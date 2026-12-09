package sn.gar.credits;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Programmation d'une action pour un exercice (ventilation DPPD / TBD), lue du remplaçant local du MS Crédits. */
@Entity
@Table(name = "source_credits_programmation")
public class ProgrammationCredits extends EntiteOrganisation {
    private UUID actionId;
    private int exercice;
    private BigDecimal aeBase = BigDecimal.ZERO;
    private BigDecimal cpBase = BigDecimal.ZERO;
    private BigDecimal aeMesures = BigDecimal.ZERO;
    private BigDecimal cpMesures = BigDecimal.ZERO;
    private String justification;
    private String statutTbd = "BROUILLON";
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public BigDecimal ae() { return aeBase.add(aeMesures); }
    public BigDecimal cp() { return cpBase.add(cpMesures); }

    public UUID getActionId() { return actionId; }
    public void setActionId(UUID v) { this.actionId = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public BigDecimal getAeBase() { return aeBase; }
    public void setAeBase(BigDecimal v) { this.aeBase = v; }
    public BigDecimal getCpBase() { return cpBase; }
    public void setCpBase(BigDecimal v) { this.cpBase = v; }
    public BigDecimal getAeMesures() { return aeMesures; }
    public void setAeMesures(BigDecimal v) { this.aeMesures = v; }
    public BigDecimal getCpMesures() { return cpMesures; }
    public void setCpMesures(BigDecimal v) { this.cpMesures = v; }
    public String getJustification() { return justification; }
    public void setJustification(String v) { this.justification = v; }
    public String getStatutTbd() { return statutTbd; }
    public void setStatutTbd(String v) { this.statutTbd = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
}
