package sn.gar.cadrage;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * Données lues du MS Cadrage du SIGIF (spécification v0.2, IF-CAD-01, PO-GAR-04) : plan national de développement
 * et ses axes stratégiques, enveloppes triennales notifiées aux ministères. Le GAR ne les saisit pas.
 * <p>
 * Implémentation actuelle : {@link SourceCadrageLocale}, valeurs de démonstration en attendant l'API du MS Cadrage.
 */
public interface SourceCadrage {
    record Plan(String codePlan, String libelle, int debut, int fin) {}
    record AxePnd(String codeAxe, String libelle) {}
    /** Enveloppe triennale notifiée (AE / CP par année N+1..N+3). */
    record Enveloppe(int annee, BigDecimal ae, BigDecimal cp) {}

    Plan plan();
    List<AxePnd> axes();
    default Optional<AxePnd> axe(String code) { return axes().stream().filter(a -> a.codeAxe().equals(code)).findFirst(); }
    List<Enveloppe> enveloppes(String codeMinistere, int campagne);
    /** Nom de la source, affiché à côté des données lues (fond beige). */
    String libelle();
}
