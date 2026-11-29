package sn.seap.calcul;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.parametrage.ParametreService;
import sn.seap.parametrage.ParametresParDefaut;
import sn.seap.parametrage.Periode;
import sn.seap.parametrage.PeriodeRepository;
import sn.seap.resultats.Noeud;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Contrôles de cohérence entre les deux saisies (conception § 2.6), appliqués à chaque recalcul.
 * Une alerte dont la condition disparaît est close automatiquement.
 */
@Service
public class AlerteService {
    public static final String IEB_HORS_BANDE = "IEB_HORS_BANDE";
    public static final String DECAISSEMENT_SANS_PROGRESSION = "DECAISSEMENT_SANS_PROGRESSION";
    public static final String PROGRESSION_SANS_DECAISSEMENT = "PROGRESSION_SANS_DECAISSEMENT";
    public static final String ECART_PLANNING = "ECART_PLANNING";
    public static final String SAISIE_MANQUANTE = "SAISIE_MANQUANTE";
    public static final String GOUVERNANCE_IRREGULIERE = "GOUVERNANCE_IRREGULIERE";
    public static final String LIVRABLE_EN_RETARD = "LIVRABLE_EN_RETARD";

    private final AlerteRepository repo;
    private final ConsolidationRepository consolidations;
    private final PeriodeRepository periodes;
    private final ParametreService parametres;

    public AlerteService(AlerteRepository repo, ConsolidationRepository consolidations,
                         PeriodeRepository periodes, ParametreService parametres) {
        this.repo = repo;
        this.consolidations = consolidations;
        this.periodes = periodes;
        this.parametres = parametres;
    }

    @Transactional
    public void evaluer(Noeud n, Periode p, Consolidation c, boolean feuille) {
        Map<String, String[]> actives = new LinkedHashMap<>();   // code -> {gravité, message}

        String bande = c.getBandeIeb();
        if (Bandes.CRITIQUE.equals(bande))
            actives.put(IEB_HORS_BANDE, new String[]{"CRITIQUE", "IEB " + fmt(c.getIeb()) + " : dépenses nettement supérieures à l'avancement (APP " + pct(c.getAppBudgetaire()) + ", TCB " + pct(c.getTcb()) + ")"});
        else if (Bandes.VIGILANCE.equals(bande))
            actives.put(IEB_HORS_BANDE, new String[]{"VIGILANCE", "IEB " + fmt(c.getIeb()) + " : légère surconsommation budgétaire"});
        else if (Bandes.A_VERIFIER.equals(bande))
            actives.put(IEB_HORS_BANDE, new String[]{"A_VERIFIER", "IEB " + fmt(c.getIeb()) + " : avancement supérieur aux dépenses, possible retard de paiement ou de saisie financière"});

        BigDecimal seuilEcart = parametres.nombre(ParametresParDefaut.SEUIL_ECART_PLANNING);
        if (c.getAppPrevu() != null && c.getAppStrategique() != null
                && c.getAppPrevu().subtract(c.getAppStrategique()).compareTo(seuilEcart) > 0)
            actives.put(ECART_PLANNING, new String[]{"VIGILANCE", "Retard sur le planning : réalisé " + pct(c.getAppStrategique()) + " pour " + pct(c.getAppPrevu()) + " prévu"});

        // Gouvernance : régularité des comités propres au nœud sous le seuil paramétré
        // (le taux consolidé reste affiché aux niveaux supérieurs ; l'alerte n'est levée qu'une fois, là où siège le comité)
        if (c.getReunionsAttenduesPropres() > 0) {
            BigDecimal seuil = parametres.nombre(ParametresParDefaut.SEUIL_REGULARITE);
            BigDecimal taux = BigDecimal.valueOf(c.getReunionsConformesPropres()).multiply(BigDecimal.valueOf(100))
                    .divide(BigDecimal.valueOf(c.getReunionsAttenduesPropres()), java.math.MathContext.DECIMAL64);
            String detail = "Régularité des comités " + pct(taux) + " (" + c.getReunionsConformesPropres() + " réunion(s) conforme(s) sur "
                    + c.getReunionsAttenduesPropres() + " attendue(s))";
            if (taux.compareTo(seuil.divide(BigDecimal.valueOf(2))) < 0)
                actives.put(GOUVERNANCE_IRREGULIERE, new String[]{"CRITIQUE", detail + " : instances de gouvernance défaillantes"});
            else if (taux.compareTo(seuil) < 0)
                actives.put(GOUVERNANCE_IRREGULIERE, new String[]{"VIGILANCE", detail + " sous le seuil de " + pct(seuil)});
        }
        // Livrables propres en retard ; s'ils conditionnent les paiements, ceux-ci sont bloqués
        if (c.getLivrablesRetardPropres() > 0)
            actives.put(LIVRABLE_EN_RETARD, new String[]{c.isLivrablesBloquants() ? "CRITIQUE" : "VIGILANCE",
                    c.getLivrablesRetardPropres() + " livrable(s) échu(s) non validé(s)"
                            + (c.isLivrablesBloquants() ? " : paiements bloqués tant qu'ils ne sont pas validés" : "")});

        if (feuille) {
            List<Consolidation> prec = precedentes(n, p, 2);
            Consolidation p1 = prec.size() > 0 ? prec.get(0) : null;
            Consolidation p2 = prec.size() > 1 ? prec.get(1) : null;
            if (p1 != null && p2 != null
                    && c.getMontantConsomme().compareTo(p1.getMontantConsomme()) > 0
                    && p1.getMontantConsomme().compareTo(p2.getMontantConsomme()) > 0
                    && eq(c.getAppStrategique(), p2.getAppStrategique()))
                actives.put(DECAISSEMENT_SANS_PROGRESSION, new String[]{"CRITIQUE", "Décaissements sans progression physique depuis deux périodes"});
            BigDecimal appAvant = p1 == null ? BigDecimal.ZERO : nz(p1.getAppStrategique());
            if (nz(c.getAppStrategique()).compareTo(appAvant) > 0 && c.getMontantConsomme().signum() == 0
                    && nz(c.getAppStrategique()).compareTo(BigDecimal.valueOf(15)) > 0)
                actives.put(PROGRESSION_SANS_DECAISSEMENT, new String[]{"A_VERIFIER", "Avancement " + pct(c.getAppStrategique()) + " sans aucun décaissement saisi"});
            if (c.getNbSaisiesRecues() < c.getNbSaisiesAttendues() && p.getLimiteSaisie().isBefore(LocalDate.now()))
                actives.put(SAISIE_MANQUANTE, new String[]{"VIGILANCE", "Saisie manquante à la date limite (" + c.getNbSaisiesRecues() + " sur " + c.getNbSaisiesAttendues() + ")"});
        }

        Map<String, Alerte> existantes = new HashMap<>();
        repo.findByNoeudIdAndPeriodeId(n.getId(), p.getId()).forEach(a -> existantes.put(a.getCodeRegle(), a));
        for (Map.Entry<String, String[]> e : actives.entrySet()) {
            Alerte a = existantes.remove(e.getKey());
            if (a == null) {
                a = new Alerte();
                a.setNoeudId(n.getId());
                a.setPeriodeId(p.getId());
                a.setCodeRegle(e.getKey());
            } else if ("CLOSE".equals(a.getStatut())) {
                a.setStatut("OUVERTE");
            }
            a.setGravite(e.getValue()[0]);
            a.setMessage(e.getValue()[1]);
            repo.save(a);
        }
        for (Alerte a : existantes.values()) {
            if (!"CLOSE".equals(a.getStatut())) {
                a.setStatut("CLOSE");
                a.setCommentaire("Condition levée au recalcul");
                repo.save(a);
            }
        }
    }

    private List<Consolidation> precedentes(Noeud n, Periode p, int nb) {
        List<Periode> avant = periodes.findAllByOrderByDebutAsc().stream()
                .filter(x -> x.getFin().isBefore(p.getFin()))
                .sorted(Comparator.comparing(Periode::getFin).reversed()).limit(nb).toList();
        List<Consolidation> res = new ArrayList<>();
        for (Periode x : avant) consolidations.findByNoeudIdAndPeriodeId(n.getId(), x.getId()).ifPresent(res::add);
        return res;
    }

    private static boolean eq(BigDecimal a, BigDecimal b) { return nz(a).compareTo(nz(b)) == 0; }
    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    private static String fmt(BigDecimal v) { return v == null ? "n.a." : v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ','); }
    private static String pct(BigDecimal v) { return v == null ? "n.a." : v.setScale(1, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " %"; }
}
