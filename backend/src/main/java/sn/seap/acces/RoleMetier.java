package sn.seap.acces;

import java.util.EnumSet;
import java.util.Set;

/**
 * Rôles métier, attribués sur un nœud de l'arbre des résultats (affectation).
 * Les rôles d'administration (ADMIN_ACCES, ADMIN_FONCTIONNEL, AUDITEUR, SUPER_ADMIN)
 * sont des rôles de realm Keycloak et ne figurent pas ici.
 */
public enum RoleMetier {
    DECIDEUR("Décideur", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD, Permission.PLANIFIER, Permission.VALIDER_N2)),
    CHEF_PROGRAMME("Chef de programme", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD, Permission.PLANIFIER, Permission.VALIDER_N2)),
    RESP_ACTION("Responsable d'action", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CREER_NOEUD, Permission.PLANIFIER, Permission.VALIDER_N2)),
    RESP_ACTIVITE("Responsable d'activité", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.PLANIFIER, Permission.VALIDER_N1)),
    AGENT_PHYSIQUE("Agent de suivi physique", EnumSet.of(Permission.LIRE, Permission.SAISIR_AVANCEMENT)),
    AGENT_FINANCIER("Agent financier", EnumSet.of(Permission.LIRE, Permission.SAISIR_DECAISSEMENT)),
    CONTROLEUR_SE("Contrôleur S&E", EnumSet.of(Permission.LIRE, Permission.LIRE_SAISIES, Permission.CONTESTER)),
    LECTEUR_EXTERNE("Lecteur externe (bailleur, tutelle)", EnumSet.of(Permission.LIRE));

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
        /** Lire les déclarations des deux agents (avancement et décaissement). */
        LIRE_SAISIES,
        CREER_NOEUD,
        /** Phases, jalons, budget, poids. */
        PLANIFIER,
        SAISIR_AVANCEMENT,
        SAISIR_DECAISSEMENT,
        VALIDER_N1,
        VALIDER_N2,
        CONTESTER
    }
}
