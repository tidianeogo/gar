package sn.gar.demo;

import org.springframework.stereotype.Component;
import sn.gar.acces.Utilisateur;
import sn.gar.acces.UtilisateurRepository;
import sn.gar.parametrage.Parametre;
import sn.gar.parametrage.ParametreRepository;
import sn.gar.parametrage.ParametresParDefaut;
import sn.gar.performance.*;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

import static sn.gar.performance.HabilitationsPerf.*;

/**
 * Jeu de démonstration du cadre de performance : référentiel (objectifs, résultats attendus, indicateurs pondérés),
 * CMR de la campagne précédente verrouillé (Objectif PAP de l'exercice), CMR de la campagne en cours en saisie,
 * suivi trimestriel de l'exercice jusqu'à la version V3. Toutes les données sont fictives.
 */
@Component
public class DemoPerformance {
    private final NoeudRepository noeuds;
    private final UtilisateurRepository utilisateurs;
    private final ObjectifPerfRepository objectifs;
    private final ActionObjectifRepository rattachements;
    private final ResultatAttenduRepository resultats;
    private final IndicateurRepository indicateurs;
    private final CampagneCmrRepository campagnes;
    private final CibleRepository cibles;
    private final ComplementIndicateurRepository complements;
    private final VersionSuiviRepository versions;
    private final SuiviIndicateurRepository suivis;
    private final PrevisionBudgetRepository previsions;
    private final EtatSaisiePerfRepository etats;
    private final ExecutionBudgetaire execution;
    private final ParametreRepository parametres;
    private final sn.gar.parametrage.ParametreService parametreService;

    /** Code ministère fictif de la démonstration (codification OG-<ministère>-nn). */
    public static final String CODE_MINISTERE = "27";

    private int an;

    public DemoPerformance(NoeudRepository noeuds, UtilisateurRepository utilisateurs, ObjectifPerfRepository objectifs,
                           ActionObjectifRepository rattachements, ResultatAttenduRepository resultats,
                           IndicateurRepository indicateurs, CampagneCmrRepository campagnes, CibleRepository cibles,
                           ComplementIndicateurRepository complements, VersionSuiviRepository versions,
                           SuiviIndicateurRepository suivis, PrevisionBudgetRepository previsions,
                           EtatSaisiePerfRepository etats, ExecutionBudgetaire execution, ParametreRepository parametres,
                           sn.gar.parametrage.ParametreService parametreService) {
        this.noeuds = noeuds; this.utilisateurs = utilisateurs; this.objectifs = objectifs; this.rattachements = rattachements;
        this.resultats = resultats; this.indicateurs = indicateurs; this.campagnes = campagnes; this.cibles = cibles;
        this.complements = complements; this.versions = versions; this.suivis = suivis; this.previsions = previsions;
        this.etats = etats; this.execution = execution; this.parametres = parametres;
        this.parametreService = parametreService;
    }

    public boolean present() { return objectifs.count() > 0; }

    private record Ind(String libelle, String format, String unite, String sens, String periodicite, double poids,
                       double ref, double pap, double[] prevus, double[] realises, double n1, double n2, double n3) {}

    /** À appeler dans une transaction, dans le contexte de l'organisation de démonstration. */
    public void peupler() {
        an = LocalDate.now().getYear();
        UUID rprog = u("rprog"), cprog = u("cprog"), raction = u("raction"), cep = u("cep");
        Parametre pm = parametres.findByCle(ParametresParDefaut.CODE_MINISTERE).orElseGet(Parametre::new);
        pm.setCle(ParametresParDefaut.CODE_MINISTERE);
        pm.setValeur("\"" + CODE_MINISTERE + "\"");
        pm.setModifiePar("demo");
        parametres.save(pm);
        parametreService.invaliderCache();

        // ---------------------------------------------------------------- objectifs (généraux saisis par la CEP, rattachés au PND)
        String og = "OG-" + CODE_MINISTERE + "-";
        ObjectifPerf og1 = objectif(og + "01", "GENERAL", "Faire du numérique un levier de croissance inclusive et de modernisation de l'État", null, null, cep);
        og1.setAxePnd("PND-2025-AX1");
        ObjectifPerf og2 = objectif(og + "02", "GENERAL", "Renforcer la gouvernance et le capital humain du secteur numérique", null, null, cep);
        og2.setAxePnd("PND-2025-AX3");
        objectifs.save(og1);
        objectifs.save(og2);
        Noeud p1 = n("1"), p2 = n("2");
        ObjectifPerf os11 = objectif("OS-1-01", "SPECIFIQUE", "Étendre la couverture et la qualité des infrastructures numériques", p1, og1, rprog);
        ObjectifPerf os12 = objectif("OS-1-02", "SPECIFIQUE", "Développer les services publics en ligne et les compétences numériques", p1, og1, rprog);
        ObjectifPerf os21 = objectif("OS-2-01", "SPECIFIQUE", "Moderniser le cadre juridique et le pilotage du secteur", p2, og2, cep);
        rattacher("1.1", os11); rattacher("1.2", os11); rattacher("1.3", os12); rattacher("1.4", os12);
        rattacher("2.1", os21); rattacher("2.2", os21);

        // ---------------------------------------------------------------- résultats attendus et indicateurs
        // prevus / realises : cumuls T1 à T4 (réalisés connus jusqu'à T3)
        Map<String, List<Indicateur>> parAction = new LinkedHashMap<>();
        parAction.put("1.1", resultat("1.1", "Le territoire est mieux couvert par le haut débit", raction, List.of(
                new Ind("Taux de couverture de la population en haut débit mobile", "POURCENTAGE", "%", "HAUSSE", "TRIMESTRIELLE", 2,
                        78, 84, new double[]{79, 80.5, 82, 84}, new double[]{79.2, 80.1, 81.0, 0}, 87, 90, 93),
                new Ind("Kilomètres de fibre optique régionale posés", "NOMBRE", "km", "HAUSSE", "TRIMESTRIELLE", 1,
                        0, 600, new double[]{60, 200, 380, 600}, new double[]{55, 210, 390, 0}, 900, 1200, 1500))));
        parAction.put("1.2", resultat("1.2", "Les administrations disposent d'infrastructures numériques fiables", raction, List.of(
                new Ind("Nombre de sites administratifs raccordés à l'intranet", "NOMBRE", "sites", "HAUSSE", "TRIMESTRIELLE", 2,
                        0, 12, new double[]{0, 2, 8, 12}, new double[]{0, 2, 5, 0}, 24, 36, 48),
                new Ind("Taux de disponibilité du centre de données gouvernemental", "POURCENTAGE", "%", "HAUSSE", "SEMESTRIELLE", 1,
                        97, 99, new double[]{0, 98, 0, 99}, new double[]{0, 98.4, 0, 0}, 99.5, 99.7, 99.9))));
        parAction.put("1.3", resultat("1.3", "Les usagers accomplissent leurs démarches en ligne", null, List.of(
                new Ind("Nombre de démarches administratives dématérialisées", "NOMBRE", "démarches", "HAUSSE", "TRIMESTRIELLE", 1,
                        35, 80, new double[]{45, 55, 65, 80}, new double[]{44, 58, 66, 0}, 120, 160, 200))));
        parAction.put("1.4", resultat("1.4", "Les agents publics maîtrisent les outils numériques", null, List.of(
                new Ind("Nombre d'agents publics formés aux outils numériques", "NOMBRE", "agents", "HAUSSE", "TRIMESTRIELLE", 1,
                        1200, 5000, new double[]{1000, 2200, 3500, 5000}, new double[]{800, 1100, 1300, 0}, 8000, 11000, 14000))));
        parAction.put("2.1", resultat("2.1", "Le cadre juridique du numérique est modernisé", null, List.of(
                new Ind("Date d'adoption de la loi sur les données personnelles", "DATE", null, "BAISSE", "TRIMESTRIELLE", 1,
                        0, an * 10000 + 1231, new double[]{0, 0, 0, an * 10000 + 1231}, new double[]{0, 0, 0, 0}, 0, 0, 0))));
        parAction.put("2.2", resultat("2.2", "Le secteur est piloté par les résultats", null, List.of(
                new Ind("Délai moyen de production des rapports de performance", "NOMBRE", "jours", "BAISSE", "TRIMESTRIELLE", 1,
                        45, 30, new double[]{40, 36, 33, 30}, new double[]{42, 35, 31, 0}, 25, 20, 15))));

        // ---------------------------------------------------------------- CMR de la campagne N-1 (verrouillé, Objectif PAP de N)
        campagne(an - 1, "VERSION_LFI");
        campagne(an, "VERSION_INITIALE");
        parAction.forEach((code, inds) -> {
            Noeud a = n(code);
            etat(WorkflowSaisiePerf.CIBLES, a, an - 1, -1, VALIDE, raction, cprog);   // validées par le CPROG
            etat(WorkflowSaisiePerf.COMPLEMENTS, a, an - 1, -1, VALIDE, raction, cprog);
        });

        // ---------------------------------------------------------------- campagne N : saisie en cours sur le programme 1
        // 1.1 : cibles arrêtées par le RPROG et soumises au CPROG ; 1.3 : propositions du RACTION à reprendre par le RPROG
        etat(WorkflowSaisiePerf.CIBLES, n("1.1"), an, -1, SOUMIS, raction, rprog);
        etat(WorkflowSaisiePerf.CIBLES, n("1.3"), an, -1, PROPOSE, raction, null);
        etat(WorkflowSaisiePerf.COMPLEMENTS, n("1.1"), an, -1, VALIDE, raction, cprog);
        etat(WorkflowSaisiePerf.COMPLEMENTS, n("1.2"), an, -1, PROPOSE, raction, null);

        // ---------------------------------------------------------------- suivi de l'exercice N : V0 à V2 historisées, V3 ouverte par chaque RPROG
        for (int v = 0; v <= 3; v++) { version(p1, rprog, v, v < 3); version(p2, cprog, v, v < 3); }
        parAction.forEach((code, inds) -> {
            Noeud a = n(code);
            for (int v = 0; v <= 2; v++) etat(WorkflowSaisiePerf.SUIVI, a, an, v, VALIDE, raction, rprog);
            budget(a);
        });
        etat(WorkflowSaisiePerf.SUIVI, n("1.2"), an, 3, SOUMIS, raction, null);   // en attente de validation par le RPROG
        etat(WorkflowSaisiePerf.SUIVI, n("1.1"), an, 3, BROUILLON, raction, null);
    }

    private List<Indicateur> resultat(String action, String libelle, UUID auteur, List<Ind> defs) {
        Noeud a = n(action);
        ResultatAttendu r = new ResultatAttendu();
        r.setCode("RA-" + action + "-01");
        r.setLibelle(libelle);
        r.setActionId(a.getId());
        valide(r, auteur);
        resultats.save(r);
        List<Indicateur> res = new ArrayList<>();
        int k = 1;
        for (Ind d : defs) {
            Indicateur i = new Indicateur();
            i.setCode("IND-" + action + "-1-0" + k++);
            i.setLibelle(d.libelle());
            i.setFormat(d.format());
            i.setUnite(d.unite());
            i.setSensSouhaite(d.sens());
            i.setPeriodiciteMesure(d.periodicite());
            i.setPoids(BigDecimal.valueOf(d.poids()));
            i.setResultatAttenduId(r.getId());
            valide(i, auteur);
            indicateurs.save(i);
            res.add(i);
            boolean date = "DATE".equals(d.format());
            // Campagne N-1 : référence et Objectif PAP de N (cible N+1)
            Cible c = new Cible();
            c.setIndicateurId(i.getId());
            c.setCampagne(an - 1);
            c.setValeurReference(date ? null : v(d.ref()));
            c.setValeurEstimeeN(date ? null : v(d.ref()));
            c.setCibleN1(v(d.pap()));
            c.setCibleN2(date ? v(d.pap()) : v(d.n1()));
            c.setCibleN3(date ? v(d.pap()) : v(d.n2()));
            cibles.save(c);
            // Campagne N (programme 1 seulement, saisie en cours)
            if (action.startsWith("1.") && !date) {
                Cible n = new Cible();
                n.setIndicateurId(i.getId());
                n.setCampagne(an);
                n.setValeurReference(v(d.ref()));
                n.setValeurEstimeeN(v(d.pap()));
                if (!"1.3".equals(action) && !"1.4".equals(action)) {
                    n.setCibleN1(v(d.n1()));
                    n.setCibleN2(v(d.n2()));
                    n.setCibleN3(v(d.n3()));
                } else {
                    // le RACTION a déposé des propositions que le RPROG doit reprendre
                    n.setPropositionN1(v(d.n1()));
                    n.setPropositionN2(v(d.n2()));
                }
                cibles.save(n);
            }
            for (String t : CmrService.TYPES_COMPLEMENTS) {
                complement(i, an - 1, t, d);
                if (action.equals("1.1") || action.equals("1.2")) complement(i, an, t, d);
            }
            // Suivi de N : prévisionnel T1 à T4, réalisé T1 à T3
            for (int t = 1; t <= 4; t++) {
                boolean mesurable = !"SEMESTRIELLE".equals(d.periodicite()) || t % 2 == 0;
                if (!mesurable) continue;
                SuiviIndicateur s = new SuiviIndicateur();
                s.setIndicateurId(i.getId());
                s.setExercice(an);
                s.setTrimestre(t);
                if (!(date && t < 4)) s.setValeurPrevue(v(d.prevus()[t - 1]));
                if (t <= 3 && !date && !("1.1".equals(action) && t == 3)) s.setValeurRealisee(v(d.realises()[t - 1]));
                if (t == 3 && "1.2".equals(action) && i.getCode().endsWith("01"))
                    s.setCommentaireEcart("Retard de livraison des équipements actifs des sites 6 à 8 : réception prévue en novembre.");
                if (t == 2 && "1.4".equals(action))
                    s.setCommentaireEcart("Formations suspendues dans l'attente du marché de prestataires.");
                suivis.save(s);
            }
        }
        return res;
    }

    private void complement(Indicateur i, int exercice, String type, Ind d) {
        ComplementIndicateur k = new ComplementIndicateur();
        k.setIndicateurId(i.getId());
        k.setExercice(exercice);
        k.setType(type);
        k.setTexte(switch (type) {
            case "AXE_PND" -> "PND-2025-AX1 — Économie compétitive et souveraineté";
            case "MODE_CALCUL" -> "POURCENTAGE".equals(d.format()) ? "Numérateur / dénominateur × 100, en cumul depuis le début de l'exercice"
                    : "Dénombrement cumulé depuis le début de l'exercice";
            case "METHODE_COLLECTE" -> "Relevé trimestriel par le service gestionnaire, consolidé par la CEP";
            case "SOURCE_DONNEES" -> "Rapports d'activité des directions techniques";
            case "PERIODICITE_COLLECTE" -> "SEMESTRIELLE".equals(d.periodicite()) ? "Semestrielle" : "Trimestrielle";
            default -> "Cellule d'études et de planification";
        });
        complements.save(k);
    }

    /** Prévisionnel budgétaire cumulé : répartition linéaire des crédits LFI de l'action. */
    private void budget(Noeud a) {
        sn.gar.credits.Credits cr = execution.credits(a, an);
        if (cr.cpLfi().signum() == 0) return;
        for (int t = 1; t <= 4; t++) {
            for (String cat : List.of("AE", "CP")) {
                PrevisionBudget p = new PrevisionBudget();
                p.setActionId(a.getId());
                p.setExercice(an);
                p.setTrimestre(t);
                p.setCategorie(cat);
                BigDecimal part = cr.lfi(cat).multiply(BigDecimal.valueOf("AE".equals(cat) ? Math.min(4, t + 1) : t)).divide(BigDecimal.valueOf(4));
                p.setMontant(part.setScale(0, java.math.RoundingMode.HALF_UP));
                previsions.save(p);
            }
        }
    }

    // ================================================================ aides

    private ObjectifPerf objectif(String code, String type, String libelle, Noeud programme, ObjectifPerf og, UUID auteur) {
        ObjectifPerf o = new ObjectifPerf();
        o.setCode(code);
        o.setType(type);
        o.setLibelle(libelle);
        o.setProgrammeId(programme == null ? null : programme.getId());
        o.setObjectifGeneralId(og == null ? null : og.getId());
        valide(o, auteur);
        return objectifs.save(o);
    }

    private void valide(ElementReferentiel e, UUID auteur) {
        e.setEtat(VALIDE);
        e.setAuteurId(auteur != null ? auteur : u("cep"));
        e.setSoumisLe(OffsetDateTime.now().minusMonths(9));
        e.setValidePar(u("cprog").equals(e.getAuteurId()) ? u("cg") : u("cprog"));
        e.setValideLe(OffsetDateTime.now().minusMonths(9).plusDays(3));
    }

    private void rattacher(String action, ObjectifPerf os) {
        ActionObjectif r = new ActionObjectif();
        r.setActionId(n(action).getId());
        r.setObjectifId(os.getId());
        rattachements.save(r);
    }

    private void campagne(int exercice, String phase) {
        CampagneCmr c = campagnes.findByExercice(exercice).orElseGet(CampagneCmr::new);
        c.setExercice(exercice);
        c.setPhase(phase);
        campagnes.save(c);
    }

    private void version(Noeud programme, UUID rprog, int numero, boolean cloturee) {
        VersionSuivi v = new VersionSuivi();
        v.setProgrammeId(programme.getId());
        v.setOuvertePar(rprog);
        v.setExercice(an);
        v.setNumero(numero);
        v.setOuverteLe(OffsetDateTime.now().withMonth(Math.max(1, numero * 3 + 1)).withDayOfMonth(5));
        if (cloturee) {
            v.setStatut("CLOTUREE");
            v.setClotureeLe(OffsetDateTime.now().withMonth(numero * 3 + 4).withDayOfMonth(2));
        }
        versions.save(v);
    }

    private void etat(String objet, Noeud a, int exercice, int version, String etat, UUID auteur, UUID validateur) {
        EtatSaisiePerf e = new EtatSaisiePerf();
        e.setObjet(objet);
        e.setActionId(a.getId());
        e.setExercice(exercice);
        e.setVersion(version);
        e.setEtat(etat);
        e.setAuteurId(auteur);
        e.setModifieLe(OffsetDateTime.now().minusDays(20));
        if (!BROUILLON.equals(etat)) e.setSoumisLe(OffsetDateTime.now().minusDays(10));
        if (validateur != null) { e.setValidePar(validateur); e.setValideLe(OffsetDateTime.now().minusDays(5)); }
        etats.save(e);
    }

    private static BigDecimal v(double d) { return BigDecimal.valueOf(d); }

    private Noeud n(String code) { return noeuds.findByCode(code).orElseThrow(); }

    private UUID u(String identifiant) {
        return utilisateurs.findByIdentifiantIgnoreCase(identifiant).map(Utilisateur::getId).orElseThrow();
    }
}
