package sn.seap.parametrage;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

/** Modèle de phasage (Infrastructure, Transformation numérique, Étude ou réforme…). */
@Entity
@Table(name = "modele_phasage")
public class ModelePhasage extends EntiteOrganisation {
    private String code;
    private String libelle;
    private boolean actif = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
