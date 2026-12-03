package sn.gar.performance;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Verrouillage du référentiel d'un exercice par la DGB / DPB (PO-PERF-01/02). */
@Entity
@Table(name = "verrou_referentiel")
public class VerrouReferentiel extends EntiteOrganisation {
    private int exercice;
    private boolean verrouille;
    private UUID modifiePar;
    private OffsetDateTime modifieLe = OffsetDateTime.now();
    private String motif;

    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public boolean isVerrouille() { return verrouille; }
    public void setVerrouille(boolean v) { this.verrouille = v; }
    public UUID getModifiePar() { return modifiePar; }
    public void setModifiePar(UUID v) { this.modifiePar = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
    public String getMotif() { return motif; }
    public void setMotif(String v) { this.motif = v; }
}
