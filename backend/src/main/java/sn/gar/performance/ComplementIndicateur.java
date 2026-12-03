package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Complément d'un indicateur, saisi à chaque exercice avec les cibles. */
@Entity
@Table(name = "complement_indicateur")
public class ComplementIndicateur extends EntiteOrganisation {
    private UUID indicateurId;
    private int exercice;
    private String type;
    private String texte;

    public UUID getIndicateurId() { return indicateurId; }
    public void setIndicateurId(UUID v) { this.indicateurId = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public String getType() { return type; }
    public void setType(String v) { this.type = v; }
    public String getTexte() { return texte; }
    public void setTexte(String v) { this.texte = v; }
}
