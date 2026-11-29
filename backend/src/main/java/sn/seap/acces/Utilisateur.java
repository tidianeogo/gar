package sn.seap.acces;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Utilisateur d'une organisation. L'identité (mot de passe, double facteur) est gérée par Keycloak. */
@Entity
@Table(name = "utilisateur")
public class Utilisateur extends EntiteOrganisation {
    private String keycloakSub;
    private String identifiant;
    private String email;
    private String prenom;
    private String nom;
    private String fonction;
    private UUID uniteOrgId;
    private UUID superieurId;
    private String rolesModules;
    private String statut = "ACTIF";
    private OffsetDateTime derniereConnexion;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public String nomComplet() {
        String s = ((prenom == null ? "" : prenom) + " " + (nom == null ? "" : nom)).trim();
        return s.isEmpty() ? identifiant : s;
    }

    public String getKeycloakSub() { return keycloakSub; }
    public void setKeycloakSub(String keycloakSub) { this.keycloakSub = keycloakSub; }
    public String getIdentifiant() { return identifiant; }
    public void setIdentifiant(String identifiant) { this.identifiant = identifiant; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPrenom() { return prenom; }
    public void setPrenom(String prenom) { this.prenom = prenom; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getFonction() { return fonction; }
    public void setFonction(String fonction) { this.fonction = fonction; }
    public UUID getUniteOrgId() { return uniteOrgId; }
    public void setUniteOrgId(UUID uniteOrgId) { this.uniteOrgId = uniteOrgId; }
    public UUID getSuperieurId() { return superieurId; }
    public void setSuperieurId(UUID superieurId) { this.superieurId = superieurId; }
    public String getRolesModules() { return rolesModules; }
    public void setRolesModules(String rolesModules) { this.rolesModules = rolesModules; }
    public java.util.Set<String> modules() {
        return rolesModules == null || rolesModules.isBlank() ? java.util.Set.of()
                : new java.util.TreeSet<>(java.util.Arrays.asList(rolesModules.split(",")));
    }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public OffsetDateTime getDerniereConnexion() { return derniereConnexion; }
    public void setDerniereConnexion(OffsetDateTime d) { this.derniereConnexion = d; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
