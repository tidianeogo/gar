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
 * Circuit BROUILLON → SOUMIS → VALIDE des saisies d'une action (UC-PERF-09) : cibles et compléments
 * d'une campagne, suivi d'une version trimestrielle. Rejet et retour pour correction renvoient en brouillon.
 * Chaque transition est horodatée, attribuée et journalisée (PERF-14).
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
        if (SOUMIS.equals(e.getEtat())) throw ApiException.conflit("Saisie soumise : elle doit être validée ou renvoyée avant toute modification");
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

    public record Regles(Permission saisir, Permission valider, Permission validerAussi) {}

    public static Regles regles(String objet) {
        return switch (objet) {
            case CIBLES -> new Regles(Permission.SAISIR_CIBLES, Permission.VALIDER_CADRE, null);
            case COMPLEMENTS -> new Regles(Permission.SAISIR_COMPLEMENTS, Permission.VALIDER_RPROG, Permission.VALIDER_CADRE);
            case SUIVI -> new Regles(Permission.SAISIR_SUIVI_PERF, Permission.VALIDER_RPROG, Permission.VALIDER_CADRE);
            default -> throw ApiException.invalide("Objet inconnu : " + objet);
        };
    }

    public boolean peutValider(String objet, Noeud action) {
        Regles r = regles(objet);
        return hab.peut(action, r.valider()) || (r.validerAussi() != null && hab.peut(action, r.validerAussi()));
    }

    /**
     * @param controleSoumission contrôles bloquants exécutés avant le passage en SOUMIS
     */
    public EtatSaisiePerf transition(String objet, Noeud action, int exercice, int version, String quoi, String motif,
                                     Consumer<EtatSaisiePerf> controleSoumission) {
        Regles r = regles(objet);
        EtatSaisiePerf e = etat(objet, action.getId(), exercice, version);
        String avant = e.getEtat();
        switch (quoi) {
            case "soumettre" -> {
                hab.exiger(action, r.saisir(), "soumettre cette saisie");
                hab.exigerEtat(e.getEtat(), BROUILLON, "Seule une saisie en brouillon peut être soumise");
                controleSoumission.accept(e);
                e.setEtat(SOUMIS);
                e.setSoumisLe(OffsetDateTime.now());
                if (e.getAuteurId() == null) e.setAuteurId(hab.moi());
                e.setMotif(null);
            }
            case "valider", "rejeter" -> {
                if (!peutValider(objet, action)) throw ApiException.interdit("Votre profil ne permet pas de valider cette saisie");
                hab.exigerEtat(e.getEtat(), SOUMIS, "Seule une saisie soumise peut être validée ou rejetée");
                hab.exigerAutreQueAuteur(e.getAuteurId());
                if ("valider".equals(quoi)) {
                    e.setEtat(VALIDE);
                    e.setValidePar(hab.moi());
                    e.setValideLe(OffsetDateTime.now());
                } else {
                    if (motif == null || motif.isBlank()) throw ApiException.invalide("Motif du rejet requis");
                    e.setEtat(BROUILLON);
                    e.setMotif(motif);
                }
            }
            case "retourner" -> {
                if (!hab.peut(action, Permission.RETOURNER_PERF) && !peutValider(objet, action))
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
