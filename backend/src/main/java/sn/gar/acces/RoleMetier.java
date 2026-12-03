package sn.gar.acces;

import java.util.EnumSet;
import java.util.Set;

/**
 * Profils métier de la gestion axée sur les résultats (cahier des charges GAR, chapitre 3),
 * attribués sur un nœud de l'arbre Programme › Action › Activité (affectation).
 * Un même acteur peut cumuler plusieurs profils (« casquettes ») : il ne valide jamais sa propre saisie (PERF-13).
 * Les rôles d'administration (ADMIN_ACCES, ADMIN_FONCTIONNEL, AUDITEUR, SUPER_ADMIN)
 * sont des rôles de realm Keycloak et ne figurent pas ici.
 */
public enum RoleMetier {
    // Circuits de validation du cadre de performance (RACI PO-PERF-01/02, 05, 06) :
    //   référentiels : saisie CPROG / RACTION › validation sectorielle RPROG / DAGE › validation centrale et publication DPB ;
    //   cibles : propositions RACTION › contrôle AE/CP et consolidation CPROG › arbitrage RPROG › entérinement DPB ;
    //   suivi : versions ouvertes et clôturées par la DPB › saisie RACTION › contrôle CPROG › validation RPROG.
    CPROG("Coordonnateur de programme (CPROG)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.ECRIRE_REFERENTIEL, Permission.CONTROLER_PERF,
            Permission.RETOURNER_PERF)),
    RPROG("Responsable de programme (RPROG)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.VALIDER_SECTORIEL, Permission.SAISIR_CIBLES,
            Permission.ARBITRER_CIBLES, Permission.VALIDER_RPROG, Permission.RETOURNER_PERF)),
    RACTION("Responsable d'action (RACTION)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.ECRIRE_REFERENTIEL, Permission.PROPOSER_CIBLES,
            Permission.SAISIR_COMPLEMENTS, Permission.SAISIR_SUIVI_PERF)),
    RACTIVITE("Responsable d'activité", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.PLANIFIER, Permission.VALIDER_N1)),
    AGENT_PHYSIQUE("Agent de suivi des réalisations physiques", EnumSet.of(Permission.LIRE, Permission.SAISIR_AVANCEMENT)),
    AGENT_FINANCIER("Agent financier (exécution des crédits)", EnumSet.of(Permission.LIRE, Permission.SAISIR_DECAISSEMENT)),
    CG("Contrôleur de gestion (CG)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CONTESTER,
            Permission.ECRIRE_REFERENTIEL, Permission.RETOURNER_PERF)),
    CEP("Cellule d'études et de planification (CEP)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CONTESTER,
            Permission.ECRIRE_REFERENTIEL, Permission.SAISIR_CIBLES, Permission.RETOURNER_PERF)),
    RFIM_DAGE("Responsable financier (RFIM / DAGE)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.VALIDER_SECTORIEL)),
    DPB("Direction de la programmation budgétaire (DPB / DGB)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES,
            Permission.VALIDER_CENTRAL, Permission.OUVRIR_VERSION_SUIVI, Permission.RETOURNER_PERF)),
    LECTEUR_EXTERNE("Lecteur externe (partenaire, tutelle)", EnumSet.of(Permission.LIRE));

    private final String libelle;
    private final Set<Permission> permissions;

    RoleMetier(String libelle, Set<Permission> permissions) {
        this.libelle = libelle;
        this.permissions = permissions;
    }

    public String getLibelle() { return libelle; }
    public Set<Permission> getPermissions() { return permissions; }

    public enum Permission {
        /** Lire le nœud et ses consolidations. */
        LIRE,
        /** Lire les déclarations des deux agents (réalisations physiques et exécution financière). */
        LIRE_SAISIES,
        CREER_NOEUD,
        /** Phases, jalons, budget, pondérations. */
        PLANIFIER,
        SAISIR_AVANCEMENT,
        SAISIR_DECAISSEMENT,
        VALIDER_N1,
        VALIDER_N2,
        CONTESTER,
        // ---- Cadre de performance (CMR) ----
        /** Créer, modifier, rendre obsolète et soumettre les objectifs, résultats attendus et indicateurs. */
        ECRIRE_REFERENTIEL,
        /** Saisir les cibles retenues (N+1 à N+3) : préparation et arbitrage. */
        SAISIR_CIBLES,
        /** Proposer et soumettre les pré-cibles de son action (PO-PERF-05). */
        PROPOSER_CIBLES,
        /** Saisir et soumettre les compléments des indicateurs. */
        SAISIR_COMPLEMENTS,
        /** Saisir le réalisé trimestriel, réajuster le prévisionnel, justifier les écarts. */
        SAISIR_SUIVI_PERF,
        /** Contrôler et consolider les saisies d'un programme (cohérence AE/CP des cibles, complétude du suivi). */
        CONTROLER_PERF,
        /** Arbitrer et arrêter les cibles du PAP (RPROG). */
        ARBITRER_CIBLES,
        /** Valider les compléments et le suivi trimestriel de ses actions (RPROG). */
        VALIDER_RPROG,
        /** Validation sectorielle du référentiel (RPROG sur son programme, DAGE pour le ministère). */
        VALIDER_SECTORIEL,
        /** Validation centrale (DGB / DPB) : publication et verrouillage du référentiel, entérinement des cibles. */
        VALIDER_CENTRAL,
        /** Ouvrir et clôturer les versions officielles de suivi (DGB / DPB, PO-PERF-06). */
        OUVRIR_VERSION_SUIVI,
        /** Renvoyer une saisie en brouillon pour correction. */
        RETOURNER_PERF
    }
}
