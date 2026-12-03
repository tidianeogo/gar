package sn.gar.parametrage;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Catalogue des paramètres fonctionnels et de leurs valeurs par défaut.
 * Les entrées marquées « à valider » reprennent les choix par défaut du document de
 * conception v0.1 (section 9) qui n'ont pas encore été confirmés.
 */
public final class ParametresParDefaut {
    private ParametresParDefaut() {}

    public record Definition(String cle, String libelle, String description, String type,
                             String valeurDefaut, String options, boolean aValider) {}

    public static final String SEUILS_IEB = "seuils_ieb";
    public static final String DEF_CONSOMME = "def_consomme";
    public static final String BUDGET_REFERENCE = "budget_reference";
    public static final String PONDERATION_PARENT = "ponderation_parent";
    public static final String PERIODICITE = "periodicite";
    public static final String CIRCUIT_VALIDATION = "circuit_validation_etapes";
    public static final String SEUIL_ECART_PLANNING = "seuil_ecart_planning";
    public static final String SAISIE_NIVEAU = "niveau_saisie";
    public static final String SAISIE_MOBILE = "saisie_mobile_hors_ligne";
    public static final String SEUIL_PREUVE_DECAISSEMENT = "seuil_preuve_decaissement";
    public static final String DEBLOCAGE_PAIEMENTS = "deblocage_paiements";
    public static final String AVANCE_DEMARRAGE = "avance_demarrage_pct";
    public static final String SEUIL_REGULARITE = "seuil_regularite_comites";
    public static final String SEUIL_EFFICACITE = "perf_seuil_efficacite";
    public static final String COHERENCE_BASSE = "perf_coherence_borne_basse";
    public static final String COHERENCE_HAUTE = "perf_coherence_borne_haute";

    public static final Map<String, Definition> CATALOGUE = new LinkedHashMap<>();

    static {
        add(new Definition(SEUILS_IEB, "Bornes de l'indice d'efficience (IEB)",
                "IEB > borne haute : à vérifier ; entre borne alignée et borne haute : aligné ; entre borne vigilance et borne alignée : vigilance ; en dessous : critique. La présentation ne classait pas 0,95–1,00 ni 0,85 : bornes proposées.",
                "SEUILS", "{\"haut\":1.05,\"aligne\":0.95,\"vigilance\":0.85}", null, true));
        add(new Definition(DEF_CONSOMME, "Définition du « consommé » (TCB)",
                "Montant retenu au numérateur du taux de consommation budgétaire. L'engagé reste affiché à côté.",
                "CHOIX", "\"PAYE\"", "PAYE,LIQUIDE,ENGAGE", true));
        add(new Definition(BUDGET_REFERENCE, "Budget de référence",
                "Budget au dénominateur du TCB : révisé approuvé (avec historique) ou initial.",
                "CHOIX", "\"REVISE\"", "REVISE,INITIAL", true));
        add(new Definition(PONDERATION_PARENT, "Pondération de l'APP au niveau parent",
                "STRATEGIQUE : APP pondéré par le poids stratégique, plus un APP pondéré par le budget utilisé seulement pour l'IEB. BUDGETAIRE : un seul APP pondéré par le budget.",
                "CHOIX", "\"STRATEGIQUE\"", "STRATEGIQUE,BUDGETAIRE", true));
        add(new Definition(PERIODICITE, "Périodicité de saisie",
                "Fréquence des périodes de saisie générées.",
                "CHOIX", "\"TRIMESTRE\"", "MOIS,TRIMESTRE,SEMESTRE", true));
        add(new Definition(SAISIE_NIVEAU, "Niveau portant les phases et les saisies",
                "FEUILLE : le niveau le plus bas de l'arbre (Activité par défaut) porte les saisies ; les niveaux supérieurs sont consolidés.",
                "CHOIX", "\"FEUILLE\"", "FEUILLE", true));
        add(new Definition(SAISIE_MOBILE, "Saisie mobile hors ligne",
                "Constats terrain hors ligne (prévu dans une version ultérieure du socle).",
                "BOOLEEN", "true", null, true));
        add(new Definition(CIRCUIT_VALIDATION, "Nombre d'étapes de validation",
                "1 : le responsable d'activité valide seul. 2 : le responsable d'activité puis le responsable d'action.",
                "ENTIER", "2", "1,2", false));
        add(new Definition(SEUIL_ECART_PLANNING, "Seuil d'écart prévu / réalisé (points)",
                "Écart entre la courbe prévue et la courbe réalisée au-delà duquel une alerte est émise.",
                "NOMBRE", "15", null, false));
        add(new Definition(SEUIL_PREUVE_DECAISSEMENT, "Seuil de pièce obligatoire pour un décaissement",
                "Au-delà de ce montant payé, une pièce comptable est exigée à la soumission (0 = toujours).",
                "NOMBRE", "10000000", null, false));
        add(new Definition(DEBLOCAGE_PAIEMENTS, "Déblocage des paiements par les livrables",
                "PRORATA : le cumul payé d'un élément ne peut dépasser son budget × (avance de démarrage + poids des livrables conditionnants validés) ; un livrable conditionnant échu et non validé d'un niveau supérieur suspend les paiements en dessous. ECHEANCE : seuls les livrables conditionnants échus et non validés (de l'élément ou de ses ancêtres) bloquent. DESACTIVE : aucun contrôle.",
                "CHOIX", "\"PRORATA\"", "PRORATA,ECHEANCE,DESACTIVE", true));
        add(new Definition(AVANCE_DEMARRAGE, "Avance de démarrage (% du budget)",
                "Part du budget payable avant toute validation de livrable (mode PRORATA).",
                "NOMBRE", "0", null, true));
        add(new Definition(SEUIL_REGULARITE, "Seuil de régularité des comités (%)",
                "En dessous : alerte de vigilance ; en dessous de la moitié du seuil : alerte critique.",
                "NOMBRE", "80", null, true));
    }

    static {
        add(new Definition(SEUIL_EFFICACITE, "Appréciation : seuil d'efficacité (%)",
                "Part pondérée des indicateurs de l'action qui atteignent leur cible de la période au-delà de laquelle l'action est jugée efficace (vert). Formule proposée, PO-PERF-03.",
                "NOMBRE", "100", null, true));
        add(new Definition(COHERENCE_BASSE, "Appréciation : borne basse de cohérence",
                "Rapport rythme de réalisation / rythme de consommation des crédits en dessous duquel l'exécution est jugée incohérente (sur-consommation sans résultat). PO-PERF-03.",
                "NOMBRE", "0.85", null, true));
        add(new Definition(COHERENCE_HAUTE, "Appréciation : borne haute de cohérence",
                "Rapport au-dessus duquel l'exécution est jugée incohérente (sous-consommation malgré un bon résultat). PO-PERF-03.",
                "NOMBRE", "1.15", null, true));
    }

    private static void add(Definition d) { CATALOGUE.put(d.cle(), d); }
}
