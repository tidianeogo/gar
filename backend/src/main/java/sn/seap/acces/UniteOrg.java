package sn.seap.acces;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.util.UUID;

/** Nœud de l'arbre organisationnel (Ministère → Direction → Service, Groupe → Filiale → Département). */
@Entity
@Table(name = "unite_org")
public class UniteOrg extends EntiteOrganisation {
    private UUID parentId;
    private String code;
    private String libelle;
    private String chemin;

    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getChemin() { return chemin; }
    public void setChemin(String chemin) { this.chemin = chemin; }
}
