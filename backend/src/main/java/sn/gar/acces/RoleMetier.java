package sn.gar.acces;

import java.util.EnumSet;
import java.util.Set;

/**
 * Profils métier du MS GAR (spécification v0.2, B.5.1),
 * attribués sur un nœud de l'arbre Programme › Action › Activité (affectation).
 * Un même acteur peut cumuler plusieurs profils (« casquettes ») : il ne valide jamais sa propre saisie (PERF-13).
 * Les rôles d'administration (ADMIN_ACCES, ADMIN_FONCTIONNEL, AUDITEUR, SUPER_ADMIN)
 * sont des rôles de realm Keycloak et ne figurent pas ici.
 */
public enum RoleMetier {
    // Circuits de la spécification MS GAR v0.2 (B.5, annexe 6) : le CPROG est le validateur final du référentiel, du CMR,
    // du PAP et du DPPD ; la CEP et le CGestion saisissent, contrôlent et renvoient pour correction sans valider ; le RPROG
    // arrête les cibles, ouvre les versions de suivi de son programme et valide le suivi saisi par les RACTION.
    CPROG("Coordonnateur des programmes (CPROG)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.VALIDER_CPROG, Permission.RETOURNER_PERF,
            Permission.REDIGER_DOCUMENT, Permission.CONSOLIDER_DOCUMENT, Permission.COMMENTER)),
    RPROG("Responsable de programme (RPROG)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.ECRIRE_REFERENTIEL, Permission.SAISIR_CIBLES,
            Permission.VALIDER_SUIVI, Permission.OUVRIR_VERSION_SUIVI, Permission.REDIGER_DOCUMENT, Permission.SOUMETTRE_DOCUMENT,
            Permission.INTEGRER_SECTION, Permission.COMMENTER)),
    RACTION("Responsable d'action (RACTION)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD,
            Permission.PLANIFIER, Permission.VALIDER_N2, Permission.PROPOSER_CIBLES, Permission.SAISIR_COMPLEMENTS,
            Permission.SAISIR_SUIVI_PERF, Permission.REDIGER_DOCUMENT, Permission.COMMENTER)),
    RACTIVITE("Responsable d'activité (RACTIVITE)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.PLANIFIER,
            Permission.VALIDER_N1, Permission.COMMENTER)),
    AGENT_PHYSIQUE("Agent de suivi des réalisations physiques", EnumSet.of(Permission.LIRE, Permission.SAISIR_AVANCEMENT)),
    AGENT_FINANCIER("Agent financier (exécution des crédits)", EnumSet.of(Permission.LIRE, Permission.SAISIR_DECAISSEMENT)),
    CG("Contrôleur de gestion (CGestion)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CONTESTER,
            Permission.ECRIRE_OBJECTIF_GENERAL, Permission.RETOURNER_PERF, Permission.REDIGER_DOCUMENT, Permission.COMMENTER)),
    CEP("Cellule d'études et de planification (CEP)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CONTESTER,
            Permission.ECRIRE_OBJECTIF_GENERAL, Permission.ECRIRE_REFERENTIEL, Permission.RETOURNER_PERF,
            Permission.REDIGER_DOCUMENT, Permission.COMMENTER)),
    RFIM_DAGE("Responsable de la fonction financière (RFIM / DAGE)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES,
            Permission.REDIGER_DOCUMENT, Permission.COMMENTER)),
    DPB("Direction de la programmation budgétaire (DPB)", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES,
            Permission.PILOTER_CAMPAGNE, Permission.PARAMETRER_GABARITS, Permission.RECEVOIR_DOCUMENT)),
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
        // ---- Cadre de performance (spécification v0.2, B.5.2) ----
        /** Saisir et soumettre les objectifs généraux du ministère (CEP, CGestion ; R-PERF-015). */
        ECRIRE_OBJECTIF_GENERAL,
        /** Saisir et soumettre objectifs spécifiques, résultats attendus et indicateurs (CEP, RPROG sur son programme). */
        ECRIRE_REFERENTIEL,
        /** Arrêter les cibles N+1 à N+3 et soumettre le CMR du programme au CPROG ; reprendre les compléments (RPROG). */
        SAISIR_CIBLES,
        /** Proposer les cibles de son action (statut PROPOSÉ) et les soumettre au RPROG (RACTION). */
        PROPOSER_CIBLES,
        /** Saisir les compléments des indicateurs (RACTION). */
        SAISIR_COMPLEMENTS,
        /** Saisir le réalisé trimestriel, réajuster le prévisionnel, justifier les écarts (RACTION). */
        SAISIR_SUIVI_PERF,
        /** Valider le suivi trimestriel des actions de son programme (RPROG). */
        VALIDER_SUIVI,
        /** Déclencher le passage au trimestre de suivi suivant pour son programme (RPROG, CG-PERF-06). */
        OUVRIR_VERSION_SUIVI,
        /** Validation finale du référentiel, du CMR, des compléments, du PAP et du DPPD (CPROG). */
        VALIDER_CPROG,
        /** Renvoyer une saisie ou un document en brouillon pour correction (CGestion, CEP, CPROG), sans valider. */
        RETOURNER_PERF,
        /** Ouvrir les campagnes et changer leur phase (DPB). */
        PILOTER_CAMPAGNE,
        // ---- Rédaction des documents (spécification v0.2, B.5.3) ----
        /** Rédiger les sections dont on est le rédacteur désigné. */
        REDIGER_DOCUMENT,
        /** Intégrer les sections action soumises par les RACTION et soumettre le PAP au CPROG (RPROG). */
        INTEGRER_SECTION,
        SOUMETTRE_DOCUMENT,
        /** Consolider le DPPD et le recueil des PAP, les générer et les transmettre (CPROG). */
        CONSOLIDER_DOCUMENT,
        COMMENTER,
        /** Paramétrer et activer les gabarits et le catalogue des tableaux (DPB). */
        PARAMETRER_GABARITS,
        /** Réception des documents transmis (DPB, PO-DOC-03). */
        RECEVOIR_DOCUMENT
    }
}
