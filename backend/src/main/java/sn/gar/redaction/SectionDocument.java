package sn.gar.redaction;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Section d'un document : rédacteur désigné (R-DOC-003), texte enrichi, état NON_COMMENCEE › BROUILLON › SOUMISE › INTEGREE. */
@Entity
@Table(name = "section_document")
public class SectionDocument extends EntiteOrganisation {
    private UUID documentId;
    private UUID sectionGabaritId;
    private int ordre;
    private String numero;
    private String titre;
    private UUID noeudId;
    private UUID redacteurId;
    private String profilRedacteur;
    private String contenu;
    private String statut = "NON_COMMENCEE";
    @Column(name = "a_relire")
    private boolean aRelire;
    private String signalement;
    private UUID modifiePar;
    private OffsetDateTime modifieLe;

    public UUID getDocumentId() { return documentId; }
    public void setDocumentId(UUID v) { this.documentId = v; }
    public UUID getSectionGabaritId() { return sectionGabaritId; }
    public void setSectionGabaritId(UUID v) { this.sectionGabaritId = v; }
    public int getOrdre() { return ordre; }
    public void setOrdre(int v) { this.ordre = v; }
    public String getNumero() { return numero; }
    public void setNumero(String v) { this.numero = v; }
    public String getTitre() { return titre; }
    public void setTitre(String v) { this.titre = v; }
    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID v) { this.noeudId = v; }
    public UUID getRedacteurId() { return redacteurId; }
    public void setRedacteurId(UUID v) { this.redacteurId = v; }
    public String getProfilRedacteur() { return profilRedacteur; }
    public void setProfilRedacteur(String v) { this.profilRedacteur = v; }
    public String getContenu() { return contenu; }
    public void setContenu(String v) { this.contenu = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public boolean isARelire() { return aRelire; }
    public void setARelire(boolean v) { this.aRelire = v; }
    public String getSignalement() { return signalement; }
    public void setSignalement(String v) { this.signalement = v; }
    public UUID getModifiePar() { return modifiePar; }
    public void setModifiePar(UUID v) { this.modifiePar = v; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime v) { this.modifieLe = v; }
}
