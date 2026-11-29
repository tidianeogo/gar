package sn.seap.acces;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import sn.seap.commun.EntiteOrganisation;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** « Telle personne a tel rôle sur tel nœud. » noeudId nul = toute l'organisation. */
@Entity
@Table(name = "affectation")
public class Affectation extends EntiteOrganisation {
    private UUID utilisateurId;
    @Enumerated(EnumType.STRING)
    private RoleMetier role;
    private UUID noeudId;
    private boolean inclutDescendants = true;
    private LocalDate debut = LocalDate.now();
    private LocalDate fin;
    private OffsetDateTime creeLe = OffsetDateTime.now();

    public boolean estActive(LocalDate jour) {
        return !debut.isAfter(jour) && (fin == null || !fin.isBefore(jour));
    }

    public UUID getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(UUID utilisateurId) { this.utilisateurId = utilisateurId; }
    public RoleMetier getRole() { return role; }
    public void setRole(RoleMetier role) { this.role = role; }
    public UUID getNoeudId() { return noeudId; }
    public void setNoeudId(UUID noeudId) { this.noeudId = noeudId; }
    public boolean isInclutDescendants() { return inclutDescendants; }
    public void setInclutDescendants(boolean v) { this.inclutDescendants = v; }
    public LocalDate getDebut() { return debut; }
    public void setDebut(LocalDate debut) { this.debut = debut; }
    public LocalDate getFin() { return fin; }
    public void setFin(LocalDate fin) { this.fin = fin; }
    public OffsetDateTime getCreeLe() { return creeLe; }
}
