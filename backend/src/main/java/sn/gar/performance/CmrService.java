package sn.gar.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

import static sn.gar.performance.HabilitationsPerf.*;
import static sn.gar.performance.WorkflowSaisiePerf.CIBLES;
import static sn.gar.performance.WorkflowSaisiePerf.COMPLEMENTS;

/**
 * Cadre de mesure des résultats (spécification v0.2, UC-PERF-03 à 05 ; écrans E-CMR-02) : campagnes et phases du
 * calendrier (pilotées par la DPB), cibles pluriannuelles par action, compléments des indicateurs et CMR valorisé
 * (cibles en regard des crédits AE / CP lus du MS Crédits).
 */
@Service
public class CmrService {
    /** Phases du calendrier budgétaire, dans l'ordre (chapitre 6). */
    public static final List<String> PHASES = List.of("ACTUALISATION_REFERENTIEL", "VERSION_INITIALE", "VERSION_ACTUALISEE", "VERSION_PLF", "VERSION_LFI");
    public static final Set<String> PHASES_SAISIE = Set.of("VERSION_INITIALE", "VERSION_ACTUALISEE");
    public static final List<String> TYPES_COMPLEMENTS = List.of("AXE_PND", "MODE_CALCUL", "METHODE_COLLECTE", "SOURCE_DONNEES",
            "PERIODICITE_COLLECTE", "RESPONSABLE_COLLECTE");

    private final CampagneCmrRepository campagnes;
    private final CibleRepository cibles;
    private final ComplementIndicateurRepository complements;
    private final SuiviIndicateurRepository suivis;
    private final ActionObjectifRepository rattachements;
    private final HistoriquePerfRepository historiques;
    private final NoeudRepository noeuds;
    private final ReferentielPerfService referentiel;
    private final WorkflowSaisiePerf workflow;
    private final ExecutionBudgetaire execution;
    private final HabilitationsPerf hab;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ObjectMapper json;
    private final org.springframework.context.ApplicationEventPublisher evenements;

    public CmrService(CampagneCmrRepository campagnes, CibleRepository cibles, ComplementIndicateurRepository complements,
                      SuiviIndicateurRepository suivis, ActionObjectifRepository rattachements, HistoriquePerfRepository historiques,
                      NoeudRepository noeuds, ReferentielPerfService referentiel, WorkflowSaisiePerf workflow,
                      ExecutionBudgetaire execution, HabilitationsPerf hab, AuditService audit, UtilisateurCourant courant,
                      ObjectMapper json, org.springframework.context.ApplicationEventPublisher evenements) {
        this.campagnes = campagnes; this.cibles = cibles; this.complements = complements; this.suivis = suivis;
        this.rattachements = rattachements; this.historiques = historiques; this.noeuds = noeuds; this.referentiel = referentiel;
        this.workflow = workflow; this.execution = execution; this.hab = hab; this.audit = audit; this.courant = courant;
        this.json = json;
        this.evenements = evenements;
    }

    // ================================================================ campagnes

    public record CampagneVue(int exercice, String phase, int rangPhase, boolean saisieOuverte, OffsetDateTime modifieLe,
                              boolean peutChangerPhase, List<String> phases) {}

    /** Campagne de l'année en cours, créée au besoin en phase « Actualisation du référentiel ». */
    @Transactional
    public CampagneCmr campagne(Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        return campagnes.findByExercice(e).orElseGet(() -> {
            CampagneCmr c = new CampagneCmr();
            c.setExercice(e);
            return campagnes.save(c);
        });
    }

    @Transactional
    public List<CampagneVue> listeCampagnes() {
        campagne(null);
        return campagnes.findAllByOrderByExerciceDesc().stream().map(this::vue).toList();
    }

    private CampagneVue vue(CampagneCmr c) {
        return new CampagneVue(c.getExercice(), c.getPhase(), PHASES.indexOf(c.getPhase()), PHASES_SAISIE.contains(c.getPhase()),
                c.getModifieLe(), peutChangerPhase(), PHASES);
    }

    private boolean peutChangerPhase() {
        // Calendrier budgétaire national : campagnes et phases pilotées par la DPB.
        return hab.peutGlobal(Permission.PILOTER_CAMPAGNE) || courant.rolesRealm().contains("ADMIN_FONCTIONNEL");
    }

    /** Changement de phase : un instantané du CMR est conservé pour comparer les situations (historisation). */
    @Transactional
    public CampagneVue changerPhase(int exercice, String phase) {
        if (!peutChangerPhase()) throw ApiException.interdit("Seules la DPB et l'administration fonctionnelle changent la phase de la campagne");
        if (!PHASES.contains(phase)) throw ApiException.invalide("Phase inconnue : " + phase);
        CampagneCmr c = campagne(exercice);
        String avant = c.getPhase();
        if (avant.equals(phase)) return vue(c);
        instantane(c, "Fin de la phase " + avant);
        c.setPhase(phase);
        c.setModifieLe(OffsetDateTime.now());
        campagnes.save(c);
        audit.tracer("CAMPAGNE_PHASE", "CAMPAGNE_CMR", c.getId(), "Campagne " + exercice + " : " + avant + " → " + phase);
        evenements.publishEvent(new PhaseCampagneChangee(exercice, avant, phase));
        return vue(c);
    }

    private void instantane(CampagneCmr c, String libelle) {
        List<Map<String, Object>> lignes = new ArrayList<>();
        for (Cible x : cibles.findByCampagne(c.getExercice())) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("indicateurId", x.getIndicateurId());
            m.put("reference", x.getValeurReference());
            m.put("estimeeN", x.getValeurEstimeeN());
            m.put("n1", x.getCibleN1());
            m.put("n2", x.getCibleN2());
            m.put("n3", x.getCibleN3());
            lignes.add(m);
        }
        HistoriquePerf h = new HistoriquePerf();
        h.setObjet("CMR");
        h.setExercice(c.getExercice());
        h.setLibelle(libelle);
        try { h.setDonnees(json.writeValueAsString(Map.of("phase", c.getPhase(), "cibles", lignes))); }
        catch (Exception e) { throw new IllegalStateException(e); }
        h.setCreePar(courant.identifiant());
        historiques.save(h);
    }

    // ================================================================ synthèse ministère (E-02)

    /** prochaineEtape : étape à franchir et son acteur (« Contrôler (cohérence AE / CP) (CPROG) »), null en brouillon ou validé. */
    public record EtatVue(String etat, String motif, OffsetDateTime soumisLe, OffsetDateTime valideLe, String prochaineEtape) {}
    public record SyntheseAction(UUID id, String code, String libelle, String objectifSpecifique, int nbIndicateurs,
                                 int nbCiblesCompletes, int nbComplementsComplets, EtatVue cibles, EtatVue complements) {}
    public record SyntheseProgramme(UUID id, String code, String libelle, int nbActions, int nbIndicateurs,
                                    int nbCiblesCompletes, int nbComplementsComplets, int nbActionsValidees,
                                    List<SyntheseAction> actions) {}
    public record SyntheseCmr(CampagneVue campagne, List<SyntheseProgramme> programmes) {}

    @Transactional
    public SyntheseCmr synthese(Integer exercice) {
        CampagneCmr c = campagne(exercice);
        List<SyntheseProgramme> progs = new ArrayList<>();
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            if (!hab.peutVoir(p)) continue;
            List<SyntheseAction> acts = new ArrayList<>();
            int ni = 0, nc = 0, nk = 0, nv = 0;
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
                if (!hab.peutVoir(a)) continue;
                SyntheseAction s = syntheseAction(a, c.getExercice());
                acts.add(s);
                ni += s.nbIndicateurs(); nc += s.nbCiblesCompletes(); nk += s.nbComplementsComplets();
                if (VALIDE.equals(s.cibles().etat())) nv++;
            }
            progs.add(new SyntheseProgramme(p.getId(), p.getCode(), p.getLibelle(), acts.size(), ni, nc, nk, nv, acts));
        }
        return new SyntheseCmr(vue(c), progs);
    }

    private SyntheseAction syntheseAction(Noeud a, int campagne) {
        List<Indicateur> inds = referentiel.indicateursAction(a.getId(), campagne + 1);
        List<UUID> ids = inds.stream().map(Indicateur::getId).toList();
        int nc = (int) cibles.findByIndicateurIdInAndCampagne(ids, campagne).stream().filter(CmrService::complete).count();
        Map<UUID, Long> parInd = new HashMap<>();
        complements.findByIndicateurIdInAndExercice(ids, campagne).forEach(k -> parInd.merge(k.getIndicateurId(), 1L, Long::sum));
        int nk = (int) parInd.values().stream().filter(v -> v >= TYPES_COMPLEMENTS.size()).count();
        String os = rattachements.findByActionId(a.getId()).map(r -> referentiel.objectif(r.getObjectifId()).getCode()).orElse(null);
        return new SyntheseAction(a.getId(), a.getCode(), a.getLibelle(), os, inds.size(), nc, nk,
                etatVue(workflow.etat(CIBLES, a.getId(), campagne, -1)), etatVue(workflow.etat(COMPLEMENTS, a.getId(), campagne, -1)));
    }

    private static boolean complete(Cible c) {
        return c.getValeurReference() != null && c.getCibleN1() != null && c.getCibleN2() != null && c.getCibleN3() != null;
    }

    static EtatVue etatVue(EtatSaisiePerf e) {
        return new EtatVue(e.getEtat(), e.getMotif(), e.getSoumisLe(), e.getValideLe(), WorkflowSaisiePerf.prochaineEtape(e.getObjet(), e.getEtat()));
    }

    // ================================================================ CMR d'un programme, par action (E-03)

    public record CibleVue(BigDecimal reference, BigDecimal referenceProposee, BigDecimal estimeeN, BigDecimal n1, BigDecimal n2,
                           BigDecimal n3, BigDecimal propositionN1, BigDecimal propositionN2, BigDecimal propositionN3) {}
    public record IndicateurCmr(UUID id, String code, String libelle, String format, String unite, String sensSouhaite,
                                String periodiciteMesure, BigDecimal poids, CibleVue cible, Map<String, String> complements) {}
    public record ResultatCmr(UUID id, String code, String libelle, List<IndicateurCmr> indicateurs) {}
    /**
     * validerCibles / validerComplements : franchir l'étape en attente ; reprendreCibles : le RPROG ajuste les propositions
     * du RACTION (état PROPOSÉ) avant de les soumettre au CPROG.
     */
    public record DroitsAction(boolean saisirCibles, boolean proposerCibles, boolean saisirComplements,
                               boolean validerCibles, boolean validerComplements, boolean retourner,
                               boolean soumettreCibles, boolean reprendreCibles) {}
    public record ActionCmr(UUID id, String code, String libelle, String objectifSpecifiqueCode, String objectifSpecifique,
                            List<ResultatCmr> resultats, EtatVue cibles, EtatVue complements, DroitsAction droits,
                            List<sn.gar.credits.Credits> credits) {}
    public record ProgrammeCmr(UUID id, String code, String libelle, CampagneVue campagne, List<ActionCmr> actions,
                               List<sn.gar.credits.Credits> credits, OffsetDateTime creditsLusLe,
                               String sourceCredits) {}

    @Transactional
    public ProgrammeCmr programme(UUID programmeId, Integer exercice) {
        CampagneCmr c = campagne(exercice);
        int n = c.getExercice();
        Noeud p = hab.noeud(programmeId);
        if (p.getParentId() != null) throw ApiException.invalide("Le CMR se consulte par programme");
        if (!hab.peutVoir(p)) throw ApiException.interdit("Ce programme est hors de votre périmètre");
        List<Integer> annees = List.of(n, n + 1, n + 2, n + 3);
        List<ActionCmr> acts = new ArrayList<>();
        for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            if (!hab.peutVoir(a)) continue;
            acts.add(actionCmr(a, n, annees));
        }
        List<sn.gar.credits.Credits> credits = new ArrayList<>(execution.credits(p, annees).values());
        return new ProgrammeCmr(p.getId(), p.getCode(), p.getLibelle(), vue(c), acts, credits, OffsetDateTime.now(),
                execution.sourceCredits());
    }

    private ActionCmr actionCmr(Noeud a, int n, List<Integer> annees) {
        List<ResultatCmr> ras = new ArrayList<>();
        List<Indicateur> inds = referentiel.indicateursAction(a.getId(), n + 1);
        List<UUID> ids = inds.stream().map(Indicateur::getId).toList();
        Map<UUID, Cible> cb = new HashMap<>();
        cibles.findByIndicateurIdInAndCampagne(ids, n).forEach(x -> cb.put(x.getIndicateurId(), x));
        Map<UUID, Map<String, String>> ck = new HashMap<>();
        complements.findByIndicateurIdInAndExercice(ids, n)
                .forEach(k -> ck.computeIfAbsent(k.getIndicateurId(), x -> new LinkedHashMap<>()).put(k.getType(), k.getTexte()));
        Map<UUID, BigDecimal> refs = referencesProposees(ids, n - 1);
        for (ResultatAttendu r : referentiel.resultatsAction(a.getId(), n + 1)) {
            List<IndicateurCmr> li = new ArrayList<>();
            for (Indicateur i : inds) {
                if (!i.getResultatAttenduId().equals(r.getId())) continue;
                Cible x = cb.get(i.getId());
                CibleVue cv = x == null ? new CibleVue(null, refs.get(i.getId()), null, null, null, null, null, null, null)
                        : new CibleVue(x.getValeurReference(), refs.get(i.getId()), x.getValeurEstimeeN(), x.getCibleN1(), x.getCibleN2(),
                        x.getCibleN3(), x.getPropositionN1(), x.getPropositionN2(), x.getPropositionN3());
                li.add(new IndicateurCmr(i.getId(), i.getCode(), i.getLibelle(), i.getFormat(), i.getUnite(), i.getSensSouhaite(),
                        i.getPeriodiciteMesure(), i.getPoids(), cv, ck.getOrDefault(i.getId(), Map.of())));
            }
            ras.add(new ResultatCmr(r.getId(), r.getCode(), r.getLibelle(), li));
        }
        ObjectifPerf os = rattachements.findByActionId(a.getId()).map(x -> referentiel.objectif(x.getObjectifId())).orElse(null);
        EtatSaisiePerf ec = workflow.etat(CIBLES, a.getId(), n, -1);
        DroitsAction d = new DroitsAction(hab.peut(a, Permission.SAISIR_CIBLES), hab.peut(a, Permission.PROPOSER_CIBLES),
                hab.peut(a, Permission.SAISIR_COMPLEMENTS), workflow.peutAvancer(CIBLES, a, ec.getEtat()),
                workflow.peutAvancer(COMPLEMENTS, a, n, -1), hab.peut(a, Permission.RETOURNER_PERF) || workflow.peutAvancer(CIBLES, a, ec.getEtat()),
                workflow.peutSoumettre(CIBLES, a), PROPOSE.equals(ec.getEtat()) && hab.peut(a, Permission.SAISIR_CIBLES));
        return new ActionCmr(a.getId(), a.getCode(), a.getLibelle(), os == null ? null : os.getCode(), os == null ? null : os.getLibelle(),
                ras, etatVue(workflow.etat(CIBLES, a.getId(), n, -1)), etatVue(workflow.etat(COMPLEMENTS, a.getId(), n, -1)), d,
                new ArrayList<>(execution.credits(a, annees).values()));
    }

    /** Situation de référence proposée : dernier réalisé cumulé connu de l'exercice N-1 (UC-PERF-03, étape 2). */
    private Map<UUID, BigDecimal> referencesProposees(List<UUID> indicateurs, int exercice) {
        Map<UUID, SuiviIndicateur> dernier = new HashMap<>();
        for (SuiviIndicateur s : suivis.findByIndicateurIdInAndExercice(indicateurs, exercice)) {
            if (s.getValeurRealisee() == null) continue;
            SuiviIndicateur d = dernier.get(s.getIndicateurId());
            if (d == null || s.getTrimestre() > d.getTrimestre()) dernier.put(s.getIndicateurId(), s);
        }
        Map<UUID, BigDecimal> res = new HashMap<>();
        dernier.forEach((k, v) -> res.put(k, v.getValeurRealisee()));
        return res;
    }

    // ================================================================ saisie des cibles et des compléments

    public record CibleForm(UUID indicateurId, BigDecimal reference, BigDecimal estimeeN, BigDecimal n1, BigDecimal n2, BigDecimal n3) {}
    public record ComplementForm(UUID indicateurId, String type, String texte) {}

    /**
     * CIR-03 : le RACTION propose des cibles (état PROPOSÉ à la soumission) ; le RPROG les reprend, les ajuste au besoin
     * et les soumet au CPROG, validateur final. Le RPROG peut aussi saisir directement les cibles en brouillon.
     */
    @Transactional
    public void enregistrerCibles(UUID actionId, Integer exercice, List<CibleForm> lignes) {
        CampagneCmr c = campagne(exercice);
        exigerSaisieOuverte(c);
        Noeud a = action(actionId);
        boolean titulaire = hab.peut(a, Permission.SAISIR_CIBLES);
        if (!titulaire && !hab.peut(a, Permission.PROPOSER_CIBLES))
            throw ApiException.interdit("Votre profil ne permet pas de saisir les cibles de cette action");
        EtatSaisiePerf etat = workflow.etat(CIBLES, a.getId(), c.getExercice(), -1);
        boolean arbitrage = titulaire && PROPOSE.equals(etat.getEtat());
        if (arbitrage) {
            // La reprise par le RPROG ne change ni l'état ni l'auteur des propositions.
        } else if (titulaire) {
            workflow.avantSaisie(CIBLES, a.getId(), c.getExercice(), -1, "VERSION_ACTUALISEE".equals(c.getPhase()));
        } else {
            if (!BROUILLON.equals(etat.getEtat()))
                throw ApiException.conflit("Les cibles sont en cours de validation ou validées : les propositions sont closes");
            workflow.avantSaisie(CIBLES, a.getId(), c.getExercice(), -1, false);
        }
        Set<UUID> autorises = new HashSet<>(referentiel.indicateursAction(a.getId(), c.getExercice() + 1).stream().map(Indicateur::getId).toList());
        for (CibleForm f : lignes) {
            if (!autorises.contains(f.indicateurId())) throw ApiException.invalide("Indicateur hors de l'action ou inactif");
            Cible x = cibles.findByIndicateurIdAndCampagne(f.indicateurId(), c.getExercice()).orElseGet(() -> {
                Cible n = new Cible();
                n.setIndicateurId(f.indicateurId());
                n.setCampagne(c.getExercice());
                return n;
            });
            if (titulaire) {
                x.setValeurReference(f.reference());
                x.setValeurEstimeeN(f.estimeeN());
                x.setCibleN1(f.n1());
                x.setCibleN2(f.n2());
                x.setCibleN3(f.n3());
            } else {
                x.setPropositionN1(f.n1());
                x.setPropositionN2(f.n2());
                x.setPropositionN3(f.n3());
            }
            x.setModifieLe(OffsetDateTime.now());
            cibles.save(x);
        }
        audit.tracer(arbitrage ? "CIBLES_ARBITREES" : titulaire ? "CIBLES_SAISIES" : "CIBLES_PROPOSEES", "ACTION", a.getId(),
                a.getCode() + " campagne " + c.getExercice() + " : " + lignes.size() + " indicateur(s)");
    }

    @Transactional
    public void enregistrerComplements(UUID actionId, Integer exercice, List<ComplementForm> lignes) {
        CampagneCmr c = campagne(exercice);
        exigerSaisieOuverte(c);
        Noeud a = action(actionId);
        hab.exiger(a, Permission.SAISIR_COMPLEMENTS, "saisir les compléments des indicateurs");
        workflow.avantSaisie(COMPLEMENTS, a.getId(), c.getExercice(), -1, true);
        Set<UUID> autorises = new HashSet<>(referentiel.indicateursAction(a.getId(), c.getExercice() + 1).stream().map(Indicateur::getId).toList());
        for (ComplementForm f : lignes) {
            if (!autorises.contains(f.indicateurId())) throw ApiException.invalide("Indicateur hors de l'action ou inactif");
            if (!TYPES_COMPLEMENTS.contains(f.type())) throw ApiException.invalide("Type de complément inconnu : " + f.type());
            Optional<ComplementIndicateur> ex = complements.findByIndicateurIdAndExerciceAndType(f.indicateurId(), c.getExercice(), f.type());
            if (f.texte() == null || f.texte().isBlank()) { ex.ifPresent(complements::delete); continue; }
            ComplementIndicateur k = ex.orElseGet(ComplementIndicateur::new);
            k.setIndicateurId(f.indicateurId());
            k.setExercice(c.getExercice());
            k.setType(f.type());
            k.setTexte(f.texte().trim());
            complements.save(k);
        }
        audit.tracer("COMPLEMENTS_SAISIS", "ACTION", a.getId(), a.getCode() + " campagne " + c.getExercice());
    }

    @Transactional
    public EtatVue transition(UUID actionId, String objet, String quoi, Integer exercice, String motif) {
        CampagneCmr c = campagne(exercice);
        if (!CIBLES.equals(objet) && !COMPLEMENTS.equals(objet)) throw ApiException.invalide("Objet : CIBLES ou COMPLEMENTS");
        if ("soumettre".equals(quoi)) exigerSaisieOuverte(c);
        Noeud a = action(actionId);
        return etatVue(workflow.transition(objet, a, c.getExercice(), -1, quoi, motif, e -> {
            List<Indicateur> inds = referentiel.indicateursAction(a.getId(), c.getExercice() + 1);
            if (inds.isEmpty()) throw ApiException.invalide("L'action n'a aucun indicateur actif");
            List<String> manquants = new ArrayList<>();
            if (CIBLES.equals(objet)) {
                Map<UUID, Cible> cb = cibles(inds, c.getExercice());
                // Soumission : pré-cibles du RACTION ou cibles préparées, complètes pour chaque indicateur.
                for (Indicateur i : inds) {
                    Cible x = cb.get(i.getId());
                    if (x == null || !(complete(x) || propositionsCompletes(x))) manquants.add(i.getCode());
                }
                if (!manquants.isEmpty()) throw ApiException.invalide("Cible ou proposition manquante (N+1, N+2 et N+3) : " + String.join(", ", manquants));
            } else {
                Map<UUID, Long> n = new HashMap<>();
                complements.findByIndicateurIdInAndExercice(inds.stream().map(Indicateur::getId).toList(), c.getExercice())
                        .forEach(k -> n.merge(k.getIndicateurId(), 1L, Long::sum));
                for (Indicateur i : inds) if (n.getOrDefault(i.getId(), 0L) < 4) manquants.add(i.getCode());
                if (!manquants.isEmpty())
                    throw ApiException.invalide("Compléments incomplets (axe du PND, mode de calcul, méthode et source de collecte au minimum) : " + String.join(", ", manquants));
            }
        }, (e, etape) -> {
            // Avant la soumission au CPROG, le RPROG doit avoir arrêté les cibles retenues (référence, N+1 à N+3).
            if (CIBLES.equals(objet) && PROPOSE.equals(etape.depuis())) {
                List<Indicateur> inds = referentiel.indicateursAction(a.getId(), c.getExercice() + 1);
                Map<UUID, Cible> cb = cibles(inds, c.getExercice());
                List<String> manquants = new ArrayList<>();
                for (Indicateur i : inds) {
                    Cible x = cb.get(i.getId());
                    if (x != null && !complete(x)) {
                        // Cibles non reprises par le RPROG : les propositions du RACTION sont retenues telles quelles.
                        if (x.getCibleN1() == null) x.setCibleN1(x.getPropositionN1());
                        if (x.getCibleN2() == null) x.setCibleN2(x.getPropositionN2());
                        if (x.getCibleN3() == null) x.setCibleN3(x.getPropositionN3());
                        cibles.save(x);
                    }
                    if (x == null || !complete(x)) manquants.add(i.getCode());
                }
                if (!manquants.isEmpty())
                    throw ApiException.invalide("Cibles à arrêter avant la soumission au CPROG (référence, N+1, N+2, N+3) pour " + String.join(", ", manquants));
            }
        }));
    }

    private Map<UUID, Cible> cibles(List<Indicateur> inds, int campagne) {
        Map<UUID, Cible> cb = new HashMap<>();
        cibles.findByIndicateurIdInAndCampagne(inds.stream().map(Indicateur::getId).toList(), campagne).forEach(x -> cb.put(x.getIndicateurId(), x));
        return cb;
    }

    private static boolean propositionsCompletes(Cible c) {
        return c.getPropositionN1() != null && c.getPropositionN2() != null && c.getPropositionN3() != null;
    }

    private Noeud action(UUID id) {
        Noeud a = hab.noeud(id);
        if (a.getProfondeur() != 1) throw ApiException.invalide("Le CMR se saisit par action");
        return a;
    }

    private static void exigerSaisieOuverte(CampagneCmr c) {
        if (!PHASES_SAISIE.contains(c.getPhase()))
            throw ApiException.conflit("La phase « " + c.getPhase() + " » de la campagne " + c.getExercice()
                    + " n'autorise pas la saisie des cibles (version initiale ou actualisée uniquement)");
    }

    /** Objectif PAP d'un indicateur pour l'exercice E : cible N+1 de la campagne E-1 (après vote de la LFI). */
    public Map<UUID, Cible> ciblesPourExercice(Collection<UUID> indicateurs, int exercice) {
        Map<UUID, Cible> m = new HashMap<>();
        cibles.findByIndicateurIdInAndCampagne(indicateurs, exercice - 1).forEach(x -> m.put(x.getIndicateurId(), x));
        return m;
    }
}
