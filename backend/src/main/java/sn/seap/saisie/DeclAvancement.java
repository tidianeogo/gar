package sn.seap.saisie;

import jakarta.persistence.*;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Déclaration d'avancement physique, saisie par l'agent de suivi physique. */
@Entity
@Table(name = "decl_avancement")
public class DeclAvancement extends EntiteOrganisation {
    private UUID noeudId;
    private UUID periodeId;
    private UUID agentId;
    @Enumerated(EnumType.STRING)
    private StatutDeclaration statut = StatutDeclaration.BROUILLON;
    private int version = 1;
    private UUID remplaceId;
    private String commentaire;
    private BigDecimal appDeclare;
    private OffsetDateTime soumiseLe;
    private OffsetDateTime creeLe = OffsetDateTime.now();
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getPeriodeId() { return periodeId; }
    public void setPeriodeId(UUID periodeId) { this.periodeId = periodeId; }
    public UUID getAgentId() { return agentId; }
    public void setAgentId(UUID agentId) { this.agentId = agentId; }
    public StatutDeclaration getStatut() { return statut; }
    public void setStatut(StatutDeclaration statut) { this.statut = statut; this.modifieLe = OffsetDateTime.now(); }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public UUID getRemplaceId() { return remplaceId; }
    public void setRemplaceId(UUID remplaceId) { this.remplaceId = remplaceId; }
    public String getCommentaire() { return commentaire; }
    public void setCommentaire(String commentaire) { this.commentaire = commentaire; }
    public BigDecimal getAppDeclare() { return appDeclare; }
    public void setAppDeclare(BigDecimal appDeclare) { this.appDeclare = appDeclare; }
    public OffsetDateTime getSoumiseLe() { return soumiseLe; }
    public void setSoumiseLe(OffsetDateTime soumiseLe) { this.soumiseLe = soumiseLe; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime m) { this.modifieLe = m; }
}
