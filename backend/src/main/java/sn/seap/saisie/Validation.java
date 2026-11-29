package sn.seap.saisie;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "validation")
public class Validation extends EntiteOrganisation {
    private String objetType;
    private UUID objetId;
    private int etape;
    private UUID validateurId;
    private String decision;
    private String motif;
    private OffsetDateTime horodatage = OffsetDateTime.now();

    public String getObjetType() { return objetType; }
    public void setObjetType(String objetType) { this.objetType = objetType; }
    public UUID getObjetId() { return objetId; }
    public void setObjetId(UUID objetId) { this.objetId = objetId; }
    public int getEtape() { return etape; }
    public void setEtape(int etape) { this.etape = etape; }
    public UUID getValidateurId() { return validateurId; }
    public void setValidateurId(UUID validateurId) { this.validateurId = validateurId; }
    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public OffsetDateTime getHorodatage() { return horodatage; }
    public void setHorodatage(OffsetDateTime horodatage) { this.horodatage = horodatage; }
}
