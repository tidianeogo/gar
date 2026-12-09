package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Document du GAR (DPPD, PAP, recueil des PAP) d'une campagne, instancié depuis un gabarit (C.5.3). */
@Entity
@Table(name = "document_gar")
public class DocumentGar extends EntiteOrganisation {
    private String code;
    private String typeDocument;
    private UUID gabaritId;
    private int campagne;
    private UUID programmeId;
    private String phase;
    private String statut = "BROUILLON";
    private UUID soumisPar;
    private OffsetDateTime soumisLe;
    private UUID validePar;
    private OffsetDateTime valideLe;
    private OffsetDateTime transmisLe;
    private String motif;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public String getTypeDocument() { return typeDocument; }
    public void setTypeDocument(String v) { this.typeDocument = v; }
    public UUID getGabaritId() { return gabaritId; }
    public void setGabaritId(UUID v) { this.gabaritId = v; }
    public int getCampagne() { return campagne; }
    public void setCampagne(int v) { this.campagne = v; }
    public UUID getProgrammeId() { return programmeId; }
    public void setProgrammeId(UUID v) { this.programmeId = v; }
    public String getPhase() { return phase; }
    public void setPhase(String v) { this.phase = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public UUID getSoumisPar() { return soumisPar; }
    public void setSoumisPar(UUID v) { this.soumisPar = v; }
    public OffsetDateTime getSoumisLe() { return soumisLe; }
    public void setSoumisLe(OffsetDateTime v) { this.soumisLe = v; }
    public UUID getValidePar() { return validePar; }
    public void setValidePar(UUID v) { this.validePar = v; }
    public OffsetDateTime getValideLe() { return valideLe; }
    public void setValideLe(OffsetDateTime v) { this.valideLe = v; }
    public OffsetDateTime getTransmisLe() { return transmisLe; }
    public void setTransmisLe(OffsetDateTime v) { this.transmisLe = v; }
    public String getMotif() { return motif; }
    public void setMotif(String v) { this.motif = v; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public void setCreeLe(OffsetDateTime v) { this.creeLe = v; }
}
