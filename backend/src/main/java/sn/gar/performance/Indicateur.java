package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Indicateur de performance d'un résultat attendu, pondéré dans son action. */
@Entity
@Table(name = "indicateur")
public class Indicateur extends ElementReferentiel {
    private String descriptionLongue;
    private String format;
    private String unite;
    private String sensSouhaite;
    private String periodiciteMesure = "TRIMESTRIELLE";
    private BigDecimal poids = BigDecimal.ONE;
    private UUID resultatAttenduId;

    public String getDescriptionLongue() { return descriptionLongue; }
    public void setDescriptionLongue(String v) { this.descriptionLongue = v; }
    public String getFormat() { return format; }
    public void setFormat(String v) { this.format = v; }
    public String getUnite() { return unite; }
    public void setUnite(String v) { this.unite = v; }
    public String getSensSouhaite() { return sensSouhaite; }
    public void setSensSouhaite(String v) { this.sensSouhaite = v; }
    public String getPeriodiciteMesure() { return periodiciteMesure; }
    public void setPeriodiciteMesure(String v) { this.periodiciteMesure = v; }
    public BigDecimal getPoids() { return poids; }
    public void setPoids(BigDecimal v) { this.poids = v; }
    public UUID getResultatAttenduId() { return resultatAttenduId; }
    public void setResultatAttenduId(UUID v) { this.resultatAttenduId = v; }
}
