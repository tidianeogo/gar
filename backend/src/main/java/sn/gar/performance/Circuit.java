package sn.gar.performance;

import sn.gar.acces.RoleMetier.Permission;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

import static sn.gar.performance.HabilitationsPerf.*;

/**
 * Circuit de validation d'un objet du cadre de performance (spécification v0.2, annexe 6, CIR-01 à CIR-05) :
 * BROUILLON › (PROPOSÉ) › SOUMIS › VALIDÉ. Chaque étape est franchie par le détenteur d'une permission ; un acteur
 * ne valide jamais sa propre saisie ni l'étape qui suit celle qu'il a franchie (R-PERF-013, casquette).
 *
 * @param soumettre        permissions qui autorisent la soumission
 * @param soumissionDirecte permission qui soumet directement au validateur final (SOUMIS) ; sans elle, la soumission
 *                          dépose une proposition (PROPOSÉ) que le RPROG reprend
 */
public record Circuit(String nom, String code, Set<Permission> soumettre, Permission soumissionDirecte, List<Etape> etapes) {

    /** Étape : depuis l'état {@code depuis}, le détenteur de {@code permission} fait passer à {@code vers}. */
    public record Etape(String depuis, String vers, Permission permission, String libelle, String acteur) {}

    private static final Etape VALIDATION_CPROG = new Etape(SOUMIS, VALIDE, Permission.VALIDER_CPROG, "Valider", "CPROG");

    /** CIR-01 : objectifs spécifiques, résultats attendus, indicateurs ; CEP / RPROG › CPROG. */
    public static final Circuit REFERENTIEL = new Circuit("REFERENTIEL", "CIR-01", Set.of(Permission.ECRIRE_REFERENTIEL), null,
            List.of(VALIDATION_CPROG));

    /** CIR-02 : objectifs généraux ; CEP / CGestion › CPROG (R-PERF-015). */
    public static final Circuit OBJECTIF_GENERAL = new Circuit("OBJECTIF_GENERAL", "CIR-02", Set.of(Permission.ECRIRE_OBJECTIF_GENERAL), null,
            List.of(VALIDATION_CPROG));

    /** CIR-03 : cibles ; propositions du RACTION (PROPOSÉ) › cibles arrêtées et soumises par le RPROG › validation CPROG. */
    public static final Circuit CIBLES = new Circuit(WorkflowSaisiePerf.CIBLES, "CIR-03",
            Set.of(Permission.PROPOSER_CIBLES, Permission.SAISIR_CIBLES), Permission.SAISIR_CIBLES, List.of(
            new Etape(PROPOSE, SOUMIS, Permission.SAISIR_CIBLES, "Arrêter les cibles et soumettre au CPROG", "RPROG"),
            VALIDATION_CPROG));

    /** CIR-04 : compléments des indicateurs ; RACTION › RPROG › CPROG (avec le CMR). */
    public static final Circuit COMPLEMENTS = new Circuit(WorkflowSaisiePerf.COMPLEMENTS, "CIR-04",
            Set.of(Permission.SAISIR_COMPLEMENTS, Permission.SAISIR_CIBLES), Permission.SAISIR_CIBLES, List.of(
            new Etape(PROPOSE, SOUMIS, Permission.SAISIR_CIBLES, "Reprendre et soumettre au CPROG", "RPROG"),
            VALIDATION_CPROG));

    /** CIR-05 : suivi trimestriel ; RACTION › RPROG (clôture V4 par le CPROG à arbitrer, PO-PERF-07). */
    public static final Circuit SUIVI = new Circuit(WorkflowSaisiePerf.SUIVI, "CIR-05", Set.of(Permission.SAISIR_SUIVI_PERF), null, List.of(
            new Etape(SOUMIS, VALIDE, Permission.VALIDER_SUIVI, "Valider", "RPROG")));

    public static Circuit de(String objet) {
        return switch (objet) {
            case WorkflowSaisiePerf.CIBLES -> CIBLES;
            case WorkflowSaisiePerf.COMPLEMENTS -> COMPLEMENTS;
            case WorkflowSaisiePerf.SUIVI -> SUIVI;
            case "OBJECTIF_GENERAL" -> OBJECTIF_GENERAL;
            default -> REFERENTIEL;
        };
    }

    /** État atteint à la soumission selon la casquette de l'auteur. */
    public String etatSoumission(Predicate<Permission> peut) {
        if (soumissionDirecte == null || peut.test(soumissionDirecte)) return SOUMIS;
        return etapes.get(0).depuis();
    }

    /** Étape à franchir depuis l'état courant (aucune en brouillon ou une fois validé). */
    public Optional<Etape> etape(String etat) {
        return etapes.stream().filter(e -> e.depuis().equals(etat)).findFirst();
    }

    public boolean enCircuit(String etat) { return etat != null && !BROUILLON.equals(etat) && !VALIDE.equals(etat); }
}
