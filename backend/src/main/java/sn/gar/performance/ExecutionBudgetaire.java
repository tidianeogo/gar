package sn.gar.performance;

import org.springframework.stereotype.Component;
import sn.gar.calcul.Consolidation;
import sn.gar.calcul.ConsolidationRepository;
import sn.gar.parametrage.Periode;
import sn.gar.parametrage.PeriodeRepository;
import sn.gar.resultats.LigneBudget;
import sn.gar.resultats.LigneBudgetRepository;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.util.*;

/**
 * Crédits et exécution d'une action, lus et jamais ressaisis (PERF-05, PERF-12) :
 * <ul>
 *   <li>crédits de l'exercice : lignes budgétaires de l'action et de ses activités
 *       (montant initial = crédit LFI, montant révisé = crédits ouverts) ;</li>
 *   <li>exécution cumulée depuis le début de l'exercice : consolidations des déclarations de décaissement
 *       validées (engagé = AE engagées, liquidé / payé = CP, consommé selon le paramètre « def_consomme »)
 *       et avancement physique pondéré (APP) de l'action.</li>
 * </ul>
 */
@Component
public class ExecutionBudgetaire {
    private final NoeudRepository noeuds;
    private final LigneBudgetRepository budgets;
    private final PeriodeRepository periodes;
    private final ConsolidationRepository consolidations;

    public ExecutionBudgetaire(NoeudRepository noeuds, LigneBudgetRepository budgets, PeriodeRepository periodes,
                               ConsolidationRepository consolidations) {
        this.noeuds = noeuds;
        this.budgets = budgets;
        this.periodes = periodes;
        this.consolidations = consolidations;
    }

    public record Credits(int exercice, BigDecimal lfi, BigDecimal ouverts) {}

    public record Execution(int trimestre, boolean disponible, BigDecimal aeEngagees, BigDecimal cpLiquides,
                            BigDecimal cpPayes, BigDecimal consomme, BigDecimal app) {}

    /** Crédits de l'action (et de ses activités) pour chacun des exercices demandés. */
    public Map<Integer, Credits> credits(Noeud action, Collection<Integer> exercices) {
        Map<Integer, BigDecimal[]> m = new TreeMap<>();
        for (Integer e : exercices) m.put(e, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        for (Noeud n : noeuds.findByCheminStartingWithOrderByCheminAsc(action.getChemin())) {
            for (LigneBudget l : budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId())) {
                BigDecimal[] v = m.get(l.getExercice());
                if (v == null) continue;
                v[0] = v[0].add(l.getMontantInitial());
                v[1] = v[1].add(l.getMontantRevise());
            }
        }
        Map<Integer, Credits> res = new TreeMap<>();
        m.forEach((e, v) -> res.put(e, new Credits(e, v[0], v[1])));
        return res;
    }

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
