package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** État de workflow des cibles, des compléments ou du suivi d'une action. */
@Entity
@Table(name = "etat_saisie_perf")
public class EtatSaisiePerf extends EntiteOrganisation {
    private String objet;
    private UUID actionId;
    private int exercice;
    private int version = -1;
    private String etat = "BROUILLON";
    private UUID auteurId;
    private OffsetDateTime modifieLe;
    private OffsetDateTime soumisLe;
    private UUID validePar;
    private OffsetDateTime valideLe;
    private String motif;

    public String getObjet() { return objet; }
    public void setObjet(String v) { this.objet = v; }
    public UUID getActionId() { return actionId; }
    public void setActionId(UUID v) { this.actionId = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public int getVersion() { return version; }
    public void setVersion(int v) { this.version = v; }
    public String getEtat() { return etat; }
    public void setEtat(String v) { this.etat = v; }
    public UUID getAuteurId() { return auteurId; }
    public void setAuteurId(UUID v) { this.auteurId = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
    public OffsetDateTime getSoumisLe() { return soumisLe; }
    public void setSoumisLe(OffsetDateTime v) { this.soumisLe = v; }
    public UUID getValidePar() { return validePar; }
    public void setValidePar(UUID v) { this.validePar = v; }
    public OffsetDateTime getValideLe() { return valideLe; }
    public void setValideLe(OffsetDateTime v) { this.valideLe = v; }
    public String getMotif() { return motif; }
    public void setMotif(String v) { this.motif = v; }
}
