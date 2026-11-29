package sn.seap.saisie;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Pièce justificative stockée dans MinIO (PV, photo géolocalisée, pièce comptable). */
@Entity
@Table(name = "piece")
public class Piece extends EntiteOrganisation {
    private String objetType;
    private UUID objetId;
    /** Catégorie du document (COMPTE_RENDU, LISTE_PRESENCE, PV_RECEPTION…), facultative. */
    private String categorie;
    private String nomFichier;
    private String typeMime;
    private Long taille;
    private String cleStockage;
    private String empreinteSha256;
    private BigDecimal latitude;
    private BigDecimal longitude;
    private UUID deposePar;
    private OffsetDateTime deposeLe = OffsetDateTime.now();

    public String getObjetType() { return objetType; }
    public void setObjetType(String objetType) { this.objetType = objetType; }
    public UUID getObjetId() { return objetId; }
    public void setObjetId(UUID objetId) { this.objetId = objetId; }
    public String getCategorie() { return categorie; }
    public void setCategorie(String categorie) { this.categorie = categorie; }
    public String getNomFichier() { return nomFichier; }
    public void setNomFichier(String nomFichier) { this.nomFichier = nomFichier; }
    public String getTypeMime() { return typeMime; }
    public void setTypeMime(String typeMime) { this.typeMime = typeMime; }
    public Long getTaille() { return taille; }
    public void setTaille(Long taille) { this.taille = taille; }
    public String getCleStockage() { return cleStockage; }
    public void setCleStockage(String cleStockage) { this.cleStockage = cleStockage; }
    public String getEmpreinteSha256() { return empreinteSha256; }
    public void setEmpreinteSha256(String e) { this.empreinteSha256 = e; }
    public BigDecimal getLatitude() { return latitude; }
    public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }
    public UUID getDeposePar() { return deposePar; }
    public void setDeposePar(UUID deposePar) { this.deposePar = deposePar; }
    public OffsetDateTime getDeposeLe() { return deposeLe; }
    public void setDeposeLe(OffsetDateTime deposeLe) { this.deposeLe = deposeLe; }
}
