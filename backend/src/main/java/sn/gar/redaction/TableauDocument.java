package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Tableau référencé inséré dans une section : lu à la source tant que le document est en brouillon, figé à la validation (R-DOC-005). */
@Entity
@Table(name = "tableau_document")
public class TableauDocument extends EntiteOrganisation {
    private UUID sectionId;
    private int ordre;
    private String codeCatalogue;
    private String parametres;
    private OffsetDateTime luLe;
    private String versionSource;
    private String empreinte;
    private String instantane;
    private OffsetDateTime instantaneLe;
    private String empreinteInstantane;

    public UUID getSectionId() { return sectionId; }
    public void setSectionId(UUID v) { this.sectionId = v; }
    public int getOrdre() { return ordre; }
    public void setOrdre(int v) { this.ordre = v; }
    public String getCodeCatalogue() { return codeCatalogue; }
    public void setCodeCatalogue(String v) { this.codeCatalogue = v; }
    public String getParametres() { return parametres; }
    public void setParametres(String v) { this.parametres = v; }
    public OffsetDateTime getLuLe() { return luLe; }
    public void setLuLe(OffsetDateTime v) { this.luLe = v; }
    public String getVersionSource() { return versionSource; }
    public void setVersionSource(String v) { this.versionSource = v; }
    public String getEmpreinte() { return empreinte; }
    public void setEmpreinte(String v) { this.empreinte = v; }
    public String getInstantane() { return instantane; }
    public void setInstantane(String v) { this.instantane = v; }
    public OffsetDateTime getInstantaneLe() { return instantaneLe; }
    public void setInstantaneLe(OffsetDateTime v) { this.instantaneLe = v; }
    public String getEmpreinteInstantane() { return empreinteInstantane; }
    public void setEmpreinteInstantane(String v) { this.empreinteInstantane = v; }
}
