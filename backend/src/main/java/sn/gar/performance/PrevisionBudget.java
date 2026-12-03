package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Prévisionnel budgétaire cumulé (AE ou CP) d'une action pour un trimestre. */
@Entity
@Table(name = "prevision_budget")
public class PrevisionBudget extends EntiteOrganisation {
    private UUID actionId;
    private int exercice;
    private int trimestre;
    private String categorie;
    private BigDecimal montant;

    public UUID getActionId() { return actionId; }
    public void setActionId(UUID v) { this.actionId = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public int getTrimestre() { return trimestre; }
    public void setTrimestre(int v) { this.trimestre = v; }
    public String getCategorie() { return categorie; }
    public void setCategorie(String v) { this.categorie = v; }
    public BigDecimal getMontant() { return montant; }
    public void setMontant(BigDecimal v) { this.montant = v; }
}
