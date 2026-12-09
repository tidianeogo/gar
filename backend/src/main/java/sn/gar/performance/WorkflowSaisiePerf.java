package sn.gar.performance;

import org.springframework.stereotype.Component;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.resultats.Noeud;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Consumer;

import static sn.gar.performance.HabilitationsPerf.*;

/**
 * Circuits de validation des saisies d'une action (CG-PERF-09, circuits CIR-03 à CIR-05) : cibles et compléments
 * d'une campagne, suivi d'une version trimestrielle. Les étapes sont décrites par {@link Circuit} ; rejet et retour
 * pour correction renvoient en brouillon. Chaque transition est horodatée, attribuée et journalisée (R-PERF-014).
 */
@Component
public class WorkflowSaisiePerf {
    public static final String CIBLES = "CIBLES", COMPLEMENTS = "COMPLEMENTS", SUIVI = "SUIVI";

    private final EtatSaisiePerfRepository etats;
    private final HabilitationsPerf hab;
    private final AuditService audit;

    public WorkflowSaisiePerf(EtatSaisiePerfRepository etats, HabilitationsPerf hab, AuditService audit) {
        this.etats = etats;
        this.hab = hab;
        this.audit = audit;
    }

    public EtatSaisiePerf etat(String objet, UUID actionId, int exercice, int version) {
        return etats.findByObjetAndActionIdAndExerciceAndVersion(objet, actionId, exercice, version).orElseGet(() -> {
            EtatSaisiePerf e = new EtatSaisiePerf();
            e.setObjet(objet);
            e.setActionId(actionId);
            e.setExercice(exercice);
            e.setVersion(version);
            return e;
        });
    }

    /** Avant une saisie : seul un brouillon est modifiable ; une saisie validée modifiable repasse en brouillon. */
    public EtatSaisiePerf avantSaisie(String objet, UUID actionId, int exercice, int version, boolean rouvrirSiValide) {
        EtatSaisiePerf e = etat(objet, actionId, exercice, version);
        if (Circuit.de(objet).enCircuit(e.getEtat()))
            throw ApiException.conflit("Saisie en cours de validation (" + e.getEtat() + ") : elle doit être validée ou renvoyée avant toute modification");
        if (VALIDE.equals(e.getEtat())) {
            if (!rouvrirSiValide) throw ApiException.conflit("Saisie validée : elle n'est plus modifiable");
            e.setEtat(BROUILLON);
            e.setValidePar(null);
            e.setValideLe(null);
        }
        e.setAuteurId(hab.moi());
        e.setModifieLe(OffsetDateTime.now());
        return etats.save(e);
    }

    /** Peut soumettre la saisie de cette action. */
    public boolean peutSoumettre(String objet, Noeud action) {
        return Circuit.de(objet).soumettre().stream().anyMatch(p -> hab.peut(action, p));
    }

    /** Détient la permission de l'étape à franchir depuis l'état courant. */
    public boolean peutAvancer(String objet, Noeud action, String etat) {
        return Circuit.de(objet).etape(etat).map(x -> hab.peut(action, x.permission())).orElse(false);
    }

    public boolean peutAvancer(String objet, Noeud action, int exercice, int version) {
        return peutAvancer(objet, action, etat(objet, action.getId(), exercice, version).getEtat());
    }

    /** Libellé de l'étape à franchir (« Valider (CPROG) »…), ou null. */
    public static String prochaineEtape(String objet, String etat) {
        return Circuit.de(objet).etape(etat).map(x -> x.libelle() + " (" + x.acteur() + ")").orElse(null);
    }

    public EtatSaisiePerf transition(String objet, Noeud action, int exercice, int version, String quoi, String motif,
                                     Consumer<EtatSaisiePerf> controleSoumission) {
        return transition(objet, action, exercice, version, quoi, motif, controleSoumission, (e, x) -> {});
    }

    /**
     * @param controleSoumission contrôles bloquants exécutés avant le passage en SOUMIS
     * @param controleEtape      contrôles bloquants exécutés avant de franchir une étape (ex. cibles arrêtées à l'arbitrage)
     */
    public EtatSaisiePerf transition(String objet, Noeud action, int exercice, int version, String quoi, String motif,
                                     Consumer<EtatSaisiePerf> controleSoumission,
                                     java.util.function.BiConsumer<EtatSaisiePerf, Circuit.Etape> controleEtape) {
        Circuit c = Circuit.de(objet);
        EtatSaisiePerf e = etat(objet, action.getId(), exercice, version);
        String avant = e.getEtat();
        switch (quoi) {
            case "soumettre" -> {
                if (!peutSoumettre(objet, action)) throw ApiException.interdit("Votre profil ne permet pas de soumettre cette saisie");
                hab.exigerEtat(e.getEtat(), BROUILLON, "Seule une saisie en brouillon peut être soumise");
                controleSoumission.accept(e);
                e.setEtat(c.etatSoumission(p -> hab.peut(action, p)));
                e.setSoumisLe(OffsetDateTime.now());
                if (e.getAuteurId() == null) e.setAuteurId(hab.moi());
                e.setMotif(null);
                e.setValidePar(null);
                e.setValideLe(null);
            }
            case "valider", "rejeter" -> {
                Circuit.Etape x = c.etape(e.getEtat()).orElseThrow(() -> ApiException.conflit(
                        "Aucune étape de validation en attente (état " + e.getEtat() + ")"));
                if (!hab.peut(action, x.permission()))
                    throw ApiException.interdit("L'étape « " + x.libelle() + " » revient à : " + x.acteur());
                hab.exigerAutreQueAuteur(e.getAuteurId());
                if ("valider".equals(quoi)) {
                    hab.exigerAutreQueValideurPrecedent(e.getValidePar());
                    controleEtape.accept(e, x);
                    e.setEtat(x.vers());
                    if (SOUMIS.equals(x.vers())) e.setSoumisLe(OffsetDateTime.now());
                    e.setValidePar(hab.moi());
                    e.setValideLe(OffsetDateTime.now());
                } else {
                    if (motif == null || motif.isBlank()) throw ApiException.invalide("Motif du rejet requis");
                    e.setEtat(BROUILLON);
                    e.setMotif(motif);
                    e.setValidePar(null);
                    e.setValideLe(null);
                }
            }
            case "retourner" -> {
                if (!hab.peut(action, Permission.RETOURNER_PERF) && !peutAvancer(objet, action, e.getEtat()))
                    throw ApiException.interdit("Votre profil ne permet pas de renvoyer pour correction");
                if (BROUILLON.equals(e.getEtat())) throw ApiException.conflit("La saisie est déjà en brouillon");
                if (motif == null || motif.isBlank()) throw ApiException.invalide("Motif du retour requis");
                e.setEtat(BROUILLON);
                e.setMotif(motif);
                e.setValidePar(null);
                e.setValideLe(null);
            }
            default -> throw ApiException.invalide("Action inconnue : " + quoi);
        }
        etats.save(e);
        audit.tracer(objet + "_" + quoi.toUpperCase(java.util.Locale.ROOT), "ACTION", action.getId(),
                action.getCode() + " " + objet.toLowerCase(java.util.Locale.ROOT) + " " + exercice
                        + (version >= 0 ? " V" + version : "") + " : " + avant + " → " + e.getEtat()
                        + (e.getMotif() != null ? " ; motif : " + e.getMotif() : ""));
        return e;
    }
}
