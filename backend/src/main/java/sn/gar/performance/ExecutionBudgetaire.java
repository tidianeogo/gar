package sn.gar.performance;

import org.springframework.stereotype.Component;
import sn.gar.calcul.Consolidation;
import sn.gar.calcul.ConsolidationRepository;
import sn.gar.credits.Credits;
import sn.gar.credits.SourceCredits;
import sn.gar.parametrage.Periode;
import sn.gar.parametrage.PeriodeRepository;
import sn.gar.resultats.Noeud;

import java.math.BigDecimal;
import java.util.*;

/**
 * Crédits et exécution d'une action, lus et jamais ressaisis (PERF-05, PERF-12) :
 * <ul>
 *   <li>crédits AE / CP de l'exercice : lus à chaque appel dans la {@link SourceCredits} (LFI et ouverts) ;</li>
 *   <li>exécution cumulée depuis le début de l'exercice : consolidations des déclarations de décaissement
 *       validées (engagé = AE engagées, liquidé / payé = CP, consommé selon le paramètre « def_consomme »)
 *       et avancement physique pondéré (APP) de l'action.</li>
 * </ul>
 */
@Component
public class ExecutionBudgetaire {
    private final SourceCredits source;
    private final PeriodeRepository periodes;
    private final ConsolidationRepository consolidations;

    public ExecutionBudgetaire(SourceCredits source, PeriodeRepository periodes, ConsolidationRepository consolidations) {
        this.source = source;
        this.periodes = periodes;
        this.consolidations = consolidations;
    }

    public record Execution(int trimestre, boolean disponible, BigDecimal aeEngagees, BigDecimal cpLiquides,
                            BigDecimal cpPayes, BigDecimal consomme, BigDecimal app) {}

    /** Crédits AE / CP du nœud (consolidés sur sa descendance) pour chacun des exercices demandés. */
    public Map<Integer, Credits> credits(Noeud noeud, Collection<Integer> exercices) {
        Map<Integer, Credits> res = new TreeMap<>(source.credits(noeud, exercices));
        for (Integer e : exercices) res.putIfAbsent(e, Credits.zero(e));
        return res;
    }

    public String sourceCredits() { return source.libelle(); }

    public Credits credits(Noeud action, int exercice) { return credits(action, List.of(exercice)).get(exercice); }

    /** Exécution cumulée de l'exercice à la fin du trimestre (consolidation de fin de trimestre moins celle de fin d'exercice précédent). */
    public Execution execution(Noeud action, int exercice, int trimestre) {
        Optional<Consolidation> c = consolidation(action, exercice, trimestre);
        if (c.isEmpty()) return new Execution(trimestre, false, null, null, null, null, null);
        Consolidation base = consolidation(action, exercice - 1, 4).orElse(null);
        return new Execution(trimestre, true,
                moins(c.get().getMontantEngage(), base == null ? null : base.getMontantEngage()),
                moins(c.get().getMontantLiquide(), base == null ? null : base.getMontantLiquide()),
                moins(c.get().getMontantPaye(), base == null ? null : base.getMontantPaye()),
                moins(c.get().getMontantConsomme(), base == null ? null : base.getMontantConsomme()),
                c.get().getAppStrategique());
    }

    public Optional<Periode> periode(int exercice, int trimestre) {
        return periodes.findByCode(exercice + "-T" + trimestre);
    }

    private Optional<Consolidation> consolidation(Noeud n, int exercice, int trimestre) {
        return periode(exercice, trimestre).flatMap(p -> consolidations.findByNoeudIdAndPeriodeId(n.getId(), p.getId()));
    }

    private static BigDecimal moins(BigDecimal a, BigDecimal b) {
        if (a == null) return null;
        return b == null ? a : a.subtract(b).max(BigDecimal.ZERO);
    }
}
