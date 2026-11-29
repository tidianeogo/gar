package sn.seap.calcul;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Consolidation précalculée d'un nœud pour une période (valeurs cumulées à la fin de la période).
 * C'est la seule table lue par les tableaux de bord.
 */
@Entity
@Table(name = "consolidation")
public class Consolidation extends EntiteOrganisation {
    private UUID noeudId;
    private UUID periodeId;
    /** APP pondéré par les poids stratégiques (en %). */
    private BigDecimal appStrategique;
    /** APP pondéré par les budgets, utilisé pour l'IEB (en %). */
    private BigDecimal appBudgetaire;
    /** Avancement prévu à la fin de la période, d'après les dates de phases et de jalons (en %). */
    private BigDecimal appPrevu;
    private BigDecimal budgetReference = BigDecimal.ZERO;
    private BigDecimal montantEngage = BigDecimal.ZERO;
    private BigDecimal montantLiquide = BigDecimal.ZERO;
    private BigDecimal montantPaye = BigDecimal.ZERO;
    private BigDecimal montantConsomme = BigDecimal.ZERO;
    /** Taux de consommation budgétaire (en %). */
    private BigDecimal tcb;
    /** Indice d'efficience budgétaire (ratio). */
    private BigDecimal ieb;
    private String bandeIeb;
    private BigDecimal completudeSaisie;
    private int nbSaisiesAttendues;
    private int nbSaisiesRecues;
    private int nbEnfants;
    private int nbEnfantsEnAlerte;
    /** Gouvernance : fenêtres de réunion attendues et satisfaites (cumul de l'exercice, sommées vers le haut). */
    private int reunionsAttendues;
    private int reunionsConformes;
    /** Régularité des comités = conformes / attendues (en %). */
    private BigDecimal tauxRegularite;
    /** Livrables validés, pondérés, parmi ceux échus ou validés (en %). */
    private BigDecimal tauxLivrables;
    private int nbLivrables;
    private int nbLivrablesValides;
    private int nbLivrablesRetard;
    /** Livrables propres au nœud en retard (non persisté : sert aux alertes). */
    @jakarta.persistence.Transient
    private int livrablesRetardPropres;
    @jakarta.persistence.Transient
    private boolean livrablesBloquants;
    /** Régularité des comités propres au nœud (non persistée : sert aux alertes, sans répétition aux niveaux supérieurs). */
    @jakarta.persistence.Transient
    private int reunionsAttenduesPropres;
    @jakarta.persistence.Transient
    private int reunionsConformesPropres;
    private int versionCalcul = 1;
    private OffsetDateTime calculeLe = OffsetDateTime.now();

    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public UUID getPeriodeId() { return periodeId; }
    public void setPeriodeId(UUID periodeId) { this.periodeId = periodeId; }
    public BigDecimal getAppStrategique() { return appStrategique; }
    public void setAppStrategique(BigDecimal v) { this.appStrategique = v; }
    public BigDecimal getAppBudgetaire() { return appBudgetaire; }
    public void setAppBudgetaire(BigDecimal v) { this.appBudgetaire = v; }
    public BigDecimal getAppPrevu() { return appPrevu; }
    public void setAppPrevu(BigDecimal v) { this.appPrevu = v; }
    public BigDecimal getBudgetReference() { return budgetReference; }
    public void setBudgetReference(BigDecimal v) { this.budgetReference = v; }
    public BigDecimal getMontantEngage() { return montantEngage; }
    public void setMontantEngage(BigDecimal v) { this.montantEngage = v; }
    public BigDecimal getMontantLiquide() { return montantLiquide; }
    public void setMontantLiquide(BigDecimal v) { this.montantLiquide = v; }
    public BigDecimal getMontantPaye() { return montantPaye; }
    public void setMontantPaye(BigDecimal v) { this.montantPaye = v; }
    public BigDecimal getMontantConsomme() { return montantConsomme; }
    public void setMontantConsomme(BigDecimal v) { this.montantConsomme = v; }
    public BigDecimal getTcb() { return tcb; }
    public void setTcb(BigDecimal v) { this.tcb = v; }
    public BigDecimal getIeb() { return ieb; }
    public void setIeb(BigDecimal v) { this.ieb = v; }
    public String getBandeIeb() { return bandeIeb; }
    public void setBandeIeb(String v) { this.bandeIeb = v; }
    public BigDecimal getCompletudeSaisie() { return completudeSaisie; }
    public void setCompletudeSaisie(BigDecimal v) { this.completudeSaisie = v; }
    public int getNbSaisiesAttendues() { return nbSaisiesAttendues; }
    public void setNbSaisiesAttendues(int v) { this.nbSaisiesAttendues = v; }
    public int getNbSaisiesRecues() { return nbSaisiesRecues; }
    public void setNbSaisiesRecues(int v) { this.nbSaisiesRecues = v; }
    public int getNbEnfants() { return nbEnfants; }
    public void setNbEnfants(int v) { this.nbEnfants = v; }
    public int getNbEnfantsEnAlerte() { return nbEnfantsEnAlerte; }
    public void setNbEnfantsEnAlerte(int v) { this.nbEnfantsEnAlerte = v; }
    public int getReunionsAttendues() { return reunionsAttendues; }
    public void setReunionsAttendues(int v) { this.reunionsAttendues = v; }
    public int getReunionsConformes() { return reunionsConformes; }
    public void setReunionsConformes(int v) { this.reunionsConformes = v; }
    public BigDecimal getTauxRegularite() { return tauxRegularite; }
    public void setTauxRegularite(BigDecimal v) { this.tauxRegularite = v; }
    public BigDecimal getTauxLivrables() { return tauxLivrables; }
    public void setTauxLivrables(BigDecimal v) { this.tauxLivrables = v; }
    public int getNbLivrables() { return nbLivrables; }
    public void setNbLivrables(int v) { this.nbLivrables = v; }
    public int getNbLivrablesValides() { return nbLivrablesValides; }
    public void setNbLivrablesValides(int v) { this.nbLivrablesValides = v; }
    public int getNbLivrablesRetard() { return nbLivrablesRetard; }
    public void setNbLivrablesRetard(int v) { this.nbLivrablesRetard = v; }
    public int getLivrablesRetardPropres() { return livrablesRetardPropres; }
    public void setLivrablesRetardPropres(int v) { this.livrablesRetardPropres = v; }
    public int getReunionsAttenduesPropres() { return reunionsAttenduesPropres; }
    public int getReunionsConformesPropres() { return reunionsConformesPropres; }
    public void setRegularitePropre(int attendues, int conformes) { this.reunionsAttenduesPropres = attendues; this.reunionsConformesPropres = conformes; }
    public boolean isLivrablesBloquants() { return livrablesBloquants; }
    public void setLivrablesBloquants(boolean v) { this.livrablesBloquants = v; }
    public int getVersionCalcul() { return versionCalcul; }
    public void setVersionCalcul(int v) { this.versionCalcul = v; }
    public OffsetDateTime getCalculeLe() { return calculeLe; }
    public void setCalculeLe(OffsetDateTime v) { this.calculeLe = v; }
}
