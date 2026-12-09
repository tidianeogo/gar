package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.util.UUID;

/** Section d'un gabarit : numéro, titre, nature, répétition, rédacteur par défaut, tableaux prédéfinis, consigne. */
@Entity
@Table(name = "section_gabarit")
public class SectionGabarit extends EntiteOrganisation {
    private UUID gabaritId;
    private int ordre;
    private String numero;
    private String titre;
    private String nature;
    private boolean obligatoire = true;
    private String repetition = "AUCUNE";
    private String profilRedacteur;
    private String tableauxPredefinis;
    private String consigne;

    public UUID getGabaritId() { return gabaritId; }
    public void setGabaritId(UUID v) { this.gabaritId = v; }
    public int getOrdre() { return ordre; }
    public void setOrdre(int v) { this.ordre = v; }
    public String getNumero() { return numero; }
    public void setNumero(String v) { this.numero = v; }
    public String getTitre() { return titre; }
    public void setTitre(String v) { this.titre = v; }
    public String getNature() { return nature; }
    public void setNature(String v) { this.nature = v; }
    public boolean isObligatoire() { return obligatoire; }
    public void setObligatoire(boolean v) { this.obligatoire = v; }
    public String getRepetition() { return repetition; }
    public void setRepetition(String v) { this.repetition = v; }
    public String getProfilRedacteur() { return profilRedacteur; }
    public void setProfilRedacteur(String v) { this.profilRedacteur = v; }
    public String getTableauxPredefinis() { return tableauxPredefinis; }
    public void setTableauxPredefinis(String v) { this.tableauxPredefinis = v; }
    public String getConsigne() { return consigne; }
    public void setConsigne(String v) { this.consigne = v; }
}
