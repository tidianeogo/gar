package sn.gar.resultats;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "ligne_budget")
public class LigneBudget extends EntiteOrganisation {
    private UUID noeudId;
    private int exercice;
    private String libelle;
    private String sourceFinancement = "Budget propre";
    /** CP initiaux (LFI). Les colonnes historiques montant_* portent les crédits de paiement. */
    private BigDecimal montantInitial;
    /** CP ouverts (révisés). */
    private BigDecimal montantRevise;
    /** AE initiales (LFI). */
    private BigDecimal aeInitial;
    /** AE ouvertes (révisées). */
    private BigDecimal aeRevise;

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public int getExercice() { return exercice; }
    public void setExercice(int exercice) { this.exercice = exercice; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getSourceFinancement() { return sourceFinancement; }
    public void setSourceFinancement(String s) { this.sourceFinancement = s; }
    public BigDecimal getMontantInitial() { return montantInitial; }
    public void setMontantInitial(BigDecimal m) { this.montantInitial = m; }
    public BigDecimal getMontantRevise() { return montantRevise; }
    public void setMontantRevise(BigDecimal m) { this.montantRevise = m; }
    public BigDecimal getAeInitial() { return aeInitial; }
    public void setAeInitial(BigDecimal m) { this.aeInitial = m; }
    public BigDecimal getAeRevise() { return aeRevise; }
    public void setAeRevise(BigDecimal m) { this.aeRevise = m; }
}
