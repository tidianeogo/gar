package sn.seap.plateforme;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Organisation cliente (locataire) : ministère, agence, entreprise publique ou privée. */
@Entity
@Table(name = "tenant")
public class Tenant {
    @Id
    private UUID id;
    private String code;
    private String nom;
    private String type;
    private String modeIsolement = "MUTUALISE";
    private String realmKeycloak;
    private UUID tenantParentId;
    private String devise = "XOF";
    private String statut = "ACTIF";
    private int quotaUtilisateurs = 2000;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    @PrePersist
    void avant() { if (id == null) id = UUID.randomUUID(); }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getModeIsolement() { return modeIsolement; }
    public void setModeIsolement(String modeIsolement) { this.modeIsolement = modeIsolement; }
    public String getRealmKeycloak() { return realmKeycloak; }
    public void setRealmKeycloak(String realmKeycloak) { this.realmKeycloak = realmKeycloak; }
    public UUID getTenantParentId() { return tenantParentId; }
    public void setTenantParentId(UUID tenantParentId) { this.tenantParentId = tenantParentId; }
    public String getDevise() { return devise; }
    public void setDevise(String devise) { this.devise = devise; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public int getQuotaUtilisateurs() { return quotaUtilisateurs; }
    public void setQuotaUtilisateurs(int quotaUtilisateurs) { this.quotaUtilisateurs = quotaUtilisateurs; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
