package sn.gar.performance;

import sn.gar.acces.RoleMetier.Permission;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static sn.gar.performance.HabilitationsPerf.*;

/**
 * Circuit de validation d'un objet du cadre de performance (RACI PO-PERF-01/02, 05 et 06) : BROUILLON › SOUMIS, puis
 * une suite d'étapes, chacune franchie par le détenteur d'une permission, jusqu'à VALIDE. Un acteur ne franchit jamais
 * une étape sur sa propre saisie ni deux étapes consécutives du même circuit.
 */
public record Circuit(String nom, Set<Permission> soumettre, List<Etape> etapes) {

    /** Étape : depuis l'état {@code depuis}, le détenteur de {@code permission} fait passer à {@code vers}. */
    public record Etape(String depuis, String vers, Permission permission, String libelle, String acteur) {}

    /** Référentiels : validation sectorielle (RPROG / DAGE) puis centrale avec publication (DGB / DPB). */
    public static final Circuit REFERENTIEL = new Circuit("REFERENTIEL", Set.of(Permission.ECRIRE_REFERENTIEL), List.of(
            new Etape(SOUMIS, VALIDE_SECTORIEL, Permission.VALIDER_SECTORIEL, "Valider (niveau sectoriel)", "RPROG / DAGE"),
            new Etape(VALIDE_SECTORIEL, VALIDE, Permission.VALIDER_CENTRAL, "Valider et publier", "DGB / DPB")));

    /** Cibles du PAP : pré-cibles du RACTION, contrôle AE/CP du CPROG, arbitrage du RPROG, entérinement de la DGB. */
    public static final Circuit CIBLES = new Circuit(WorkflowSaisiePerf.CIBLES,
            Set.of(Permission.PROPOSER_CIBLES, Permission.SAISIR_CIBLES), List.of(
            new Etape(SOUMIS, CONTROLE, Permission.CONTROLER_PERF, "Contrôler (cohérence AE / CP)", "CPROG"),
            new Etape(CONTROLE, ARBITRE, Permission.ARBITRER_CIBLES, "Arbitrer et arrêter les cibles", "RPROG"),
            new Etape(ARBITRE, VALIDE, Permission.VALIDER_CENTRAL, "Entériner", "DGB / DPB")));

    public static final Circuit COMPLEMENTS = new Circuit(WorkflowSaisiePerf.COMPLEMENTS, Set.of(Permission.SAISIR_COMPLEMENTS), List.of(
            new Etape(SOUMIS, VALIDE, Permission.VALIDER_RPROG, "Valider", "RPROG")));

    /** Suivi trimestriel : saisie du RACTION, contrôle de complétude du CPROG, validation du RPROG (transmis à la DGB). */
    public static final Circuit SUIVI = new Circuit(WorkflowSaisiePerf.SUIVI, Set.of(Permission.SAISIR_SUIVI_PERF), List.of(
            new Etape(SOUMIS, CONTROLE, Permission.CONTROLER_PERF, "Contrôler (complétude, écarts)", "CPROG"),
            new Etape(CONTROLE, VALIDE, Permission.VALIDER_RPROG, "Valider", "RPROG")));

    public static Circuit de(String objet) {
        return switch (objet) {
            case WorkflowSaisiePerf.CIBLES -> CIBLES;
            case WorkflowSaisiePerf.COMPLEMENTS -> COMPLEMENTS;
            case WorkflowSaisiePerf.SUIVI -> SUIVI;
            default -> REFERENTIEL;
        };
    }

    /** Étape à franchir depuis l'état courant (aucune en brouillon ou une fois validé). */
    public Optional<Etape> etape(String etat) {
        return etapes.stream().filter(e -> e.depuis().equals(etat)).findFirst();
    }

    public boolean enCircuit(String etat) { return etat != null && !BROUILLON.equals(etat) && !VALIDE.equals(etat); }
}
