package sn.gar.credits;

import sn.gar.resultats.Noeud;

import java.util.Collection;
import java.util.Map;

/**
 * Source de vérité unique des crédits AE / CP. Le cadre de performance n'en garde aucune copie figée :
 * chaque écran (saisie des cibles du CMR, consultation, suivi trimestriel) les relit au moment de l'affichage,
 * pour refléter arbitrages, virements et lois de finances rectificatives.
 * <p>
 * Implémentation actuelle : {@link SourceCreditsLocale} (lignes budgétaires de GAR). Quand le micro-service Crédit
 * du SIGIF sera disponible, une implémentation appelant son API remplacera celle-ci sans toucher aux écrans.
 */
public interface SourceCredits {
    /** Crédits du nœud, consolidés sur toute sa descendance (programme = somme de ses actions), par exercice. */
    Map<Integer, Credits> credits(Noeud noeud, Collection<Integer> exercices);

    /** Nom de la source, affiché à côté des montants. */
    String libelle();
}
