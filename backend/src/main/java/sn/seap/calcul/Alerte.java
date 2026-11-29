package sn.seap.calcul;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "alerte")
public class Alerte extends EntiteOrganisation {
    private UUID noeudId;
    private UUID periodeId;
    private String codeRegle;
    private String gravite;
    private String message;
    private String statut = "OUVERTE";
    private String commentaire;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getPeriodeId() { return periodeId; }
    public void setPeriodeId(UUID periodeId) { this.periodeId = periodeId; }
    public String getCodeRegle() { return codeRegle; }
    public void setCodeRegle(String codeRegle) { this.codeRegle = codeRegle; }
    public String getGravite() { return gravite; }
    public void setGravite(String gravite) { this.gravite = gravite; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public String getCommentaire() { return commentaire; }
    public void setCommentaire(String commentaire) { this.commentaire = commentaire; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
