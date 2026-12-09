package sn.gar.credits;

import org.springframework.stereotype.Component;
import sn.gar.resultats.LigneBudget;
import sn.gar.resultats.LigneBudgetRepository;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** Crédits lus dans les lignes budgétaires de GAR (nœud et descendance) : AE et CP, initiaux = LFI, révisés = ouverts. */
@Component
public class SourceCreditsLocale implements SourceCredits {
    private final NoeudRepository noeuds;
    private final LigneBudgetRepository budgets;

    public SourceCreditsLocale(NoeudRepository noeuds, LigneBudgetRepository budgets) {
        this.noeuds = noeuds;
        this.budgets = budgets;
    }

    @Override
    public Map<Integer, Credits> credits(Noeud noeud, Collection<Integer> exercices) {
        Map<Integer, BigDecimal[]> m = new TreeMap<>();
        for (Integer e : exercices) m.put(e, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
        for (Noeud n : noeuds.findByCheminStartingWithOrderByCheminAsc(noeud.getChemin())) {
            for (LigneBudget l : budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId())) {
                BigDecimal[] v = m.get(l.getExercice());
                if (v == null) continue;
                v[0] = v[0].add(l.getAeInitial());
                v[1] = v[1].add(l.getMontantInitial());
                v[2] = v[2].add(l.getAeRevise());
                v[3] = v[3].add(l.getMontantRevise());
            }
        }
        Map<Integer, Credits> res = new TreeMap<>();
        m.forEach((e, v) -> res.put(e, new Credits(e, v[0], v[1], v[2], v[3])));
        return res;
    }

    @Override
    public String libelle() { return "lignes budgétaires GAR"; }
}
