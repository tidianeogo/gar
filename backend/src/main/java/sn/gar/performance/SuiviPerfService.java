package sn.gar.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.parametrage.ParametreService;
import sn.gar.parametrage.ParametresParDefaut;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

import static sn.gar.performance.HabilitationsPerf.*;
import static sn.gar.performance.WorkflowSaisiePerf.SUIVI;

/**
 * Suivi infra-annuel de la performance (UC-PERF-06 à UC-PERF-08, UC-PERF-11 ; écran E-04).
 * <p>
 * Versions : V0 (janvier, répartition du prévisionnel), puis V1 à V4 en fin de trimestre. En version Vk,
 * le réalisé du trimestre k se saisit, les réalisés antérieurs sont figés (PERF-04) et le prévisionnel des
 * trimestres suivants reste modifiable (PERF-01). Les valeurs sont cumulées depuis le début de l'exercice (PERF-10).
 * <p>
 * Appréciation de l'action (proposition à valider, PO-PERF-03), chaque axe vert ou rouge :
 * <ul>
 *   <li><b>Efficacité</b> : part pondérée des indicateurs dont le réalisé cumulé atteint la cible de la période
 *       (prévisionnel du trimestre, ou Objectif PAP en fin d'exercice), compte tenu du sens d'amélioration ;</li>
 *   <li><b>Efficience</b> : action efficace et CP consommés ≤ prévisionnel budgétaire CP de la période ;</li>
 *   <li><b>Cohérence</b> : rythme de réalisation (progression pondérée des indicateurs de la référence vers l'Objectif PAP,
 *       à défaut avancement physique pondéré des activités) rapporté au rythme de consommation (CP consommés / crédits ouverts)
 *       compris entre les deux bornes paramétrées.</li>
 * </ul>
 */
@Service
public class SuiviPerfService {
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);
    public static final String VERT = "VERT", ROUGE = "ROUGE";

    private final VersionSuiviRepository versions;
    private final SuiviIndicateurRepository suivis;
    private final PrevisionBudgetRepository previsions;
    private final HistoriquePerfRepository historiques;
    private final NoeudRepository noeuds;
    private final ReferentielPerfService referentiel;
    private final CmrService cmr;
    private final WorkflowSaisiePerf workflow;
    private final ExecutionBudgetaire execution;
    private final ParametreService parametres;
    private final HabilitationsPerf hab;
    private final AuditService audit;
    private final UtilisateurCourant courant;
    private final ObjectMapper json;

    public SuiviPerfService(VersionSuiviRepository versions, SuiviIndicateurRepository suivis, PrevisionBudgetRepository previsions,
                            HistoriquePerfRepository historiques, NoeudRepository noeuds, ReferentielPerfService referentiel,
                            CmrService cmr, WorkflowSaisiePerf workflow, ExecutionBudgetaire execution, ParametreService parametres,
                            HabilitationsPerf hab, AuditService audit, UtilisateurCourant courant, ObjectMapper json) {
        this.versions = versions; this.suivis = suivis; this.previsions = previsions; this.historiques = historiques;
        this.noeuds = noeuds; this.referentiel = referentiel; this.cmr = cmr; this.workflow = workflow; this.execution = execution;
        this.parametres = parametres; this.hab = hab; this.audit = audit; this.courant = courant; this.json = json;
    }

    // ================================================================ versions (UC-PERF-06)

    public record VersionVue(int exercice, int numero, String libelle, String statut, OffsetDateTime ouverteLe, OffsetDateTime clotureeLe) {}
    public record Versions(int exercice, List<VersionVue> versions, Integer courante, boolean peutOuvrir, String prochaine) {}

    public static String libelleVersion(int numero) {
        return numero == 0 ? "V0 · répartition du prévisionnel (janvier)" : "V" + numero + " · fin du " + (numero == 1 ? "1er" : numero + "e") + " trimestre";
    }

    @Transactional(readOnly = true)
    public Versions versions(Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        List<VersionVue> l = versions.findByExerciceOrderByNumeroAsc(e).stream().map(SuiviPerfService::vue).toList();
        Integer cour = l.isEmpty() ? null : l.get(l.size() - 1).numero();
        String prochaine = cour == null ? "V0" : cour < 4 ? "V" + (cour + 1) : null;
        return new Versions(e, l, cour, peutOuvrir() && prochaine != null, prochaine);
    }

    private static VersionVue vue(VersionSuivi v) {
        return new VersionVue(v.getExercice(), v.getNumero(), libelleVersion(v.getNumero()), v.getStatut(), v.getOuverteLe(), v.getClotureeLe());
    }

    private boolean peutOuvrir() {
        return hab.peutGlobal(Permission.VALIDER_CADRE) || courant.rolesRealm().contains("ADMIN_FONCTIONNEL");
    }

    public record Ouverture(VersionVue version, List<String> avertissements) {}

    /**
     * Passage à la version suivante : historisation de l'état précédent (instantané), clôture de la version précédente
     * (lecture seule), réalisés des trimestres clos figés, prévisionnel conservé et modifiable.
     */
    @Transactional
    public Ouverture ouvrirVersionSuivante(Integer exercice) {
        if (!peutOuvrir()) throw ApiException.interdit("Le passage au trimestre suivant est déclenché par le CPROG ou l'administrateur fonctionnel (PO-PERF-06)");
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        List<VersionSuivi> l = versions.findByExerciceOrderByNumeroAsc(e);
        int numero = l.isEmpty() ? 0 : l.get(l.size() - 1).getNumero() + 1;
        if (numero > 4) throw ApiException.conflit("La version V4 clôture déjà la mesure de performance de l'exercice " + e);
        List<String> avert = new ArrayList<>();
        if (numero == 0) {
            CampagneCmr c = cmr.campagne(e - 1);
            if (!"VERSION_LFI".equals(c.getPhase()))
                throw ApiException.conflit("Le CMR de la campagne " + (e - 1) + " doit être verrouillé (version finale LFI) avant d'ouvrir le suivi " + e);
        } else {
            if (execution.periode(e, numero).isEmpty())
                throw ApiException.conflit("Période " + e + "-T" + numero + " absente : données d'exécution du trimestre indisponibles");
            VersionSuivi prec = l.get(l.size() - 1);
            for (Noeud a : actions()) {
                EtatSaisiePerf s = workflow.etat(SUIVI, a.getId(), e, prec.getNumero());
                if (!referentiel.indicateursAction(a.getId(), e).isEmpty() && !VALIDE.equals(s.getEtat()))
                    avert.add(a.getCode() + " : suivi V" + prec.getNumero() + " non validé (" + s.getEtat() + ")");
            }
            instantane(e, prec.getNumero());
            prec.setStatut("CLOTUREE");
            prec.setClotureeLe(OffsetDateTime.now());
            versions.save(prec);
        }
        VersionSuivi v = new VersionSuivi();
        v.setExercice(e);
        v.setNumero(numero);
        versions.save(v);
        audit.tracer("SUIVI_VERSION_OUVERTE", "VERSION_SUIVI", v.getId(), "Exercice " + e + " : V" + numero
                + (avert.isEmpty() ? "" : " ; " + avert.size() + " avertissement(s)"));
        return new Ouverture(vue(v), avert);
    }

    private void instantane(int exercice, int numero) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("version", numero);
        d.put("suivi", suivis.findByExercice(exercice).stream().map(s -> Arrays.asList(s.getIndicateurId(), s.getTrimestre(),
                s.getValeurPrevue(), s.getValeurRealisee(), s.getCommentaireEcart())).toList());
        d.put("previsions", previsions.findByExercice(exercice).stream().map(p -> Arrays.asList(p.getActionId(), p.getTrimestre(),
                p.getCategorie(), p.getMontant())).toList());
        HistoriquePerf h = new HistoriquePerf();
        h.setObjet("SUIVI");
        h.setExercice(exercice);
        h.setLibelle("Clôture de la version V" + numero);
        try { h.setDonnees(json.writeValueAsString(d)); }
        catch (Exception x) { throw new IllegalStateException(x); }
        h.setCreePar(courant.identifiant());
        historiques.save(h);
    }

    private List<Noeud> actions() {
        List<Noeud> res = new ArrayList<>();
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) res.addAll(noeuds.findByParentIdOrderByCodeAsc(p.getId()));
        return res;
    }

    // ================================================================ lecture (E-04)

    public record Trimestre(int trimestre, BigDecimal prevu, BigDecimal realise, boolean prevuModifiable, boolean realiseModifiable,
                            boolean fige, BigDecimal ciblePeriode, Boolean atteint) {}
    public record IndicateurSuivi(UUID id, String code, String libelle, String resultatAttendu, String format, String unite,
                                  String sensSouhaite, String periodiciteMesure, BigDecimal poids, BigDecimal reference,
                                  BigDecimal objectifPap, List<Trimestre> trimestres, String commentaireEcart,
                                  boolean justificationRequise, BigDecimal progression) {}
    public record Budget(int trimestre, BigDecimal prevuAe, BigDecimal prevuCp, boolean prevuModifiable,
                         ExecutionBudgetaire.Execution execution) {}
    public record Axe(String statut, String explication) {}
    public record Appreciation(int trimestre, Axe efficacite, Axe efficience, Axe coherence, BigDecimal tauxAtteinte,
                               BigDecimal rythmeRealisation, String sourceRythme, BigDecimal rythmeConsommation) {}
    public record ActionSuivi(UUID id, String code, String libelle, List<IndicateurSuivi> indicateurs, BigDecimal creditLfi,
                              BigDecimal creditsOuverts, List<Budget> budget, Appreciation appreciation,
                              CmrService.EtatVue etat, boolean peutSaisir, boolean peutValider, boolean peutRetourner) {}
    public record SuiviProgramme(UUID id, String code, String libelle, int exercice, VersionVue version, boolean versionOuverte,
                                 List<ActionSuivi> actions) {}

    @Transactional(readOnly = true)
    public SuiviProgramme programme(UUID programmeId, Integer exercice, Integer numero) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = hab.noeud(programmeId);
        if (p.getParentId() != null) throw ApiException.invalide("Le suivi se consulte par programme");
        if (!hab.peutVoir(p)) throw ApiException.interdit("Ce programme est hors de votre périmètre");
        VersionSuivi v = version(e, numero);
        List<ActionSuivi> acts = new ArrayList<>();
        for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            if (!hab.peutVoir(a)) continue;
            acts.add(actionSuivi(a, e, v));
        }
        return new SuiviProgramme(p.getId(), p.getCode(), p.getLibelle(), e, v == null ? null : vue(v), estCourante(v), acts);
    }

    private VersionSuivi version(int exercice, Integer numero) {
        List<VersionSuivi> l = versions.findByExerciceOrderByNumeroAsc(exercice);
        if (l.isEmpty()) return null;
        if (numero == null) return l.get(l.size() - 1);
        return l.stream().filter(x -> x.getNumero() == numero).findFirst()
                .orElseThrow(() -> ApiException.introuvable("Version V" + numero + " de l'exercice " + exercice));
    }

    private boolean estCourante(VersionSuivi v) {
        return v != null && "OUVERTE".equals(v.getStatut());
    }

    public ActionSuivi actionSuivi(Noeud a, int e, VersionSuivi v) {
        int k = v == null ? -1 : v.getNumero();
        boolean ouverte = estCourante(v);
        EtatSaisiePerf etat = v == null ? null : workflow.etat(SUIVI, a.getId(), e, k);
        boolean brouillon = etat != null && BROUILLON.equals(etat.getEtat());
        boolean peutSaisir = ouverte && brouillon && hab.peut(a, Permission.SAISIR_SUIVI_PERF);

        List<Indicateur> inds = referentiel.indicateursAction(a.getId(), e);
        Map<UUID, String> ras = new HashMap<>();
        referentiel.resultatsAction(a.getId(), e).forEach(r -> ras.put(r.getId(), r.getCode() + " " + r.getLibelle()));
        List<UUID> ids = inds.stream().map(Indicateur::getId).toList();
        Map<UUID, Cible> objectifs = cmr.ciblesPourExercice(ids, e);
        Map<UUID, Map<Integer, SuiviIndicateur>> sv = new HashMap<>();
        suivis.findByIndicateurIdInAndExercice(ids, e).forEach(s -> sv.computeIfAbsent(s.getIndicateurId(), x -> new HashMap<>()).put(s.getTrimestre(), s));

        List<IndicateurSuivi> li = new ArrayList<>();
        for (Indicateur i : inds) {
            Cible c = objectifs.get(i.getId());
            BigDecimal pap = c == null ? null : c.getCibleN1();
            BigDecimal ref = c == null ? null : c.getValeurReference();
            Map<Integer, SuiviIndicateur> m = sv.getOrDefault(i.getId(), Map.of());
            boolean semestriel = "SEMESTRIELLE".equals(i.getPeriodiciteMesure());
            List<Trimestre> ts = new ArrayList<>();
            for (int t = 1; t <= 4; t++) {
                SuiviIndicateur s = m.get(t);
                boolean mesurable = !semestriel || t % 2 == 0;
                BigDecimal prevu = s == null ? null : s.getValeurPrevue();
                BigDecimal real = s == null ? null : s.getValeurRealisee();
                BigDecimal cp = ciblePeriode(prevu, pap, t);
                ts.add(new Trimestre(t, prevu, real, peutSaisir && mesurable && t > k,
                        peutSaisir && mesurable && k >= 1 && t == k, k >= 1 && t < k,
                        cp, mesurable && real != null && cp != null ? atteint(i, real, cp) : null));
            }
            SuiviIndicateur cour = k >= 1 ? m.get(k) : null;
            Trimestre tk = k >= 1 ? ts.get(k - 1) : null;
            boolean justif = tk != null && Boolean.FALSE.equals(tk.atteint()) && (!semestriel || k % 2 == 0);
            li.add(new IndicateurSuivi(i.getId(), i.getCode(), i.getLibelle(), ras.get(i.getResultatAttenduId()), i.getFormat(),
                    i.getUnite(), i.getSensSouhaite(), i.getPeriodiciteMesure(), i.getPoids(), ref, pap, ts,
                    cour == null ? null : cour.getCommentaireEcart(), justif, progression(i, ref, pap, dernierRealise(m, k))));
        }

        ExecutionBudgetaire.Credits cr = execution.credits(a, e);
        Map<String, BigDecimal> pb = new HashMap<>();
        previsions.findByActionIdAndExercice(a.getId(), e).forEach(x -> pb.put(x.getCategorie() + x.getTrimestre(), x.getMontant()));
        List<Budget> budget = new ArrayList<>();
        for (int t = 1; t <= 4; t++) {
            ExecutionBudgetaire.Execution ex = k >= 1 && t <= k ? execution.execution(a, e, t) : null;
            budget.add(new Budget(t, pb.get("AE" + t), pb.get("CP" + t), peutSaisir && t > k, ex));
        }
        Appreciation app = k >= 1 ? apprecier(li, k, cr, budget.get(k - 1), execution.execution(a, e, k)) : null;
        return new ActionSuivi(a.getId(), a.getCode(), a.getLibelle(), li, cr.lfi(), cr.ouverts(), budget, app,
                etat == null ? null : new CmrService.EtatVue(etat.getEtat(), etat.getMotif(), etat.getSoumisLe(), etat.getValideLe()),
                peutSaisir, v != null && workflow.peutValider(SUIVI, a), v != null && hab.peut(a, Permission.RETOURNER_PERF));
    }

    private static BigDecimal dernierRealise(Map<Integer, SuiviIndicateur> m, int k) {
        for (int t = Math.min(k, 4); t >= 1; t--) {
            SuiviIndicateur s = m.get(t);
            if (s != null && s.getValeurRealisee() != null) return s.getValeurRealisee();
        }
        return null;
    }

    /** Cible de la période : prévisionnel cumulé du trimestre, ou Objectif PAP au 4e trimestre. */
    static BigDecimal ciblePeriode(BigDecimal prevu, BigDecimal pap, int t) {
        if (prevu != null) return prevu;
        return t == 4 ? pap : null;
    }

    static boolean atteint(Indicateur i, BigDecimal realise, BigDecimal cible) {
        if ("DATE".equals(i.getFormat())) return realise.compareTo(cible) <= 0;   // échéance tenue
        return "BAISSE".equals(i.getSensSouhaite()) ? realise.compareTo(cible) <= 0 : realise.compareTo(cible) >= 0;
    }

    /** Progression de la référence vers l'Objectif PAP, bornée à [0 ; 1,5] ; non calculée pour une date. */
    static BigDecimal progression(Indicateur i, BigDecimal ref, BigDecimal pap, BigDecimal realise) {
        if ("DATE".equals(i.getFormat()) || pap == null || realise == null) return null;
        BigDecimal p;
        if (ref == null || pap.compareTo(ref) == 0) {
            if (pap.signum() == 0) return null;
            p = "BAISSE".equals(i.getSensSouhaite()) ? (realise.compareTo(pap) <= 0 ? BigDecimal.ONE : BigDecimal.ZERO)
                    : realise.divide(pap, MC);
        } else {
            p = realise.subtract(ref).divide(pap.subtract(ref), MC);
        }
        return p.max(BigDecimal.ZERO).min(new BigDecimal("1.5")).setScale(4, RoundingMode.HALF_UP);
    }

    Appreciation apprecier(List<IndicateurSuivi> inds, int k, ExecutionBudgetaire.Credits cr, Budget bk,
                           ExecutionBudgetaire.Execution ex) {
        // Efficacité
        BigDecimal pAtteint = BigDecimal.ZERO, pEvalue = BigDecimal.ZERO, pProg = BigDecimal.ZERO, sProg = BigDecimal.ZERO;
        int nAtteint = 0, nEvalue = 0;
        for (IndicateurSuivi i : inds) {
            Trimestre t = dernierMesure(i, k);
            if (t != null && t.atteint() != null) {
                nEvalue++;
                pEvalue = pEvalue.add(i.poids());
                if (t.atteint()) { nAtteint++; pAtteint = pAtteint.add(i.poids()); }
            }
            if (i.progression() != null) {
                pProg = pProg.add(i.poids());
                sProg = sProg.add(i.poids().multiply(i.progression(), MC));
            }
        }
        BigDecimal seuil = parametres.nombre(ParametresParDefaut.SEUIL_EFFICACITE);
        BigDecimal taux = pEvalue.signum() == 0 ? null : pAtteint.multiply(CENT).divide(pEvalue, MC).setScale(1, RoundingMode.HALF_UP);
        Axe efficacite = taux == null ? new Axe(null, "Aucun indicateur mesuré avec une cible pour la période")
                : new Axe(taux.compareTo(seuil) >= 0 ? VERT : ROUGE,
                nAtteint + " indicateur(s) sur " + nEvalue + " atteignent leur cible (" + taux.toPlainString() + " % pondéré ; seuil " + seuil.toPlainString() + " %)");

        // Rythmes
        String source;
        BigDecimal rythmeReal;
        if (pProg.signum() > 0) { rythmeReal = sProg.divide(pProg, MC); source = "INDICATEURS"; }
        else if (ex != null && ex.app() != null) { rythmeReal = ex.app().divide(CENT, MC); source = "APP"; }
        else { rythmeReal = null; source = null; }
        BigDecimal consomme = ex == null || !ex.disponible() ? null : ex.consomme();
        BigDecimal rythmeConso = consomme == null || cr.ouverts().signum() == 0 ? null : consomme.divide(cr.ouverts(), MC);

        // Efficience
        BigDecimal prevuCp = bk.prevuCp() != null ? bk.prevuCp()
                : cr.ouverts().multiply(BigDecimal.valueOf(k)).divide(BigDecimal.valueOf(4), MC);
        Axe efficience;
        if (efficacite.statut() == null || consomme == null) efficience = new Axe(null, "Efficacité ou exécution non disponible");
        else {
            boolean sousBudget = consomme.compareTo(prevuCp) <= 0;
            efficience = new Axe(VERT.equals(efficacite.statut()) && sousBudget ? VERT : ROUGE,
                    (VERT.equals(efficacite.statut()) ? "Résultat atteint" : "Résultat non atteint") + " avec "
                            + (sousBudget ? "une consommation inférieure ou égale" : "une consommation supérieure")
                            + " au prévisionnel CP de la période");
        }

        // Cohérence
        BigDecimal bas = parametres.nombre(ParametresParDefaut.COHERENCE_BASSE), haut = parametres.nombre(ParametresParDefaut.COHERENCE_HAUTE);
        Axe coherence;
        if (rythmeReal == null || rythmeConso == null) coherence = new Axe(null, "Rythme de réalisation ou de consommation non disponible");
        else if (rythmeConso.signum() == 0) coherence = rythmeReal.signum() == 0
                ? new Axe(VERT, "Ni consommation ni réalisation sur la période")
                : new Axe(ROUGE, "Réalisation sans consommation de crédits : sous-consommation malgré un résultat");
        else {
            BigDecimal ratio = rythmeReal.divide(rythmeConso, MC).setScale(2, RoundingMode.HALF_UP);
            String sens = ratio.compareTo(bas) < 0 ? "sur-consommation au regard du résultat"
                    : ratio.compareTo(haut) > 0 ? "sous-consommation au regard du résultat" : "rythmes proportionnés";
            coherence = new Axe(ratio.compareTo(bas) >= 0 && ratio.compareTo(haut) <= 0 ? VERT : ROUGE,
                    "Réalisation / consommation = " + ratio.toPlainString() + " (bornes " + bas.toPlainString() + " – " + haut.toPlainString() + ") : " + sens);
        }
        return new Appreciation(k, efficacite, efficience, coherence, taux,
                rythmeReal == null ? null : rythmeReal.multiply(CENT).setScale(1, RoundingMode.HALF_UP), source,
                rythmeConso == null ? null : rythmeConso.multiply(CENT).setScale(1, RoundingMode.HALF_UP));
    }

    /** Dernier trimestre mesurable jusqu'à k (un indicateur semestriel n'est apprécié qu'aux trimestres pairs, PERF-11). */
    private static Trimestre dernierMesure(IndicateurSuivi i, int k) {
        int t = "SEMESTRIELLE".equals(i.periodiciteMesure()) ? k - (k % 2) : k;
        return t < 1 ? null : i.trimestres().get(t - 1);
    }

    // ================================================================ saisie (UC-PERF-07, UC-PERF-08)

    public record ValeurForm(UUID indicateurId, int trimestre, BigDecimal prevu, BigDecimal realise, String commentaireEcart) {}
    public record BudgetForm(int trimestre, String categorie, BigDecimal montant) {}
    public record SaisieForm(List<ValeurForm> indicateurs, List<BudgetForm> budget) {}

    @Transactional
    public ActionSuivi enregistrer(UUID actionId, Integer exercice, SaisieForm f) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud a = action(actionId);
        VersionSuivi v = version(e, null);
        if (!estCourante(v)) throw ApiException.conflit("Aucune version de suivi ouverte pour l'exercice " + e);
        int k = v.getNumero();
        hab.exiger(a, Permission.SAISIR_SUIVI_PERF, "saisir le suivi de performance");
        workflow.avantSaisie(SUIVI, a.getId(), e, k, false);
        Map<UUID, Indicateur> inds = new HashMap<>();
        referentiel.indicateursAction(a.getId(), e).forEach(i -> inds.put(i.getId(), i));
        if (f.indicateurs() != null) for (ValeurForm x : f.indicateurs()) {
            Indicateur i = inds.get(x.indicateurId());
            if (i == null) throw ApiException.invalide("Indicateur hors de l'action ou inactif");
            int t = x.trimestre();
            if (t < 1 || t > 4) throw ApiException.invalide("Trimestre de 1 à 4");
            boolean semestriel = "SEMESTRIELLE".equals(i.getPeriodiciteMesure());
            SuiviIndicateur s = suivis.findByIndicateurIdAndExerciceAndTrimestre(i.getId(), e, t).orElseGet(() -> {
                SuiviIndicateur n = new SuiviIndicateur();
                n.setIndicateurId(i.getId());
                n.setExercice(e);
                n.setTrimestre(t);
                return n;
            });
            boolean change = false;
            if (!Objects.equals(norm(s.getValeurPrevue()), norm(x.prevu()))) {
                if (t <= k) throw ApiException.conflit(i.getCode() + " T" + t + " : trimestre clos, le prévisionnel n'est plus modifiable");
                if (semestriel && t % 2 == 1) throw ApiException.invalide(i.getCode() + " : indicateur semestriel, saisie en T2 et T4 seulement (PERF-11)");
                s.setValeurPrevue(x.prevu());
                change = true;
            }
            if (!Objects.equals(norm(s.getValeurRealisee()), norm(x.realise()))) {
                if (t != k) throw ApiException.conflit(i.getCode() + " T" + t + " : seul le réalisé du trimestre " + (k == 0 ? "clos (aucun en V0)" : k) + " se saisit (PERF-04)");
                if (semestriel && t % 2 == 1) throw ApiException.invalide(i.getCode() + " : indicateur semestriel, réalisé saisi en V2 et V4 seulement (PERF-11)");
                s.setValeurRealisee(x.realise());
                change = true;
            }
            if (t == k && !Objects.equals(s.getCommentaireEcart(), blancNul(x.commentaireEcart()))) {
                s.setCommentaireEcart(blancNul(x.commentaireEcart()));
                change = true;
            }
            if (change) { s.setModifieLe(OffsetDateTime.now()); suivis.save(s); }
        }
        if (f.budget() != null) {
            ExecutionBudgetaire.Credits cr = execution.credits(a, e);
            for (BudgetForm b : f.budget()) {
                if (!"AE".equals(b.categorie()) && !"CP".equals(b.categorie())) throw ApiException.invalide("Catégorie AE ou CP");
                if (b.trimestre() <= k) {
                    BigDecimal ex = previsions.findByActionIdAndExerciceAndTrimestreAndCategorie(a.getId(), e, b.trimestre(), b.categorie())
                            .map(PrevisionBudget::getMontant).orElse(null);
                    if (!Objects.equals(norm(ex), norm(b.montant())))
                        throw ApiException.conflit("Prévisionnel budgétaire T" + b.trimestre() + " : trimestre clos, l'exécution fait foi (PERF-05)");
                    continue;
                }
                if (b.montant() != null && b.montant().signum() < 0) throw ApiException.invalide("Montant négatif");
                // PERF-03 : de V1 à V3, le prévisionnel cumulé T4 ne peut excéder les crédits ouverts.
                if (k >= 1 && k <= 3 && b.trimestre() == 4 && b.montant() != null && b.montant().compareTo(cr.ouverts()) > 0)
                    throw ApiException.invalide("Prévisionnel " + b.categorie() + " T4 supérieur aux crédits ouverts de l'action (PERF-03)");
                Optional<PrevisionBudget> ex = previsions.findByActionIdAndExerciceAndTrimestreAndCategorie(a.getId(), e, b.trimestre(), b.categorie());
                if (b.montant() == null) { ex.ifPresent(previsions::delete); continue; }
                PrevisionBudget p = ex.orElseGet(PrevisionBudget::new);
                p.setActionId(a.getId());
                p.setExercice(e);
                p.setTrimestre(b.trimestre());
                p.setCategorie(b.categorie());
                p.setMontant(b.montant());
                previsions.save(p);
            }
        }
        audit.tracer("SUIVI_SAISI", "ACTION", a.getId(), a.getCode() + " exercice " + e + " V" + k);
        return actionSuivi(a, e, v);
    }

    @Transactional
    public ActionSuivi transition(UUID actionId, String quoi, Integer exercice, String motif) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud a = action(actionId);
        VersionSuivi v = version(e, null);
        if (v == null) throw ApiException.conflit("Aucune version de suivi pour l'exercice " + e);
        if ("soumettre".equals(quoi) && !estCourante(v)) throw ApiException.conflit("La version V" + v.getNumero() + " est clôturée");
        workflow.transition(SUIVI, a, e, v.getNumero(), quoi, motif, etat -> controlerSoumission(a, e, v));
        return actionSuivi(a, e, v);
    }

    /** Contrôles bloquants à la soumission : PERF-02 (V0), PERF-03 (V1 à V3), PERF-08 et PERF-11. */
    private void controlerSoumission(Noeud a, int e, VersionSuivi v) {
        ActionSuivi s = actionSuivi(a, e, v);
        List<String> err = new ArrayList<>();
        int k = v.getNumero();
        for (IndicateurSuivi i : s.indicateurs()) {
            if (k == 0) {
                BigDecimal t4 = i.trimestres().get(3).prevu();
                if (i.objectifPap() != null && (t4 == null || t4.compareTo(i.objectifPap()) != 0))
                    err.add(i.code() + " : le prévisionnel cumulé T4 doit égaler l'Objectif PAP " + i.objectifPap().stripTrailingZeros().toPlainString() + " (PERF-02)");
            } else {
                boolean mesurable = !"SEMESTRIELLE".equals(i.periodiciteMesure()) || k % 2 == 0;
                if (mesurable && i.trimestres().get(k - 1).realise() == null) err.add(i.code() + " : réalisé T" + k + " manquant");
                if (i.justificationRequise() && (i.commentaireEcart() == null || i.commentaireEcart().isBlank()))
                    err.add(i.code() + " : justification de l'écart à la cible obligatoire (PERF-08)");
            }
        }
        Budget b4 = s.budget().get(3);
        if (k == 0) {
            for (String cat : List.of("AE", "CP")) {
                BigDecimal m = "AE".equals(cat) ? b4.prevuAe() : b4.prevuCp();
                if (m == null || m.compareTo(s.creditLfi()) != 0)
                    err.add("Prévisionnel " + cat + " cumulé T4 différent des crédits votés en LFI (PERF-02)");
            }
        } else if (k <= 3) {
            if (b4.prevuAe() != null && b4.prevuAe().compareTo(s.creditsOuverts()) > 0) err.add("Prévisionnel AE T4 supérieur aux crédits ouverts (PERF-03)");
            if (b4.prevuCp() != null && b4.prevuCp().compareTo(s.creditsOuverts()) > 0) err.add("Prévisionnel CP T4 supérieur aux crédits ouverts (PERF-03)");
        }
        if (!err.isEmpty()) throw ApiException.invalide(String.join(" ; ", err));
    }

    private Noeud action(UUID id) {
        Noeud a = hab.noeud(id);
        if (a.getProfondeur() != 1) throw ApiException.invalide("Le suivi de performance se saisit par action");
        return a;
    }

    private static BigDecimal norm(BigDecimal b) { return b == null ? null : b.stripTrailingZeros(); }
    private static String blancNul(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    // ================================================================ synthèse (E-00, UC-PERF-10 et 11)

    public record LigneSynthese(UUID actionId, String actionCode, String actionLibelle, UUID indicateurId, String code, String libelle,
                                String format, String unite, BigDecimal reference, BigDecimal objectifPap, BigDecimal n1,
                                BigDecimal n2, BigDecimal n3, Integer trimestreRealise, BigDecimal dernierRealise,
                                BigDecimal ecart, Boolean atteint) {}
    public record SyntheseIndicateurs(UUID programmeId, String code, String libelle, int exercice, VersionVue version,
                                      int nbIndicateursActifs, int nbCiblesRenseignees, List<LigneSynthese> lignes,
                                      Map<UUID, Appreciation> appreciations) {}

    @Transactional
    public SyntheseIndicateurs syntheseIndicateurs(UUID programmeId, Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = hab.noeud(programmeId);
        if (!hab.peutVoir(p)) throw ApiException.interdit("Ce programme est hors de votre périmètre");
        VersionSuivi v = version(e, null);
        CmrService.ProgrammeCmr c = cmr.programme(programmeId, e);
        Map<UUID, CmrService.IndicateurCmr> ciblesN = new HashMap<>();
        c.actions().forEach(a -> a.resultats().forEach(r -> r.indicateurs().forEach(i -> ciblesN.put(i.id(), i))));
        List<LigneSynthese> lignes = new ArrayList<>();
        Map<UUID, Appreciation> apps = new LinkedHashMap<>();
        int nbCibles = 0, nbInd = 0;
        for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            if (!hab.peutVoir(a)) continue;
            ActionSuivi s = actionSuivi(a, e, v);
            if (s.appreciation() != null) apps.put(a.getId(), s.appreciation());
            for (IndicateurSuivi i : s.indicateurs()) {
                nbInd++;
                CmrService.IndicateurCmr ic = ciblesN.get(i.id());
                CmrService.CibleVue cv = ic == null ? null : ic.cible();
                if (cv != null && cv.n1() != null) nbCibles++;
                Trimestre der = null;
                for (Trimestre t : i.trimestres()) if (t.realise() != null) der = t;
                BigDecimal ecart = der == null || der.ciblePeriode() == null ? null : der.realise().subtract(der.ciblePeriode());
                lignes.add(new LigneSynthese(a.getId(), a.getCode(), a.getLibelle(), i.id(), i.code(), i.libelle(), i.format(), i.unite(),
                        i.reference(), i.objectifPap(), cv == null ? null : cv.n1(), cv == null ? null : cv.n2(), cv == null ? null : cv.n3(),
                        der == null ? null : der.trimestre(), der == null ? null : der.realise(), ecart, der == null ? null : der.atteint()));
            }
        }
        return new SyntheseIndicateurs(p.getId(), p.getCode(), p.getLibelle(), e, v == null ? null : vue(v), nbInd, nbCibles, lignes, apps);
    }
}
