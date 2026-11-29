package sn.seap.calcul;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.acces.PerimetreService;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.parametrage.*;
import sn.seap.resultats.*;
import sn.seap.resultats.Vues.*;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Tableaux de bord : lecture exclusive des consolidations précalculées, filtrées sur le périmètre.
 * Le portefeuille d'un utilisateur affecté à plusieurs nœuds est agrégé à la volée à partir des
 * lignes déjà consolidées (quelques lignes, jamais les saisies brutes).
 */
@Service
public class TableauBordService {
    private static final MathContext MC = MathContext.DECIMAL64;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final NoeudService noeudService;
    private final NoeudRepository noeuds;
    private final NiveauRepository niveaux;
    private final ConsolidationRepository consolidations;
    private final AlerteRepository alertes;
    private final PeriodeRepository periodes;
    private final PerimetreService perimetre;
    private final ParametreService parametres;
    private final AuditService audit;

    public TableauBordService(NoeudService noeudService, NoeudRepository noeuds, NiveauRepository niveaux,
                              ConsolidationRepository consolidations, AlerteRepository alertes, PeriodeRepository periodes,
                              PerimetreService perimetre, ParametreService parametres, AuditService audit) {
        this.noeudService = noeudService; this.noeuds = noeuds; this.niveaux = niveaux; this.consolidations = consolidations;
        this.alertes = alertes; this.periodes = periodes; this.perimetre = perimetre; this.parametres = parametres; this.audit = audit;
    }

    public record Synthese(String titre, String niveau, UUID noeudId, UUID periodeId, String periode, ConsoVue conso,
                           List<NoeudVue> elements, List<AlerteVue> alertes, List<PointHistorique> historique,
                           ParametreService.SeuilsIeb seuils) {}

    public record AlerteVue(UUID id, UUID noeudId, String noeud, String gravite, String code, String message, String statut,
                            String commentaire, OffsetDateTime creeLe) {}

    public record PointCorrelation(UUID noeudId, String code, String libelle, BigDecimal app, BigDecimal tcb, BigDecimal ieb,
                                   String bande, BigDecimal budget) {}

    @Transactional(readOnly = true)
    public Synthese synthese(UUID noeudId, UUID periodeId) {
        UUID per = noeudService.periodeOuCourante(periodeId);
        Periode p = periodes.findById(per).orElseThrow();
        ParametreService.SeuilsIeb seuils = parametres.seuilsIeb();
        if (noeudId != null) {
            Noeud n = noeudService.charger(noeudId);
            perimetre.exiger(n, Permission.LIRE);
            NoeudVue v = noeudService.vues(List.of(n), per).get(0);
            return new Synthese(n.getCode() + " · " + n.getLibelle(), v.niveau(), n.getId(), per, p.getLibelle(), v.conso(),
                    noeudService.vues(noeuds.findByParentIdOrderByCodeAsc(n.getId()), per), alertes(List.of(n), per),
                    noeudService.historique(n.getId()), seuils);
        }
        List<NoeudVue> racines = noeudService.racines(per);
        List<Noeud> rn = noeuds.findAllById(racines.stream().map(NoeudVue::id).toList());
        if (racines.size() == 1) {
            NoeudVue r = racines.get(0);
            return new Synthese(r.code() + " · " + r.libelle(), r.niveau(), r.id(), per, p.getLibelle(), r.conso(),
                    noeudService.vues(noeuds.findByParentIdOrderByCodeAsc(r.id()), per), alertes(rn, per),
                    noeudService.historique(r.id()), seuils);
        }
        // Portefeuille : agrégation des racines du périmètre
        List<PointHistorique> hist = new ArrayList<>();
        LocalDate auj = LocalDate.now();
        for (Periode x : periodes.findAllByOrderByDebutAsc()) {
            if (x.getDebut().isAfter(auj)) continue;
            List<Consolidation> cs = consolidations.findByPeriodeIdAndNoeudIdIn(x.getId(), rn.stream().map(Noeud::getId).toList());
            Consolidation a = agreger(rn, cs, seuils);
            hist.add(new PointHistorique(x.getId(), x.getLibelle(), x.getFin(), a.getAppStrategique(), a.getAppPrevu(), a.getTcb(),
                    a.getIeb(), a.getBandeIeb(), a.getMontantConsomme(), a.getTauxRegularite(), a.getTauxLivrables()));
        }
        Consolidation agr = agreger(rn, consolidations.findByPeriodeIdAndNoeudIdIn(per, rn.stream().map(Noeud::getId).toList()), seuils);
        return new Synthese("Portefeuille", "Portefeuille", null, per, p.getLibelle(), ConsoVue.de(agr), racines, alertes(rn, per), hist, seuils);
    }

    /** Agrégation des racines selon les mêmes règles que le moteur (jamais de moyenne de taux). */
    static Consolidation agreger(List<Noeud> rn, List<Consolidation> cs, ParametreService.SeuilsIeb seuils) {
        Map<UUID, Consolidation> m = cs.stream().collect(Collectors.toMap(Consolidation::getNoeudId, Function.identity()));
        BigDecimal sw = BigDecimal.ZERO, swa = BigDecimal.ZERO, swp = BigDecimal.ZERO, swpv = BigDecimal.ZERO;
        BigDecimal sb = BigDecimal.ZERO, sba = BigDecimal.ZERO, bud = BigDecimal.ZERO;
        BigDecimal eng = BigDecimal.ZERO, liq = BigDecimal.ZERO, pay = BigDecimal.ZERO, cons = BigDecimal.ZERO;
        int att = 0, rec = 0, enAlerte = 0, reuAtt = 0, reuConf = 0, nbL = 0, nbLv = 0, nbLr = 0;
        BigDecimal swl = BigDecimal.ZERO, swlt = BigDecimal.ZERO;
        for (Noeud n : rn) {
            Consolidation c = m.get(n.getId());
            if (c == null) continue;
            BigDecimal w = n.getPoidsStrategique();
            reuAtt += c.getReunionsAttendues(); reuConf += c.getReunionsConformes();
            nbL += c.getNbLivrables(); nbLv += c.getNbLivrablesValides(); nbLr += c.getNbLivrablesRetard();
            if (c.getTauxLivrables() != null) { swl = swl.add(w); swlt = swlt.add(w.multiply(c.getTauxLivrables(), MC)); }
            if (c.getAppStrategique() != null) { sw = sw.add(w); swa = swa.add(w.multiply(c.getAppStrategique(), MC)); }
            if (c.getAppPrevu() != null) { swpv = swpv.add(w); swp = swp.add(w.multiply(c.getAppPrevu(), MC)); }
            if (c.getAppBudgetaire() != null && c.getBudgetReference().signum() > 0) {
                sb = sb.add(c.getBudgetReference());
                sba = sba.add(c.getBudgetReference().multiply(c.getAppBudgetaire(), MC));
            }
            bud = bud.add(c.getBudgetReference());
            eng = eng.add(c.getMontantEngage()); liq = liq.add(c.getMontantLiquide());
            pay = pay.add(c.getMontantPaye()); cons = cons.add(c.getMontantConsomme());
            att += c.getNbSaisiesAttendues(); rec += c.getNbSaisiesRecues();
            if (Bandes.enAlerte(c.getBandeIeb())) enAlerte++;
        }
        Consolidation a = new Consolidation();
        a.setAppStrategique(sw.signum() > 0 ? swa.divide(sw, MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setAppBudgetaire(sb.signum() > 0 ? sba.divide(sb, MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setAppPrevu(swpv.signum() > 0 ? swp.divide(swpv, MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setBudgetReference(bud);
        a.setMontantEngage(eng); a.setMontantLiquide(liq); a.setMontantPaye(pay); a.setMontantConsomme(cons);
        a.setTcb(bud.signum() > 0 ? cons.multiply(CENT).divide(bud, MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setIeb(a.getTcb() != null && a.getTcb().signum() > 0 && a.getAppBudgetaire() != null
                ? a.getAppBudgetaire().divide(a.getTcb(), MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setBandeIeb(Bandes.classer(a.getIeb(), seuils));
        a.setNbSaisiesAttendues(att);
        a.setNbSaisiesRecues(rec);
        a.setCompletudeSaisie(att > 0 ? BigDecimal.valueOf(rec).multiply(CENT).divide(BigDecimal.valueOf(att), MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setNbEnfants(rn.size());
        a.setNbEnfantsEnAlerte(enAlerte);
        // Gouvernance : somme des numérateurs et dénominateurs ; livrables : moyenne pondérée par les poids stratégiques
        a.setReunionsAttendues(reuAtt);
        a.setReunionsConformes(reuConf);
        a.setTauxRegularite(reuAtt > 0 ? BigDecimal.valueOf(reuConf).multiply(CENT).divide(BigDecimal.valueOf(reuAtt), MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setTauxLivrables(swl.signum() > 0 ? swlt.divide(swl, MC).setScale(4, RoundingMode.HALF_UP) : null);
        a.setNbLivrables(nbL); a.setNbLivrablesValides(nbLv); a.setNbLivrablesRetard(nbLr);
        a.setCalculeLe(cs.stream().map(Consolidation::getCalculeLe).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null));
        return a;
    }

    /** Alertes ouvertes des nœuds donnés et de leurs descendants. */
    List<AlerteVue> alertes(List<Noeud> racines, UUID periodeId) {
        Map<UUID, Noeud> sousArbre = new HashMap<>();
        for (Noeud r : racines) noeuds.findByCheminStartingWithOrderByCheminAsc(r.getChemin()).forEach(n -> sousArbre.put(n.getId(), n));
        if (sousArbre.isEmpty()) return List.of();
        List<String> ordre = List.of("CRITIQUE", "VIGILANCE", "A_VERIFIER");
        return alertes.findByPeriodeIdAndNoeudIdInAndStatutIn(periodeId, sousArbre.keySet(), List.of("OUVERTE", "PRISE_EN_CHARGE")).stream()
                .map(a -> {
                    Noeud n = sousArbre.get(a.getNoeudId());
                    return new AlerteVue(a.getId(), a.getNoeudId(), n.getCode() + " · " + n.getLibelle(), a.getGravite(), a.getCodeRegle(),
                            a.getMessage(), a.getStatut(), a.getCommentaire(), a.getCreeLe());
                })
                .sorted(Comparator.comparingInt((AlerteVue a) -> ordre.indexOf(a.gravite())).thenComparing(AlerteVue::noeud))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AlerteVue> alertesPerimetre(UUID periodeId) {
        UUID per = noeudService.periodeOuCourante(periodeId);
        List<NoeudVue> racines = noeudService.racines(per);
        return alertes(noeuds.findAllById(racines.stream().map(NoeudVue::id).toList()), per);
    }

    @Transactional
    public void traiterAlerte(UUID id, String statut, String commentaire) {
        Alerte a = alertes.findById(id).orElseThrow(() -> ApiException.introuvable("Alerte"));
        Noeud n = noeudService.charger(a.getNoeudId());
        if (!perimetre.peut(n, Permission.LIRE_SAISIES)) throw ApiException.interdit("Vous ne pouvez pas traiter cette alerte");
        if (!List.of("OUVERTE", "PRISE_EN_CHARGE", "CLOSE").contains(statut)) throw ApiException.invalide("Statut inconnu");
        a.setStatut(statut);
        a.setCommentaire(commentaire);
        alertes.save(a);
        audit.tracer("ALERTE_" + statut, "ALERTE", id, n.getCode() + " " + a.getCodeRegle() + (commentaire == null ? "" : " ; " + commentaire));
    }

    /** Nuage APP / TCB des nœuds de saisie du périmètre (contrôleur S&E). */
    @Transactional(readOnly = true)
    public List<PointCorrelation> correlation(UUID periodeId) {
        UUID per = noeudService.periodeOuCourante(periodeId);
        Set<UUID> niveauxSaisie = niveaux.findAll().stream().filter(Niveau::isPorteSaisie).map(Niveau::getId).collect(Collectors.toSet());
        Map<UUID, Noeud> feuilles = new LinkedHashMap<>();
        for (NoeudVue r : noeudService.racines(per)) {
            Noeud rn = noeudService.charger(r.id());
            if (!perimetre.peut(rn, Permission.LIRE)) continue;
            for (Noeud n : noeuds.findByCheminStartingWithOrderByCheminAsc(rn.getChemin()))
                if (niveauxSaisie.contains(n.getNiveauId())) feuilles.put(n.getId(), n);
        }
        if (feuilles.isEmpty()) return List.of();
        return consolidations.findByPeriodeIdAndNoeudIdIn(per, feuilles.keySet()).stream().map(c -> {
            Noeud n = feuilles.get(c.getNoeudId());
            return new PointCorrelation(n.getId(), n.getCode(), n.getLibelle(), c.getAppBudgetaire(), c.getTcb(), c.getIeb(),
                    c.getBandeIeb(), c.getBudgetReference());
        }).sorted(Comparator.comparing(PointCorrelation::code)).toList();
    }
}
