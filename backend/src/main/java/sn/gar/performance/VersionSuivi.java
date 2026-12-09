package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Version du suivi infra-annuel d'un programme (V0 en janvier, V1 à V4 en fin de trimestre), ouverte par son RPROG. */
@Entity
@Table(name = "version_suivi")
public class VersionSuivi extends EntiteOrganisation {
    private UUID programmeId;
    private int exercice;
    private int numero;
    private String statut = "OUVERTE";
    private OffsetDateTime ouverteLe = OffsetDateTime.now();
    private OffsetDateTime clotureeLe;
    private UUID ouvertePar;

    public UUID getProgrammeId() { return programmeId; }
    public void setProgrammeId(UUID v) { this.programmeId = v; }
    public UUID getOuvertePar() { return ouvertePar; }
    public void setOuvertePar(UUID v) { this.ouvertePar = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public int getNumero() { return numero; }
    public void setNumero(int v) { this.numero = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public OffsetDateTime getOuverteLe() { return ouverteLe; }
    public void setOuverteLe(OffsetDateTime v) { this.ouverteLe = v; }
    public OffsetDateTime getClotureeLe() { return clotureeLe; }
    public void setClotureeLe(OffsetDateTime v) { this.clotureeLe = v; }
}
