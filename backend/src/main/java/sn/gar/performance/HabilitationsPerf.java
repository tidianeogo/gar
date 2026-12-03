package sn.gar.performance;

import org.springframework.stereotype.Component;
import sn.gar.acces.Affectation;
import sn.gar.acces.PerimetreService;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.UtilisateurCourant;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.util.UUID;

/**
 * Habilitations du cadre de performance (PERF-13) : consultation, écriture, soumission et validation,
 * déduites des profils affectés ; un acteur ne valide jamais sa propre saisie, quelle que soit sa casquette.
 */
@Component
public class HabilitationsPerf {
    public static final String BROUILLON = "BROUILLON", SOUMIS = "SOUMIS", VALIDE = "VALIDE";
    /** États intermédiaires des circuits de validation (voir {@link Circuit}). */
    public static final String CONTROLE = "CONTROLE", ARBITRE = "ARBITRE", VALIDE_SECTORIEL = "VALIDE_SECTORIEL";

    private final PerimetreService perimetre;
    private final UtilisateurCourant courant;
    private final NoeudRepository noeuds;

    public HabilitationsPerf(PerimetreService perimetre, UtilisateurCourant courant, NoeudRepository noeuds) {
        this.perimetre = perimetre;
        this.courant = courant;
        this.noeuds = noeuds;
    }

    public UUID moi() { return courant.id(); }

    public Noeud noeud(UUID id) {
        return noeuds.findById(id).orElseThrow(() -> ApiException.introuvable("Programme ou action"));
    }

    /** Permission détenue au niveau du ministère (affectation sur toute l'organisation). */
    public boolean peutGlobal(Permission p) {
        for (Affectation a : perimetre.affectationsActives(courant.id()))
            if (a.getNoeudId() == null && a.getRole().getPermissions().contains(p)) return true;
        return false;
    }

    /** Permission sur le nœud, ou sur toute l'organisation quand le nœud est absent. */
    public boolean peut(Noeud n, Permission p) {
        return n == null ? peutGlobal(p) : perimetre.peut(n, p);
    }

    public boolean peutVoir(Noeud n) {
        return n == null || perimetre.peutVoir(n);
    }

    public void exiger(Noeud n, Permission p, String quoi) {
        if (!peut(n, p)) throw ApiException.interdit("Votre profil ne permet pas de " + quoi
                + (n == null ? "" : " sur « " + n.getCode() + " " + n.getLibelle() + " »"));
    }

    /** Valider ou rejeter : jamais sa propre saisie (casquette, SA-PERF-11). */
    public void exigerAutreQueAuteur(UUID auteurId) {
        if (auteurId != null && auteurId.equals(courant.id()))
            throw ApiException.interdit("Vous ne pouvez pas valider votre propre saisie, quelle que soit la casquette sous laquelle vous intervenez");
    }

    /** Séparation des étapes : celui qui a franchi l'étape précédente ne franchit pas la suivante. */
    public void exigerAutreQueValideurPrecedent(UUID valideurPrecedent) {
        if (valideurPrecedent != null && valideurPrecedent.equals(courant.id()))
            throw ApiException.interdit("Vous avez franchi l'étape précédente de ce circuit : l'étape suivante revient à un autre acteur");
    }

    public void exigerEtat(String etat, String attendu, String message) {
        if (!attendu.equals(etat)) throw ApiException.conflit(message);
    }
}
