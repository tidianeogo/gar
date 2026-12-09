package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Prévisionnel et réalisé cumulés d'un indicateur pour un trimestre (PERF-10). */
@Entity
@Table(name = "suivi_indicateur")
public class SuiviIndicateur extends EntiteOrganisation {
    private UUID indicateurId;
    private int exercice;
    private int trimestre;
    private BigDecimal valeurPrevue;
    private BigDecimal valeurRealisee;
    private String commentaireEcart;
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public UUID getIndicateurId() { return indicateurId; }
    public void setIndicateurId(UUID v) { this.indicateurId = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public int getTrimestre() { return trimestre; }
    public void setTrimestre(int v) { this.trimestre = v; }
    public BigDecimal getValeurPrevue() { return valeurPrevue; }
    public void setValeurPrevue(BigDecimal v) { this.valeurPrevue = v; }
    public BigDecimal getValeurRealisee() { return valeurRealisee; }
    public void setValeurRealisee(BigDecimal v) { this.valeurRealisee = v; }
    public String getCommentaireEcart() { return commentaireEcart; }
    public void setCommentaireEcart(String v) { this.commentaireEcart = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
}
