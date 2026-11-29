package sn.seap.livrables;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.acces.PerimetreService;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.acces.Utilisateur;
import sn.seap.acces.UtilisateurRepository;
import sn.seap.calcul.CalculDemande;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.parametrage.*;
import sn.seap.resultats.*;
import sn.seap.saisie.*;
import sn.seap.saisie.SaisieVues.PieceVue;
import sn.seap.saisie.SaisieVues.ValidationVue;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Livrables pondérés des programmes, actions et activités, et règle de déblocage des paiements
 * (conception v0.2, § 11).
 * <pre>
 *   part débloquée (%) = avance de démarrage + Σ poids des livrables conditionnants validés / Σ poids conditionnants × 100
 *   plafond payable    = budget de référence × min(100, part débloquée) / 100
 * </pre>
 * Un livrable conditionnant échu et non validé d'un niveau supérieur suspend tous les paiements en dessous.
 */
@Service
public class LivrableService {
    public static final String LIVRABLE = "LIVRABLE";
    private static final BigDecimal CENT = BigDecimal.valueOf(100);
    private static final MathContext MC = MathContext.DECIMAL64;
    /** Déclarations dont le payé compte dans le cumul contrôlé : retenues et en cours de validation. */
    private static final Set<StatutDeclaration> PAYE_ENGAGE = EnumSet.of(StatutDeclaration.SOUMISE, StatutDeclaration.VALIDEE_N1,
            StatutDeclaration.VALIDEE, StatutDeclaration.FIGEE);

    private final LivrableRepository repo;
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final LigneBudgetRepository budgets;
    private final DeclDecaissementRepository declDec;
    private final ValidationRepository validations;
    private final PieceRepository pieces;
    private final UtilisateurRepository utilisateurs;
    private final PeriodeService periodes;
    private final ParametreService parametres;
    private final PerimetreService perimetre;
    private final NoeudService noeudService;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ApplicationEventPublisher events;

    public LivrableService(LivrableRepository repo, NoeudRepository noeuds, NiveauRepository niveaux, LigneBudgetRepository budgets,
                           DeclDecaissementRepository declDec, ValidationRepository validations, PieceRepository pieces,
                           UtilisateurRepository utilisateurs, PeriodeService periodes, ParametreService parametres,
                           PerimetreService perimetre, NoeudService noeudService, AuditService audit,
                           UtilisateurCourant courant, ApplicationEventPublisher events) {
        this.repo = repo; this.noeuds = noeuds; this.niveaux = niveaux; this.budgets = budgets; this.declDec = declDec;
        this.validations = validations; this.pieces = pieces; this.utilisateurs = utilisateurs; this.periodes = periodes;
        this.parametres = parametres; this.perimetre = perimetre; this.noeudService = noeudService; this.audit = audit;
        this.courant = courant; this.events = events;
    }

    // ================================================================ vues

    public record LivrableVue(UUID id, UUID noeudId, String noeud, String code, String libelle, String description,
                              String typeLivrable, BigDecimal poids, LocalDate echeance, boolean conditionnePaiement,
                              boolean preuveRequise, String statut, boolean enRetard, String soumisPar, OffsetDateTime soumisLe,
                              String validePar, OffsetDateTime valideLe, String motif, List<PieceVue> pieces,
                              List<ValidationVue> validations, boolean modifiable, boolean peutSoumettre, boolean peutDecider) {}

    public record DeblocageVue(String mode, BigDecimal budgetReference, BigDecimal avanceDemarrage, BigDecimal partDebloquee,
                               BigDecimal plafond, BigDecimal payeCumul, BigDecimal disponible, boolean suspendu,
                               List<String> blocages, List<String> livrablesAValider) {}

    public record LivrablesNoeud(UUID noeudId, String noeud, BigDecimal sommePoids, List<LivrableVue> livrables,
                                 DeblocageVue deblocage, boolean peutDefinir) {}

    @Transactional(readOnly = true)
    public LivrablesNoeud liste(UUID noeudId) {
        Noeud n = noeudService.charger(noeudId);
        perimetre.exiger(n, Permission.LIRE);
        Set<Permission> perms = perimetre.permissions(n);
        List<Livrable> ls = repo.findByNoeudIdOrderByEcheanceAscLibelleAsc(noeudId);
        BigDecimal somme = ls.stream().map(Livrable::getPoids).reduce(BigDecimal.ZERO, BigDecimal::add);
        String lib = n.getCode() + " · " + n.getLibelle();
        return new LivrablesNoeud(n.getId(), lib, somme, ls.stream().map(l -> vue(l, lib, perms)).toList(),
                deblocage(n, BigDecimal.ZERO, null), perms.contains(Permission.PLANIFIER));
    }

    private LivrableVue vue(Livrable l, String noeud, Set<Permission> perms) {
        UUID moi = courant.id();
        boolean soumettre = l.modifiable() && peutSoumettre(perms);
        boolean decider = Livrable.SOUMIS.equals(l.getStatut()) && peutDecider(perms) && !moi.equals(l.getSoumisPar());
        List<PieceVue> pv = pieces.findByObjetIdOrderByDeposeLeAsc(l.getId()).stream().map(PieceService::vue).toList();
        List<ValidationVue> vv = validations.findByObjetIdOrderByHorodatageAsc(l.getId()).stream()
                .map(v -> new ValidationVue(v.getEtape(), nom(v.getValidateurId()), v.getDecision(), v.getMotif(), v.getHorodatage())).toList();
        return new LivrableVue(l.getId(), l.getNoeudId(), noeud, l.getCode(), l.getLibelle(), l.getDescription(), l.getTypeLivrable(),
                l.getPoids(), l.getEcheance(), l.isConditionnePaiement(), l.isPreuveRequise(), l.getStatut(),
                l.enRetardAu(LocalDate.now()), nom(l.getSoumisPar()), l.getSoumisLe(), nom(l.getValidePar()), l.getValideLe(),
                l.getMotif(), pv, vv, l.modifiable() && perms.contains(Permission.PLANIFIER), soumettre, decider);
    }

    private static boolean peutSoumettre(Set<Permission> p) { return p.contains(Permission.PLANIFIER) || p.contains(Permission.SAISIR_AVANCEMENT); }
    private static boolean peutDecider(Set<Permission> p) { return p.contains(Permission.VALIDER_N1) || p.contains(Permission.VALIDER_N2); }

    /** Livrables soumis du périmètre qui attendent une décision de l'utilisateur, et livrables en retard. */
    public record SuiviLivrables(List<LivrableVue> aValider, List<LivrableVue> enRetard) {}

    @Transactional(readOnly = true)
    public SuiviLivrables suivi() {
        Map<UUID, Noeud> visibles = noeudsVisibles();
        if (visibles.isEmpty()) return new SuiviLivrables(List.of(), List.of());
        Map<UUID, Set<Permission>> perms = new HashMap<>();
        List<LivrableVue> av = new ArrayList<>(), retard = new ArrayList<>();
        LocalDate auj = LocalDate.now();
        for (Livrable l : repo.findByNoeudIdIn(visibles.keySet())) {
            Noeud n = visibles.get(l.getNoeudId());
            Set<Permission> p = perms.computeIfAbsent(n.getId(), k -> perimetre.permissions(n));
            boolean decider = Livrable.SOUMIS.equals(l.getStatut()) && peutDecider(p) && !courant.id().equals(l.getSoumisPar());
            if (!decider && !l.enRetardAu(auj)) continue;
            LivrableVue v = vue(l, n.getCode() + " · " + n.getLibelle(), p);
            if (decider) av.add(v);
            if (l.enRetardAu(auj)) retard.add(v);
        }
        Comparator<LivrableVue> ordre = Comparator.comparing(LivrableVue::echeance, Comparator.nullsLast(Comparator.naturalOrder()));
        av.sort(ordre);
        retard.sort(ordre);
        return new SuiviLivrables(av, retard);
    }

    /** Nœuds du périmètre de lecture de l'utilisateur (sous-arbres de ses racines). */
    private Map<UUID, Noeud> noeudsVisibles() {
        Map<UUID, Noeud> res = new LinkedHashMap<>();
        UUID per = noeudService.periodeOuCourante(null);
        for (Vues.NoeudVue r : noeudService.racines(per)) {
            Noeud rn = noeudService.charger(r.id());
            if (!perimetre.peut(rn, Permission.LIRE)) continue;
            noeuds.findByCheminStartingWithOrderByCheminAsc(rn.getChemin()).forEach(x -> res.put(x.getId(), x));
        }
        return res;
    }

    // ================================================================ définition (planification)

    public record LivrableForm(String code, String libelle, String description, String typeLivrable, BigDecimal poids,
                               LocalDate echeance, Boolean conditionnePaiement, Boolean preuveRequise) {}

    @Transactional
    public Livrable creer(UUID noeudId, LivrableForm f) {
        Noeud n = noeudService.charger(noeudId);
        perimetre.exiger(n, Permission.PLANIFIER);
        Livrable l = new Livrable();
        l.setNoeudId(n.getId());
        l.setCreePar(courant.identifiant());
        appliquer(l, f, n);
        repo.save(l);
        audit.tracer("LIVRABLE_CREE", LIVRABLE, l.getId(), n.getCode() + " « " + l.getLibelle() + " » poids " + l.getPoids() + " %");
        recalculer(n);
        return l;
    }

    @Transactional
    public Livrable modifier(UUID id, LivrableForm f) {
        Livrable l = charger(id);
        Noeud n = noeudService.charger(l.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (!l.modifiable()) throw ApiException.conflit("Un livrable soumis ou validé n'est plus modifiable");
        appliquer(l, f, n);
        repo.save(l);
        audit.tracer("LIVRABLE_MODIFIE", LIVRABLE, id, n.getCode() + " « " + l.getLibelle() + " » poids " + l.getPoids() + " %");
        recalculer(n);
        return l;
    }

    @Transactional
    public void supprimer(UUID id) {
        Livrable l = charger(id);
        Noeud n = noeudService.charger(l.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (!Livrable.PREVU.equals(l.getStatut())) throw ApiException.conflit("Seul un livrable encore prévu peut être supprimé");
        repo.delete(l);
        audit.tracer("LIVRABLE_SUPPRIME", LIVRABLE, id, n.getCode() + " « " + l.getLibelle() + " »");
        recalculer(n);
    }

    private void appliquer(Livrable l, LivrableForm f, Noeud n) {
        if (f.libelle() == null || f.libelle().isBlank()) throw ApiException.invalide("Libellé du livrable requis");
        if (f.poids() == null || f.poids().signum() <= 0 || f.poids().compareTo(CENT) > 0)
            throw ApiException.invalide("Le poids doit être compris entre 0 et 100 %");
        BigDecimal autres = repo.findByNoeudIdOrderByEcheanceAscLibelleAsc(n.getId()).stream()
                .filter(x -> !x.getId().equals(l.getId())).map(Livrable::getPoids).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (autres.add(f.poids()).compareTo(CENT) > 0)
            throw ApiException.invalide("La somme des poids des livrables de " + n.getCode() + " dépasserait 100 % (déjà "
                    + autres.stripTrailingZeros().toPlainString() + " %)");
        l.setCode(f.code() == null || f.code().isBlank() ? null : f.code().trim());
        l.setLibelle(f.libelle().trim());
        l.setDescription(f.description());
        l.setTypeLivrable(f.typeLivrable());
        l.setPoids(f.poids().setScale(4, RoundingMode.HALF_UP));
        l.setEcheance(f.echeance());
        if (f.conditionnePaiement() != null) l.setConditionnePaiement(f.conditionnePaiement());
        if (f.preuveRequise() != null) l.setPreuveRequise(f.preuveRequise());
    }

    // ================================================================ cycle de vie

    @Transactional
    public LivrableVue soumettre(UUID id) {
        Livrable l = charger(id);
        Noeud n = noeudService.charger(l.getNoeudId());
        Set<Permission> perms = perimetre.permissions(n);
        if (!peutSoumettre(perms)) throw ApiException.interdit("Vous ne pouvez pas soumettre les livrables de ce nœud");
        if (!l.modifiable()) throw ApiException.conflit("Livrable déjà soumis ou validé");
        if (l.isPreuveRequise() && pieces.countByObjetId(id) == 0)
            throw ApiException.invalide("Joignez le livrable ou son procès-verbal de réception avant de le soumettre");
        l.setStatut(Livrable.SOUMIS);
        l.setSoumisPar(courant.id());
        l.setSoumisLe(OffsetDateTime.now());
        l.setMotif(null);
        repo.save(l);
        audit.tracer("LIVRABLE_SOUMIS", LIVRABLE, id, n.getCode() + " « " + l.getLibelle() + " »");
        return vue(l, n.getCode() + " · " + n.getLibelle(), perms);
    }

    @Transactional
    public LivrableVue decider(UUID id, String decision, String motif) {
        Livrable l = charger(id);
        Noeud n = noeudService.charger(l.getNoeudId());
        Set<Permission> perms = perimetre.permissions(n);
        if (!peutDecider(perms)) throw ApiException.interdit("La validation des livrables relève des validateurs de ce nœud");
        if (!Livrable.SOUMIS.equals(l.getStatut())) throw ApiException.conflit("Ce livrable n'attend pas de décision");
        if (courant.id().equals(l.getSoumisPar())) throw ApiException.interdit("Nul ne valide un livrable qu'il a lui-même soumis");
        if (!List.of("VALIDE", "REJETE").contains(decision)) throw ApiException.invalide("Décision inconnue");
        if ("REJETE".equals(decision) && (motif == null || motif.isBlank())) throw ApiException.invalide("Un motif est obligatoire pour un rejet");
        if ("VALIDE".equals(decision)) {
            l.setStatut(Livrable.VALIDE);
            l.setValidePar(courant.id());
            l.setValideLe(OffsetDateTime.now());
        } else {
            l.setStatut(Livrable.REJETE);
        }
        l.setMotif(motif);
        repo.save(l);
        Validation v = new Validation();
        v.setObjetType(LIVRABLE);
        v.setObjetId(id);
        v.setEtape(1);
        v.setValidateurId(courant.id());
        v.setDecision(decision);
        v.setMotif(motif);
        validations.save(v);
        audit.tracer("LIVRABLE_" + decision, LIVRABLE, id, n.getCode() + " « " + l.getLibelle() + " » poids " + l.getPoids()
                + " %" + (motif == null ? "" : " ; " + motif));
        recalculer(n);
        return vue(l, n.getCode() + " · " + n.getLibelle(), perms);
    }

    // ================================================================ déblocage des paiements

    /**
     * État du déblocage des paiements d'un nœud.
     * @param supplement payé supplémentaire envisagé (déclaration à soumettre), 0 pour une simple lecture
     * @param exclue     déclaration à ne pas compter dans le cumul (celle qu'on soumet), ou null
     */
    @Transactional(readOnly = true)
    public DeblocageVue deblocage(Noeud n, BigDecimal supplement, UUID exclue) {
        String mode = parametres.texte(ParametresParDefaut.DEBLOCAGE_PAIEMENTS);
        boolean initial = "INITIAL".equals(parametres.texte(ParametresParDefaut.BUDGET_REFERENCE));
        BigDecimal budget = budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId()).stream()
                .map(b -> initial ? b.getMontantInitial() : b.getMontantRevise()).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal paye = declDec.findByNoeudIdOrderByCreeLeDesc(n.getId()).stream()
                .filter(d -> PAYE_ENGAGE.contains(d.getStatut()) && !d.getId().equals(exclue))
                .map(DeclDecaissement::getMontantPaye).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (supplement != null) paye = paye.add(supplement);
        if ("DESACTIVE".equals(mode))
            return new DeblocageVue(mode, budget, null, null, null, paye, null, false, List.of(), List.of());

        LocalDate auj = LocalDate.now();
        List<String> blocages = new ArrayList<>();
        // Livrables conditionnants échus et non validés des niveaux supérieurs (et du nœud en mode ECHEANCE)
        List<Noeud> anc = noeuds.findByIdInOrderByProfondeurAscCodeAsc(n.ancetres());
        Map<UUID, Noeud> parId = new HashMap<>();
        anc.forEach(a -> parId.put(a.getId(), a));
        Set<UUID> controles = new LinkedHashSet<>(parId.keySet());
        if ("ECHEANCE".equals(mode)) { controles.add(n.getId()); parId.put(n.getId(), n); }
        for (Livrable l : repo.findByNoeudIdIn(controles)) {
            if (l.isConditionnePaiement() && l.enRetardAu(auj)) {
                Noeud x = parId.get(l.getNoeudId());
                blocages.add("« " + l.getLibelle() + " » (" + x.getCode() + ", échéance " + date(l.getEcheance()) + ") n'est pas validé");
            }
        }

        BigDecimal avance = null, part = null, plafond = null, dispo = null;
        List<String> aValider = new ArrayList<>();
        List<Livrable> propres = repo.findByNoeudIdOrderByEcheanceAscLibelleAsc(n.getId()).stream()
                .filter(Livrable::isConditionnePaiement).toList();
        if ("PRORATA".equals(mode) && !propres.isEmpty()) {
            avance = parametres.nombre(ParametresParDefaut.AVANCE_DEMARRAGE);
            BigDecimal total = propres.stream().map(Livrable::getPoids).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal valides = propres.stream().filter(l -> l.valideAu(auj)).map(Livrable::getPoids).reduce(BigDecimal.ZERO, BigDecimal::add);
            part = avance.add(valides.multiply(CENT).divide(total, MC)).min(CENT).setScale(2, RoundingMode.HALF_UP);
            plafond = budget.multiply(part).divide(CENT, MC).setScale(2, RoundingMode.HALF_UP);
            dispo = plafond.subtract(paye).max(BigDecimal.ZERO);
            propres.stream().filter(l -> !l.valideAu(auj))
                    .map(l -> "« " + l.getLibelle() + " » (" + l.getPoids().stripTrailingZeros().toPlainString() + " %, " + libelleStatut(l.getStatut()) + ")")
                    .forEach(aValider::add);
        }
        boolean suspendu = !blocages.isEmpty();
        if (suspendu) dispo = BigDecimal.ZERO;
        return new DeblocageVue(mode, budget, avance, part, plafond, paye, dispo, suspendu, blocages, aValider);
    }

    /** Refuse un paiement que les livrables ne débloquent pas. Appelé à la soumission et à la validation finale. */
    public void controlerPaiement(Noeud n, BigDecimal payeDeclaration, UUID declaration, boolean dejaCompte) {
        if (payeDeclaration == null || payeDeclaration.signum() <= 0) return;
        DeblocageVue d = deblocage(n, dejaCompte ? BigDecimal.ZERO : payeDeclaration, dejaCompte ? null : declaration);
        if (d.suspendu())
            throw ApiException.conflit("Paiements suspendus : " + String.join(" ; ", d.blocages())
                    + ". Faites valider ce livrable conditionnant avant de soumettre un paiement.");
        if (d.plafond() != null && d.payeCumul().compareTo(d.plafond()) > 0) {
            NumberFormat nf = NumberFormat.getIntegerInstance(Locale.FRANCE);
            throw ApiException.conflit("Paiement non débloqué : le cumul payé atteindrait " + nf.format(d.payeCumul())
                    + " pour un plafond de " + nf.format(d.plafond()) + " (" + d.partDebloquee().stripTrailingZeros().toPlainString()
                    + " % du budget débloqués par les livrables validés). Livrables à faire valider : " + String.join(", ", d.livrablesAValider()) + ".");
        }
    }

    // ================================================================ indicateurs (moteur de calcul)

    /**
     * Indicateurs des livrables propres d'un nœud à la fin d'une période : taux pondéré des livrables
     * validés parmi ceux échus (ou déjà validés), nombre, validés, en retard.
     */
    public record Indicateurs(BigDecimal taux, int nb, int valides, int retard) {}

    public Indicateurs indicateurs(List<Livrable> ls, LocalDate finPeriode, LocalDate aujourdhui) {
        LocalDate ref = finPeriode.isBefore(aujourdhui) ? finPeriode : aujourdhui;
        BigDecimal den = BigDecimal.ZERO, num = BigDecimal.ZERO;
        int valides = 0, retard = 0;
        for (Livrable l : ls) {
            boolean ok = l.valideAu(finPeriode);
            boolean echu = l.getEcheance() != null && !l.getEcheance().isAfter(ref);
            if (ok) valides++;
            if (echu && !ok && l.getEcheance().isBefore(ref)) retard++;
            if (echu || ok) {
                den = den.add(l.getPoids());
                if (ok) num = num.add(l.getPoids());
            }
        }
        BigDecimal taux = den.signum() > 0 ? num.multiply(CENT).divide(den, MC).setScale(4, RoundingMode.HALF_UP) : null;
        return new Indicateurs(taux, ls.size(), valides, retard);
    }

    // ================================================================ utilitaires

    private Livrable charger(UUID id) { return repo.findById(id).orElseThrow(() -> ApiException.introuvable("Livrable")); }

    private void recalculer(Noeud n) {
        Periode p = periodes.courante();
        if (p != null) events.publishEvent(new CalculDemande(TenantContext.require(), n.getId(), p.getId()));
    }

    private String nom(UUID id) { return id == null ? null : utilisateurs.findById(id).map(Utilisateur::nomComplet).orElse("?"); }

    private static String date(LocalDate d) {
        return d == null ? "—" : d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRANCE));
    }

    private static String libelleStatut(String s) {
        return switch (s) { case "SOUMIS" -> "soumis"; case "REJETE" -> "rejeté"; case "VALIDE" -> "validé"; default -> "prévu"; };
    }
}
