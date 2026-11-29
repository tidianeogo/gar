package sn.seap.gouvernance;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

/**
 * Type de comité paramétré par l'organisation : comité de pilotage (programme), comité projet (action),
 * comité technique (activité)… avec sa fréquence et ses documents obligatoires par défaut.
 */
@Entity
@Table(name = "type_comite")
public class TypeComite extends EntiteOrganisation {
    private String code;
    private String libelle;
    /** Rang du niveau de l'arbre auquel ce comité est rattaché (1 = Programme). */
    private int niveauRang;
    private int frequenceMois;
    /** Codes de documents séparés par des virgules (COMPTE_RENDU, LISTE_PRESENCE…). */
    private String documentsObligatoires = "COMPTE_RENDU";
    private int delaiCrJours = 15;
    private boolean actif = true;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public int getNiveauRang() { return niveauRang; }
    public void setNiveauRang(int niveauRang) { this.niveauRang = niveauRang; }
    public int getFrequenceMois() { return frequenceMois; }
    public void setFrequenceMois(int frequenceMois) { this.frequenceMois = frequenceMois; }
    public String getDocumentsObligatoires() { return documentsObligatoires; }
    public void setDocumentsObligatoires(String d) { this.documentsObligatoires = d; }
    public int getDelaiCrJours() { return delaiCrJours; }
    public void setDelaiCrJours(int delaiCrJours) { this.delaiCrJours = delaiCrJours; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
}
