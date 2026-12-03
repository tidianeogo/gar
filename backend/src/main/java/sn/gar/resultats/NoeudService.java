package sn.gar.resultats;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.*;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.calcul.CalculDemande;
import sn.gar.calcul.Consolidation;
import sn.gar.calcul.ConsolidationRepository;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.commun.TenantContext;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.parametrage.*;
import sn.gar.resultats.Vues.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Référentiel des résultats : arbre, phasage, jalons, budgets ; vues descendante et ascendante. */
@Service
public class NoeudService {
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final ModelePhasageRepository modeles;
    private final PhaseModeleRepository phasesModele;
    private final PhaseNoeudRepository phases;
    private final JalonRepository jalons;
    private final LigneBudgetRepository budgets;
    private final ConsolidationRepository consolidations;
    private final PeriodeService periodes;
    private final PeriodeRepository periodeRepo;
    private final PerimetreService perimetre;
    private final AffectationRepository affectations;
    private final UtilisateurRepository utilisateurs;
    private final UniteOrgRepository unites;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ApplicationEventPublisher events;

    public NoeudService(NoeudRepository noeuds, NiveauRepository niveaux, ModelePhasageRepository modeles,
                        PhaseModeleRepository phasesModele, PhaseNoeudRepository phases, JalonRepository jalons,
                        LigneBudgetRepository budgets, ConsolidationRepository consolidations, PeriodeService periodes,
                        PeriodeRepository periodeRepo, PerimetreService perimetre, AffectationRepository affectations,
                        UtilisateurRepository utilisateurs, UniteOrgRepository unites, AuditService audit,
                        UtilisateurCourant courant, ApplicationEventPublisher events) {
        this.noeuds = noeuds; this.niveaux = niveaux; this.modeles = modeles; this.phasesModele = phasesModele;
        this.phases = phases; this.jalons = jalons; this.budgets = budgets; this.consolidations = consolidations;
        this.periodes = periodes; this.periodeRepo = periodeRepo; this.perimetre = perimetre; this.affectations = affectations;
        this.utilisateurs = utilisateurs; this.unites = unites; this.audit = audit; this.courant = courant; this.events = events;
    }

    // ================================================================ lecture

    public Noeud charger(UUID id) {
        return noeuds.findById(id).orElseThrow(() -> ApiException.introuvable("Nœud"));
    }

    public UUID periodeOuCourante(UUID periodeId) {
        if (periodeId != null) return periodeId;
        Periode p = periodes.courante();
        if (p == null) throw ApiException.invalide("Aucune période n'est définie");
        return p.getId();
    }

    /** Racines de la vue descendante : les plus hauts nœuds du périmètre. */
    @Transactional(readOnly = true)
    public List<NoeudVue> racines(UUID periodeId) {
        UUID per = periodeOuCourante(periodeId);
        List<Noeud> res;
        if (perimetre.toutOrganisation()) {
            res = noeuds.findByParentIdIsNullOrderByCodeAsc();
        } else {
            List<Noeud> aff = noeuds.findByIdInOrderByProfondeurAscCodeAsc(perimetre.noeudsAffectes());
            Set<UUID> ids = aff.stream().map(Noeud::getId).collect(Collectors.toSet());
            // on retire les nœuds déjà couverts par un ancêtre affecté
            res = aff.stream().filter(n -> n.ancetres().stream().noneMatch(ids::contains)).toList();
        }
        return vues(res, per);
    }

    @Transactional(readOnly = true)
    public List<NoeudVue> enfants(UUID id, UUID periodeId) {
        Noeud n = charger(id);
        perimetre.exiger(n, Permission.LIRE);
        return vues(noeuds.findByParentIdOrderByCodeAsc(id), periodeOuCourante(periodeId));
    }

    @Transactional(readOnly = true)
    public DetailVue detail(UUID id, UUID periodeId) {
        Noeud n = charger(id);
        perimetre.exigerVue(n);
        UUID per = periodeOuCourante(periodeId);
        Set<Permission> perms = perimetre.permissions(n);
        boolean complet = perms.contains(Permission.LIRE);
        NoeudVue vue = vues(List.of(n), per).get(0);
        List<NoeudVue> anc = vues(noeuds.findByIdInOrderByProfondeurAscCodeAsc(n.ancetres()), per);
        if (!complet) {
            return new DetailVue(vue, n.getDescription(), n.getTypeResultat(), null, null, null, null, anc, List.of(),
                    List.of(), List.of(), List.of(), Set.of(), Set.of(), List.of());
        }
        Niveau niv = niveaux.findById(n.getNiveauId()).orElseThrow();
        List<PhaseVue> ph = List.of();
        List<BudgetVue> bu = List.of();
        if (niv.isPorteSaisie()) {
            List<PhaseNoeud> pn = phases.findByNoeudIdOrderByRangAsc(id);
            Map<UUID, List<Jalon>> js = jalons.findByPhaseNoeudIdIn(pn.stream().map(PhaseNoeud::getId).toList()).stream()
                    .collect(Collectors.groupingBy(Jalon::getPhaseNoeudId));
            ph = pn.stream().map(p -> new PhaseVue(p.getId(), p.getRang(), p.getCode(), p.getLibelle(), p.getPoids(),
                    p.getDebutPrevu(), p.getFinPrevue(), js.getOrDefault(p.getId(), List.of()).stream()
                    .sorted(Comparator.comparing(Jalon::getDatePrevue, Comparator.nullsLast(Comparator.naturalOrder())))
                    .map(j -> new JalonVue(j.getId(), j.getLibelle(), j.getPoidsDansPhase(), j.getDatePrevue(), j.isPreuveRequise()))
                    .toList())).toList();
            bu = budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(id).stream().map(b -> new BudgetVue(b.getId(), b.getExercice(),
                    b.getLibelle(), b.getSourceFinancement(), b.getMontantInitial(), b.getMontantRevise(), b.getAeInitial(), b.getAeRevise())).toList();
        }
        String modele = n.getModelePhasageId() == null ? null : modeles.findById(n.getModelePhasageId()).map(ModelePhasage::getLibelle).orElse(null);
        String unite = n.getUniteOrgId() == null ? null : unites.findById(n.getUniteOrgId()).map(UniteOrg::getLibelle).orElse(null);
        return new DetailVue(vue, n.getDescription(), n.getTypeResultat(), n.getModelePhasageId(), modele, n.getUniteOrgId(), unite,
                anc, vues(noeuds.findByParentIdOrderByCodeAsc(id), per), ph, bu, acteurs(n),
                perms.stream().map(Enum::name).collect(Collectors.toCollection(TreeSet::new)),
                perimetre.roles(n).stream().map(Enum::name).collect(Collectors.toCollection(TreeSet::new)),
                "BROUILLON".equals(n.getStatut()) ? blocagesPlanification(n) : List.of());
    }

    /** Personnes ayant un rôle sur le nœud (directement ou par héritage d'un ancêtre). */
    private List<ActeurVue> acteurs(Noeud n) {
        Set<UUID> anc = new HashSet<>(n.ancetres());
        List<UUID> ids = new ArrayList<>(anc);
        ids.add(n.getId());
        List<Affectation> affs = affectations.findByNoeudIdIn(ids).stream()
                .filter(a -> a.estActive(LocalDate.now()))
                .filter(a -> a.getNoeudId().equals(n.getId()) || a.isInclutDescendants()).toList();
        Map<UUID, Utilisateur> us = utilisateurs.findAllById(affs.stream().map(Affectation::getUtilisateurId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Utilisateur::getId, Function.identity()));
        return affs.stream().map(a -> new ActeurVue(a.getRole().name(), a.getRole().getLibelle(),
                        Optional.ofNullable(us.get(a.getUtilisateurId())).map(Utilisateur::nomComplet).orElse("?"),
                        !a.getNoeudId().equals(n.getId())))
                .sorted(Comparator.comparing(ActeurVue::herite).thenComparing(ActeurVue::role)).toList();
    }

    @Transactional(readOnly = true)
    public List<PointHistorique> historique(UUID id) {
        Noeud n = charger(id);
        perimetre.exigerVue(n);
        Map<UUID, Consolidation> parPeriode = consolidations.findByNoeudId(id).stream()
                .collect(Collectors.toMap(Consolidation::getPeriodeId, Function.identity()));
        LocalDate auj = LocalDate.now();
        return periodeRepo.findAllByOrderByDebutAsc().stream().filter(p -> !p.getDebut().isAfter(auj) || parPeriode.containsKey(p.getId()))
                .map(p -> {
                    Consolidation c = parPeriode.get(p.getId());
                    return new PointHistorique(p.getId(), p.getLibelle(), p.getFin(), c == null ? null : c.getAppStrategique(),
                            c == null ? null : c.getAppPrevu(), c == null ? null : c.getTcb(), c == null ? null : c.getIeb(),
                            c == null ? null : c.getBandeIeb(), c == null ? null : c.getMontantConsomme(),
                            c == null ? null : c.getTauxRegularite(), c == null ? null : c.getTauxLivrables());
                }).toList();
    }

    /**
     * Vue ascendante (bottom-up) : pour chaque nœud affecté à l'utilisateur, la chaîne jusqu'à la racine
     * avec la part (poids stratégique) que chaque maillon représente dans son parent et dans la racine.
     */
    @Transactional(readOnly = true)
    public List<List<MaillonContribution>> contribution(UUID periodeId) {
        UUID per = periodeOuCourante(periodeId);
        List<List<MaillonContribution>> res = new ArrayList<>();
        for (Noeud n : noeuds.findByIdInOrderByProfondeurAscCodeAsc(perimetre.noeudsAffectes())) {
            List<Noeud> chaine = new ArrayList<>(noeuds.findByIdInOrderByProfondeurAscCodeAsc(n.ancetres()));
            chaine.add(n);
            List<NoeudVue> vs = vues(chaine, per);
            List<MaillonContribution> maillons = new ArrayList<>();
            BigDecimal cumul = BigDecimal.ONE;
            for (int i = 0; i < chaine.size(); i++) {
                Noeud x = chaine.get(i);
                BigDecimal part = BigDecimal.ONE;
                if (x.getParentId() != null) {
                    BigDecimal total = noeuds.findByParentIdOrderByCodeAsc(x.getParentId()).stream()
                            .map(Noeud::getPoidsStrategique).reduce(BigDecimal.ZERO, BigDecimal::add);
                    part = total.signum() > 0 ? x.getPoidsStrategique().divide(total, MathContext.DECIMAL64) : BigDecimal.ZERO;
                    cumul = cumul.multiply(part, MathContext.DECIMAL64);
                }
                maillons.add(new MaillonContribution(vs.get(i), pct(part), pct(cumul)));
            }
            Collections.reverse(maillons); // du nœud vers la racine
            res.add(maillons);
        }
        return res;
    }

    private static BigDecimal pct(BigDecimal v) { return v.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP); }

    /** Construit les vues de plusieurs nœuds en lisant les consolidations en une requête. */
    public List<NoeudVue> vues(List<Noeud> liste, UUID periodeId) {
        if (liste.isEmpty()) return List.of();
        Map<UUID, Niveau> nivs = niveaux.findAll().stream().collect(Collectors.toMap(Niveau::getId, Function.identity()));
        Map<UUID, Consolidation> cs = consolidations.findByPeriodeIdAndNoeudIdIn(periodeId,
                liste.stream().map(Noeud::getId).toList()).stream().collect(Collectors.toMap(Consolidation::getNoeudId, Function.identity()));
        return liste.stream().map(n -> {
            Niveau nv = nivs.get(n.getNiveauId());
            String acces = perimetre.peut(n, Permission.LIRE) ? "COMPLET" : "ASCENDANT";
            return new NoeudVue(n.getId(), n.getParentId(), n.getCode(), n.getLibelle(), nv == null ? "" : nv.getLibelle(),
                    nv == null ? 0 : nv.getRang(), nv != null && nv.isPorteSaisie(), n.getPoidsStrategique(), n.getStatut(),
                    n.getDebutPrevu(), n.getFinPrevue(), nv != null && nv.isPorteSaisie() ? 0 : noeuds.countByParentId(n.getId()),
                    ConsoVue.de(cs.get(n.getId())), acces);
        }).toList();
    }

    // ================================================================ écriture

    public record NoeudForm(UUID parentId, String code, String libelle, String description, String typeResultat,
                            BigDecimal poidsStrategique, UUID modelePhasageId, UUID uniteOrgId, LocalDate debutPrevu,
                            LocalDate finPrevue, String statut, String motif) {}

    @Transactional
    public Noeud creer(NoeudForm f) {
        if (f.libelle() == null || f.libelle().isBlank()) throw ApiException.invalide("Libellé requis");
        Noeud parent = null;
        int rang = 1;
        if (f.parentId() != null) {
            parent = charger(f.parentId());
            perimetre.exiger(parent, Permission.CREER_NOEUD);
            Niveau np = niveaux.findById(parent.getNiveauId()).orElseThrow();
            if (np.isPorteSaisie()) throw ApiException.invalide("Le niveau « " + np.getLibelle() + " » est le plus bas : il ne peut pas avoir d'enfants");
            rang = np.getRang() + 1;
        } else {
            boolean autorise = perimetre.affectationsActives(courant.id()).stream()
                    .anyMatch(a -> a.getNoeudId() == null && a.getRole().getPermissions().contains(Permission.CREER_NOEUD));
            if (!autorise) throw ApiException.interdit("Seul un décideur ou un chef de programme affecté à toute l'organisation peut créer un nœud racine");
        }
        final int r = rang;
        Niveau niv = niveaux.findByRang(rang).orElseThrow(() -> ApiException.invalide("Aucun niveau de rang " + r + " n'est paramétré"));

        Noeud n = new Noeud();
        n.setId(UUID.randomUUID());
        n.setParentId(f.parentId());
        n.setNiveauId(niv.getId());
        n.setLibelle(f.libelle().trim());
        n.setDescription(f.description());
        n.setTypeResultat(f.typeResultat() != null ? f.typeResultat() : (niv.isPorteSaisie() ? "ACTIVITE" : "OUTPUT"));
        n.setPoidsStrategique(f.poidsStrategique() == null ? BigDecimal.ONE : positif(f.poidsStrategique()));
        n.setUniteOrgId(f.uniteOrgId());
        n.setDebutPrevu(f.debutPrevu());
        n.setFinPrevue(f.finPrevue());
        n.setCreePar(courant.identifiant());
        n.setCode(f.code() != null && !f.code().isBlank() ? f.code().trim() : codeSuivant(parent));
        if (noeuds.existsByCode(n.getCode())) throw ApiException.conflit("Le code " + n.getCode() + " est déjà utilisé");
        n.setChemin((parent == null ? "/" : parent.getChemin()) + n.getId() + "/");
        n.setProfondeur(parent == null ? 0 : parent.getProfondeur() + 1);
        if (niv.isPorteSaisie()) {
            if (f.modelePhasageId() == null) throw ApiException.invalide("Choisissez un modèle de phasage pour un nœud de saisie");
            ModelePhasage m = modeles.findById(f.modelePhasageId()).orElseThrow(() -> ApiException.introuvable("Modèle de phasage"));
            n.setModelePhasageId(m.getId());
        }
        noeuds.save(n);
        if (niv.isPorteSaisie()) instancierPhases(n);
        audit.tracer("NOEUD_CREE", "NOEUD", n.getId(), n.getCode() + " " + n.getLibelle());
        demanderCalcul(n);
        return n;
    }

    private void instancierPhases(Noeud n) {
        List<PhaseModele> pm = phasesModele.findByModeleIdOrderByRangAsc(n.getModelePhasageId());
        for (PhaseModele x : pm) {
            PhaseNoeud p = new PhaseNoeud();
            p.setNoeudId(n.getId());
            p.setPhaseModeleId(x.getId());
            p.setRang(x.getRang());
            p.setCode(x.getCode());
            p.setLibelle(x.getLibelle());
            p.setPoids(x.getPoidsDefaut());
            phases.save(p);
        }
    }

    private String codeSuivant(Noeud parent) {
        List<Noeud> freres = parent == null ? noeuds.findByParentIdIsNullOrderByCodeAsc() : noeuds.findByParentIdOrderByCodeAsc(parent.getId());
        int i = freres.size() + 1;
        String code;
        do { code = (parent == null ? "" : parent.getCode() + ".") + i++; } while (noeuds.existsByCode(code));
        return code;
    }

    /** Transitions de statut permises ; CLOS → EN_COURS est la réouverture (motif obligatoire). */
    private static final Map<String, List<String>> TRANSITIONS = Map.of(
            "BROUILLON", List.of("PLANIFIE"),
            "PLANIFIE", List.of("EN_COURS"),
            "EN_COURS", List.of("CLOS"),
            "CLOS", List.of("EN_COURS"));

    private static String libelleStatut(String s) {
        return switch (s) { case "BROUILLON" -> "brouillon"; case "PLANIFIE" -> "planifié"; case "EN_COURS" -> "en cours"; case "CLOS" -> "clos"; default -> s; };
    }

    @Transactional
    public Noeud modifier(UUID id, NoeudForm f) {
        Noeud n = charger(id);
        perimetre.exiger(n, Permission.PLANIFIER);
        boolean referenceFigee = !"BROUILLON".equals(n.getStatut());
        if (f.libelle() != null) n.setLibelle(f.libelle().trim());
        if (f.description() != null) n.setDescription(f.description());
        if (f.uniteOrgId() != null) n.setUniteOrgId(f.uniteOrgId());
        if (f.typeResultat() != null) n.setTypeResultat(f.typeResultat());
        if (f.debutPrevu() != null) n.setDebutPrevu(f.debutPrevu());
        if (f.finPrevue() != null) n.setFinPrevue(f.finPrevue());
        if (f.poidsStrategique() != null && f.poidsStrategique().compareTo(n.getPoidsStrategique()) != 0) {
            // le poids stratégique est fixé par le niveau supérieur
            if (n.getParentId() != null) perimetre.exiger(charger(n.getParentId()), Permission.PLANIFIER);
            if (referenceFigee && (f.motif() == null || f.motif().isBlank()))
                throw ApiException.invalide("La planification est validée : un motif de révision est obligatoire pour changer le poids");
            audit.tracer("POIDS_REVISE", "NOEUD", id, n.getPoidsStrategique() + " → " + f.poidsStrategique() + " ; motif : " + f.motif());
            n.setPoidsStrategique(positif(f.poidsStrategique()));
        }
        if (f.statut() != null && !f.statut().equals(n.getStatut())) {
            String de = n.getStatut(), vers = f.statut();
            if (!List.of("BROUILLON", "PLANIFIE", "EN_COURS", "CLOS").contains(vers)) throw ApiException.invalide("Statut inconnu");
            // Cycle de vie : brouillon → planifié → en cours → clos, et réouverture clos → en cours.
            boolean permise = TRANSITIONS.getOrDefault(de, List.of()).contains(vers);
            if (!permise) throw ApiException.conflit("Passage de « " + libelleStatut(de) + " » à « " + libelleStatut(vers) + " » non autorisé");
            if ("PLANIFIE".equals(vers)) controlerPlanification(n);
            if ("CLOS".equals(de)) {
                // réouverture : réservée au responsable du nœud (permission planifier, déjà exigée plus haut), motif obligatoire
                if (f.motif() == null || f.motif().isBlank())
                    throw ApiException.invalide("Un motif est obligatoire pour rouvrir un élément clos");
                audit.tracer("NOEUD_ROUVERT", "NOEUD", id, n.getCode() + " clos → en cours ; motif : " + f.motif().trim());
            } else {
                audit.tracer("NOEUD_STATUT", "NOEUD", id, de + " → " + vers);
            }
            n.setStatut(vers);
        }
        audit.tracer("NOEUD_MODIFIE", "NOEUD", id, n.getCode());
        noeuds.save(n);
        demanderCalcul(n);
        return n;
    }

    /** Conditions à remplir avant de figer la planification ; toutes les anomalies sont renvoyées ensemble. */
    public List<String> blocagesPlanification(Noeud n) {
        List<String> res = new ArrayList<>();
        Niveau niv = niveaux.findById(n.getNiveauId()).orElseThrow();
        if (!niv.isPorteSaisie()) return res;
        List<PhaseNoeud> ph = phases.findByNoeudIdOrderByRangAsc(n.getId());
        if (ph.isEmpty()) res.add("aucune phase n'est définie (choisissez un modèle de phasage)");
        else if (somme(ph.stream().map(PhaseNoeud::getPoids).toList()).compareTo(BigDecimal.valueOf(100)) != 0)
            res.add("la somme des poids des phases enregistrées doit faire 100 % (actuellement "
                    + somme(ph.stream().map(PhaseNoeud::getPoids).toList()).stripTrailingZeros().toPlainString() + " %)");
        for (PhaseNoeud p : ph) {
            List<Jalon> js = jalons.findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(p.getId());
            if (!js.isEmpty() && somme(js.stream().map(Jalon::getPoidsDansPhase).toList()).compareTo(BigDecimal.valueOf(100)) != 0)
                res.add("les jalons de la phase " + p.getCode() + " doivent totaliser 100 % (actuellement "
                        + somme(js.stream().map(Jalon::getPoidsDansPhase).toList()).stripTrailingZeros().toPlainString() + " %)");
        }
        if (budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId()).isEmpty())
            res.add("au moins une ligne budgétaire est requise");
        return res;
    }

    private void controlerPlanification(Noeud n) {
        List<String> b = blocagesPlanification(n);
        if (!b.isEmpty()) throw ApiException.invalide("Planification incomplète : " + String.join(" ; ", b) + ".");
    }

    @Transactional
    public void supprimer(UUID id) {
        Noeud n = charger(id);
        if (n.getParentId() != null) perimetre.exiger(charger(n.getParentId()), Permission.CREER_NOEUD);
        else perimetre.exiger(n, Permission.CREER_NOEUD);
        if (noeuds.existsByParentId(id)) throw ApiException.conflit("Ce nœud a des enfants");
        if (!"BROUILLON".equals(n.getStatut())) throw ApiException.conflit("Seul un nœud en brouillon peut être supprimé");
        noeuds.delete(n);
        audit.tracer("NOEUD_SUPPRIME", "NOEUD", id, n.getCode() + " " + n.getLibelle());
        if (n.getParentId() != null) demanderCalcul(charger(n.getParentId()));
    }

    // ---------------------------------------------------------------- phases et jalons

    public record PhaseForm(UUID id, BigDecimal poids, LocalDate debutPrevu, LocalDate finPrevue) {}

    @Transactional
    public void planifierPhases(UUID noeudId, List<PhaseForm> liste, String motif) {
        Noeud n = charger(noeudId);
        perimetre.exiger(n, Permission.PLANIFIER);
        Map<UUID, PhaseNoeud> ph = phases.findByNoeudIdOrderByRangAsc(noeudId).stream()
                .collect(Collectors.toMap(PhaseNoeud::getId, Function.identity()));
        BigDecimal total = BigDecimal.ZERO;
        StringBuilder trace = new StringBuilder();
        for (PhaseForm f : liste) {
            PhaseNoeud p = ph.get(f.id());
            if (p == null) throw ApiException.introuvable("Phase");
            if (f.poids() != null && f.poids().compareTo(p.getPoids()) != 0) {
                trace.append(p.getCode()).append(' ').append(p.getPoids().stripTrailingZeros().toPlainString())
                        .append("→").append(f.poids().stripTrailingZeros().toPlainString()).append(" ");
                p.setPoids(f.poids());
            }
            if (f.debutPrevu() != null) p.setDebutPrevu(f.debutPrevu());
            if (f.finPrevue() != null) p.setFinPrevue(f.finPrevue());
            if (p.getDebutPrevu() != null && p.getFinPrevue() != null && p.getFinPrevue().isBefore(p.getDebutPrevu()))
                throw ApiException.invalide("Phase " + p.getCode() + " : la fin précède le début");
        }
        for (PhaseNoeud p : ph.values()) total = total.add(p.getPoids());
        if (total.compareTo(BigDecimal.valueOf(100)) != 0)
            throw ApiException.invalide("La somme des poids des phases doit faire 100 % (actuellement " + total.stripTrailingZeros().toPlainString() + " %)");
        if (!trace.isEmpty() && !"BROUILLON".equals(n.getStatut()) && (motif == null || motif.isBlank()))
            throw ApiException.invalide("La planification est validée : un motif de révision est obligatoire pour changer les poids");
        phases.saveAll(ph.values());
        audit.tracer("PHASES_PLANIFIEES", "NOEUD", noeudId, trace + (motif == null ? "" : "motif : " + motif));
        demanderCalcul(n);
    }

    public record JalonForm(String libelle, BigDecimal poidsDansPhase, LocalDate datePrevue, Boolean preuveRequise) {}

    @Transactional
    public Jalon ajouterJalon(UUID phaseId, JalonForm f) {
        PhaseNoeud p = phases.findById(phaseId).orElseThrow(() -> ApiException.introuvable("Phase"));
        Noeud n = charger(p.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (f.libelle() == null || f.libelle().isBlank() || f.poidsDansPhase() == null) throw ApiException.invalide("Libellé et poids requis");
        Jalon j = new Jalon();
        j.setPhaseNoeudId(phaseId);
        j.setLibelle(f.libelle().trim());
        j.setPoidsDansPhase(positif(f.poidsDansPhase()));
        j.setDatePrevue(f.datePrevue());
        j.setPreuveRequise(f.preuveRequise() == null || f.preuveRequise());
        BigDecimal total = somme(jalons.findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(phaseId).stream().map(Jalon::getPoidsDansPhase).toList())
                .add(j.getPoidsDansPhase());
        if (total.compareTo(BigDecimal.valueOf(100)) > 0) throw ApiException.invalide("Les jalons de la phase dépasseraient 100 %");
        jalons.save(j);
        audit.tracer("JALON_AJOUTE", "JALON", j.getId(), n.getCode() + " " + p.getCode() + " " + j.getLibelle());
        demanderCalcul(n);
        return j;
    }

    @Transactional
    public void modifierJalon(UUID id, JalonForm f) {
        Jalon j = jalons.findById(id).orElseThrow(() -> ApiException.introuvable("Jalon"));
        PhaseNoeud p = phases.findById(j.getPhaseNoeudId()).orElseThrow();
        Noeud n = charger(p.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (f.libelle() != null) j.setLibelle(f.libelle().trim());
        if (f.poidsDansPhase() != null) j.setPoidsDansPhase(positif(f.poidsDansPhase()));
        if (f.datePrevue() != null) j.setDatePrevue(f.datePrevue());
        if (f.preuveRequise() != null) j.setPreuveRequise(f.preuveRequise());
        BigDecimal total = somme(jalons.findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(p.getId()).stream()
                .map(x -> x.getId().equals(id) ? j.getPoidsDansPhase() : x.getPoidsDansPhase()).toList());
        if (total.compareTo(BigDecimal.valueOf(100)) > 0) throw ApiException.invalide("Les jalons de la phase dépasseraient 100 %");
        jalons.save(j);
        audit.tracer("JALON_MODIFIE", "JALON", id, j.getLibelle());
        demanderCalcul(n);
    }

    @Transactional
    public void supprimerJalon(UUID id) {
        Jalon j = jalons.findById(id).orElseThrow(() -> ApiException.introuvable("Jalon"));
        PhaseNoeud p = phases.findById(j.getPhaseNoeudId()).orElseThrow();
        Noeud n = charger(p.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        jalons.delete(j);
        audit.tracer("JALON_SUPPRIME", "JALON", id, j.getLibelle());
        demanderCalcul(n);
    }

    // ---------------------------------------------------------------- budget

    /** montantInitial / montantRevise : CP ; aeInitial / aeRevise : AE (par défaut égales aux CP). */
    public record BudgetForm(Integer exercice, String libelle, String sourceFinancement, BigDecimal montantInitial,
                             BigDecimal montantRevise, BigDecimal aeInitial, BigDecimal aeRevise, String motif) {}

    @Transactional
    public LigneBudget ajouterBudget(UUID noeudId, BudgetForm f) {
        Noeud n = charger(noeudId);
        perimetre.exiger(n, Permission.PLANIFIER);
        if (!niveaux.findById(n.getNiveauId()).map(Niveau::isPorteSaisie).orElse(false))
            throw ApiException.invalide("Le budget est porté par les nœuds de saisie ; les niveaux supérieurs le consolident");
        if (f.libelle() == null || f.montantInitial() == null) throw ApiException.invalide("Libellé et CP initiaux requis");
        LigneBudget b = new LigneBudget();
        b.setNoeudId(noeudId);
        b.setExercice(f.exercice() == null ? LocalDate.now().getYear() : f.exercice());
        b.setLibelle(f.libelle().trim());
        if (f.sourceFinancement() != null && !f.sourceFinancement().isBlank()) b.setSourceFinancement(f.sourceFinancement().trim());
        b.setMontantInitial(positifOuNul(f.montantInitial()));
        b.setMontantRevise(positifOuNul(f.montantRevise() == null ? f.montantInitial() : f.montantRevise()));
        b.setAeInitial(positifOuNul(f.aeInitial() == null ? f.montantInitial() : f.aeInitial()));
        b.setAeRevise(positifOuNul(f.aeRevise() == null ? b.getAeInitial() : f.aeRevise()));
        budgets.save(b);
        audit.tracer("BUDGET_AJOUTE", "LIGNE_BUDGET", b.getId(), n.getCode() + " " + b.getLibelle() + " AE " + b.getAeRevise() + " CP " + b.getMontantRevise());
        demanderCalcul(n);
        return b;
    }

    @Transactional
    public void modifierBudget(UUID id, BudgetForm f) {
        LigneBudget b = budgets.findById(id).orElseThrow(() -> ApiException.introuvable("Ligne budgétaire"));
        Noeud n = charger(b.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (f.libelle() != null) b.setLibelle(f.libelle().trim());
        if (f.sourceFinancement() != null) b.setSourceFinancement(f.sourceFinancement().trim());
        if ("BROUILLON".equals(n.getStatut())) {
            if (f.montantInitial() != null) b.setMontantInitial(positifOuNul(f.montantInitial()));
            if (f.aeInitial() != null) b.setAeInitial(positifOuNul(f.aeInitial()));
        }
        boolean reviseCp = f.montantRevise() != null && f.montantRevise().compareTo(b.getMontantRevise()) != 0;
        boolean reviseAe = f.aeRevise() != null && f.aeRevise().compareTo(b.getAeRevise()) != 0;
        if ((reviseCp || reviseAe) && !"BROUILLON".equals(n.getStatut()) && (f.motif() == null || f.motif().isBlank()))
            throw ApiException.invalide("Une révision budgétaire doit être motivée");
        if (reviseAe) {
            audit.tracer("BUDGET_REVISE", "LIGNE_BUDGET", id, "AE " + b.getAeRevise() + " → " + f.aeRevise() + " ; motif : " + f.motif());
            b.setAeRevise(positifOuNul(f.aeRevise()));
        }
        if (reviseCp) {
            audit.tracer("BUDGET_REVISE", "LIGNE_BUDGET", id, "CP " + b.getMontantRevise() + " → " + f.montantRevise() + " ; motif : " + f.motif());
            b.setMontantRevise(positifOuNul(f.montantRevise()));
        }
        budgets.save(b);
        demanderCalcul(n);
    }

    @Transactional
    public void supprimerBudget(UUID id) {
        LigneBudget b = budgets.findById(id).orElseThrow(() -> ApiException.introuvable("Ligne budgétaire"));
        Noeud n = charger(b.getNoeudId());
        perimetre.exiger(n, Permission.PLANIFIER);
        if (!"BROUILLON".equals(n.getStatut())) throw ApiException.conflit("Planification validée : révisez le montant plutôt que de supprimer la ligne");
        budgets.delete(b);
        audit.tracer("BUDGET_SUPPRIME", "LIGNE_BUDGET", id, b.getLibelle());
        demanderCalcul(n);
    }

    // ---------------------------------------------------------------- utilitaires

    private void demanderCalcul(Noeud n) {
        Periode p = periodes.courante();
        if (p != null) events.publishEvent(new CalculDemande(TenantContext.require(), n.getId(), p.getId()));
    }

    private static BigDecimal somme(List<BigDecimal> l) { return l.stream().reduce(BigDecimal.ZERO, BigDecimal::add); }

    private static BigDecimal positif(BigDecimal v) {
        if (v.signum() < 0) throw ApiException.invalide("Les poids doivent être positifs");
        return v;
    }

    private static BigDecimal positifOuNul(BigDecimal v) {
        if (v.signum() < 0) throw ApiException.invalide("Les montants doivent être positifs");
        return v;
    }
}
