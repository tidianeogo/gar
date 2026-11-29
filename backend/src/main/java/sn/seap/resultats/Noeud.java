package sn.seap.resultats;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Nœud de l'arbre des résultats : Programme, Action, Activité (libellés paramétrables). */
@Entity
@Table(name = "noeud")
public class Noeud extends EntiteOrganisation {
    private UUID parentId;
    private UUID niveauId;
    private String code;
    private String libelle;
    private String description;
    private String typeResultat;
    private BigDecimal poidsStrategique = BigDecimal.ONE;
    private UUID modelePhasageId;
    private UUID uniteOrgId;
    private LocalDate debutPrevu;
    private LocalDate finPrevue;
    private String statut = "BROUILLON";
    /** Chemin matérialisé « /idRacine/.../idNoeud/ » : ancêtres et descendants en une requête indexée. */
    private String chemin;
    private int profondeur;
    @Version
    private int version;
    private String creePar;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    /** Identifiants des ancêtres, de la racine au parent. */
    public List<UUID> ancetres() {
        List<UUID> res = new ArrayList<>();
        for (String s : chemin.split("/")) if (!s.isBlank()) res.add(UUID.fromString(s));
        res.remove(res.size() - 1);
        return res;
    }

    public UUID getParentId() { return parentId; }
    public void setParentId(UUID parentId) { this.parentId = parentId; }
    public UUID getNiveauId() { return niveauId; }
    public void setNiveauId(UUID niveauId) { this.niveauId = niveauId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getLibelle() { return libelle; }
    public void setLibelle(String libelle) { this.libelle = libelle; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTypeResultat() { return typeResultat; }
    public void setTypeResultat(String typeResultat) { this.typeResultat = typeResultat; }
    public BigDecimal getPoidsStrategique() { return poidsStrategique; }
    public void setPoidsStrategique(BigDecimal p) { this.poidsStrategique = p; }
    public UUID getModelePhasageId() { return modelePhasageId; }
    public void setModelePhasageId(UUID modelePhasageId) { this.modelePhasageId = modelePhasageId; }
    public UUID getUniteOrgId() { return uniteOrgId; }
    public void setUniteOrgId(UUID uniteOrgId) { this.uniteOrgId = uniteOrgId; }
    public LocalDate getDebutPrevu() { return debutPrevu; }
    public void setDebutPrevu(LocalDate debutPrevu) { this.debutPrevu = debutPrevu; }
    public LocalDate getFinPrevue() { return finPrevue; }
    public void setFinPrevue(LocalDate finPrevue) { this.finPrevue = finPrevue; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
    public String getChemin() { return chemin; }
    public void setChemin(String chemin) { this.chemin = chemin; }
    public int getProfondeur() { return profondeur; }
    public void setProfondeur(int profondeur) { this.profondeur = profondeur; }
    public int getVersion() { return version; }
    public String getCreePar() { return creePar; }
    public void setCreePar(String creePar) { this.creePar = creePar; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
