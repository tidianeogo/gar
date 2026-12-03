package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Situation de référence, estimation N et cibles N+1 à N+3 d'un indicateur pour une campagne. */
@Entity
@Table(name = "cible")
public class Cible extends EntiteOrganisation {
    private UUID indicateurId;
    private int campagne;
    private BigDecimal valeurReference;
    @Column(name = "valeur_estimee_n")
    private BigDecimal valeurEstimeeN;
    @Column(name = "cible_n1")
    private BigDecimal cibleN1;
    @Column(name = "cible_n2")
    private BigDecimal cibleN2;
    @Column(name = "cible_n3")
    private BigDecimal cibleN3;
    @Column(name = "proposition_n1")
    private BigDecimal propositionN1;
    @Column(name = "proposition_n2")
    private BigDecimal propositionN2;
    @Column(name = "proposition_n3")
    private BigDecimal propositionN3;
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public UUID getIndicateurId() { return indicateurId; }
    public void setIndicateurId(UUID v) { this.indicateurId = v; }
    public int getCampagne() { return campagne; }
    public void setCampagne(int v) { this.campagne = v; }
    public BigDecimal getValeurReference() { return valeurReference; }
    public void setValeurReference(BigDecimal v) { this.valeurReference = v; }
    public BigDecimal getValeurEstimeeN() { return valeurEstimeeN; }
    public void setValeurEstimeeN(BigDecimal v) { this.valeurEstimeeN = v; }
    public BigDecimal getCibleN1() { return cibleN1; }
    public void setCibleN1(BigDecimal v) { this.cibleN1 = v; }
    public BigDecimal getCibleN2() { return cibleN2; }
    public void setCibleN2(BigDecimal v) { this.cibleN2 = v; }
    public BigDecimal getCibleN3() { return cibleN3; }
    public void setCibleN3(BigDecimal v) { this.cibleN3 = v; }
    public BigDecimal getPropositionN1() { return propositionN1; }
    public void setPropositionN1(BigDecimal v) { this.propositionN1 = v; }
    public BigDecimal getPropositionN2() { return propositionN2; }
    public void setPropositionN2(BigDecimal v) { this.propositionN2 = v; }
    public BigDecimal getPropositionN3() { return propositionN3; }
    public void setPropositionN3(BigDecimal v) { this.propositionN3 = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
}
