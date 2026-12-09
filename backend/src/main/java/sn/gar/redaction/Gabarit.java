package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;

/** Gabarit d'un type de document (DPPD, PAP, recueil), versionné et activé par la DPB (CG-DOC-01, R-DOC-002). */
@Entity
@Table(name = "gabarit")
public class Gabarit extends EntiteOrganisation {
    private String code;
    private String typeDocument;
    private int version;
    private int campagneDebut;
    private String statut = "BROUILLON";
    private OffsetDateTime creeLe = OffsetDateTime.now();
    private OffsetDateTime activeLe;

    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public String getTypeDocument() { return typeDocument; }
    public void setTypeDocument(String v) { this.typeDocument = v; }
    public int getVersion() { return version; }
    public void setVersion(int v) { this.version = v; }
    public int getCampagneDebut() { return campagneDebut; }
    public void setCampagneDebut(int v) { this.campagneDebut = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public void setCreeLe(OffsetDateTime v) { this.creeLe = v; }
    public OffsetDateTime getActiveLe() { return activeLe; }
    public void setActiveLe(OffsetDateTime v) { this.activeLe = v; }
}
