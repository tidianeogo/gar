package sn.gar.resultats;

import sn.gar.calcul.Consolidation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Objets de restitution de l'arbre des résultats. */
public final class Vues {
    private Vues() {}

    public record ConsoVue(BigDecimal appStrategique, BigDecimal appBudgetaire, BigDecimal appPrevu,
                           BigDecimal budgetReference, BigDecimal montantEngage, BigDecimal montantLiquide,
                           BigDecimal montantPaye, BigDecimal montantConsomme, BigDecimal tcb, BigDecimal ieb,
                           String bandeIeb, BigDecimal completudeSaisie, int nbSaisiesAttendues, int nbSaisiesRecues,
                           int nbEnfantsEnAlerte, OffsetDateTime calculeLe,
                           int reunionsAttendues, int reunionsConformes, BigDecimal tauxRegularite,
                           BigDecimal tauxLivrables, int nbLivrables, int nbLivrablesValides, int nbLivrablesRetard) {
        public static ConsoVue de(Consolidation c) {
            if (c == null) return null;
            return new ConsoVue(c.getAppStrategique(), c.getAppBudgetaire(), c.getAppPrevu(), c.getBudgetReference(),
                    c.getMontantEngage(), c.getMontantLiquide(), c.getMontantPaye(), c.getMontantConsomme(), c.getTcb(),
                    c.getIeb(), c.getBandeIeb(), c.getCompletudeSaisie(), c.getNbSaisiesAttendues(), c.getNbSaisiesRecues(),
                    c.getNbEnfantsEnAlerte(), c.getCalculeLe(), c.getReunionsAttendues(), c.getReunionsConformes(),
                    c.getTauxRegularite(), c.getTauxLivrables(), c.getNbLivrables(), c.getNbLivrablesValides(), c.getNbLivrablesRetard());
        }
    }

    public record NoeudVue(UUID id, UUID parentId, String code, String libelle, String niveau, int niveauRang,
                           boolean porteSaisie, BigDecimal poidsStrategique, String statut, LocalDate debutPrevu,
                           LocalDate finPrevue, long nbEnfants, ConsoVue conso, String acces) {}

    public record PhaseVue(UUID id, int rang, String code, String libelle, BigDecimal poids, LocalDate debutPrevu,
                           LocalDate finPrevue, List<JalonVue> jalons) {}

    public record JalonVue(UUID id, String libelle, BigDecimal poidsDansPhase, LocalDate datePrevue, boolean preuveRequise) {}

    /** montantInitial / montantRevise : CP initiaux et ouverts ; aeInitial / aeRevise : AE initiales et ouvertes. */
    public record BudgetVue(UUID id, int exercice, String libelle, String sourceFinancement, BigDecimal montantInitial,
                            BigDecimal montantRevise, BigDecimal aeInitial, BigDecimal aeRevise) {}

    public record ActeurVue(String role, String roleLibelle, String nom, boolean herite) {}

    public record DetailVue(NoeudVue noeud, String description, String typeResultat, UUID modelePhasageId, String modelePhasage,
                            UUID uniteOrgId, String uniteOrg, List<NoeudVue> ancetres, List<NoeudVue> enfants,
                            List<PhaseVue> phases, List<BudgetVue> budget, List<ActeurVue> acteurs,
                            Set<String> permissions, Set<String> roles, List<String> blocagesPlanification) {}

    public record PointHistorique(UUID periodeId, String periode, LocalDate fin, BigDecimal app, BigDecimal appPrevu,
                                  BigDecimal tcb, BigDecimal ieb, String bande, BigDecimal montantConsomme,
                                  BigDecimal tauxRegularite, BigDecimal tauxLivrables) {}

    public record MaillonContribution(NoeudVue noeud, BigDecimal partDansParent, BigDecimal partDansRacine) {}
}
