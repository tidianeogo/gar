package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Résultat attendu d'une action. */
@Entity
@Table(name = "resultat_attendu")
public class ResultatAttendu extends ElementReferentiel {
    private UUID actionId;

    public UUID getActionId() { return actionId; }
    public void setActionId(UUID v) { this.actionId = v; }
}
