package sn.seap.saisie;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.util.UUID;

/** Taux d'achèvement d'une phase dans une déclaration (estimé, ou calculé à partir des jalons). */
@Entity
@Table(name = "ligne_avancement")
public class LigneAvancement extends EntiteOrganisation {
    private UUID declId;
    private UUID phaseNoeudId;
    private BigDecimal tauxAchevement;
    private String mode = "ESTIME";

    public UUID getDeclId() { return declId; }
    public void setDeclId(UUID declId) { this.declId = declId; }
    public UUID getPhaseNoeudId() { return phaseNoeudId; }
    public void setPhaseNoeudId(UUID phaseNoeudId) { this.phaseNoeudId = phaseNoeudId; }
    public BigDecimal getTauxAchevement() { return tauxAchevement; }
    public void setTauxAchevement(BigDecimal t) { this.tauxAchevement = t; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
}
