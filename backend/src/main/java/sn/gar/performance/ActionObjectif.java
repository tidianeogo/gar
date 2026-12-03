package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Rattachement d'une action à l'objectif spécifique de son programme. */
@Entity
@Table(name = "action_objectif")
public class ActionObjectif extends EntiteOrganisation {
    private UUID actionId;
    private UUID objectifId;

    public UUID getActionId() { return actionId; }
    public void setActionId(UUID v) { this.actionId = v; }
    public UUID getObjectifId() { return objectifId; }
    public void setObjectifId(UUID v) { this.objectifId = v; }
}
