package sn.seap.resultats;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Jalon pondéré d'une phase ; une fois franchi et validé, il rend l'avancement vérifiable. */
@Entity
@Table(name = "jalon")
public class Jalon extends EntiteOrganisation {
    private UUID phaseNoeudId;
    private String libelle;
    private BigDecimal poidsDansPhase;
    private LocalDate datePrevue;
    private boolean preuveRequise = true;

    public UUID getPhaseNoeudId() { return phaseNoeudId; }
    public void setPhaseNoeudId(UUID phaseNoeudId) { this.phaseNoeudId = phaseNoeudId; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public BigDecimal getPoidsDansPhase() { return poidsDansPhase; }
    public void setPoidsDansPhase(BigDecimal p) { this.poidsDansPhase = p; }
    public LocalDate getDatePrevue() { return datePrevue; }
    public void setDatePrevue(LocalDate datePrevue) { this.datePrevue = datePrevue; }
    public boolean isPreuveRequise() { return preuveRequise; }
    public void setPreuveRequise(boolean preuveRequise) { this.preuveRequise = preuveRequise; }
}
