package sn.seap.saisie;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.util.UUID;

@Entity
@Table(name = "jalon_franchi")
public class JalonFranchi extends EntiteOrganisation {
    private UUID declId;
    private UUID jalonId;

    public UUID getDeclId() { return declId; }
    public void setDeclId(UUID declId) { this.declId = declId; }
    public UUID getJalonId() { return jalonId; }
    public void setJalonId(UUID jalonId) { this.jalonId = jalonId; }
}
