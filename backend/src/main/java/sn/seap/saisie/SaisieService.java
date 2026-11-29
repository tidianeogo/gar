package sn.seap.saisie;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.acces.*;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.calcul.Bandes;
import sn.seap.calcul.CalculDemande;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.parametrage.*;
import sn.seap.plateforme.TenantRepository;
import sn.seap.resultats.*;
import sn.seap.saisie.SaisieVues.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Saisie et validation des deux mesures indépendantes :
 * l'avancement physique (agent de suivi physique) et le décaissement (agent financier).
 * Chaque agent ne voit que sa propre saisie ; les deux ne se rencontrent qu'à la validation et au calcul.
 */
@Service
public class SaisieService {
    public static final String AVANCEMENT = "AVANCEMENT";
    public static final String DECAISSEMENT = "DECAISSEMENT";
    private static final BigDecimal CENT = BigDecimal.valueOf(100);
    private static final MathContext MC = MathContext.DECIMAL64;

    private final DeclAvancementRepository declAv;
    private final LigneAvancementRepository lignesAv;
    private final JalonFranchiRepository franchis;
    private final DeclDecaissementRepository declDec;
    private final ValidationRepository validations;
    private final PieceRepository pieces;
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final PhaseNoeudRepository phases;
    private final JalonRepository jalons;
    private final LigneBudgetRepository budgets;
    private final PeriodeRepository periodes;
    private final UtilisateurRepository utilisateurs;
    private final PerimetreService perimetre;
    private final ParametreService parametres;
    private final TenantRepository tenants;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ApplicationEventPublisher events;
    private final sn.seap.livrables.LivrableService livrables;

    public SaisieService(sn.seap.livrables.LivrableService livrables, DeclAvancementRepository declAv, LigneAvancementRepository lignesAv, JalonFranchiRepository franchis,
                         DeclDecaissementRepository declDec, ValidationRepository validations, PieceRepository pieces,
                         NoeudRepository noeuds, NiveauRepository niveaux, PhaseNoeudRepository phases, JalonRepository jalons,
                         LigneBudgetRepository budgets, PeriodeRepository periodes, UtilisateurRepository utilisateurs,
                         PerimetreService perimetre, ParametreService parametres, TenantRepository tenants,
                         AuditService audit, UtilisateurCourant courant, ApplicationEventPublisher events) {
        this.declAv = declAv; this.lignesAv = lignesAv; this.franchis = franchis; this.declDec = declDec;
        this.validations = validations; this.pieces = pieces; this.noeuds = noeuds; this.niveaux = niveaux;
        this.phases = phases; this.jalons = jalons; this.budgets = budgets; this.periodes = periodes;
        this.utilisateurs = utilisateurs; this.perimetre = perimetre; this.parametres = parametres; this.tenants = tenants;
        this.audit = audit; this.courant = courant; this.events = events; this.livrables = livrables;
    }

    // ================================================================ tâches de saisie

    /** Nœuds de saisie sur lesquels l'utilisateur doit déclarer, avec l'état de sa déclaration pour la période. */
    @Transactional(readOnly = true)
    public List<Tache> mesTaches(UUID periodeId) {
        Periode p = periode(periodeId);
        UUID moi = courant.id();
        Set<UUID> feuillesAv = new LinkedHashSet<>(), feuillesDec = new LinkedHashSet<>();
        Set<UUID> niveauxSaisie = niveaux.findAll().stream().filter(Niveau::isPorteSaisie).map(Niveau::getId).collect(Collectors.toSet());
        Map<UUID, Noeud> parId = new HashMap<>();
        for (Affectation a : perimetre.affectationsActives(moi)) {
            boolean av = a.getRole().getPermissions().contains(Permission.SAISIR_AVANCEMENT);
            boolean dec = a.getRole().getPermissions().contains(Permission.SAISIR_DECAISSEMENT);
            if (!av && !dec) continue;
            List<Noeud> cibles;
            if (a.getNoeudId() == null) cibles = noeuds.findAll();
            else {
                Noeud n = noeuds.findById(a.getNoeudId()).orElse(null);
                if (n == null) continue;
                cibles = a.isInclutDescendants() ? noeuds.findByCheminStartingWithOrderByCheminAsc(n.getChemin()) : List.of(n);
            }
            for (Noeud c : cibles) {
                if (!niveauxSaisie.contains(c.getNiveauId())) continue;
                parId.put(c.getId(), c);
                if (av) feuillesAv.add(c.getId());
                if (dec) feuillesDec.add(c.getId());
            }
        }
        // chemin lisible (« 1 Infrastructures › 1.2 Connectivité ») à partir des ancêtres, lus en une requête
        Set<UUID> anc = new HashSet<>();
        parId.values().forEach(n -> anc.addAll(n.ancetres()));
        Map<UUID, Noeud> ancetres = noeuds.findAllById(anc).stream().collect(Collectors.toMap(Noeud::getId, x -> x));
        Map<UUID, String> chemins = new HashMap<>();
        parId.values().forEach(n -> chemins.put(n.getId(), n.ancetres().stream().map(ancetres::get).filter(Objects::nonNull)
                .map(x -> x.getCode() + " " + x.getLibelle()).collect(Collectors.joining(" › "))));
        List<Tache> res = new ArrayList<>();
        for (UUID id : feuillesAv) {
            Noeud n = parId.get(id);
            DeclAvancement d = declAv.findByNoeudIdAndPeriodeIdOrderByVersionDesc(id, p.getId()).stream().findFirst().orElse(null);
            res.add(new Tache(id, n.getCode(), n.getLibelle(), chemins.get(id), AVANCEMENT, d == null ? null : d.getId(),
                    d == null ? "A_SAISIR" : d.getStatut().name(), p.getLimiteSaisie(), d == null ? null : d.getModifieLe()));
        }
        for (UUID id : feuillesDec) {
            Noeud n = parId.get(id);
            List<DeclDecaissement> ds = declDec.findByNoeudIdAndPeriodeIdOrderByCreeLeDesc(id, p.getId()).stream()
                    .filter(d -> d.getStatut() != StatutDeclaration.REMPLACEE).toList();
            String statut = ds.isEmpty() ? "A_SAISIR" : statutGlobal(ds.stream().map(DeclDecaissement::getStatut).toList());
            res.add(new Tache(id, n.getCode(), n.getLibelle(), chemins.get(id), DECAISSEMENT, null, statut, p.getLimiteSaisie(),
                    ds.isEmpty() ? null : ds.get(0).getModifieLe()));
        }
        res.sort(Comparator.comparing(Tache::code).thenComparing(Tache::type));
        return res;
    }

    private static String statutGlobal(List<StatutDeclaration> l) {
        for (StatutDeclaration s : List.of(StatutDeclaration.A_COMPLETER, StatutDeclaration.REJETEE, StatutDeclaration.BROUILLON,
                StatutDeclaration.SOUMISE, StatutDeclaration.VALIDEE_N1, StatutDeclaration.CONTESTEE, StatutDeclaration.VALIDEE, StatutDeclaration.FIGEE))
            if (l.contains(s)) return s.name();
        return l.get(0).name();
    }

    // ================================================================ avancement

    @Transactional(readOnly = true)
    public AvancementVue avancement(UUID noeudId, UUID periodeId) {
        Noeud n = feuille(noeudId);
        Set<Permission> perms = perimetre.permissions(n);
        if (!perms.contains(Permission.SAISIR_AVANCEMENT) && !perms.contains(Permission.LIRE_SAISIES))
            throw ApiException.interdit("Vous n'avez pas accès à l'avancement de ce nœud");
        Periode p = periode(periodeId);
        DeclAvancement d = declAv.findByNoeudIdAndPeriodeIdOrderByVersionDesc(noeudId, p.getId()).stream().findFirst().orElse(null);
        return vueAvancement(n, p, d, perms.contains(Permission.SAISIR_AVANCEMENT));
    }

    AvancementVue vueAvancement(Noeud n, Periode p, DeclAvancement d, boolean agent) {
        List<PhaseNoeud> ph = phases.findByNoeudIdOrderByRangAsc(n.getId());
        // référence : dernière déclaration retenue d'une période antérieure
        DeclAvancement prec = declAv.retenuesJusqua(n.getId(), p.getDebut().minusDays(1), StatutDeclaration.RETENUS).stream().findFirst().orElse(null);
        Map<UUID, BigDecimal> tauxPrec = taux(prec);
        Set<UUID> franchisPrec = prec == null ? Set.of() : franchis.findByDeclId(prec.getId()).stream().map(JalonFranchi::getJalonId).collect(Collectors.toSet());
        Map<UUID, BigDecimal> tauxCour = taux(d);
        Map<UUID, String> modes = d == null ? Map.of() : lignesAv.findByDeclId(d.getId()).stream()
                .collect(Collectors.toMap(LigneAvancement::getPhaseNoeudId, LigneAvancement::getMode));
        Set<UUID> franchisCour = d == null ? Set.of() : franchis.findByDeclId(d.getId()).stream().map(JalonFranchi::getJalonId).collect(Collectors.toSet());
        Map<UUID, List<Jalon>> js = jalons.findByPhaseNoeudIdIn(ph.stream().map(PhaseNoeud::getId).toList()).stream()
                .collect(Collectors.groupingBy(Jalon::getPhaseNoeudId));
        BigDecimal appPrec = BigDecimal.ZERO;
        List<PhaseSaisie> lignes = new ArrayList<>();
        for (PhaseNoeud x : ph) {
            BigDecimal tp = tauxPrec.getOrDefault(x.getId(), BigDecimal.ZERO);
            appPrec = appPrec.add(x.getPoids().multiply(tp, MC).divide(CENT, MC));
            List<JalonSaisie> jl = js.getOrDefault(x.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(Jalon::getDatePrevue, Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(j -> new JalonSaisie(j.getId(), j.getLibelle(), j.getPoidsDansPhase(), j.getDatePrevue(), j.isPreuveRequise(),
                            franchisPrec.contains(j.getId()), d == null ? franchisPrec.contains(j.getId()) : franchisCour.contains(j.getId())))
                    .toList();
            lignes.add(new PhaseSaisie(x.getId(), x.getCode(), x.getLibelle(), x.getPoids(), tp,
                    d == null ? tp : tauxCour.getOrDefault(x.getId(), BigDecimal.ZERO),
                    jl.isEmpty() ? "ESTIME" : modes.getOrDefault(x.getId(), "JALONS"), jl));
        }
        boolean modifiable = agent && periodeOuverte(p) && (d == null || StatutDeclaration.EDITABLES.contains(d.getStatut()));
        return new AvancementVue(d == null ? null : d.getId(), n.getId(), n.getCode() + " · " + n.getLibelle(), p.getId(), p.getLibelle(),
                d == null ? null : nomAgent(d.getAgentId()), d == null ? "A_SAISIR" : d.getStatut().name(), d == null ? 0 : d.getVersion(),
                d == null ? null : d.getCommentaire(), d == null ? null : d.getAppDeclare(), appPrec.setScale(2, RoundingMode.HALF_UP),
                lignes, d == null ? List.of() : historique(d.getId()), d == null ? List.of() : pieces(d.getId()), modifiable);
    }

    private Map<UUID, BigDecimal> taux(DeclAvancement d) {
        if (d == null) return Map.of();
        return lignesAv.findByDeclId(d.getId()).stream().collect(Collectors.toMap(LigneAvancement::getPhaseNoeudId, LigneAvancement::getTauxAchevement));
    }

    public record LigneForm(UUID phaseId, BigDecimal taux) {}
    public record AvancementForm(UUID noeudId, UUID periodeId, List<LigneForm> lignes, List<UUID> jalonsFranchis, String commentaire) {}

    /** Enregistre le brouillon de l'agent physique (création ou mise à jour). */
    @Transactional
    public AvancementVue enregistrerAvancement(AvancementForm f) {
        Noeud n = feuille(f.noeudId());
        perimetre.exiger(n, Permission.SAISIR_AVANCEMENT);
        Periode p = periode(f.periodeId());
        if (!periodeOuverte(p)) throw ApiException.conflit("La période " + p.getLibelle() + " n'est pas ouverte à la saisie");
        DeclAvancement d = declAv.findByNoeudIdAndPeriodeIdOrderByVersionDesc(n.getId(), p.getId()).stream().findFirst().orElse(null);
        if (d != null && !StatutDeclaration.EDITABLES.contains(d.getStatut())) {
            if (d.getStatut() == StatutDeclaration.REJETEE || d.getStatut() == StatutDeclaration.CONTESTEE) {
                DeclAvancement nouvelle = new DeclAvancement();
                nouvelle.setNoeudId(n.getId());
                nouvelle.setPeriodeId(p.getId());
                nouvelle.setVersion(d.getVersion() + 1);
                nouvelle.setRemplaceId(d.getId());
                d = nouvelle;
            } else throw ApiException.conflit("La déclaration est " + d.getStatut().name().toLowerCase().replace('_', ' ') + " : elle n'est plus modifiable");
        }
        if (d == null) {
            d = new DeclAvancement();
            d.setNoeudId(n.getId());
            d.setPeriodeId(p.getId());
        }
        d.setAgentId(courant.id());
        d.setCommentaire(f.commentaire());
        d = declAv.save(d);

        List<PhaseNoeud> ph = phases.findByNoeudIdOrderByRangAsc(n.getId());
        Map<UUID, List<Jalon>> js = jalons.findByPhaseNoeudIdIn(ph.stream().map(PhaseNoeud::getId).toList()).stream()
                .collect(Collectors.groupingBy(Jalon::getPhaseNoeudId));
        Set<UUID> coches = f.jalonsFranchis() == null ? Set.of() : new HashSet<>(f.jalonsFranchis());
        Map<UUID, BigDecimal> saisis = new HashMap<>();
        if (f.lignes() != null) f.lignes().forEach(l -> saisis.put(l.phaseId(), l.taux()));

        lignesAv.deleteByDeclId(d.getId());
        franchis.deleteByDeclId(d.getId());
        lignesAv.flush();
        BigDecimal app = BigDecimal.ZERO;
        for (PhaseNoeud x : ph) {
            List<Jalon> jx = js.getOrDefault(x.getId(), List.of());
            BigDecimal t;
            String mode;
            if (!jx.isEmpty()) {
                // Après planification, Ai = somme des poids des jalons franchis (mesure vérifiable).
                mode = "JALONS";
                t = BigDecimal.ZERO;
                for (Jalon j : jx) {
                    if (coches.contains(j.getId())) {
                        t = t.add(j.getPoidsDansPhase());
                        JalonFranchi jf = new JalonFranchi();
                        jf.setDeclId(d.getId());
                        jf.setJalonId(j.getId());
                        franchis.save(jf);
                    }
                }
                t = t.min(CENT);
            } else {
                mode = "ESTIME";
                t = saisis.getOrDefault(x.getId(), BigDecimal.ZERO);
                if (t == null) t = BigDecimal.ZERO;
                if (t.signum() < 0 || t.compareTo(CENT) > 0) throw ApiException.invalide("Phase " + x.getCode() + " : le taux doit être compris entre 0 et 100 %");
            }
            LigneAvancement l = new LigneAvancement();
            l.setDeclId(d.getId());
            l.setPhaseNoeudId(x.getId());
            l.setTauxAchevement(t);
            l.setMode(mode);
            lignesAv.save(l);
            app = app.add(x.getPoids().multiply(t, MC).divide(CENT, MC));
        }
        d.setAppDeclare(app.setScale(4, RoundingMode.HALF_UP));
        d.setModifieLe(OffsetDateTime.now());
        declAv.save(d);
        audit.tracer("AVANCEMENT_ENREGISTRE", AVANCEMENT, d.getId(), n.getCode() + " " + p.getCode() + " APP=" + d.getAppDeclare());
        return vueAvancement(n, p, d, true);
    }

    @Transactional
    public AvancementVue soumettreAvancement(UUID id) {
        DeclAvancement d = declAv.findById(id).orElseThrow(() -> ApiException.introuvable("Déclaration"));
        Noeud n = feuille(d.getNoeudId());
        perimetre.exiger(n, Permission.SAISIR_AVANCEMENT);
        Periode p = periode(d.getPeriodeId());
        if (!periodeOuverte(p)) throw ApiException.conflit("La période n'est pas ouverte");
        if (!StatutDeclaration.EDITABLES.contains(d.getStatut())) throw ApiException.conflit("Déclaration déjà soumise");
        // Preuve obligatoire pour franchir un jalon qui l'exige
        DeclAvancement prec = declAv.retenuesJusqua(n.getId(), p.getDebut().minusDays(1), StatutDeclaration.RETENUS).stream().findFirst().orElse(null);
        Set<UUID> avant = prec == null ? Set.of() : franchis.findByDeclId(prec.getId()).stream().map(JalonFranchi::getJalonId).collect(Collectors.toSet());
        boolean preuveExigee = franchis.findByDeclId(id).stream().map(JalonFranchi::getJalonId).filter(j -> !avant.contains(j))
                .map(jalons::findById).flatMap(Optional::stream).anyMatch(Jalon::isPreuveRequise);
        if (preuveExigee && pieces.countByObjetId(id) == 0)
            throw ApiException.invalide("Un jalon franchi exige une preuve : joignez un procès-verbal, une photo ou un rapport avant de soumettre");
        d.setStatut(StatutDeclaration.SOUMISE);
        d.setSoumiseLe(OffsetDateTime.now());
        declAv.save(d);
        audit.tracer("AVANCEMENT_SOUMIS", AVANCEMENT, id, n.getCode() + " " + p.getCode());
        demanderCalcul(n, p); // complétude
        return vueAvancement(n, p, d, true);
    }

    // ================================================================ décaissement

    @Transactional(readOnly = true)
    public DecaissementsVue decaissements(UUID noeudId, UUID periodeId) {
        Noeud n = feuille(noeudId);
        Set<Permission> perms = perimetre.permissions(n);
        if (!perms.contains(Permission.SAISIR_DECAISSEMENT) && !perms.contains(Permission.LIRE_SAISIES))
            throw ApiException.interdit("Vous n'avez pas accès aux décaissements de ce nœud");
        return vueDecaissements(n, periode(periodeId), perms.contains(Permission.SAISIR_DECAISSEMENT));
    }

    DecaissementsVue vueDecaissements(Noeud n, Periode p, boolean agent) {
        boolean initial = "INITIAL".equals(parametres.texte(ParametresParDefaut.BUDGET_REFERENCE));
        List<LigneBudget> lb = budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId());
        // cumul payé retenu avant la période, par ligne
        Map<UUID, BigDecimal> payeAvant = new HashMap<>();
        Map<UUID, Periode> pers = periodes.findAll().stream().collect(Collectors.toMap(Periode::getId, Function.identity()));
        for (DeclDecaissement x : declDec.findByNoeudIdOrderByCreeLeDesc(n.getId())) {
            Periode px = pers.get(x.getPeriodeId());
            if (px != null && px.getFin().isBefore(p.getDebut()) && StatutDeclaration.RETENUS.contains(x.getStatut()) && x.getLigneBudgetId() != null)
                payeAvant.merge(x.getLigneBudgetId(), x.getMontantPaye(), BigDecimal::add);
        }
        Map<UUID, String> libLignes = lb.stream().collect(Collectors.toMap(LigneBudget::getId, LigneBudget::getLibelle));
        List<DecaissementVue> decls = declDec.findByNoeudIdAndPeriodeIdOrderByCreeLeDesc(n.getId(), p.getId()).stream()
                .filter(d -> d.getStatut() != StatutDeclaration.REMPLACEE)
                .map(d -> vueDecaissement(d, libLignes, agent && periodeOuverte(p))).toList();
        String devise = tenants.findById(TenantContext.require()).map(t -> t.getDevise()).orElse("XOF");
        return new DecaissementsVue(n.getId(), n.getCode() + " · " + n.getLibelle(), p.getId(), p.getLibelle(), devise,
                lb.stream().map(b -> new LigneBudgetSaisie(b.getId(), b.getLibelle(), b.getSourceFinancement(),
                        initial ? b.getMontantInitial() : b.getMontantRevise(), payeAvant.getOrDefault(b.getId(), BigDecimal.ZERO))).toList(),
                decls, livrables.deblocage(n, BigDecimal.ZERO, null));
    }

    DecaissementVue vueDecaissement(DeclDecaissement d, Map<UUID, String> libLignes, boolean agentEtOuverte) {
        return new DecaissementVue(d.getId(), d.getLigneBudgetId(), libLignes.get(d.getLigneBudgetId()), nomAgent(d.getAgentId()),
                d.getMontantEngage(), d.getMontantLiquide(), d.getMontantPaye(), d.getReferenceComptable(), d.getStatut().name(),
                d.getVersion(), d.getCommentaire(), historique(d.getId()), pieces(d.getId()),
                agentEtOuverte && StatutDeclaration.EDITABLES.contains(d.getStatut()));
    }

    public record DecaissementForm(UUID id, UUID noeudId, UUID periodeId, UUID ligneBudgetId, BigDecimal montantEngage,
                                   BigDecimal montantLiquide, BigDecimal montantPaye, String referenceComptable, String commentaire) {}

    @Transactional
    public DecaissementsVue enregistrerDecaissement(DecaissementForm f) {
        Noeud n = feuille(f.noeudId());
        perimetre.exiger(n, Permission.SAISIR_DECAISSEMENT);
        Periode p = periode(f.periodeId());
        if (!periodeOuverte(p)) throw ApiException.conflit("La période " + p.getLibelle() + " n'est pas ouverte à la saisie");
        if (f.ligneBudgetId() == null) throw ApiException.invalide("Choisissez la ligne budgétaire imputée");
        LigneBudget lb = budgets.findById(f.ligneBudgetId()).filter(b -> b.getNoeudId().equals(n.getId()))
                .orElseThrow(() -> ApiException.invalide("Ligne budgétaire inconnue pour ce nœud"));
        BigDecimal eng = nz(f.montantEngage()), liq = nz(f.montantLiquide()), pay = nz(f.montantPaye());
        if (eng.signum() < 0 || liq.signum() < 0 || pay.signum() < 0) throw ApiException.invalide("Les montants doivent être positifs");
        if (pay.compareTo(liq) > 0 || liq.compareTo(eng) > 0)
            throw ApiException.invalide("Ordre de la dépense non respecté : payé ≤ liquidé ≤ engagé");
        DeclDecaissement d;
        if (f.id() != null) {
            d = declDec.findById(f.id()).orElseThrow(() -> ApiException.introuvable("Déclaration"));
            if (!d.getNoeudId().equals(n.getId())) throw ApiException.invalide("Déclaration d'un autre nœud");
            if (!StatutDeclaration.EDITABLES.contains(d.getStatut())) {
                if (d.getStatut() == StatutDeclaration.REJETEE || d.getStatut() == StatutDeclaration.CONTESTEE) {
                    DeclDecaissement nv = new DeclDecaissement();
                    nv.setNoeudId(n.getId());
                    nv.setPeriodeId(p.getId());
                    nv.setVersion(d.getVersion() + 1);
                    nv.setRemplaceId(d.getId());
                    d.setStatut(StatutDeclaration.REMPLACEE);
                    declDec.save(d);
                    d = nv;
                } else throw ApiException.conflit("Cette déclaration n'est plus modifiable");
            }
        } else {
            d = new DeclDecaissement();
            d.setNoeudId(n.getId());
            d.setPeriodeId(p.getId());
        }
        d.setLigneBudgetId(lb.getId());
        d.setAgentId(courant.id());
        d.setMontantEngage(eng);
        d.setMontantLiquide(liq);
        d.setMontantPaye(pay);
        d.setReferenceComptable(f.referenceComptable());
        d.setCommentaire(f.commentaire());
        d.setModifieLe(OffsetDateTime.now());
        d = declDec.save(d);
        audit.tracer("DECAISSEMENT_ENREGISTRE", DECAISSEMENT, d.getId(), n.getCode() + " " + p.getCode() + " payé=" + pay);
        return vueDecaissements(n, p, true);
    }

    @Transactional
    public void supprimerDecaissement(UUID id) {
        DeclDecaissement d = declDec.findById(id).orElseThrow(() -> ApiException.introuvable("Déclaration"));
        Noeud n = feuille(d.getNoeudId());
        perimetre.exiger(n, Permission.SAISIR_DECAISSEMENT);
        if (d.getStatut() != StatutDeclaration.BROUILLON) throw ApiException.conflit("Seul un brouillon peut être supprimé");
        declDec.delete(d);
        audit.tracer("DECAISSEMENT_SUPPRIME", DECAISSEMENT, id, n.getCode());
    }

    @Transactional
    public DecaissementsVue soumettreDecaissement(UUID id) {
        DeclDecaissement d = declDec.findById(id).orElseThrow(() -> ApiException.introuvable("Déclaration"));
        Noeud n = feuille(d.getNoeudId());
        perimetre.exiger(n, Permission.SAISIR_DECAISSEMENT);
        Periode p = periode(d.getPeriodeId());
        if (!periodeOuverte(p)) throw ApiException.conflit("La période n'est pas ouverte");
        if (!StatutDeclaration.EDITABLES.contains(d.getStatut())) throw ApiException.conflit("Déclaration déjà soumise");
        // Déblocage : les livrables conditionnants validés plafonnent le cumul payé
        livrables.controlerPaiement(n, d.getMontantPaye(), d.getId(), false);
        BigDecimal seuil = parametres.nombre(ParametresParDefaut.SEUIL_PREUVE_DECAISSEMENT);
        if (d.getMontantPaye().compareTo(seuil) > 0 && pieces.countByObjetId(id) == 0)
            throw ApiException.invalide("Au-delà de " + java.text.NumberFormat.getIntegerInstance(java.util.Locale.FRANCE).format(seuil) + " payés, une pièce comptable est obligatoire : joignez-la avant de soumettre");
        d.setStatut(StatutDeclaration.SOUMISE);
        d.setSoumiseLe(OffsetDateTime.now());
        declDec.save(d);
        audit.tracer("DECAISSEMENT_SOUMIS", DECAISSEMENT, id, n.getCode() + " " + p.getCode());
        demanderCalcul(n, p);
        return vueDecaissements(n, p, true);
    }

    // ================================================================ validation

    /** Déclarations en attente d'une décision de l'utilisateur, regroupées par nœud. */
    @Transactional(readOnly = true)
    public List<AValider> aValider(UUID periodeId) {
        int etapes = parametres.entier(ParametresParDefaut.CIRCUIT_VALIDATION);
        UUID moi = courant.id();
        Map<UUID, Noeud> cache = new HashMap<>();
        Map<UUID, Set<UUID>> cibles = new LinkedHashMap<>(); // noeud -> périodes
        List<StatutDeclaration> st = List.of(StatutDeclaration.SOUMISE, StatutDeclaration.VALIDEE_N1);
        for (DeclAvancement d : declAv.findByStatutIn(st))
            if (periodeId == null || periodeId.equals(d.getPeriodeId())) cibles.computeIfAbsent(d.getNoeudId(), k -> new LinkedHashSet<>()).add(d.getPeriodeId());
        for (DeclDecaissement d : declDec.findByStatutIn(st))
            if (periodeId == null || periodeId.equals(d.getPeriodeId())) cibles.computeIfAbsent(d.getNoeudId(), k -> new LinkedHashSet<>()).add(d.getPeriodeId());
        List<AValider> res = new ArrayList<>();
        for (Map.Entry<UUID, Set<UUID>> e : cibles.entrySet()) {
            Noeud n = cache.computeIfAbsent(e.getKey(), k -> noeuds.findById(k).orElse(null));
            if (n == null) continue;
            Set<Permission> perms = perimetre.permissions(n);
            for (UUID per : e.getValue()) {
                Periode p = periodes.findById(per).orElseThrow();
                DeclAvancement av = declAv.findByNoeudIdAndPeriodeIdOrderByVersionDesc(n.getId(), per).stream().findFirst().orElse(null);
                List<DeclDecaissement> decs = declDec.findByNoeudIdAndPeriodeIdOrderByCreeLeDesc(n.getId(), per).stream()
                        .filter(d -> d.getStatut() != StatutDeclaration.REMPLACEE).toList();
                boolean pAv = av != null && peutDecider(av.getStatut(), av.getAgentId(), perms, etapes, moi);
                boolean pDec = decs.stream().anyMatch(d -> peutDecider(d.getStatut(), d.getAgentId(), perms, etapes, moi));
                if (!pAv && !pDec) continue;
                res.add(aValider(n, p, av, decs, pAv, pDec));
            }
        }
        res.sort(Comparator.comparing(AValider::code));
        return res;
    }

    private AValider aValider(Noeud n, Periode p, DeclAvancement av, List<DeclDecaissement> decs, boolean pAv, boolean pDec) {
        // IEB provisoire : avancement déclaré et cumul des décaissements (retenus + déclarés de la période)
        DecaissementsVue dv = vueDecaissements(n, p, false);
        BigDecimal budget = dv.lignes().stream().map(LigneBudgetSaisie::montantReference).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal payeAvant = dv.lignes().stream().map(LigneBudgetSaisie::payeCumulAvant).reduce(BigDecimal.ZERO, BigDecimal::add);
        String def = parametres.texte(ParametresParDefaut.DEF_CONSOMME);
        BigDecimal periode = decs.stream().map(d -> switch (def) {
            case "ENGAGE" -> d.getMontantEngage();
            case "LIQUIDE" -> d.getMontantLiquide();
            default -> d.getMontantPaye();
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal app = av == null ? null : av.getAppDeclare();
        BigDecimal tcb = budget.signum() > 0 ? payeAvant.add(periode).multiply(CENT).divide(budget, MC).setScale(2, RoundingMode.HALF_UP) : null;
        BigDecimal ieb = app != null && tcb != null && tcb.signum() > 0 ? app.divide(tcb, MC).setScale(2, RoundingMode.HALF_UP) : null;
        return new AValider(n.getId(), n.getCode(), n.getLibelle(), p.getId(), p.getLibelle(),
                av == null ? null : vueAvancement(n, p, av, false), dv.declarations(), app, tcb, ieb,
                Bandes.classer(ieb, parametres.seuilsIeb()), pAv, pDec);
    }

    private boolean peutDecider(StatutDeclaration s, UUID agent, Set<Permission> perms, int etapes, UUID moi) {
        if (moi.equals(agent)) return false; // nul ne valide sa propre saisie
        if (s == StatutDeclaration.SOUMISE) return perms.contains(Permission.VALIDER_N1) || (etapes == 1 && perms.contains(Permission.VALIDER_N2));
        if (s == StatutDeclaration.VALIDEE_N1) return perms.contains(Permission.VALIDER_N2);
        return false;
    }

    public record DecisionForm(String objetType, UUID objetId, String decision, String motif) {}

    @Transactional
    public void decider(DecisionForm f) {
        if (!List.of("VALIDE", "REJETE", "A_COMPLETER").contains(f.decision())) throw ApiException.invalide("Décision inconnue");
        if (!"VALIDE".equals(f.decision()) && (f.motif() == null || f.motif().isBlank()))
            throw ApiException.invalide("Un motif est obligatoire pour un rejet ou une demande de complément");
        int etapes = parametres.entier(ParametresParDefaut.CIRCUIT_VALIDATION);
        UUID moi = courant.id();
        boolean av = AVANCEMENT.equals(f.objetType());
        if (!av && !DECAISSEMENT.equals(f.objetType())) throw ApiException.invalide("Type d'objet inconnu");
        DeclAvancement da = av ? declAv.findById(f.objetId()).orElseThrow(() -> ApiException.introuvable("Déclaration")) : null;
        DeclDecaissement dd = av ? null : declDec.findById(f.objetId()).orElseThrow(() -> ApiException.introuvable("Déclaration"));
        StatutDeclaration s = av ? da.getStatut() : dd.getStatut();
        UUID agent = av ? da.getAgentId() : dd.getAgentId();
        Noeud n = feuille(av ? da.getNoeudId() : dd.getNoeudId());
        Periode p = periode(av ? da.getPeriodeId() : dd.getPeriodeId());
        if ("CLOTUREE".equals(p.getStatut())) throw ApiException.conflit("La période est clôturée");
        Set<Permission> perms = perimetre.permissions(n);
        if (!peutDecider(s, agent, perms, etapes, moi)) throw ApiException.interdit("Cette déclaration n'attend pas votre décision");

        int etape = s == StatutDeclaration.SOUMISE ? 1 : 2;
        StatutDeclaration nouveau = switch (f.decision()) {
            case "REJETE" -> StatutDeclaration.REJETEE;
            case "A_COMPLETER" -> StatutDeclaration.A_COMPLETER;
            default -> (etape == 1 && etapes >= 2) ? StatutDeclaration.VALIDEE_N1 : StatutDeclaration.VALIDEE;
        };
        // Un paiement ne devient définitif que si les livrables le débloquent toujours (déjà compté dans le cumul)
        if (!av && nouveau == StatutDeclaration.VALIDEE) livrables.controlerPaiement(n, dd.getMontantPaye(), dd.getId(), true);
        if (av) { da.setStatut(nouveau); declAv.save(da); } else { dd.setStatut(nouveau); declDec.save(dd); }
        Validation v = new Validation();
        v.setObjetType(f.objetType());
        v.setObjetId(f.objetId());
        v.setEtape(etape);
        v.setValidateurId(moi);
        v.setDecision(f.decision());
        v.setMotif(f.motif());
        validations.save(v);
        audit.tracer("DECISION_" + f.decision(), f.objetType(), f.objetId(), n.getCode() + " " + p.getCode() + " étape " + etape + " → " + nouveau
                + (f.motif() == null ? "" : " ; " + f.motif()));
        demanderCalcul(n, p);
    }

    /** Le contrôleur S&E conteste une saisie validée après vérification terrain : elle sort des consolidations. */
    @Transactional
    public void contester(String objetType, UUID id, String motif) {
        if (motif == null || motif.isBlank()) throw ApiException.invalide("Le constat est obligatoire");
        boolean av = AVANCEMENT.equals(objetType);
        DeclAvancement da = av ? declAv.findById(id).orElseThrow(() -> ApiException.introuvable("Déclaration")) : null;
        DeclDecaissement dd = av ? null : declDec.findById(id).orElseThrow(() -> ApiException.introuvable("Déclaration"));
        Noeud n = feuille(av ? da.getNoeudId() : dd.getNoeudId());
        perimetre.exiger(n, Permission.CONTESTER);
        StatutDeclaration s = av ? da.getStatut() : dd.getStatut();
        if (s != StatutDeclaration.VALIDEE) throw ApiException.conflit("Seule une déclaration validée et non figée peut être contestée");
        if (av) { da.setStatut(StatutDeclaration.CONTESTEE); declAv.save(da); } else { dd.setStatut(StatutDeclaration.CONTESTEE); declDec.save(dd); }
        Validation v = new Validation();
        v.setObjetType(objetType);
        v.setObjetId(id);
        v.setEtape(9);
        v.setValidateurId(courant.id());
        v.setDecision("CONTESTE");
        v.setMotif(motif);
        validations.save(v);
        Periode p = periode(av ? da.getPeriodeId() : dd.getPeriodeId());
        audit.tracer("SAISIE_CONTESTEE", objetType, id, n.getCode() + " ; " + motif);
        demanderCalcul(n, p);
    }

    /** Clôture : les déclarations validées de la période sont figées. */
    @Transactional
    public int figer(UUID periodeId) {
        int nb = 0;
        for (DeclAvancement d : declAv.findByStatutIn(List.of(StatutDeclaration.VALIDEE)))
            if (d.getPeriodeId().equals(periodeId)) { d.setStatut(StatutDeclaration.FIGEE); declAv.save(d); nb++; }
        for (DeclDecaissement d : declDec.findByStatutIn(List.of(StatutDeclaration.VALIDEE)))
            if (d.getPeriodeId().equals(periodeId)) { d.setStatut(StatutDeclaration.FIGEE); declDec.save(d); nb++; }
        audit.tracer("PERIODE_FIGEE", "PERIODE", periodeId, nb + " déclaration(s) figée(s)");
        return nb;
    }

    // ================================================================ utilitaires

    private Noeud feuille(UUID id) {
        Noeud n = noeuds.findById(id).orElseThrow(() -> ApiException.introuvable("Nœud"));
        if (!niveaux.findById(n.getNiveauId()).map(Niveau::isPorteSaisie).orElse(false))
            throw ApiException.invalide("Les saisies se font au niveau le plus bas de l'arbre");
        return n;
    }

    private Periode periode(UUID id) {
        if (id != null) return periodes.findById(id).orElseThrow(() -> ApiException.introuvable("Période"));
        LocalDate auj = LocalDate.now();
        return periodes.findAllByOrderByDebutAsc().stream().filter(p -> !p.getDebut().isAfter(auj))
                .reduce((a, b) -> b).orElseThrow(() -> ApiException.invalide("Aucune période n'est définie"));
    }

    private static boolean periodeOuverte(Periode p) { return "OUVERTE".equals(p.getStatut()); }

    private String nomAgent(UUID id) {
        return id == null ? null : utilisateurs.findById(id).map(Utilisateur::nomComplet).orElse("?");
    }

    private List<ValidationVue> historique(UUID objetId) {
        return validations.findByObjetIdOrderByHorodatageAsc(objetId).stream()
                .map(v -> new ValidationVue(v.getEtape(), nomAgent(v.getValidateurId()), v.getDecision(), v.getMotif(), v.getHorodatage()))
                .toList();
    }

    List<PieceVue> pieces(UUID objetId) {
        return pieces.findByObjetIdOrderByDeposeLeAsc(objetId).stream().map(PieceService::vue).toList();
    }

    private void demanderCalcul(Noeud n, Periode p) {
        events.publishEvent(new CalculDemande(TenantContext.require(), n.getId(), p.getId()));
    }

    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
}
