package sn.seap.gouvernance;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Réunion d'un comité : planifiée, tenue (avec ses documents), reportée ou annulée. */
@Entity
@Table(name = "reunion")
public class Reunion extends EntiteOrganisation {
    private UUID comiteId;
    private LocalDate datePrevue;
    private LocalDate dateTenue;
    private String statut = "PLANIFIEE";
    private String lieu;
    private String ordreDuJour;
    private String decisions;
    private Integer nbParticipants;
    private String saisiPar;
    private OffsetDateTime creeLe = OffsetDateTime.now();
    private OffsetDateTime modifieLe = OffsetDateTime.now();

    public UUID getComiteId() { return comiteId; }
    public void setComiteId(UUID comiteId) { this.comiteId = comiteId; }
    public LocalDate getDatePrevue() { return datePrevue; }
    public void setDatePrevue(LocalDate datePrevue) { this.datePrevue = datePrevue; }
    public LocalDate getDateTenue() { return dateTenue; }
    public void setDateTenue(LocalDate dateTenue) { this.dateTenue = dateTenue; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; this.modifieLe = OffsetDateTime.now(); }
    public String getLieu() { return lieu; }
    public void setLieu(String lieu) { this.lieu = lieu; }
    public String getOrdreDuJour() { return ordreDuJour; }
    public void setOrdreDuJour(String ordreDuJour) { this.ordreDuJour = ordreDuJour; }
    public String getDecisions() { return decisions; }
    public void setDecisions(String decisions) { this.decisions = decisions; }
    public Integer getNbParticipants() { return nbParticipants; }
    public void setNbParticipants(Integer nbParticipants) { this.nbParticipants = nbParticipants; }
    public String getSaisiPar() { return saisiPar; }
    public void setSaisiPar(String saisiPar) { this.saisiPar = saisiPar; }
    public OffsetDateTime getCreeLe() { return creeLe; }
    public OffsetDateTime getModifieLe() { return modifieLe; }
    public void setModifieLe(OffsetDateTime m) { this.modifieLe = m; }
}
