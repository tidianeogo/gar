package sn.seap.saisie;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class SaisieVues {
    private SaisieVues() {}

    public record Tache(UUID noeudId, String code, String libelle, String chemin, String type, UUID declId,
                        String statut, LocalDate limite, OffsetDateTime modifieLe) {}

    public record PhaseSaisie(UUID phaseId, String code, String libelle, BigDecimal poids, BigDecimal tauxPrecedent,
                              BigDecimal taux, String mode, List<JalonSaisie> jalons) {}

    public record JalonSaisie(UUID id, String libelle, BigDecimal poidsDansPhase, LocalDate datePrevue, boolean preuveRequise,
                              boolean franchiAvant, boolean franchi) {}

    public record ValidationVue(int etape, String validateur, String decision, String motif, OffsetDateTime horodatage) {}

    public record PieceVue(UUID id, String nomFichier, String typeMime, Long taille, String empreinteSha256,
                           BigDecimal latitude, BigDecimal longitude, OffsetDateTime deposeLe, String categorie) {}

    public record AvancementVue(UUID id, UUID noeudId, String noeud, UUID periodeId, String periode, String agent,
                                String statut, int version, String commentaire, BigDecimal appDeclare,
                                BigDecimal appPrecedent, List<PhaseSaisie> phases, List<ValidationVue> validations,
                                List<PieceVue> pieces, boolean modifiable) {}

    public record LigneBudgetSaisie(UUID id, String libelle, String sourceFinancement, BigDecimal montantReference,
                                    BigDecimal payeCumulAvant) {}

    public record DecaissementVue(UUID id, UUID ligneBudgetId, String ligneBudget, String agent, BigDecimal montantEngage,
                                  BigDecimal montantLiquide, BigDecimal montantPaye, String referenceComptable,
                                  String statut, int version, String commentaire, List<ValidationVue> validations,
                                  List<PieceVue> pieces, boolean modifiable) {}

    public record DecaissementsVue(UUID noeudId, String noeud, UUID periodeId, String periode, String devise,
                                   List<LigneBudgetSaisie> lignes, List<DecaissementVue> declarations,
                                   sn.seap.livrables.LivrableService.DeblocageVue deblocage) {}

    /** Les deux déclarations d'un nœud côte à côte, pour le validateur. */
    public record AValider(UUID noeudId, String code, String libelle, UUID periodeId, String periode,
                           AvancementVue avancement, List<DecaissementVue> decaissements,
                           BigDecimal appProvisoire, BigDecimal tcbProvisoire, BigDecimal iebProvisoire,
                           String bandeProvisoire, boolean peutValiderAvancement, boolean peutValiderDecaissement) {}
}
