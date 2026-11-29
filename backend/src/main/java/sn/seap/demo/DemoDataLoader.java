package sn.seap.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import sn.seap.acces.*;
import sn.seap.calcul.ConsolidationService;
import sn.seap.commun.TenantContext;
import sn.seap.parametrage.*;
import sn.seap.plateforme.Tenant;
import sn.seap.plateforme.TenantProvisioningService;
import sn.seap.plateforme.TenantRegistry;
import sn.seap.plateforme.TenantRepository;
import sn.seap.resultats.*;
import sn.seap.saisie.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Jeu de démonstration (profil SEAP_DEMO=true) : une organisation fictive, ses comptes
 * (identiques à ceux du realm Keycloak « seap-demo » importé par docker-compose), un portefeuille
 * reprenant l'exemple chiffré du document de conception et des saisies sur 2026.
 * Toutes les données sont fictives.
 */
@Component
@ConditionalOnProperty(name = "seap.demo.enabled", havingValue = "true")
public class DemoDataLoader implements ApplicationRunner {
    private static final Logger LOG = LoggerFactory.getLogger(DemoDataLoader.class);
    private static final BigDecimal M = BigDecimal.valueOf(1_000_000);

    private final TenantRepository tenants;
    private final TenantRegistry registry;
    private final TenantProvisioningService provisioning;
    private final UtilisateurRepository utilisateurs;
    private final UniteOrgRepository unites;
    private final AffectationRepository affectations;
    private final NiveauRepository niveaux;
    private final ModelePhasageRepository modeles;
    private final PhaseModeleRepository phasesModele;
    private final NoeudRepository noeuds;
    private final PhaseNoeudRepository phases;
    private final JalonRepository jalons;
    private final LigneBudgetRepository budgets;
    private final PeriodeRepository periodes;
    private final PeriodeService periodeService;
    private final DeclAvancementRepository declAv;
    private final LigneAvancementRepository lignesAv;
    private final JalonFranchiRepository franchis;
    private final DeclDecaissementRepository declDec;
    private final ValidationRepository validations;
    private final ConsolidationService consolidation;
    private final TransactionTemplate tx;
    private final DemoGouvernance gouvernance;

    private final Map<String, Utilisateur> u = new HashMap<>();

    public DemoDataLoader(TenantRepository tenants, TenantRegistry registry, TenantProvisioningService provisioning,
                          UtilisateurRepository utilisateurs, UniteOrgRepository unites, AffectationRepository affectations,
                          NiveauRepository niveaux, ModelePhasageRepository modeles, PhaseModeleRepository phasesModele,
                          NoeudRepository noeuds, PhaseNoeudRepository phases, JalonRepository jalons,
                          LigneBudgetRepository budgets, PeriodeRepository periodes, PeriodeService periodeService,
                          DeclAvancementRepository declAv, LigneAvancementRepository lignesAv, JalonFranchiRepository franchis,
                          DeclDecaissementRepository declDec, ValidationRepository validations,
                          ConsolidationService consolidation, PlatformTransactionManager tm, DemoGouvernance gouvernance) {
        this.gouvernance = gouvernance;
        this.tenants = tenants; this.registry = registry; this.provisioning = provisioning; this.utilisateurs = utilisateurs;
        this.unites = unites; this.affectations = affectations; this.niveaux = niveaux; this.modeles = modeles;
        this.phasesModele = phasesModele; this.noeuds = noeuds; this.phases = phases; this.jalons = jalons;
        this.budgets = budgets; this.periodes = periodes; this.periodeService = periodeService; this.declAv = declAv;
        this.lignesAv = lignesAv; this.franchis = franchis; this.declDec = declDec; this.validations = validations;
        this.consolidation = consolidation; this.tx = new TransactionTemplate(tm);
    }

    @Override
    public void run(ApplicationArguments args) {
        Optional<Tenant> existante = tenants.findByCodeIgnoreCase("demo");
        if (existante.isPresent()) {
            // Organisation créée par une version antérieure : on ajoute seulement la gouvernance et les livrables (v0.2).
            TenantContext.executer(existante.get().getId(), () -> {
                if (Boolean.TRUE.equals(tx.execute(s -> gouvernance.present()))) {
                    LOG.info("Organisation de démonstration déjà présente");
                } else {
                    LOG.info("Ajout de la gouvernance et des livrables de démonstration (v0.2)…");
                    tx.executeWithoutResult(s -> gouvernance.peupler());
                    tx.executeWithoutResult(s -> consolidation.recalculerToutesPeriodes());
                }
                return null;
            });
            return;
        }
        LOG.info("Création de l'organisation de démonstration…");
        Tenant t = tx.execute(s -> {
            Tenant x = new Tenant();
            x.setCode("demo");
            x.setNom("Agence nationale du numérique (démonstration)");
            x.setType("ADMINISTRATION_PUBLIQUE");
            x.setRealmKeycloak("seap-demo");
            x.setDevise("XOF");
            return tenants.save(x);
        });
        provisioning.provisionner(t, new TenantProvisioningService.AdminInitial("admin.acces", "admin.acces@demo.seap.local",
                "Fatou", "Sarr", null));
        TenantContext.executer(t.getId(), () -> {
            tx.executeWithoutResult(s -> peupler());
            tx.executeWithoutResult(s -> gouvernance.peupler());
            tx.executeWithoutResult(s -> consolidation.recalculerToutesPeriodes());
            return null;
        });
        registry.invalider();
        LOG.info("Organisation de démonstration prête (code « demo »)");
    }

    private void peupler() {
        int an = LocalDate.now().getYear();
        // ---------------------------------------------------------------- arbre organisationnel
        UniteOrg racine = unites.findAllByOrderByCheminAsc().get(0);
        UniteOrg dg = unite(racine, "DG", "Direction générale");
        UniteOrg dsi = unite(racine, "DIN", "Direction des infrastructures numériques");
        UniteOrg dse = unite(racine, "DSE", "Direction du suivi-évaluation");
        UniteOrg daf = unite(racine, "DAF", "Direction administrative et financière");
        UniteOrg sr = unite(dsi, "SRES", "Service réseaux");

        utilisateur("admin.acces", null, null, null, null, null);  // créé par le provisionnement
        utilisateur("admin.fonctionnel", "Ousmane", "Faye", "Administrateur fonctionnel", dse, "ADMIN_FONCTIONNEL,AUDITEUR");
        utilisateur("decideur", "Aminata", "Diop", "Directrice générale", dg, null);
        utilisateur("chef.programme", "Moussa", "Ndiaye", "Chef du programme Infrastructures", dsi, null);
        utilisateur("resp.action", "Khady", "Fall", "Responsable de l'action 1.2", dsi, null);
        utilisateur("resp.activite", "Ibrahima", "Sow", "Chef du service réseaux", sr, null);
        utilisateur("agent.physique", "Mariama", "Ba", "Ingénieure de suivi terrain", sr, null);
        utilisateur("agent.financier", "Cheikh", "Gueye", "Comptable matières", daf, null);
        utilisateur("controleur", "Ndèye", "Mbaye", "Contrôleuse S&E", dse, null);
        utilisateur("bailleur", "Lecteur", "Bailleur", "Partenaire technique et financier", null, null);
        hierarchie("chef.programme", "decideur");
        hierarchie("resp.action", "chef.programme");
        hierarchie("resp.activite", "resp.action");
        hierarchie("agent.physique", "resp.activite");
        hierarchie("controleur", "decideur");

        // ---------------------------------------------------------------- périodes : 2026 par trimestre
        List<Periode> pers = periodes.findAllByOrderByDebutAsc();
        if (pers.isEmpty()) pers = periodeService.generer(an, "TRIMESTRE", 15);
        Map<String, Periode> P = new HashMap<>();
        for (Periode p : periodes.findAllByOrderByDebutAsc()) P.put(p.getCode(), p);
        String T1 = an + "-T1", T2 = an + "-T2", T3 = an + "-T3", T4 = an + "-T4";
        // La période courante reste ouverte pour la démonstration.
        for (Periode p : P.values()) {
            if (!p.getDebut().isAfter(LocalDate.now()) && !p.getFin().isBefore(LocalDate.now())) { p.setStatut("OUVERTE"); periodes.save(p); }
        }

        // ---------------------------------------------------------------- portefeuille
        Niveau nProg = niveaux.findByRang(1).orElseThrow(), nAct = niveaux.findByRang(2).orElseThrow(), nActi = niveaux.findByRang(3).orElseThrow();
        Noeud p1 = noeud(null, nProg, "1", "Infrastructures et services numériques", 60, null, dsi, LocalDate.of(an, 1, 1), LocalDate.of(an + 2, 12, 31), "EN_COURS");
        Noeud p2 = noeud(null, nProg, "2", "Gouvernance et capital humain numérique", 40, null, dg, LocalDate.of(an, 1, 1), LocalDate.of(an + 1, 12, 31), "EN_COURS");

        Noeud a11 = noeud(p1, nAct, "1.1", "Connectivité", 30, null, dsi, null, null, "EN_COURS");
        Noeud a12 = noeud(p1, nAct, "1.2", "Infrastructures numériques", 30, null, dsi, null, null, "EN_COURS");
        Noeud a13 = noeud(p1, nAct, "1.3", "Services en ligne", 25, null, dsi, null, null, "EN_COURS");
        Noeud a14 = noeud(p1, nAct, "1.4", "Compétences numériques", 15, null, dg, null, null, "EN_COURS");
        Noeud a21 = noeud(p2, nAct, "2.1", "Cadre juridique et réglementaire", 50, null, dg, null, null, "EN_COURS");
        Noeud a22 = noeud(p2, nAct, "2.2", "Pilotage et suivi-évaluation", 50, null, dse, null, null, "EN_COURS");

        // Exemple chiffré de la conception (§ 2.4 et 2.5) : 1.2.1 et 1.2.2
        Noeud x121 = activite(a12, nActi, "1.2.1", "Déploiement de l'intranet sur 12 sites", 40, "INFRA", new int[]{10, 5, 65, 20}, 500, sr, an);
        Noeud x122 = activite(a12, nActi, "1.2.2", "Centre de données gouvernemental", 60, "INFRA", null, 2000, sr, an);
        Noeud x111 = activite(a11, nActi, "1.1.1", "Fibre optique régionale", 60, "INFRA", null, 3000, sr, an);
        Noeud x112 = activite(a11, nActi, "1.1.2", "Points d'accès publics", 40, "INFRA", null, 1200, sr, an);
        Noeud x131 = activite(a13, nActi, "1.3.1", "Portail des démarches en ligne", 60, "NUMERIQUE", null, 1500, dsi, an);
        Noeud x132 = activite(a13, nActi, "1.3.2", "Messagerie de l'administration", 40, "NUMERIQUE", null, 800, dsi, an);
        Noeud x141 = activite(a14, nActi, "1.4.1", "Formation des agents publics", 100, "NUMERIQUE", null, 600, dg, an);
        Noeud x211 = activite(a21, nActi, "2.1.1", "Projet de loi sur les données personnelles", 100, "ETUDE", null, 150, dg, an);
        Noeud x221 = activite(a22, nActi, "2.2.1", "Plateforme de suivi-évaluation", 100, "NUMERIQUE", null, 400, dse, an);

        // Jalons de la phase P3 de 1.2.1 : 12 sites réceptionnés
        PhaseNoeud p3 = phases.findByNoeudIdOrderByRangAsc(x121.getId()).get(2);
        List<Jalon> sites = new ArrayList<>();
        BigDecimal poidsSite = new BigDecimal("8.3333");
        for (int i = 1; i <= 12; i++) {
            Jalon j = new Jalon();
            j.setPhaseNoeudId(p3.getId());
            j.setLibelle("Site " + i + " réceptionné");
            j.setPoidsDansPhase(i == 12 ? new BigDecimal("100").subtract(poidsSite.multiply(BigDecimal.valueOf(11))) : poidsSite);
            j.setDatePrevue(LocalDate.of(an, 5, 15).plusMonths(i <= 4 ? 1 : i - 3));
            sites.add(jalons.save(j));
        }

        // ---------------------------------------------------------------- affectations
        affecter("decideur", RoleMetier.DECIDEUR, null);
        affecter("controleur", RoleMetier.CONTROLEUR_SE, null);
        affecter("chef.programme", RoleMetier.CHEF_PROGRAMME, p1);
        affecter("bailleur", RoleMetier.LECTEUR_EXTERNE, p1);
        affecter("resp.action", RoleMetier.RESP_ACTION, a12);
        affecter("resp.action", RoleMetier.RESP_ACTION, a11);
        affecter("resp.activite", RoleMetier.RESP_ACTIVITE, x121);
        affecter("resp.activite", RoleMetier.RESP_ACTIVITE, x122);
        affecter("resp.activite", RoleMetier.RESP_ACTIVITE, a11);
        affecter("agent.physique", RoleMetier.AGENT_PHYSIQUE, a12);
        affecter("agent.physique", RoleMetier.AGENT_PHYSIQUE, a11);
        affecter("agent.financier", RoleMetier.AGENT_FINANCIER, a12);
        affecter("agent.financier", RoleMetier.AGENT_FINANCIER, a11);
        affecter("decideur", RoleMetier.CHEF_PROGRAMME, p2);

        // ---------------------------------------------------------------- saisies
        // 1.2.1 : APP fin T3 = 10 + 5 + 65×5/12 + 0 = 42,1 % ; payé 260 M sur 500 M → IEB 0,81 (critique)
        avancement(x121, P.get(T1), Map.of("P1", 100, "P2", 40), List.of(), StatutDeclaration.FIGEE);
        decaissement(x121, P.get(T1), 120, 60, StatutDeclaration.FIGEE);
        avancement(x121, P.get(T2), Map.of("P1", 100, "P2", 100), sites.subList(0, 2), StatutDeclaration.FIGEE);
        decaissement(x121, P.get(T2), 150, 90, StatutDeclaration.FIGEE);
        avancement(x121, P.get(T3), Map.of("P1", 100, "P2", 100), sites.subList(0, 5), StatutDeclaration.FIGEE);
        decaissement(x121, P.get(T3), 140, 110, StatutDeclaration.FIGEE);
        // T4 : l'agent physique a soumis le site 6 ; l'agent financier est encore en brouillon
        avancement(x121, P.get(T4), Map.of("P1", 100, "P2", 100), sites.subList(0, 6), StatutDeclaration.SOUMISE);
        decaissement(x121, P.get(T4), 30, 25, StatutDeclaration.BROUILLON);

        // 1.2.2 : APP 30 % ; payé 400 M sur 2 000 M
        avancement(x122, P.get(T1), Map.of("P1", 60), List.of(), StatutDeclaration.FIGEE);
        decaissement(x122, P.get(T1), 80, 50, StatutDeclaration.FIGEE);
        avancement(x122, P.get(T2), Map.of("P1", 100, "P2", 60), List.of(), StatutDeclaration.FIGEE);
        decaissement(x122, P.get(T2), 300, 150, StatutDeclaration.FIGEE);
        avancement(x122, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 21.43), List.of(), StatutDeclaration.FIGEE);
        decaissement(x122, P.get(T3), 400, 200, StatutDeclaration.FIGEE);

        // 1.1.1 : en avance sur les paiements (à vérifier)
        avancement(x111, P.get(T2), Map.of("P1", 100, "P2", 100, "P3", 20), List.of(), StatutDeclaration.FIGEE);
        decaissement(x111, P.get(T2), 300, 120, StatutDeclaration.FIGEE);
        avancement(x111, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 55), List.of(), StatutDeclaration.FIGEE);
        decaissement(x111, P.get(T3), 400, 330, StatutDeclaration.FIGEE);
        avancement(x111, P.get(T4), Map.of("P1", 100, "P2", 100, "P3", 70), List.of(), StatutDeclaration.VALIDEE_N1);

        // 1.1.2 : aligné
        avancement(x112, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 30), List.of(), StatutDeclaration.FIGEE);
        decaissement(x112, P.get(T3), 500, 440, StatutDeclaration.FIGEE);

        // 1.3.1 et 1.3.2
        avancement(x131, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 25), List.of(), StatutDeclaration.FIGEE);
        decaissement(x131, P.get(T3), 600, 480, StatutDeclaration.FIGEE);
        avancement(x132, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 30), List.of(), StatutDeclaration.FIGEE);
        decaissement(x132, P.get(T3), 280, 250, StatutDeclaration.FIGEE);

        // 1.4.1 : décaissements sans progression (critique)
        avancement(x141, P.get(T1), Map.of("P1", 100, "P2", 50), List.of(), StatutDeclaration.FIGEE);
        decaissement(x141, P.get(T1), 120, 60, StatutDeclaration.FIGEE);
        avancement(x141, P.get(T2), Map.of("P1", 100, "P2", 50), List.of(), StatutDeclaration.FIGEE);
        decaissement(x141, P.get(T2), 200, 60, StatutDeclaration.FIGEE);
        avancement(x141, P.get(T3), Map.of("P1", 100, "P2", 50), List.of(), StatutDeclaration.FIGEE);
        decaissement(x141, P.get(T3), 250, 50, StatutDeclaration.FIGEE);

        // Programme 2
        avancement(x211, P.get(T3), Map.of("P1", 100, "P2", 80, "P3", 10), List.of(), StatutDeclaration.FIGEE);
        decaissement(x211, P.get(T3), 60, 45, StatutDeclaration.FIGEE);
        avancement(x221, P.get(T3), Map.of("P1", 100, "P2", 100, "P3", 15), List.of(), StatutDeclaration.FIGEE);
        decaissement(x221, P.get(T3), 120, 90, StatutDeclaration.FIGEE);
    }

    // ================================================================ aides

    private UniteOrg unite(UniteOrg parent, String code, String libelle) {
        UniteOrg x = new UniteOrg();
        x.setId(UUID.randomUUID());
        x.setParentId(parent.getId());
        x.setCode(code);
        x.setLibelle(libelle);
        x.setChemin(parent.getChemin() + x.getId() + "/");
        return unites.save(x);
    }

    private void utilisateur(String id, String prenom, String nom, String fonction, UniteOrg unite, String modules) {
        Utilisateur x = utilisateurs.findByIdentifiantIgnoreCase(id).orElseGet(Utilisateur::new);
        x.setIdentifiant(id);
        if (prenom != null) x.setPrenom(prenom);
        if (nom != null) x.setNom(nom);
        if (fonction != null) x.setFonction(fonction);
        if (unite != null) x.setUniteOrgId(unite.getId());
        if (modules != null) x.setRolesModules(modules);
        if (x.getEmail() == null) x.setEmail(id + "@demo.seap.local");
        u.put(id, utilisateurs.save(x));
    }

    private void hierarchie(String qui, String superieur) {
        Utilisateur x = u.get(qui);
        x.setSuperieurId(u.get(superieur).getId());
        utilisateurs.save(x);
    }

    private void affecter(String qui, RoleMetier role, Noeud n) {
        Affectation a = new Affectation();
        a.setUtilisateurId(u.get(qui).getId());
        a.setRole(role);
        a.setNoeudId(n == null ? null : n.getId());
        a.setDebut(LocalDate.now().withDayOfYear(1));
        affectations.save(a);
    }

    private Noeud noeud(Noeud parent, Niveau niv, String code, String libelle, double poids, ModelePhasage m, UniteOrg unite,
                        LocalDate debut, LocalDate fin, String statut) {
        Noeud n = new Noeud();
        n.setId(UUID.randomUUID());
        n.setParentId(parent == null ? null : parent.getId());
        n.setNiveauId(niv.getId());
        n.setCode(code);
        n.setLibelle(libelle);
        n.setTypeResultat(niv.isPorteSaisie() ? "ACTIVITE" : (parent == null ? "OUTCOME" : "OUTPUT"));
        n.setPoidsStrategique(BigDecimal.valueOf(poids));
        n.setModelePhasageId(m == null ? null : m.getId());
        n.setUniteOrgId(unite == null ? null : unite.getId());
        n.setDebutPrevu(debut);
        n.setFinPrevue(fin);
        n.setStatut(statut);
        n.setChemin((parent == null ? "/" : parent.getChemin()) + n.getId() + "/");
        n.setProfondeur(parent == null ? 0 : parent.getProfondeur() + 1);
        n.setCreePar("demo");
        return noeuds.save(n);
    }

    private Noeud activite(Noeud action, Niveau niv, String code, String libelle, double poids, String modele, int[] poidsPhases,
                           int budgetM, UniteOrg unite, int an) {
        ModelePhasage m = modeles.findByCode(modele).orElseThrow();
        Noeud n = noeud(action, niv, code, libelle, poids, m, unite, LocalDate.of(an, 1, 1), LocalDate.of(an + 1, 12, 31), "EN_COURS");
        List<PhaseModele> pm = phasesModele.findByModeleIdOrderByRangAsc(m.getId());
        // calendrier type : P1 T1, P2 T2, P3 de juillet à fin de l'année suivante (moins 3 mois), P4 les 3 derniers mois
        LocalDate[][] dates = {
                {LocalDate.of(an, 1, 1), LocalDate.of(an, 3, 31)},
                {LocalDate.of(an, 4, 1), LocalDate.of(an, 6, 30)},
                {LocalDate.of(an, 7, 1), LocalDate.of(an + 1, 9, 30)},
                {LocalDate.of(an + 1, 10, 1), LocalDate.of(an + 1, 12, 31)}};
        for (int i = 0; i < pm.size(); i++) {
            PhaseNoeud p = new PhaseNoeud();
            p.setNoeudId(n.getId());
            p.setPhaseModeleId(pm.get(i).getId());
            p.setRang(pm.get(i).getRang());
            p.setCode(pm.get(i).getCode());
            p.setLibelle(pm.get(i).getLibelle());
            p.setPoids(poidsPhases != null ? BigDecimal.valueOf(poidsPhases[i]) : pm.get(i).getPoidsDefaut());
            if (i < 4) { p.setDebutPrevu(dates[i][0]); p.setFinPrevue(dates[i][1]); }
            phases.save(p);
        }
        LigneBudget b = new LigneBudget();
        b.setNoeudId(n.getId());
        b.setExercice(an);
        b.setLibelle("Investissement");
        b.setSourceFinancement("Budget de l'État");
        b.setMontantInitial(BigDecimal.valueOf(budgetM).multiply(M));
        b.setMontantRevise(BigDecimal.valueOf(budgetM).multiply(M));
        budgets.save(b);
        return n;
    }

    private void avancement(Noeud n, Periode p, Map<String, Number> taux, List<Jalon> franchisListe, StatutDeclaration statut) {
        DeclAvancement d = new DeclAvancement();
        d.setNoeudId(n.getId());
        d.setPeriodeId(p.getId());
        d.setAgentId(u.get("agent.physique").getId());
        d.setStatut(statut);
        d.setSoumiseLe(statut == StatutDeclaration.BROUILLON ? null : OffsetDateTime.now());
        d.setCommentaire("Saisie de démonstration");
        d = declAv.save(d);
        BigDecimal app = BigDecimal.ZERO;
        Set<UUID> ids = new HashSet<>();
        franchisListe.forEach(j -> ids.add(j.getId()));
        for (PhaseNoeud ph : phases.findByNoeudIdOrderByRangAsc(n.getId())) {
            List<Jalon> js = jalons.findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(ph.getId());
            BigDecimal t;
            String mode = "ESTIME";
            if (!js.isEmpty()) {
                mode = "JALONS";
                t = BigDecimal.ZERO;
                for (Jalon j : js) if (ids.contains(j.getId())) {
                    t = t.add(j.getPoidsDansPhase());
                    JalonFranchi f = new JalonFranchi();
                    f.setDeclId(d.getId());
                    f.setJalonId(j.getId());
                    franchis.save(f);
                }
            } else {
                Number v = taux.get(ph.getCode());
                t = v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
            }
            LigneAvancement l = new LigneAvancement();
            l.setDeclId(d.getId());
            l.setPhaseNoeudId(ph.getId());
            l.setTauxAchevement(t);
            l.setMode(mode);
            lignesAv.save(l);
            app = app.add(ph.getPoids().multiply(t).divide(BigDecimal.valueOf(100), java.math.MathContext.DECIMAL64));
        }
        d.setAppDeclare(app.setScale(4, java.math.RoundingMode.HALF_UP));
        declAv.save(d);
        tracerValidations(SaisieService.AVANCEMENT, d.getId(), statut);
    }

    private void decaissement(Noeud n, Periode p, int engageM, int payeM, StatutDeclaration statut) {
        DeclDecaissement d = new DeclDecaissement();
        d.setNoeudId(n.getId());
        d.setPeriodeId(p.getId());
        d.setLigneBudgetId(budgets.findByNoeudIdOrderByExerciceAscLibelleAsc(n.getId()).get(0).getId());
        d.setAgentId(u.get("agent.financier").getId());
        d.setMontantEngage(BigDecimal.valueOf(engageM).multiply(M));
        d.setMontantLiquide(BigDecimal.valueOf(payeM).multiply(M));
        d.setMontantPaye(BigDecimal.valueOf(payeM).multiply(M));
        d.setReferenceComptable("MDT-" + p.getCode() + "-" + n.getCode());
        d.setStatut(statut);
        d.setSoumiseLe(statut == StatutDeclaration.BROUILLON ? null : OffsetDateTime.now());
        d = declDec.save(d);
        tracerValidations(SaisieService.DECAISSEMENT, d.getId(), statut);
    }

    private void tracerValidations(String type, UUID id, StatutDeclaration statut) {
        if (statut == StatutDeclaration.VALIDEE_N1 || statut == StatutDeclaration.VALIDEE || statut == StatutDeclaration.FIGEE)
            validation(type, id, 1, "resp.activite");
        if (statut == StatutDeclaration.VALIDEE || statut == StatutDeclaration.FIGEE)
            validation(type, id, 2, "resp.action");
    }

    private void validation(String type, UUID id, int etape, String qui) {
        Validation v = new Validation();
        v.setObjetType(type);
        v.setObjetId(id);
        v.setEtape(etape);
        v.setValidateurId(u.get(qui).getId());
        v.setDecision("VALIDE");
        validations.save(v);
    }
}
