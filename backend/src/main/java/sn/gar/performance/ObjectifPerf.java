package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Objectif général (niveau ministère) ou spécifique (niveau programme). */
@Entity
@Table(name = "objectif_perf")
public class ObjectifPerf extends ElementReferentiel {
    private String type;
    private UUID programmeId;
    private UUID objectifGeneralId;
    private String axePnd;

    public String getType() { return type; }
    public void setType(String v) { this.type = v; }
    public UUID getProgrammeId() { return programmeId; }
    public void setProgrammeId(UUID v) { this.programmeId = v; }
    public UUID getObjectifGeneralId() { return objectifGeneralId; }
    public void setObjectifGeneralId(UUID v) { this.objectifGeneralId = v; }
    public String getAxePnd() { return axePnd; }
    public void setAxePnd(String v) { this.axePnd = v; }
}
