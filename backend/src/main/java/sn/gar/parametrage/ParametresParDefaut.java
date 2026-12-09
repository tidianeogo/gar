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
    public static final String SEUIL_EFFICACITE_PARTIELLE = "perf_seuil_efficacite_partielle";
    public static final String SEUIL_EFFICIENCE = "perf_seuil_efficience";
    public static final String PLAFOND_TEFF = "perf_plafond_teff";
    public static final String BASE_FINANCIERE = "perf_base_financiere";
    public static final String REFERENCE_TFIN = "perf_reference_tfin";
    public static final String COHERENCE_TOLERANCE = "perf_coherence_tolerance";
    public static final String COHERENCE_ALERTE = "perf_coherence_alerte";
    public static final String CODE_MINISTERE = "code_ministere";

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
                "Taux d'efficacité Teff de l'action (moyenne pondérée des Teff de ses indicateurs) à partir duquel le résultat est efficace (vert). "
                        + "Teff d'un indicateur = réalisé cumulé / cible de la période × 100 (sens croissant), cible / réalisé × 100 (sens décroissant), "
                        + "ou (réalisé − V0) / (cible − V0) × 100 si la valeur de référence V0 est non nulle.",
                "NOMBRE", "100", null, false));
        add(new Definition(SEUIL_EFFICACITE_PARTIELLE, "Appréciation : seuil d'efficacité partielle (%)",
                "Entre ce seuil et le seuil d'efficacité, le résultat est partiellement efficace (orange, à surveiller) ; en dessous, non efficace (rouge).",
                "NOMBRE", "80", null, false));
        add(new Definition(BASE_FINANCIERE, "Appréciation : crédits du taux d'exécution financière",
                "Tfin = crédits consommés / crédits de référence × 100, en CP (décaissements, consommé selon « def_consomme ») ou en AE (engagements). Les deux taux restent affichés.",
                "CHOIX", "\"CP\"", "CP,AE", false));
        add(new Definition(REFERENCE_TFIN, "Appréciation : dénominateur du taux d'exécution financière",
                "CREDITS_OUVERTS : crédits ouverts révisés de l'exercice (LFI ± LFR, virements, transferts, lus à la source), avancement cumulé par rapport à l'année. "
                        + "PREVISION_PERIODE : crédits budgétisés pour la période (prévisionnel cumulé du trimestre, à défaut crédits ouverts au prorata), "
                        + "si le suivi se fait sur des tranches mises à disposition par période.",
                "CHOIX", "\"CREDITS_OUVERTS\"", "CREDITS_OUVERTS,PREVISION_PERIODE", false));
        add(new Definition(PLAFOND_TEFF, "Appréciation : plafond de Teff pour l'agrégation (%)",
                "Le Teff brut de chaque indicateur est affiché sans plafond ; pour le Teff de l'action, l'efficience et l'écart de cohérence, "
                        + "chaque Teff est ramené entre 0 et ce plafond (100 % : un dépassement ne compense pas l'échec d'un autre indicateur ; 120 % toléré par certaines administrations).",
                "NOMBRE", "100", null, false));
        add(new Definition(SEUIL_EFFICIENCE, "Appréciation : seuil de l'indice d'efficience",
                "Indice d'efficience = Teff / Tfin. Au-dessus ou égal : résultat efficient (vert) ; en dessous : non efficient (rouge, budget consommé plus vite que les résultats).",
                "NOMBRE", "1", null, false));
        add(new Definition(COHERENCE_TOLERANCE, "Appréciation : tolérance de cohérence (points)",
                "Écart Δ = Teff − Tfin. |Δ| inférieur ou égal : exécution cohérente (vert).",
                "NOMBRE", "10", null, false));
        add(new Definition(COHERENCE_ALERTE, "Appréciation : seuil d'alerte de cohérence (points)",
                "Δ < −seuil : sur-consommation sans résultat, alerte critique (rouge). Δ > +seuil : sous-consommation avec bon résultat, alerte de sincérité / trésorerie (orange). "
                        + "Entre la tolérance et ce seuil : écart à surveiller (orange).",
                "NOMBRE", "15", null, false));
    }

    static {
        add(new Definition(CODE_MINISTERE, "Code du ministère (MS Référentiels)",
                "Code du ministère porté par cette organisation, utilisé dans la codification des objectifs généraux (OG-<ministère>-nn) et sur les documents du GAR.",
                "TEXTE", "\"00\"", null, false));
    }

    private static void add(Definition d) { CATALOGUE.put(d.cle(), d); }
}
