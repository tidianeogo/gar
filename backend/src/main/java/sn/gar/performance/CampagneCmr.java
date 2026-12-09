package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Campagne budgétaire N (cibles N+1 à N+3) et sa phase du calendrier. */
@Entity
@Table(name = "campagne_cmr")
public class CampagneCmr extends EntiteOrganisation {
    private int exercice;
    private String phase = "ACTUALISATION_REFERENTIEL";
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public String getPhase() { return phase; }
    public void setPhase(String v) { this.phase = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
}
