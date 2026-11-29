package sn.seap.resultats;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Phase d'une unité suivie (P1 études, P2 planification, P3 build, P4 run), avec son poids. */
@Entity
@Table(name = "phase_noeud")
public class PhaseNoeud extends EntiteOrganisation {
    private UUID noeudId;
    private UUID phaseModeleId;
    private int rang;
    private String code;
    private String libelle;
    private BigDecimal poids;
    private LocalDate debutPrevu;
    private LocalDate finPrevue;

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getPhaseModeleId() { return phaseModeleId; }
    public void setPhaseModeleId(UUID phaseModeleId) { this.phaseModeleId = phaseModeleId; }
    public int getRang() { return rang; }
    public void setRang(int rang) { this.rang = rang; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public BigDecimal getPoids() { return poids; }
    public void setPoids(BigDecimal poids) { this.poids = poids; }
    public LocalDate getDebutPrevu() { return debutPrevu; }
    public void setDebutPrevu(LocalDate debutPrevu) { this.debutPrevu = debutPrevu; }
    public LocalDate getFinPrevue() { return finPrevue; }
    public void setFinPrevue(LocalDate finPrevue) { this.finPrevue = finPrevue; }
}
