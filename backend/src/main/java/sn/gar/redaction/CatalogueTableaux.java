package sn.gar.redaction;

import org.springframework.stereotype.Component;
import sn.gar.cadrage.SourceCadrage;
import sn.gar.credits.ProgrammationCredits;
import sn.gar.credits.ProgrammationCreditsRepository;
import sn.gar.performance.*;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;

/**
 * Catalogue des tableaux référencés (spécification v0.2, B.10.2) et leur lecture auprès des sources : cadre de
 * performance du GAR (CMR-01 à 03), MS Crédits (CRE-*) et MS Cadrage (CAD-ENV). Les montants d'un document ne
 * viennent que de ces tableaux (R-DOC-004). La lecture ne dépend pas du profil de l'utilisateur, pour que tous
 * voient le même tableau et que l'empreinte ne change que si les données changent.
 */
@Component
public class CatalogueTableaux {

    public record Entree(String code, String titre, String source, String usage, String parametres, boolean disponible) {}
    public record Ligne(int niveau, List<String> cellules) {}
    public record Tableau(String code, String titre, String source, String versionSource, boolean disponible, String message,
                          List<String> colonnes, List<Ligne> lignes) {}

    public static final List<Entree> CATALOGUE = List.of(
            new Entree("CMR-01", "Cadre de performance : objectifs, résultats attendus, indicateurs, référence et cibles N+1 à N+3",
                    "GAR — Cadre de performance", "PAP §3 ; DPPD §2 (niveau ministère) et §5", "niveau = MINISTERE | PROGRAMME ; programme", true),
            new Entree("CMR-02", "Compléments des indicateurs", "GAR — Cadre de performance", "PAP §3 (annexe)", "programme", true),
            new Entree("CMR-03", "Suivi de la performance (réalisé, écarts, appréciation)", "GAR — Cadre de performance",
                    "RAP (version ultérieure)", "programme", true),
            new Entree("CRE-T11", "Ventilation des crédits DPPD N+1 à N+3 (T 1.1)", "MS Crédits", "DPPD §4", "maille = PROGRAMME | ACTION", true),
            new Entree("CAD-ENV", "Enveloppes triennales notifiées au ministère", "MS Cadrage", "DPPD §4", "ministère", true),
            new Entree("CRE-M212", "Restitution budgétaire du TBD : LFI, mesures nouvelles, total, en AE et CP (M 2.1.2)", "MS Crédits",
                    "PAP §5", "programme", true),
            new Entree("CRE-M2121", "Restitution par service (M 2.1.2.1)", "MS Crédits", "PAP §9 Annexes", "service", false),
            new Entree("CRE-M213", "Variations N → N+1 et justification par action (M 2.1.3)", "MS Crédits", "PAP §6", "programme", true),
            new Entree("CRE-T23", "Échéancier des CP des activités projets (T 2.3)", "MS Crédits", "PAP §7", "programme", false),
            new Entree("EMP-01", "Emplois et effectifs", "À définir (PO-DOC-05)", "DPPD §6 ; PAP §8", "—", false));

    private final NoeudRepository noeuds;
    private final ObjectifPerfRepository objectifs;
    private final ActionObjectifRepository rattachements;
    private final CibleRepository cibles;
    private final ComplementIndicateurRepository complements;
    private final ReferentielPerfService referentiel;
    private final WorkflowSaisiePerf workflow;
    private final SuiviPerfService suivi;
    private final VersionSuiviRepository versions;
    private final ProgrammationCreditsRepository programmation;
    private final ExecutionBudgetaire execution;
    private final SourceCadrage cadrage;

    public CatalogueTableaux(NoeudRepository noeuds, ObjectifPerfRepository objectifs, ActionObjectifRepository rattachements,
                             CibleRepository cibles, ComplementIndicateurRepository complements, ReferentielPerfService referentiel,
                             WorkflowSaisiePerf workflow, SuiviPerfService suivi, VersionSuiviRepository versions,
                             ProgrammationCreditsRepository programmation, ExecutionBudgetaire execution, SourceCadrage cadrage) {
        this.noeuds = noeuds; this.objectifs = objectifs; this.rattachements = rattachements; this.cibles = cibles;
        this.complements = complements; this.referentiel = referentiel; this.workflow = workflow; this.suivi = suivi;
        this.versions = versions; this.programmation = programmation; this.execution = execution; this.cadrage = cadrage;
    }

    public static Optional<Entree> entree(String code) { return CATALOGUE.stream().filter(e -> e.code().equals(code)).findFirst(); }

    /**
     * @param campagne   campagne du document (cibles N+1 à N+3 de la campagne N)
     * @param programme  programme du document (PAP) ou du paramètre ; null : tous les programmes
     */
    public Tableau lire(String code, Map<String, String> parametres, int campagne, UUID programme) {
        Map<String, String> p = parametres == null ? Map.of() : parametres;
        UUID prog = p.get("programmeId") != null ? UUID.fromString(p.get("programmeId")) : programme;
        Entree e = entree(code).orElseThrow(() -> new IllegalArgumentException("Tableau inconnu du catalogue : " + code));
        return switch (code) {
            case "CMR-01" -> "MINISTERE".equals(p.get("niveau")) ? objectifsGeneraux(e, campagne) : cmr(e, campagne, prog);
            case "CMR-02" -> complements(e, campagne, prog);
            case "CMR-03" -> suiviPerformance(e, campagne, prog);
            case "CRE-T11" -> ventilation(e, campagne, prog, "ACTION".equals(p.get("maille")));
            case "CAD-ENV" -> enveloppes(e, campagne);
            case "CRE-M212" -> tbd(e, campagne, prog);
            case "CRE-M213" -> variations(e, campagne, prog);
            default -> indisponible(e, switch (code) {
                case "EMP-01" -> "Source des emplois et effectifs à définir (PO-DOC-05) : tableau à compléter quand la source sera arrêtée.";
                default -> "Restitution non encore exposée par le MS Crédits (IF-CRE-02) : le tableau s'affichera dès que l'interface sera disponible.";
            });
        };
    }

    // ================================================================ cadre de performance

    private List<Noeud> programmes(UUID prog) {
        if (prog != null) return noeuds.findById(prog).map(List::of).orElse(List.of());
        return noeuds.findByParentIdIsNullOrderByCodeAsc();
    }

    private Tableau objectifsGeneraux(Entree e, int campagne) {
        List<Ligne> l = new ArrayList<>();
        for (ObjectifPerf o : objectifs.findAllByOrderByTypeAscCodeAsc()) {
            if (!"GENERAL".equals(o.getType()) || !ReferentielPerfService.actif(o, campagne + 1)) continue;
            String axe = o.getAxePnd() == null ? "—" : cadrage.axe(o.getAxePnd()).map(SourceCadrage.AxePnd::libelle).orElse(o.getAxePnd());
            l.add(new Ligne(0, List.of(o.getCode(), o.getLibelle(), axe, etat(o.getEtat()))));
            for (ObjectifPerf os : objectifs.findAllByOrderByTypeAscCodeAsc())
                if (o.getId().equals(os.getObjectifGeneralId()) && ReferentielPerfService.actif(os, campagne + 1))
                    l.add(new Ligne(1, List.of(os.getCode(), os.getLibelle(),
                            noeuds.findById(os.getProgrammeId()).map(n -> "Programme " + n.getCode()).orElse(""), etat(os.getEtat()))));
        }
        return new Tableau(e.code(), "Objectifs généraux du ministère et objectifs spécifiques des programmes", e.source(),
                "Référentiel CMR · " + cadrage.plan().libelle(), true, null,
                List.of("Code", "Objectif", "Axe du PND / programme", "État"), l);
    }

    private Tableau cmr(Entree e, int campagne, UUID prog) {
        List<Ligne> l = new ArrayList<>();
        Map<String, Integer> etats = new TreeMap<>();
        for (Noeud p : programmes(prog)) {
            if (prog == null) l.add(new Ligne(0, cellules("Programme " + p.getCode() + " — " + p.getLibelle(), 8)));
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
                List<Indicateur> inds = referentiel.indicateursAction(a.getId(), campagne + 1);
                if (inds.isEmpty()) continue;
                etats.merge(etat(workflow.etat(WorkflowSaisiePerf.CIBLES, a.getId(), campagne, -1).getEtat()), 1, Integer::sum);
                String os = rattachements.findByActionId(a.getId()).map(r -> referentiel.objectif(r.getObjectifId()))
                        .map(o -> o.getCode() + " " + o.getLibelle()).orElse("—");
                l.add(new Ligne(1, cellules("Action " + a.getCode() + " — " + a.getLibelle() + " · " + os, 8)));
                Map<UUID, Cible> cb = new HashMap<>();
                cibles.findByIndicateurIdInAndCampagne(inds.stream().map(Indicateur::getId).toList(), campagne).forEach(c -> cb.put(c.getIndicateurId(), c));
                Map<UUID, String> ras = new HashMap<>();
                referentiel.resultatsAction(a.getId(), campagne + 1).forEach(r -> ras.put(r.getId(), r.getCode() + " " + r.getLibelle()));
                for (Indicateur i : inds) {
                    Cible c = cb.get(i.getId());
                    l.add(new Ligne(2, List.of(ras.getOrDefault(i.getResultatAttenduId(), ""), i.getCode() + " " + i.getLibelle(),
                            i.getUnite() == null ? "" : i.getUnite(), val(c == null ? null : c.getValeurReference(), i),
                            val(c == null ? null : c.getValeurEstimeeN(), i), val(c == null ? null : c.getCibleN1(), i),
                            val(c == null ? null : c.getCibleN2(), i), val(c == null ? null : c.getCibleN3(), i))));
                }
            }
        }
        String ver = "CMR campagne " + campagne + " · cibles " + etats.entrySet().stream().map(x -> x.getValue() + " " + x.getKey()).reduce((a, b) -> a + ", " + b).orElse("—");
        return new Tableau(e.code(), "Cadre de performance " + (campagne + 1) + "-" + (campagne + 3), e.source(), ver, true, null,
                List.of("Résultat attendu", "Indicateur", "Unité", "Référence", "Estimée " + campagne, "Cible " + (campagne + 1),
                        "Cible " + (campagne + 2), "Cible " + (campagne + 3)), l);
    }

    private Tableau complements(Entree e, int campagne, UUID prog) {
        List<Ligne> l = new ArrayList<>();
        List<String> types = List.of("MODE_CALCUL", "METHODE_COLLECTE", "SOURCE_DONNEES", "PERIODICITE_COLLECTE", "RESPONSABLE_COLLECTE");
        for (Noeud p : programmes(prog)) for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
            List<Indicateur> inds = referentiel.indicateursAction(a.getId(), campagne + 1);
            Map<UUID, Map<String, String>> ck = new HashMap<>();
            complements.findByIndicateurIdInAndExercice(inds.stream().map(Indicateur::getId).toList(), campagne)
                    .forEach(k -> ck.computeIfAbsent(k.getIndicateurId(), x -> new HashMap<>()).put(k.getType(), k.getTexte()));
            for (Indicateur i : inds) {
                List<String> c = new ArrayList<>(List.of(i.getCode() + " " + i.getLibelle()));
                for (String t : types) c.add(ck.getOrDefault(i.getId(), Map.of()).getOrDefault(t, "—"));
                l.add(new Ligne(2, c));
            }
        }
        return new Tableau(e.code(), "Compléments des indicateurs", e.source(), "CMR campagne " + campagne, true, null,
                List.of("Indicateur", "Mode de calcul", "Méthode de collecte", "Source des données", "Périodicité", "Responsable"), l);
    }

    private Tableau suiviPerformance(Entree e, int exercice, UUID prog) {
        List<Ligne> l = new ArrayList<>();
        String ver = null;
        for (Noeud p : programmes(prog)) {
            List<VersionSuivi> vs = versions.findByProgrammeIdAndExerciceOrderByNumeroAsc(p.getId(), exercice);
            if (vs.isEmpty()) continue;
            VersionSuivi v = vs.get(vs.size() - 1);
            ver = "Suivi " + exercice + " · V" + v.getNumero() + " (" + ("OUVERTE".equals(v.getStatut()) ? "en cours" : "historisée") + ")";
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
                SuiviPerfService.ActionSuivi s = suivi.actionSuivi(a, exercice, v);
                if (s.indicateurs().isEmpty()) continue;
                String app = s.appreciation() == null || s.appreciation().tauxEfficacite() == null ? "non appréciée"
                        : "Teff " + s.appreciation().tauxEfficacite().stripTrailingZeros().toPlainString() + " %";
                l.add(new Ligne(1, cellules("Action " + a.getCode() + " — " + a.getLibelle() + " · " + app, 6)));
                for (SuiviPerfService.IndicateurSuivi i : s.indicateurs()) {
                    SuiviPerfService.Trimestre der = null;
                    for (SuiviPerfService.Trimestre t : i.trimestres()) if (t.realise() != null) der = t;
                    l.add(new Ligne(2, List.of(i.code() + " " + i.libelle(), i.objectifPap() == null ? "—" : nombre(i.objectifPap()),
                            der == null ? "—" : "T" + der.trimestre(), der == null ? "—" : nombre(der.realise()),
                            der == null || der.ciblePeriode() == null ? "—" : nombre(der.ciblePeriode()),
                            der == null || der.atteint() == null ? "—" : der.atteint() ? "atteinte" : "non atteinte")));
                }
            }
        }
        if (ver == null) return indisponible(e, "Aucune version de suivi pour l'exercice " + exercice);
        return new Tableau(e.code(), "Suivi de la performance " + exercice, e.source(), ver, true, null,
                List.of("Indicateur", "Objectif PAP", "Trimestre", "Réalisé cumulé", "Cible de la période", "Cible"), l);
    }

    // ================================================================ crédits et cadrage

    private Map<UUID, Map<Integer, ProgrammationCredits>> programmation(List<Noeud> actions, List<Integer> annees) {
        Map<UUID, Map<Integer, ProgrammationCredits>> m = new HashMap<>();
        programmation.findByActionIdInAndExerciceIn(actions.stream().map(Noeud::getId).toList(), annees)
                .forEach(x -> m.computeIfAbsent(x.getActionId(), k -> new HashMap<>()).put(x.getExercice(), x));
        return m;
    }

    private Tableau ventilation(Entree e, int campagne, UUID prog, boolean parAction) {
        List<Integer> an = List.of(campagne + 1, campagne + 2, campagne + 3);
        List<Ligne> l = new ArrayList<>();
        BigDecimal[] total = zeros(6);
        boolean donnees = false;
        for (Noeud p : programmes(prog)) {
            List<Noeud> acts = noeuds.findByParentIdOrderByCodeAsc(p.getId());
            Map<UUID, Map<Integer, ProgrammationCredits>> m = programmation(acts, an);
            BigDecimal[] tp = zeros(6);
            List<Ligne> detail = new ArrayList<>();
            for (Noeud a : acts) {
                BigDecimal[] ta = zeros(6);
                for (int k = 0; k < 3; k++) {
                    ProgrammationCredits x = m.getOrDefault(a.getId(), Map.of()).get(an.get(k));
                    if (x == null) continue;
                    donnees = true;
                    ta[2 * k] = ta[2 * k].add(x.ae());
                    ta[2 * k + 1] = ta[2 * k + 1].add(x.cp());
                }
                ajouter(tp, ta);
                if (parAction) detail.add(new Ligne(2, montants("Action " + a.getCode() + " — " + a.getLibelle(), ta)));
            }
            ajouter(total, tp);
            l.add(new Ligne(1, montants("Programme " + p.getCode() + " — " + p.getLibelle(), tp)));
            l.addAll(detail);
        }
        if (!donnees) return indisponible(e, "Aucune ventilation DPPD " + an.get(0) + "-" + an.get(2) + " lue au MS Crédits");
        l.add(new Ligne(0, montants("Total ministère", total)));
        return new Tableau(e.code(), "Ventilation des crédits " + an.get(0) + "-" + an.get(2) + " (FCFA)", e.source(),
                "Ventilation DPPD · " + execution.sourceCredits(), true, null,
                List.of("", "AE " + an.get(0), "CP " + an.get(0), "AE " + an.get(1), "CP " + an.get(1), "AE " + an.get(2), "CP " + an.get(2)), l);
    }

    private Tableau enveloppes(Entree e, int campagne) {
        List<SourceCadrage.Enveloppe> env = cadrage.enveloppes(null, campagne);
        if (env.isEmpty()) return indisponible(e, "Enveloppes " + (campagne + 1) + "-" + (campagne + 3)
                + " non encore notifiées par le MS Cadrage : le rapprochement avec la ventilation n'est qu'indicatif (R-DOC-006, avertissement).");
        List<Ligne> l = new ArrayList<>();
        for (SourceCadrage.Enveloppe x : env) l.add(new Ligne(1, List.of(String.valueOf(x.annee()), nombre(x.ae()), nombre(x.cp()))));
        return new Tableau(e.code(), "Enveloppes notifiées au ministère (FCFA)", e.source(), cadrage.libelle(), true, null,
                List.of("Année", "AE", "CP"), l);
    }

    private Tableau tbd(Entree e, int campagne, UUID prog) {
        int n1 = campagne + 1;
        List<Ligne> l = new ArrayList<>();
        BigDecimal[] total = zeros(6);
        boolean donnees = false;
        Map<String, Integer> statuts = new TreeMap<>();
        for (Noeud p : programmes(prog)) {
            List<Noeud> acts = noeuds.findByParentIdOrderByCodeAsc(p.getId());
            Map<UUID, Map<Integer, ProgrammationCredits>> m = programmation(acts, List.of(n1));
            for (Noeud a : acts) {
                ProgrammationCredits x = m.getOrDefault(a.getId(), Map.of()).get(n1);
                if (x == null) continue;
                donnees = true;
                statuts.merge(x.getStatutTbd(), 1, Integer::sum);
                BigDecimal[] v = {x.getAeBase(), x.getCpBase(), x.getAeMesures(), x.getCpMesures(), x.ae(), x.cp()};
                ajouter(total, v);
                l.add(new Ligne(2, montants("Action " + a.getCode() + " — " + a.getLibelle(), v)));
            }
        }
        if (!donnees) return indisponible(e, "Tableau budgétaire détaillé " + n1 + " non disponible au MS Crédits");
        l.add(new Ligne(0, montants("Total programme", total)));
        return new Tableau(e.code(), "Crédits " + n1 + " du programme (FCFA)", e.source(),
                "TBD " + n1 + " · " + statuts.entrySet().stream().map(x -> x.getValue() + " " + x.getKey()).reduce((a, b) -> a + ", " + b).orElse(""),
                true, null, List.of("", "AE base", "CP base", "AE mesures nouvelles", "CP mesures nouvelles", "AE total", "CP total"), l);
    }

    private Tableau variations(Entree e, int campagne, UUID prog) {
        int n = campagne, n1 = campagne + 1;
        List<Ligne> l = new ArrayList<>();
        boolean donnees = false;
        for (Noeud p : programmes(prog)) {
            List<Noeud> acts = noeuds.findByParentIdOrderByCodeAsc(p.getId());
            Map<UUID, Map<Integer, ProgrammationCredits>> m = programmation(acts, List.of(n1));
            for (Noeud a : acts) {
                ProgrammationCredits x = m.getOrDefault(a.getId(), Map.of()).get(n1);
                if (x == null) continue;
                donnees = true;
                BigDecimal cpN = execution.credits(a, n).cpLfi();
                BigDecimal var = x.cp().subtract(cpN);
                String pct = cpN.signum() == 0 ? "—" : var.multiply(BigDecimal.valueOf(100)).divide(cpN, 1, RoundingMode.HALF_UP).toPlainString() + " %";
                l.add(new Ligne(2, List.of("Action " + a.getCode() + " — " + a.getLibelle(), nombre(cpN), nombre(x.cp()), nombre(var), pct,
                        x.getJustification() == null ? "—" : x.getJustification())));
            }
        }
        if (!donnees) return indisponible(e, "Variations " + n + " → " + n1 + " non disponibles au MS Crédits");
        return new Tableau(e.code(), "Variations des CP " + n + " → " + n1 + " et justification", e.source(),
                "TBD " + n1 + " · LFI " + n + " · " + execution.sourceCredits(), true, null,
                List.of("", "CP LFI " + n, "CP " + n1, "Variation", "Variation (%)", "Justification"), l);
    }

    // ================================================================ aides

    private static Tableau indisponible(Entree e, String message) {
        return new Tableau(e.code(), e.titre(), e.source(), null, false, message, List.of(), List.of());
    }

    private static List<String> cellules(String premier, int n) {
        List<String> c = new ArrayList<>(List.of(premier));
        while (c.size() < n) c.add("");
        return c;
    }

    private static List<String> montants(String libelle, BigDecimal[] v) {
        List<String> c = new ArrayList<>(List.of(libelle));
        for (BigDecimal x : v) c.add(nombre(x));
        return c;
    }

    private static BigDecimal[] zeros(int n) { BigDecimal[] z = new BigDecimal[n]; Arrays.fill(z, BigDecimal.ZERO); return z; }

    private static void ajouter(BigDecimal[] a, BigDecimal[] b) { for (int i = 0; i < a.length; i++) a[i] = a[i].add(b[i]); }

    private static String etat(String e) {
        return switch (e == null ? "" : e) {
            case "VALIDE" -> "validé";
            case "SOUMIS" -> "soumis";
            case "PROPOSE" -> "proposé";
            default -> "brouillon";
        };
    }

    private static String val(BigDecimal v, Indicateur i) {
        if (v == null) return "—";
        if ("DATE".equals(i.getFormat())) {
            String s = v.toBigInteger().toString();
            return s.length() == 8 ? s.substring(6) + "/" + s.substring(4, 6) + "/" + s.substring(0, 4) : s;
        }
        return nombre(v);
    }

    static String nombre(BigDecimal v) {
        if (v == null) return "—";
        DecimalFormatSymbols s = DecimalFormatSymbols.getInstance(Locale.FRANCE);
        s.setGroupingSeparator(' ');
        s.setDecimalSeparator(',');
        return new DecimalFormat("#,##0.##", s).format(v);
    }
}
