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
 * Suivi infra-annuel de la performance (spécification v0.2, CG-PERF-06 à 08 ; écran E-CMR-04).
 * <p>
 * Versions par programme, ouvertes par le RPROG : V0 (janvier, répartition du prévisionnel), puis V1 à V4 en fin de
 * trimestre, quand l'exécution du trimestre est disponible et la version précédente validée. En version Vk,
 * le réalisé du trimestre k se saisit, les réalisés antérieurs sont figés (PERF-04) et le prévisionnel des
 * trimestres suivants reste modifiable (PERF-01). Les valeurs sont cumulées depuis le début de l'exercice (PERF-10).
 * <p>
 * Appréciation de l'action sur deux axes (spécification v0.2, C.4.3 ; formules PO-PERF-03 encore à confirmer) :
 * <ul>
 *   <li><b>Efficacité</b> : Teff = moyenne pondérée des taux d'efficacité des indicateurs (réalisé / cible de la période) ;</li>
 *   <li><b>Efficience</b> : Teff / Tfin, Tfin = crédits consommés / crédits ouverts ;</li>
 * </ul>
 * Le <b>rythme d'exécution</b> (AE engagées / AE ouvertes, CP consommés / CP ouverts, écart Δ = Teff − Tfin) est affiché
 * en contexte, sans couleur d'appréciation.
 */
@Service
public class SuiviPerfService {
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);
    public static final String VERT = "VERT", ORANGE = "ORANGE", ROUGE = "ROUGE";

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

    public record VersionVue(UUID programmeId, int exercice, int numero, String libelle, String statut, OffsetDateTime ouverteLe,
                             OffsetDateTime clotureeLe) {}
    /** conditions : préconditions d'ouverture de la version suivante non remplies (vide si elle peut s'ouvrir). */
    public record Versions(UUID programmeId, int exercice, List<VersionVue> versions, Integer courante, boolean peutOuvrir,
                           String prochaine, boolean peutCloturer, List<String> conditions) {}

    public static String libelleVersion(int numero) {
        return numero == 0 ? "V0 · répartition du prévisionnel (janvier)" : "V" + numero + " · fin du " + (numero == 1 ? "1er" : numero + "e") + " trimestre";
    }

    @Transactional(readOnly = true)
    public Versions versions(UUID programmeId, Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = programme(programmeId);
        List<VersionVue> l = versions.findByProgrammeIdAndExerciceOrderByNumeroAsc(p.getId(), e).stream().map(SuiviPerfService::vue).toList();
        Integer cour = l.isEmpty() ? null : l.get(l.size() - 1).numero();
        String prochaine = cour == null ? "V0" : cour < 4 ? "V" + (cour + 1) : null;
        boolean ouverte = !l.isEmpty() && "OUVERTE".equals(l.get(l.size() - 1).statut());
        boolean rprog = hab.peut(p, Permission.OUVRIR_VERSION_SUIVI);
        List<String> conditions = prochaine == null ? List.of() : conditionsOuverture(p, e, cour == null ? 0 : cour + 1);
        return new Versions(p.getId(), e, l, cour, rprog && prochaine != null && conditions.isEmpty(), prochaine,
                cour != null && cour == 4 && ouverte && hab.peut(p, Permission.VALIDER_CPROG), conditions);
    }

    private static VersionVue vue(VersionSuivi v) {
        return new VersionVue(v.getProgrammeId(), v.getExercice(), v.getNumero(), libelleVersion(v.getNumero()), v.getStatut(),
                v.getOuverteLe(), v.getClotureeLe());
    }

    private Noeud programme(UUID id) {
        Noeud p = hab.noeud(id);
        if (p.getParentId() != null) throw ApiException.invalide("Le suivi se pilote par programme");
        if (!hab.peutVoir(p)) throw ApiException.interdit("Ce programme est hors de votre périmètre");
        return p;
    }

    /** Préconditions de CG-PERF-06 : CMR verrouillé (LFI), exécution du trimestre disponible, version précédente validée. */
    private List<String> conditionsOuverture(Noeud p, int e, int numero) {
        List<String> c = new ArrayList<>();
        CampagneCmr cm = cmr.campagne(e - 1);
        if (!"VERSION_LFI".equals(cm.getPhase()))
            c.add("Le CMR de la campagne " + (e - 1) + " doit être en version LFI (phase actuelle : " + cm.getPhase() + ")");
        if (numero >= 1) {
            if (execution.periode(e, numero).isEmpty())
                c.add("Données d'exécution du trimestre " + e + "-T" + numero + " indisponibles dans le MS Crédits");
            for (Noeud a : actions(p)) {
                if (referentiel.indicateursAction(a.getId(), e).isEmpty()) continue;
                EtatSaisiePerf s = workflow.etat(SUIVI, a.getId(), e, numero - 1);
                if (!VALIDE.equals(s.getEtat())) c.add(a.getCode() + " : suivi V" + (numero - 1) + " non validé (" + s.getEtat() + ")");
            }
        }
        return c;
    }

    public record Ouverture(VersionVue version, List<String> avertissements) {}

    /**
     * CG-PERF-06 : le RPROG passe son programme à la version suivante. La version précédente est historisée (instantané)
     * et passe en lecture seule ; les réalisés des trimestres clos sont figés, le prévisionnel reste modifiable.
     */
    @Transactional
    public Ouverture ouvrirVersionSuivante(UUID programmeId, Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = programme(programmeId);
        hab.exiger(p, Permission.OUVRIR_VERSION_SUIVI, "ouvrir la version de suivi du programme (RPROG)");
        List<VersionSuivi> l = versions.findByProgrammeIdAndExerciceOrderByNumeroAsc(p.getId(), e);
        int numero = l.isEmpty() ? 0 : l.get(l.size() - 1).getNumero() + 1;
        if (numero > 4) throw ApiException.conflit("La version V4 clôture déjà la mesure de performance de l'exercice " + e);
        List<String> conditions = conditionsOuverture(p, e, numero);
        if (!conditions.isEmpty()) throw ApiException.conflit("Ouverture de V" + numero + " impossible : " + String.join(" ; ", conditions));
        if (!l.isEmpty() && estCourante(l.get(l.size() - 1))) cloturer(p, l.get(l.size() - 1));
        VersionSuivi v = new VersionSuivi();
        v.setProgrammeId(p.getId());
        v.setExercice(e);
        v.setNumero(numero);
        v.setOuvertePar(hab.moi());
        versions.save(v);
        audit.tracer("SUIVI_VERSION_OUVERTE", "VERSION_SUIVI", v.getId(), p.getCode() + " exercice " + e + " : V" + numero);
        return new Ouverture(vue(v), List.of());
    }

    /** Clôture de V4 en fin d'exercice (alimente le RAP) ; confiée au CPROG en attendant l'arbitrage PO-PERF-07. */
    @Transactional
    public Ouverture cloturerVersion(UUID programmeId, Integer exercice) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = programme(programmeId);
        hab.exiger(p, Permission.VALIDER_CPROG, "clôturer la version V4 (CPROG, PO-PERF-07)");
        List<VersionSuivi> l = versions.findByProgrammeIdAndExerciceOrderByNumeroAsc(p.getId(), e);
        if (l.isEmpty() || !estCourante(l.get(l.size() - 1)) || l.get(l.size() - 1).getNumero() != 4)
            throw ApiException.conflit("Seule la version V4 ouverte se clôture explicitement ; les autres le sont à l'ouverture de la suivante");
        VersionSuivi v = l.get(l.size() - 1);
        List<String> avert = cloturer(p, v);
        audit.tracer("SUIVI_VERSION_CLOTUREE", "VERSION_SUIVI", v.getId(), p.getCode() + " exercice " + e + " : V4"
                + (avert.isEmpty() ? "" : " ; " + avert.size() + " avertissement(s)"));
        return new Ouverture(vue(v), avert);
    }

    /** Historise la version (instantané), la fige en lecture seule et signale les actions non validées. */
    private List<String> cloturer(Noeud p, VersionSuivi v) {
        List<String> avert = new ArrayList<>();
        for (Noeud a : actions(p)) {
            EtatSaisiePerf s = workflow.etat(SUIVI, a.getId(), v.getExercice(), v.getNumero());
            if (!referentiel.indicateursAction(a.getId(), v.getExercice()).isEmpty() && !VALIDE.equals(s.getEtat()))
                avert.add(a.getCode() + " : suivi V" + v.getNumero() + " non validé (" + s.getEtat() + ")");
        }
        instantane(p, v.getExercice(), v.getNumero());
        v.setStatut("CLOTUREE");
        v.setClotureeLe(OffsetDateTime.now());
        versions.save(v);
        return avert;
    }

    private void instantane(Noeud prog, int exercice, int numero) {
        Set<UUID> acts = new HashSet<>(actions(prog).stream().map(Noeud::getId).toList());
        Set<UUID> inds = new HashSet<>();
        acts.forEach(a -> referentiel.indicateursAction(a, exercice).forEach(i -> inds.add(i.getId())));
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("programme", prog.getCode());
        d.put("version", numero);
        d.put("suivi", suivis.findByExercice(exercice).stream().filter(s -> inds.contains(s.getIndicateurId()))
                .map(s -> Arrays.asList(s.getIndicateurId(), s.getTrimestre(), s.getValeurPrevue(), s.getValeurRealisee(), s.getCommentaireEcart())).toList());
        d.put("previsions", previsions.findByExercice(exercice).stream().filter(p -> acts.contains(p.getActionId()))
                .map(p -> Arrays.asList(p.getActionId(), p.getTrimestre(), p.getCategorie(), p.getMontant())).toList());
        HistoriquePerf h = new HistoriquePerf();
        h.setObjet("SUIVI");
        h.setExercice(exercice);
        h.setLibelle(prog.getCode() + " : historisation de la version V" + numero);
        try { h.setDonnees(json.writeValueAsString(d)); }
        catch (Exception x) { throw new IllegalStateException(x); }
        h.setCreePar(courant.identifiant());
        historiques.save(h);
    }

    private List<Noeud> actions(Noeud programme) {
        return noeuds.findByParentIdOrderByCodeAsc(programme.getId());
    }

    // ================================================================ lecture (E-04)

    public record Trimestre(int trimestre, BigDecimal prevu, BigDecimal realise, boolean prevuModifiable, boolean realiseModifiable,
                            boolean fige, BigDecimal ciblePeriode, Boolean atteint, BigDecimal tauxEfficacite) {}
    public record IndicateurSuivi(UUID id, String code, String libelle, String resultatAttendu, String format, String unite,
                                  String sensSouhaite, String periodiciteMesure, BigDecimal poids, BigDecimal reference,
                                  BigDecimal objectifPap, List<Trimestre> trimestres, String commentaireEcart,
                                  boolean justificationRequise, BigDecimal progression) {}
    public record Budget(int trimestre, BigDecimal prevuAe, BigDecimal prevuCp, boolean prevuModifiable,
                         ExecutionBudgetaire.Execution execution) {}
    public record Axe(String statut, String explication) {}
    /**
     * Appréciation de l'action à la fin du trimestre (ratios UEMOA) : tauxEfficacite = Teff retenu (plafonné, %), tauxEfficaciteBrut
     * = moyenne pondérée des Teff bruts (information), tauxFinancier = Tfin (%) sur la
     * base retenue (AE ou CP), indiceEfficience = Teff / Tfin, ecartCoherence = Δ = Teff − Tfin (points).
     */
    public record Appreciation(int trimestre, Axe efficacite, Axe efficience, Axe rythmeExecution, BigDecimal tauxEfficacite, BigDecimal tauxEfficaciteBrut,
                               String baseFinanciere, BigDecimal tauxFinancier, BigDecimal tauxFinancierAe, BigDecimal tauxFinancierCp,
                               BigDecimal indiceEfficience, BigDecimal ecartCoherence) {}
    public record ActionSuivi(UUID id, String code, String libelle, List<IndicateurSuivi> indicateurs,
                              sn.gar.credits.Credits credits, List<Budget> budget, Appreciation appreciation,
                              CmrService.EtatVue etat, boolean peutSaisir, boolean peutValider, boolean peutRetourner) {}
    public record SuiviProgramme(UUID id, String code, String libelle, int exercice, VersionVue version, boolean versionOuverte,
                                 List<ActionSuivi> actions) {}

    @Transactional(readOnly = true)
    public SuiviProgramme programme(UUID programmeId, Integer exercice, Integer numero) {
        int e = exercice != null ? exercice : LocalDate.now().getYear();
        Noeud p = hab.noeud(programmeId);
        if (p.getParentId() != null) throw ApiException.invalide("Le suivi se consulte par programme");
        if (!hab.peutVoir(p)) throw ApiException.interdit("Ce programme est hors de votre périmètre");
        VersionSuivi v = version(p.getId(), e, numero);
        List<ActionSuivi> acts = new ArrayList<>();
        for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            if (!hab.peutVoir(a)) continue;
            acts.add(actionSuivi(a, e, v));
        }
        return new SuiviProgramme(p.getId(), p.getCode(), p.getLibelle(), e, v == null ? null : vue(v), estCourante(v), acts);
    }

    private VersionSuivi version(UUID programmeId, int exercice, Integer numero) {
        List<VersionSuivi> l = versions.findByProgrammeIdAndExerciceOrderByNumeroAsc(programmeId, exercice);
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
                        cp, mesurable && real != null && cp != null ? atteint(i, real, cp) : null,
                        mesurable && real != null && cp != null ? tauxEfficacite(i, ref, cp, real) : null));
            }
            SuiviIndicateur cour = k >= 1 ? m.get(k) : null;
            Trimestre tk = k >= 1 ? ts.get(k - 1) : null;
            boolean justif = tk != null && Boolean.FALSE.equals(tk.atteint()) && (!semestriel || k % 2 == 0);
            li.add(new IndicateurSuivi(i.getId(), i.getCode(), i.getLibelle(), ras.get(i.getResultatAttenduId()), i.getFormat(),
                    i.getUnite(), i.getSensSouhaite(), i.getPeriodiciteMesure(), i.getPoids(), ref, pap, ts,
                    cour == null ? null : cour.getCommentaireEcart(), justif, progression(i, ref, pap, dernierRealise(m, k))));
        }

        sn.gar.credits.Credits cr = execution.credits(a, e);
        Map<String, BigDecimal> pb = new HashMap<>();
        previsions.findByActionIdAndExercice(a.getId(), e).forEach(x -> pb.put(x.getCategorie() + x.getTrimestre(), x.getMontant()));
        List<Budget> budget = new ArrayList<>();
        for (int t = 1; t <= 4; t++) {
            ExecutionBudgetaire.Execution ex = k >= 1 && t <= k ? execution.execution(a, e, t) : null;
            budget.add(new Budget(t, pb.get("AE" + t), pb.get("CP" + t), peutSaisir && t > k, ex));
        }
        Appreciation app = k >= 1 ? apprecier(li, k, cr, budget.get(k - 1), execution.execution(a, e, k)) : null;
        return new ActionSuivi(a.getId(), a.getCode(), a.getLibelle(), li, cr, budget, app,
                etat == null ? null : CmrService.etatVue(etat),
                peutSaisir, etat != null && workflow.peutAvancer(SUIVI, a, etat.getEtat()),
                etat != null && (hab.peut(a, Permission.RETOURNER_PERF) || workflow.peutAvancer(SUIVI, a, etat.getEtat())));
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

    /**
     * Taux d'efficacité Teff d'un indicateur (%) : réalisé cumulé / cible de la période (sens croissant), cible / réalisé
     * (sens décroissant), ou taux de progression (réalisé − V0) / (cible − V0) si la valeur de référence V0 est non nulle.
     * Une date vaut 100 si l'échéance est tenue, 0 sinon. Taux brut : ni plafond ni plancher (un recul depuis V0 est négatif) ;
     * l'agrégation le ramène entre 0 et le plafond paramétré.
     */
    static BigDecimal tauxEfficacite(Indicateur i, BigDecimal v0, BigDecimal cible, BigDecimal realise) {
        if (cible == null || realise == null) return null;
        if ("DATE".equals(i.getFormat())) return realise.compareTo(cible) <= 0 ? CENT : BigDecimal.ZERO;
        boolean baisse = "BAISSE".equals(i.getSensSouhaite());
        BigDecimal t;
        if (v0 != null && v0.signum() != 0 && cible.compareTo(v0) != 0) {
            t = realise.subtract(v0).divide(cible.subtract(v0), MC);
        } else if (baisse) {
            if (realise.signum() == 0) return CENT;   // délai, taux d'abandon… ramené à zéro : cible tenue
            t = cible.divide(realise, MC);
        } else {
            if (cible.signum() == 0) return realise.signum() >= 0 ? CENT : BigDecimal.ZERO;
            t = realise.divide(cible, MC);
        }
        return t.multiply(CENT).setScale(1, RoundingMode.HALF_UP);
    }

    Appreciation apprecier(List<IndicateurSuivi> inds, int k, sn.gar.credits.Credits cr, Budget bk,
                           ExecutionBudgetaire.Execution ex) {
        // 1. Efficacité : Teff de l'action = moyenne pondérée des Teff retenus de ses indicateurs (brut ramené entre 0 et le plafond).
        BigDecimal plafond = parametres.nombre(ParametresParDefaut.PLAFOND_TEFF);
        BigDecimal pTotal = BigDecimal.ZERO, sTeff = BigDecimal.ZERO, sBrut = BigDecimal.ZERO;
        int n = 0;
        for (IndicateurSuivi i : inds) {
            Trimestre t = dernierMesure(i, k);
            if (t == null || t.tauxEfficacite() == null) continue;
            n++;
            pTotal = pTotal.add(i.poids());
            sBrut = sBrut.add(i.poids().multiply(t.tauxEfficacite(), MC));
            sTeff = sTeff.add(i.poids().multiply(t.tauxEfficacite().max(BigDecimal.ZERO).min(plafond), MC));
        }
        BigDecimal teff = pTotal.signum() == 0 ? null : sTeff.divide(pTotal, MC).setScale(1, RoundingMode.HALF_UP);
        BigDecimal teffBrut = pTotal.signum() == 0 ? null : sBrut.divide(pTotal, MC).setScale(1, RoundingMode.HALF_UP);
        BigDecimal seuil = parametres.nombre(ParametresParDefaut.SEUIL_EFFICACITE);
        BigDecimal partiel = parametres.nombre(ParametresParDefaut.SEUIL_EFFICACITE_PARTIELLE);
        Axe efficacite;
        if (teff == null) efficacite = new Axe(null, "Aucun indicateur mesuré avec une cible pour la période");
        else {
            String detail = "Teff = " + pct(teff) + " (" + n + " indicateur(s) pondéré(s), chacun plafonné à " + pct(plafond)
                    + (teffBrut.compareTo(teff) != 0 ? " ; brut " + pct(teffBrut) : "") + ")";
            efficacite = teff.compareTo(seuil) >= 0 ? new Axe(VERT, "Résultat efficace : " + detail + " ≥ " + pct(seuil))
                    : teff.compareTo(partiel) >= 0 ? new Axe(ORANGE, "Résultat partiellement efficace, à surveiller : " + detail + " entre " + pct(partiel) + " et " + pct(seuil))
                    : new Axe(ROUGE, "Résultat non efficace : " + detail + " < " + pct(partiel));
        }

        // 2. Taux d'exécution financière : crédits consommés / crédits de référence (AE et CP).
        boolean disponible = ex != null && ex.disponible();
        boolean surPrevision = "PREVISION_PERIODE".equals(parametres.texte(ParametresParDefaut.REFERENCE_TFIN));
        BigDecimal tfinAe = !disponible ? null : taux(ex.aeEngagees(), reference(surPrevision, bk.prevuAe(), cr.aeOuverts(), k));
        BigDecimal tfinCp = !disponible ? null : taux(ex.consomme(), reference(surPrevision, bk.prevuCp(), cr.cpOuverts(), k));
        String base = parametres.texte(ParametresParDefaut.BASE_FINANCIERE);
        BigDecimal tfin = "AE".equals(base) ? tfinAe : tfinCp;
        String refLib = (surPrevision ? base + " budgétisés pour la période" : base + " ouverts révisés de l'exercice");

        // 3. Efficience : indice Teff / Tfin.
        BigDecimal seuilEff = parametres.nombre(ParametresParDefaut.SEUIL_EFFICIENCE);
        BigDecimal indice = null;
        Axe efficience;
        if (teff == null || tfin == null) efficience = new Axe(null, "Efficacité ou exécution financière non disponible");
        else if (tfin.signum() == 0) efficience = teff.signum() > 0
                ? new Axe(VERT, "Résultat obtenu sans consommation de crédits (Tfin = 0 %)")
                : new Axe(null, "Ni résultat ni consommation de crédits");
        else {
            indice = teff.divide(tfin, MC).setScale(2, RoundingMode.HALF_UP);
            efficience = indice.compareTo(seuilEff) >= 0
                    ? new Axe(VERT, "Résultat efficient : Teff / Tfin = " + pct(teff) + " / " + pct(tfin) + " = " + indice.toPlainString() + " ≥ " + seuilEff.toPlainString())
                    : new Axe(ROUGE, "Résultat non efficient : Teff / Tfin = " + pct(teff) + " / " + pct(tfin) + " = " + indice.toPlainString()
                    + " < " + seuilEff.toPlainString() + " (budget consommé plus vite que les résultats)");
        }

        // 4. Rythme d'exécution (contexte, sans couleur) : AE engagées / AE ouvertes, CP consommés / CP ouverts, écart Δ = Teff − Tfin.
        BigDecimal tol = parametres.nombre(ParametresParDefaut.COHERENCE_TOLERANCE), alerte = parametres.nombre(ParametresParDefaut.COHERENCE_ALERTE);
        BigDecimal delta = teff == null || tfin == null ? null : teff.subtract(tfin).setScale(1, RoundingMode.HALF_UP);
        Axe rythme;
        if (!disponible) rythme = new Axe(null, "Exécution du trimestre non disponible dans le MS Crédits");
        else {
            StringBuilder d = new StringBuilder("AE engagées / AE " + (surPrevision ? "budgétisées" : "ouvertes") + " : " + (tfinAe == null ? "n.d." : pct(tfinAe))
                    + " ; CP consommés / CP " + (surPrevision ? "budgétisés" : "ouverts") + " : " + (tfinCp == null ? "n.d." : pct(tfinCp)));
            if (delta != null) {
                d.append(" ; écart Δ = Teff − Tfin = ").append(delta.signum() > 0 ? "+" : "").append(delta.toPlainString()).append(" points");
                if (delta.compareTo(alerte.negate()) < 0) d.append(" (consommation nettement plus rapide que les résultats)");
                else if (delta.compareTo(alerte) > 0) d.append(" (résultats nettement en avance sur la consommation)");
                else if (delta.abs().compareTo(tol) <= 0) d.append(" (rythmes concordants)");
            }
            rythme = new Axe(null, d.toString());
        }
        return new Appreciation(k, efficacite, efficience, rythme, teff, teffBrut, base + " · " + refLib, tfin, tfinAe, tfinCp, indice, delta);
    }

    /** Crédits de référence de Tfin : budgétisés pour la période (prévisionnel cumulé, à défaut ouverts au prorata) ou ouverts. */
    private static BigDecimal reference(boolean surPrevision, BigDecimal prevu, BigDecimal ouverts, int k) {
        if (!surPrevision) return ouverts;
        return prevu != null ? prevu : ouverts.multiply(BigDecimal.valueOf(k)).divide(BigDecimal.valueOf(4), MC);
    }

    private static BigDecimal taux(BigDecimal consomme, BigDecimal reference) {
        if (consomme == null || reference == null || reference.signum() == 0) return null;
        return consomme.multiply(CENT).divide(reference, MC).setScale(1, RoundingMode.HALF_UP);
    }

    private static String pct(BigDecimal v) { return v.stripTrailingZeros().toPlainString() + " %"; }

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
        VersionSuivi v = version(a.getParentId(), e, null);
        if (!estCourante(v)) throw ApiException.conflit("Aucune version de suivi ouverte pour le programme, exercice " + e);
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
            sn.gar.credits.Credits cr = execution.credits(a, e);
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
                if (k >= 1 && k <= 3 && b.trimestre() == 4 && b.montant() != null && b.montant().compareTo(cr.ouverts(b.categorie())) > 0)
                    throw ApiException.invalide("Prévisionnel " + b.categorie() + " T4 supérieur aux " + b.categorie() + " ouverts de l'action (PERF-03)");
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
        VersionSuivi v = version(a.getParentId(), e, null);
        if (v == null) throw ApiException.conflit("Aucune version de suivi pour le programme, exercice " + e);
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
                if (m == null || m.compareTo(s.credits().lfi(cat)) != 0)
                    err.add("Prévisionnel " + cat + " cumulé T4 différent des " + cat + " votées en LFI (PERF-02)");
            }
        } else if (k <= 3) {
            if (b4.prevuAe() != null && b4.prevuAe().compareTo(s.credits().aeOuverts()) > 0) err.add("Prévisionnel AE T4 supérieur aux AE ouvertes (PERF-03)");
            if (b4.prevuCp() != null && b4.prevuCp().compareTo(s.credits().cpOuverts()) > 0) err.add("Prévisionnel CP T4 supérieur aux CP ouverts (PERF-03)");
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
        VersionSuivi v = version(p.getId(), e, null);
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
