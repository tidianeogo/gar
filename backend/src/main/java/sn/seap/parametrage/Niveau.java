package sn.seap.parametrage;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

/** Niveau de l'arbre des résultats (Programme, Action, Activité… ou Axe, Projet, Sous-projet). */
@Entity
@Table(name = "niveau")
public class Niveau extends EntiteOrganisation {
    private int rang;
    private String code;
    private String libelle;
    private String libellePluriel;
    private boolean porteSaisie;

    public int getRang() { return rang; }
    public void setRang(int rang) { this.rang = rang; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getLibellePluriel() { return libellePluriel; }
    public void setLibellePluriel(String libellePluriel) { this.libellePluriel = libellePluriel; }
    public boolean isPorteSaisie() { return porteSaisie; }
    public void setPorteSaisie(boolean porteSaisie) { this.porteSaisie = porteSaisie; }
}
