package sn.seap.calcul;

import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.commun.ApiException;
import sn.seap.commun.TenantContext;
import sn.seap.parametrage.*;
import sn.seap.resultats.*;
import sn.seap.saisie.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Moteur de calcul : APP, TCB, IEB, avancement prévu et complétude.
 * <p>
 * Règles (conception § 2.5) : aux niveaux supérieurs on additionne montants et poids puis on
 * recalcule les taux ; on ne fait jamais la moyenne de pourcentages.
 * <pre>
 *   APP(feuille)  = Σ Pi × Ai
 *   TCB           = Σ consommé / Σ budget
 *   APPs(parent)  = Σ wi × APPi / Σ wi         (poids stratégiques)
 *   APPb(parent)  = Σ Bi × APPi / Σ Bi         (budgets, pour l'IEB)
 *   IEB           = APPb / TCB
 * </pre>
 * Les valeurs sont cumulées à la fin de chaque période. Le recalcul touche le nœud modifié et
 * ses ancêtres seulement : son coût dépend de la profondeur de l'arbre, pas de sa largeur.
 */
@Service
public class ConsolidationService {
    private static final Logger LOG = LoggerFactory.getLogger(ConsolidationService.class);
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final PhaseNoeudRepository phases;
    private final JalonRepository jalons;
    private final LigneBudgetRepository budgets;
    private final DeclAvancementRepository declAv;
    private final LigneAvancementRepository lignesAv;
    private final DeclDecaissementRepository declDec;
    private final PeriodeRepository periodes;
    private final ConsolidationRepository consolidations;
    private final AlerteService alertes;
    private final ParametreService parametres;
    private final EntityManager em;
    private final sn.seap.gouvernance.GouvernanceService gouvernance;
    private final sn.seap.livrables.LivrableService livrableService;
    private final sn.seap.livrables.LivrableRepository livrables;

    public ConsolidationService(NoeudRepository noeuds, NiveauRepository niveaux, PhaseNoeudRepository phases,
                                JalonRepository jalons, LigneBudgetRepository budgets, DeclAvancementRepository declAv,
                                LigneAvancementRepository lignesAv, DeclDecaissementRepository declDec,
                                PeriodeRepository periodes, ConsolidationRepository consolidations,
                                AlerteService alertes, ParametreService parametres, EntityManager em,
                                sn.seap.gouvernance.GouvernanceService gouvernance,
                                sn.seap.livrables.LivrableService livrableService,
                                sn.seap.livrables.LivrableRepository livrables) {
        this.gouvernance = gouvernance; this.livrableService = livrableService; this.livrables = livrables;
        this.noeuds = noeuds; this.niveaux = niveaux; this.phases = phases; this.jalons = jalons;
        this.budgets = budgets; this.declAv = declAv; this.lignesAv = lignesAv; this.declDec = declDec;
        this.periodes = periodes; this.consolidations = consolidations; this.alertes = alertes;
        this.parametres = parametres; this.em = em;
    }

    /** Recalcule le nœud et ses ancêtres pour la période donnée et les périodes suivantes déjà commencées. */
    @Transactional
    public void recalculer(UUID noeudId, UUID periodeId) {
        verrouiller();
        Noeud n = noeuds.findById(noeudId).orElseThrow(() -> ApiException.introuvable("Nœud"));
        List<Periode> cibles = periodesImpactees(periodeId);
        List<Noeud> chaine = new ArrayList<>();
        chaine.add(n);
        noeuds.findAllById(n.ancetres()).stream()
                .sorted(Comparator.comparingInt(Noeud::getProfondeur).reversed()).forEach(chaine::add);
        Contexte ctx = new Contexte();
        for (Periode p : cibles) {
            Map<UUID, Consolidation> frais = new HashMap<>();
            for (Noeud x : chaine) calculer(x, p, frais, false, ctx);
        }
    }

    /** Recalcul complet d'une organisation pour une période (rejouable, idempotent). */
    @Transactional
    public int recalculerTout(UUID periodeId) {
        verrouiller();
        Periode p = periodes.findById(periodeId).orElseThrow(() -> ApiException.introuvable("Période"));
        Map<UUID, Consolidation> frais = new HashMap<>();
        Contexte ctx = new Contexte();
        for (Noeud r : noeuds.findByParentIdIsNullOrderByCodeAsc()) calculer(r, p, frais, true, ctx);
        return frais.size();
    }

    @Transactional
    public void recalculerToutesPeriodes() {
        LocalDate auj = LocalDate.now();
        for (Periode p : periodes.findAllByOrderByDebutAsc()) if (!p.getDebut().isAfter(auj)) recalculerTout(p.getId());
    }

    private void verrouiller() {
        UUID t = TenantContext.require();
        em.createNativeQuery("select pg_advisory_xact_lock(:k)")
                .setParameter("k", t.getMostSignificantBits() ^ t.getLeastSignificantBits() ^ 0x5EA9L).getSingleResult();
    }

    private List<Periode> periodesImpactees(UUID periodeId) {
        Periode p0 = periodes.findById(periodeId).orElseThrow(() -> ApiException.introuvable("Période"));
        LocalDate auj = LocalDate.now();
        return periodes.findAllByOrderByDebutAsc().stream()
                .filter(p -> !p.getFin().isBefore(p0.getFin()))
                .filter(p -> p.getId().equals(p0.getId()) || !p.getDebut().isAfter(auj))
                .toList();
    }

    /** Données lues une seule fois par recalcul. */
    private final class Contexte {
        final Map<UUID, Boolean> porteSaisie = new HashMap<>();
        final ParametreService.SeuilsIeb seuils = parametres.seuilsIeb();
        final String defConsomme = parametres.texte(ParametresParDefaut.DEF_CONSOMME);
        final boolean budgetInitial = "INITIAL".equals(parametres.texte(ParametresParDefaut.BUDGET_REFERENCE));
        final boolean ponderationBudget = "BUDGETAIRE".equals(parametres.texte(ParametresParDefaut.PONDERATION_PARENT));

        boolean estFeuille(Noeud n) {
            return porteSaisie.computeIfAbsent(n.getNiveauId(),
                    id -> niveaux.findById(id).map(Niveau::isPorteSaisie).orElse(false));
        }
    }

    private Consolidation calculer(Noeud n, Periode p, Map<UUID, Consolidation> frais, boolean force, Contexte ctx) {
        Consolidation c = consolidations.findByNoeudIdAndPeriodeId(n.getId(), p.getId()).orElseGet(() -> {
            Consolidation x = new Consolidation();
            x.setNoeudId(n.getId());
            x.setPeriodeId(p.getId());
            x.setVersionCalcul(0);
            return x;
        });
        if (ctx.estFeuille(n)) calculerFeuille(n, p, c, ctx);
        else calculerParent(n, p, c, frais, force, ctx);
        c.setBandeIeb(Bandes.classer(c.getIeb(), ctx.seuils));
        c.setVersionCalcul(c.getVersionCalcul() + 1);
        c.setCalculeLe(OffsetDateTime.now());
        c = consolidations.save(c);
        frais.put(n.getId(), c);
        alertes.evaluer(n, p, c, ctx.estFeuille(n));
        return c;
    }

    private void calculerFeuille(Noeud n, Periode p, Consolidation c, Contexte ctx) {
        List<PhaseNoeud> ph = phases.findByNoeudIdOrderByRangAsc(n.getId());

        // Avancement physique pondéré : dernière déclaration retenue à la fin de la période.
        BigDecimal app = BigDecimal.ZERO;
        List<DeclAvancement> retenues = declAv.retenuesJusqua(n.getId(), p.getFin(), StatutDeclaration.RETENUS);
        if (!retenues.isEmpty()) {
            Map<UUID, BigDecimal> taux = new HashMap<>();
            lignesAv.findByDeclId(retenues.get(0).getId()).forEach(l -> taux.put(l.getPhaseNoeudId(), l.getTauxAchevement()));
            for (PhaseNoeud x : ph) {
                app = app.add(x.getPoids().multiply(taux.getOrDefault(x.getId(), BigDecimal.ZERO), MC).divide(CENT, MC));
            }
        }
        c.setAppStrategique(r(app));
        c.setAppBudgetaire(r(app));
        c.setAppPrevu(appPrevu(ph, p.getFin()));

        // Budget et consommation cumulée.
        BigDecimal budget = budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId()).stream()
                .map(l -> ctx.budgetInitial ? l.getMontantInitial() : l.getMontantRevise())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        DeclDecaissementRepository.Cumul cu = declDec.cumulJusqua(n.getId(), p.getFin(), StatutDeclaration.RETENUS);
        c.setBudgetReference(budget);
        c.setMontantEngage(cu.getEngage());
        c.setMontantLiquide(cu.getLiquide());
        c.setMontantPaye(cu.getPaye());
        c.setMontantConsomme(switch (ctx.defConsomme) {
            case "ENGAGE" -> cu.getEngage();
            case "LIQUIDE" -> cu.getLiquide();
            default -> cu.getPaye();
        });
        tauxEtIndice(c, c.getAppBudgetaire());

        // Complétude : deux saisies attendues par période (physique et financière).
        boolean av = declAv.findByNoeudIdAndPeriodeIdOrderByVersionDesc(n.getId(), p.getId()).stream()
                .anyMatch(d -> StatutDeclaration.RECUS.contains(d.getStatut()));
        boolean dec = declDec.findByNoeudIdAndPeriodeIdOrderByCreeLeDesc(n.getId(), p.getId()).stream()
                .anyMatch(d -> StatutDeclaration.RECUS.contains(d.getStatut()));
        c.setNbSaisiesAttendues(2);
        c.setNbSaisiesRecues((av ? 1 : 0) + (dec ? 1 : 0));
        c.setCompletudeSaisie(r(BigDecimal.valueOf(c.getNbSaisiesRecues()).multiply(CENT).divide(BigDecimal.valueOf(2), MC)));
        c.setNbEnfants(0);
        c.setNbEnfantsEnAlerte(0);
        gouvernanceEtLivrables(n, p, c, List.of());
    }

    private void calculerParent(Noeud n, Periode p, Consolidation c, Map<UUID, Consolidation> frais,
                                boolean force, Contexte ctx) {
        List<Noeud> enfants = noeuds.findByParentIdOrderByCodeAsc(n.getId());
        BigDecimal sw = BigDecimal.ZERO, swa = BigDecimal.ZERO, swp = BigDecimal.ZERO, swPrevu = BigDecimal.ZERO;
        BigDecimal sb = BigDecimal.ZERO, sba = BigDecimal.ZERO, budgetTotal = BigDecimal.ZERO;
        BigDecimal eng = BigDecimal.ZERO, liq = BigDecimal.ZERO, pay = BigDecimal.ZERO, cons = BigDecimal.ZERO;
        int att = 0, rec = 0, enAlerte = 0;
        List<Map.Entry<BigDecimal, Consolidation>> parEnfant = new ArrayList<>();
        for (Noeud e : enfants) {
            Consolidation ce = frais.get(e.getId());
            if (ce == null && !force) ce = consolidations.findByNoeudIdAndPeriodeId(e.getId(), p.getId()).orElse(null);
            if (ce == null) ce = calculer(e, p, frais, force, ctx);
            parEnfant.add(Map.entry(e.getPoidsStrategique() == null ? BigDecimal.ZERO : e.getPoidsStrategique(), ce));
            BigDecimal w = e.getPoidsStrategique() == null ? BigDecimal.ZERO : e.getPoidsStrategique();
            if (ce.getAppStrategique() != null) {
                sw = sw.add(w);
                swa = swa.add(w.multiply(ce.getAppStrategique(), MC));
            }
            if (ce.getAppPrevu() != null) {
                swPrevu = swPrevu.add(w);
                swp = swp.add(w.multiply(ce.getAppPrevu(), MC));
            }
            if (ce.getAppBudgetaire() != null && ce.getBudgetReference().signum() > 0) {
                sb = sb.add(ce.getBudgetReference());
                sba = sba.add(ce.getBudgetReference().multiply(ce.getAppBudgetaire(), MC));
            }
            budgetTotal = budgetTotal.add(ce.getBudgetReference());
            eng = eng.add(ce.getMontantEngage());
            liq = liq.add(ce.getMontantLiquide());
            pay = pay.add(ce.getMontantPaye());
            cons = cons.add(ce.getMontantConsomme());
            att += ce.getNbSaisiesAttendues();
            rec += ce.getNbSaisiesRecues();
            if (Bandes.enAlerte(ce.getBandeIeb())) enAlerte++;
        }

        BigDecimal appB = sb.signum() > 0 ? r(sba.divide(sb, MC)) : null;
        BigDecimal appS = sw.signum() > 0 ? r(swa.divide(sw, MC)) : null;
        c.setAppBudgetaire(appB);
        c.setAppStrategique(ctx.ponderationBudget ? appB : appS);
        c.setAppPrevu(swPrevu.signum() > 0 ? r(swp.divide(swPrevu, MC)) : null);
        c.setBudgetReference(budgetTotal);
        c.setMontantEngage(eng);
        c.setMontantLiquide(liq);
        c.setMontantPaye(pay);
        c.setMontantConsomme(cons);
        tauxEtIndice(c, appB);
        c.setNbSaisiesAttendues(att);
        c.setNbSaisiesRecues(rec);
        c.setCompletudeSaisie(att > 0 ? r(BigDecimal.valueOf(rec).multiply(CENT).divide(BigDecimal.valueOf(att), MC)) : null);
        c.setNbEnfants(enfants.size());
        c.setNbEnfantsEnAlerte(enAlerte);
        gouvernanceEtLivrables(n, p, c, parEnfant);
    }

    /**
     * Régularité des comités : somme des fenêtres attendues et satisfaites (nœud + descendants), puis taux.
     * Livrables : taux pondéré des livrables propres ; au niveau parent, moyenne pondérée par les poids
     * stratégiques des enfants, les livrables propres formant une composante de poids égal au poids moyen d'un enfant.
     */
    private void gouvernanceEtLivrables(Noeud n, Periode p, Consolidation c, List<Map.Entry<BigDecimal, Consolidation>> enfants) {
        LocalDate auj = LocalDate.now();
        sn.seap.gouvernance.Regularite.Resultat reg = gouvernance.regularite(n.getId(), p);
        int ra = reg.attendues(), rc = reg.conformes();
        c.setRegularitePropre(reg.attendues(), reg.conformes());
        List<sn.seap.livrables.Livrable> propres = livrables.findByNoeudIdOrderByEcheanceAscLibelleAsc(n.getId());
        sn.seap.livrables.LivrableService.Indicateurs ind = livrableService.indicateurs(propres, p.getFin(), auj);
        int nb = ind.nb(), nbv = ind.valides(), nbr = ind.retard();
        BigDecimal sw = BigDecimal.ZERO, swt = BigDecimal.ZERO;
        int avecTaux = 0;
        for (Map.Entry<BigDecimal, Consolidation> e : enfants) {
            Consolidation ce = e.getValue();
            ra += ce.getReunionsAttendues();
            rc += ce.getReunionsConformes();
            nb += ce.getNbLivrables();
            nbv += ce.getNbLivrablesValides();
            nbr += ce.getNbLivrablesRetard();
            if (ce.getTauxLivrables() != null) {
                sw = sw.add(e.getKey());
                swt = swt.add(e.getKey().multiply(ce.getTauxLivrables(), MC));
                avecTaux++;
            }
        }
        if (ind.taux() != null) {
            BigDecimal wPropre = avecTaux > 0 && sw.signum() > 0 ? sw.divide(BigDecimal.valueOf(avecTaux), MC) : BigDecimal.ONE;
            sw = sw.add(wPropre);
            swt = swt.add(wPropre.multiply(ind.taux(), MC));
        }
        c.setReunionsAttendues(ra);
        c.setReunionsConformes(rc);
        c.setTauxRegularite(ra > 0 ? r(BigDecimal.valueOf(rc).multiply(CENT).divide(BigDecimal.valueOf(ra), MC)) : null);
        c.setTauxLivrables(sw.signum() > 0 ? r(swt.divide(sw, MC)) : null);
        c.setNbLivrables(nb);
        c.setNbLivrablesValides(nbv);
        c.setNbLivrablesRetard(nbr);
        c.setLivrablesRetardPropres(ind.retard());
        LocalDate ref = p.getFin().isBefore(auj) ? p.getFin() : auj;
        c.setLivrablesBloquants(propres.stream().anyMatch(l -> l.isConditionnePaiement() && l.enRetardAu(ref)));
    }

    /** TCB = consommé / budget ; IEB = APP / TCB, non applicable si rien n'est consommé. */
    private static void tauxEtIndice(Consolidation c, BigDecimal app) {
        BigDecimal tcb = c.getBudgetReference().signum() > 0
                ? r(c.getMontantConsomme().multiply(CENT).divide(c.getBudgetReference(), MC)) : null;
        c.setTcb(tcb);
        c.setIeb(tcb != null && tcb.signum() > 0 && app != null ? app.divide(tcb, MC).setScale(4, RoundingMode.HALF_UP) : null);
    }

    /** Avancement prévu à une date : jalons datés franchis, sinon progression linéaire entre les dates de phase. */
    BigDecimal appPrevu(List<PhaseNoeud> ph, LocalDate date) {
        boolean auMoinsUneDate = false;
        BigDecimal total = BigDecimal.ZERO;
        for (PhaseNoeud x : ph) {
            BigDecimal frac = null;
            List<Jalon> js = jalons.findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(x.getId());
            if (!js.isEmpty() && js.stream().allMatch(j -> j.getDatePrevue() != null)) {
                frac = js.stream().filter(j -> !j.getDatePrevue().isAfter(date))
                        .map(Jalon::getPoidsDansPhase).reduce(BigDecimal.ZERO, BigDecimal::add).divide(CENT, MC);
            } else if (x.getDebutPrevu() != null && x.getFinPrevue() != null) {
                if (!date.isAfter(x.getDebutPrevu())) frac = BigDecimal.ZERO;
                else if (!date.isBefore(x.getFinPrevue())) frac = BigDecimal.ONE;
                else {
                    long tot = Math.max(1, ChronoUnit.DAYS.between(x.getDebutPrevu(), x.getFinPrevue()));
                    frac = BigDecimal.valueOf(ChronoUnit.DAYS.between(x.getDebutPrevu(), date)).divide(BigDecimal.valueOf(tot), MC);
                }
            }
            if (frac != null) {
                auMoinsUneDate = true;
                total = total.add(x.getPoids().multiply(frac, MC));
            }
        }
        return auMoinsUneDate ? r(total) : null;
    }

    private static BigDecimal r(BigDecimal v) { return v == null ? null : v.setScale(4, RoundingMode.HALF_UP); }
}
