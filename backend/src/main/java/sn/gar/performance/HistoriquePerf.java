package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Instantané du CMR (changement de phase) ou du suivi (passage de version). */
@Entity
@Table(name = "historique_perf")
public class HistoriquePerf extends EntiteOrganisation {
    private String objet;
    private int exercice;
    private String libelle;
    private String donnees;
    private String creePar;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public String getObjet() { return objet; }
    public void setObjet(String v) { this.objet = v; }
    public int getExercice() { return exercice; }
    public void setExercice(int v) { this.exercice = v; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String v) { this.libelle = v; }
    public String getDonnees() { return donnees; }
    public void setDonnees(String v) { this.donnees = v; }
    public String getCreePar() { return creePar; }
    public void setCreePar(String v) { this.creePar = v; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public void setCreeLe(OffsetDateTime v) { this.creeLe = v; }
}
