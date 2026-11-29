package sn.seap.livrables;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Livrable attendu d'un programme, d'une action ou d'une activité. Son poids (en %) mesure sa part dans les
 * livrables du nœud ; sa validation débloque la part correspondante des paiements.
 */
@Entity
@Table(name = "livrable")
public class Livrable extends EntiteOrganisation {
    public static final String PREVU = "PREVU", SOUMIS = "SOUMIS", VALIDE = "VALIDE", REJETE = "REJETE";

    private UUID noeudId;
    private String code;
    private String libelle;
    private String description;
    private String typeLivrable;
    private BigDecimal poids;
    private LocalDate echeance;
    private boolean conditionnePaiement = true;
    private boolean preuveRequise = true;
    private String statut = PREVU;
    private UUID soumisPar;
    private OffsetDateTime soumisLe;
    private UUID validePar;
    private OffsetDateTime valideLe;
    private String motif;
    private String creePar;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    /** Validé au plus tard à la date donnée. */
    public boolean valideAu(LocalDate d) {
        return VALIDE.equals(statut) && valideLe != null && !valideLe.toLocalDate().isAfter(d);
    }

    /** Échéance dépassée à la date donnée sans validation. */
    public boolean enRetardAu(LocalDate d) {
        return echeance != null && echeance.isBefore(d) && !valideAu(d);
    }

    public boolean modifiable() { return PREVU.equals(statut) || REJETE.equals(statut); }

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTypeLivrable() { return typeLivrable; }
    public void setTypeLivrable(String typeLivrable) { this.typeLivrable = typeLivrable; }
    public BigDecimal getPoids() { return poids; }
    public void setPoids(BigDecimal poids) { this.poids = poids; }
    public LocalDate getEcheance() { return echeance; }
    public void setEcheance(LocalDate echeance) { this.echeance = echeance; }
    public boolean isConditionnePaiement() { return conditionnePaiement; }
    public void setConditionnePaiement(boolean c) { this.conditionnePaiement = c; }
    public boolean isPreuveRequise() { return preuveRequise; }
    public void setPreuveRequise(boolean preuveRequise) { this.preuveRequise = preuveRequise; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public UUID getSoumisPar() { return soumisPar; }
    public void setSoumisPar(UUID soumisPar) { this.soumisPar = soumisPar; }
    public OffsetDateTime getSoumisLe() { return soumisLe; }
    public void setSoumisLe(OffsetDateTime soumisLe) { this.soumisLe = soumisLe; }
    public UUID getValidePar() { return validePar; }
    public void setValidePar(UUID validePar) { this.validePar = validePar; }
    public OffsetDateTime getValideLe() { return valideLe; }
    public void setValideLe(OffsetDateTime valideLe) { this.valideLe = valideLe; }
    public String getMotif() { return motif; }
    public void setMotif(String motif) { this.motif = motif; }
    public String getCreePar() { return creePar; }
    public void setCreePar(String creePar) { this.creePar = creePar; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
