package sn.seap.parametrage;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.LocalDate;

/** Période de saisie (mois, trimestre, semestre). */
@Entity
@Table(name = "periode")
public class Periode extends EntiteOrganisation {
    private String type;
    private String code;
    private String libelle;
    private LocalDate debut;
    private LocalDate fin;
    private LocalDate limiteSaisie;
    private String statut = "OUVERTE";

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public LocalDate getDebut() { return debut; }
    public void setDebut(LocalDate debut) { this.debut = debut; }
    public LocalDate getFin() { return fin; }
    public void setFin(LocalDate fin) { this.fin = fin; }
    public LocalDate getLimiteSaisie() { return limiteSaisie; }
    public void setLimiteSaisie(LocalDate limiteSaisie) { this.limiteSaisie = limiteSaisie; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
}
