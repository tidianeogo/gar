package sn.gar.performance;

import jakarta.persistence.*;
import sn.gar.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Élément du référentiel du cadre de performance : cycle de vie (actif / obsolète, PERF-06) et workflow (brouillon / soumis / validé, PERF-13). */
@MappedSuperclass
public abstract class ElementReferentiel extends EntiteOrganisation {
    protected String code;
    protected String libelle;
    protected String statut = "ACTIF";
    protected Integer anneeFinValidite;
    protected String etat = "BROUILLON";
    protected UUID auteurId;
    protected OffsetDateTime soumisLe;
    protected UUID validePar;
    protected OffsetDateTime valideLe;
    protected String motif;
    protected OffsetDateTime creeLe = OffsetDateTime.now();

    public String getCode() { return code; }
    public void setCode(String v) { this.code = v; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String v) { this.libelle = v; }
    public String getStatut() { return statut; }
    public void setStatut(String v) { this.statut = v; }
    public Integer getAnneeFinValidite() { return anneeFinValidite; }
    public void setAnneeFinValidite(Integer v) { this.anneeFinValidite = v; }
    public String getEtat() { return etat; }
    public void setEtat(String v) { this.etat = v; }
    public UUID getAuteurId() { return auteurId; }
    public void setAuteurId(UUID v) { this.auteurId = v; }
    public OffsetDateTime getSoumisLe() { return soumisLe; }
    public void setSoumisLe(OffsetDateTime v) { this.soumisLe = v; }
    public UUID getValidePar() { return validePar; }
    public void setValidePar(UUID v) { this.validePar = v; }
    public OffsetDateTime getValideLe() { return valideLe; }
    public void setValideLe(OffsetDateTime v) { this.valideLe = v; }
    public String getMotif() { return motif; }
    public void setMotif(String v) { this.motif = v; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public void setCreeLe(OffsetDateTime v) { this.creeLe = v; }
}
