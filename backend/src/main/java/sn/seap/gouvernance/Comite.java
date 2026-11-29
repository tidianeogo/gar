package sn.seap.gouvernance;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Comité de gouvernance rattaché à un nœud de l'arbre des résultats. */
@Entity
@Table(name = "comite")
public class Comite extends EntiteOrganisation {
    private UUID noeudId;
    private UUID typeComiteId;
    private String libelle;
    private int frequenceMois;
    private String documentsObligatoires;
    private int delaiCrJours;
    private String president;
    private String secretariat;
    private String membres;
    private LocalDate dateInstallation;
    private boolean actif = true;
    private String creePar;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public List<String> documents() {
        if (documentsObligatoires == null || documentsObligatoires.isBlank()) return List.of();
        return Arrays.stream(documentsObligatoires.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getTypeComiteId() { return typeComiteId; }
    public void setTypeComiteId(UUID typeComiteId) { this.typeComiteId = typeComiteId; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public int getFrequenceMois() { return frequenceMois; }
    public void setFrequenceMois(int frequenceMois) { this.frequenceMois = frequenceMois; }
    public String getDocumentsObligatoires() { return documentsObligatoires; }
    public void setDocumentsObligatoires(String d) { this.documentsObligatoires = d; }
    public int getDelaiCrJours() { return delaiCrJours; }
    public void setDelaiCrJours(int delaiCrJours) { this.delaiCrJours = delaiCrJours; }
    public String getPresident() { return president; }
    public void setPresident(String president) { this.president = president; }
    public String getSecretariat() { return secretariat; }
    public void setSecretariat(String secretariat) { this.secretariat = secretariat; }
    public String getMembres() { return membres; }
    public void setMembres(String membres) { this.membres = membres; }
    public LocalDate getDateInstallation() { return dateInstallation; }
    public void setDateInstallation(LocalDate d) { this.dateInstallation = d; }
    public boolean isActif() { return actif; }
    public void setActif(boolean actif) { this.actif = actif; }
    public String getCreePar() { return creePar; }
    public void setCreePar(String creePar) { this.creePar = creePar; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
