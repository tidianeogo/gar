package sn.seap.parametrage;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.util.UUID;

@Entity
@Table(name = "phase_modele")
public class PhaseModele extends EntiteOrganisation {
    private UUID modeleId;
    private int rang;
    private String etape;
    private String code;
    private String libelle;
    private BigDecimal poidsDefaut;

    public UUID getModeleId() { return modeleId; }
    public void setModeleId(UUID modeleId) { this.modeleId = modeleId; }
    public int getRang() { return rang; }
    public void setRang(int rang) { this.rang = rang; }
    public String getEtape() { return etape; }
    public void setEtape(String etape) { this.etape = etape; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public BigDecimal getPoidsDefaut() { return poidsDefaut; }
    public void setPoidsDefaut(BigDecimal poidsDefaut) { this.poidsDefaut = poidsDefaut; }
}
