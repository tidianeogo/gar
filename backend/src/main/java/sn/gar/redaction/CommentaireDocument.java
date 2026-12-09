package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Commentaire sur un document ou une section, et événements de la piste d'audit (soumission, retour…). */
@Entity
@Table(name = "commentaire_document")
public class CommentaireDocument extends EntiteOrganisation {
    private UUID documentId;
    private UUID sectionId;
    private UUID auteurId;
    private String auteur;
    private String casquette;
    private String texte;
    private String statut = "OUVERT";
    private String evenement;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public UUID getDocumentId() { return documentId; }
    public void setDocumentId(UUID v) { this.documentId = v; }
    public UUID getSectionId() { return sectionId; }
    public void setSectionId(UUID v) { this.sectionId = v; }
    public UUID getAuteurId() { return auteurId; }
    public void setAuteurId(UUID v) { this.auteurId = v; }
    public String getAuteur() { return auteur; }
    public void setAuteur(String v) { this.auteur = v; }
    public String getCasquette() { return casquette; }
    public void setCasquette(String v) { this.casquette = v; }
    public String getTexte() { return texte; }
    public void setTexte(String v) { this.texte = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public String getEvenement() { return evenement; }
    public void setEvenement(String v) { this.evenement = v; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public void setCreeLe(OffsetDateTime v) { this.creeLe = v; }
}
