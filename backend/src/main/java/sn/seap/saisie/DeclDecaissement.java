package sn.seap.saisie;

import jakarta.persistence.*;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Déclaration de décaissement de la période, saisie par l'agent financier.
 * Aucune clé vers la déclaration d'avancement : les deux saisies ne se rejoignent qu'au calcul.
 */
@Entity
@Table(name = "decl_decaissement")
public class DeclDecaissement extends EntiteOrganisation {
    private UUID noeudId;
    private UUID periodeId;
    private UUID ligneBudgetId;
    private UUID agentId;
    private BigDecimal montantEngage = BigDecimal.ZERO;
    private BigDecimal montantLiquide = BigDecimal.ZERO;
    private BigDecimal montantPaye = BigDecimal.ZERO;
    private String referenceComptable;
    @Enumerated(EnumType.STRING)
    private StatutDeclaration statut = StatutDeclaration.BROUILLON;
    private int version = 1;
    private UUID remplaceId;
    private String commentaire;
    private OffsetDateTime soumiseLe;
    private OffsetDateTime creeLe = OffsetDateTime.now();
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getPeriodeId() { return periodeId; }
    public void setPeriodeId(UUID periodeId) { this.periodeId = periodeId; }
    public UUID getLigneBudgetId() { return ligneBudgetId; }
    public void setLigneBudgetId(UUID ligneBudgetId) { this.ligneBudgetId = ligneBudgetId; }
    public UUID getAgentId() { return agentId; }
    public void setAgentId(UUID agentId) { this.agentId = agentId; }
    public BigDecimal getMontantEngage() { return montantEngage; }
    public void setMontantEngage(BigDecimal m) { this.montantEngage = m; }
    public BigDecimal getMontantLiquide() { return montantLiquide; }
    public void setMontantLiquide(BigDecimal m) { this.montantLiquide = m; }
    public BigDecimal getMontantPaye() { return montantPaye; }
    public void setMontantPaye(BigDecimal m) { this.montantPaye = m; }
    public String getReferenceComptable() { return referenceComptable; }
    public void setReferenceComptable(String r) { this.referenceComptable = r; }
    public StatutDeclaration getStatut() { return statut; }
    public void setStatut(StatutDeclaration statut) { this.statut = statut; this.modifieLe = OffsetDateTime.now(); }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public UUID getRemplaceId() { return remplaceId; }
    public void setRemplaceId(UUID remplaceId) { this.remplaceId = remplaceId; }
    public String getCommentaire() { return commentaire; }
    public void setCommentaire(String commentaire) { this.commentaire = commentaire; }
    public OffsetDateTime getSoumiseLe() { return soumiseLe; }
    public void setSoumiseLe(OffsetDateTime soumiseLe) { this.soumiseLe = soumiseLe; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime m) { this.modifieLe = m; }
}
