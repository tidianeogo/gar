package sn.gar.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import sn.gar.acces.*;
import sn.gar.calcul.ConsolidationService;
import sn.gar.commun.TenantContext;
import sn.gar.parametrage.*;
import sn.gar.plateforme.Tenant;
import sn.gar.plateforme.TenantProvisioningService;
import sn.gar.plateforme.TenantRegistry;
import sn.gar.plateforme.TenantRepository;
import sn.gar.resultats.*;
import sn.gar.saisie.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * Jeu de démonstration (profil GAR_DEMO=true) : une organisation fictive, ses comptes
 * (identiques à ceux du realm Keycloak « gar-demo » importé par docker-compose), un portefeuille
 * reprenant l'exemple chiffré du document de conception et des saisies sur 2026.
 * Toutes les données sont fictives.
 */
@Component
@ConditionalOnProperty(name = "gar.demo.enabled", havingValue = "true")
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
    private final DemoPerformance performance;
    private final DemoRedaction redaction;

    private final Map<String, Utilisateur> u = new HashMap<>();

    public DemoDataLoader(TenantRepository tenants, TenantRegistry registry, TenantProvisioningService provisioning,
                          UtilisateurRepository utilisateurs, UniteOrgRepository unites, AffectationRepository affectations,
                          NiveauRepository niveaux, ModelePhasageRepository modeles, PhaseModeleRepository phasesModele,
                          NoeudRepository noeuds, PhaseNoeudRepository phases, JalonRepository jalons,
                          LigneBudgetRepository budgets, PeriodeRepository periodes, PeriodeService periodeService,
                          DeclAvancementRepository declAv, LigneAvancementRepository lignesAv, JalonFranchiRepository franchis,
                          DeclDecaissementRepository declDec, ValidationRepository validations,
                          ConsolidationService consolidation, PlatformTransactionManager tm, DemoGouvernance gouvernance,
                          DemoPerformance performance, DemoRedaction redaction) {
        this.gouvernance = gouvernance;
        this.performance = performance;
        this.redaction = redaction;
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
                if (!Boolean.TRUE.equals(tx.execute(s -> performance.present()))) {
                    LOG.info("Ajout du cadre de performance de démonstration…");
                    try { tx.executeWithoutResult(s -> performance.peupler()); }
                    catch (RuntimeException e) { LOG.warn("Cadre de performance de démonstration non ajouté (comptes de démonstration antérieurs ?) : {}", e.toString()); }
                }
                if (Boolean.TRUE.equals(tx.execute(s -> performance.present())) && !Boolean.TRUE.equals(tx.execute(s -> redaction.present()))) {
                    LOG.info("Ajout des documents de démonstration (DPPD, PAP, recueil)…");
                    try { tx.executeWithoutResult(s -> redaction.peupler()); }
                    catch (RuntimeException e) { LOG.warn("Documents de démonstration non ajoutés : {}", e.toString()); }
                }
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
            x.setNom("Ministère de l'Économie numérique (démonstration)");
            x.setType("ADMINISTRATION_PUBLIQUE");
            x.setRealmKeycloak("gar-demo");
            x.setDevise("XOF");
            return tenants.save(x);
        });
        provisioning.provisionner(t, new TenantProvisioningService.AdminInitial("admin.acces", "admin.acces@demo.gar.local",
                "Fatou", "Sarr", null));
        TenantContext.executer(t.getId(), () -> {
            tx.executeWithoutResult(s -> peupler());
            tx.executeWithoutResult(s -> gouvernance.peupler());
            tx.executeWithoutResult(s -> consolidation.recalculerToutesPeriodes());
            tx.executeWithoutResult(s -> performance.peupler());
            tx.executeWithoutResult(s -> redaction.peupler());
            return null;
        });
        registry.invalider();
        LOG.info("Organisation de démonstration prête (code « demo »)");
    }

    private void peupler() {
        int an = LocalDate.now().getYear();
        // ---------------------------------------------------------------- arbre organisationnel
        UniteOrg racine = unites.findAllByOrderByCheminAsc().get(0);
        UniteOrg dg = unite(racine, "SG", "Secrétariat général");
        UniteOrg dsi = unite(racine, "DIN", "Direction des infrastructures numériques");
        UniteOrg dse = unite(racine, "CEP", "Cellule d'études et de planification");
        UniteOrg daf = unite(racine, "DAGE", "Direction de l'administration générale et de l'équipement");
        UniteOrg cgx = unite(racine, "CG", "Contrôle de gestion");
        UniteOrg sr = unite(dsi, "SRES", "Service réseaux");

        utilisateur("admin.acces", null, null, null, null, null);  // créé par le provisionnement
        utilisateur("admin.fonctionnel", "Ousmane", "Faye", "Administrateur fonctionnel", dse, "ADMIN_FONCTIONNEL,AUDITEUR");
        utilisateur("cprog", "Aminata", "Diop", "Secrétaire générale, coordonnatrice des programmes", dg, null);
        utilisateur("rprog", "Moussa", "Ndiaye", "Responsable du programme 1 « Infrastructures et services numériques »", dsi, null);
        utilisateur("raction", "Khady", "Fall", "Responsable de l'action 1.2", dsi, null);
        utilisateur("ractivite", "Ibrahima", "Sow", "Chef du service réseaux", sr, null);
        utilisateur("agent.physique", "Mariama", "Ba", "Ingénieure de suivi terrain", sr, null);
        utilisateur("agent.financier", "Cheikh", "Gueye", "Comptable matières", daf, null);
        utilisateur("cg", "Ndèye", "Mbaye", "Contrôleuse de gestion", cgx, null);
        utilisateur("cep", "Abdoulaye", "Kane", "Chef de la cellule d'études et de planification", dse, null);
        utilisateur("rfim", "Awa", "Sy", "Directrice de l'administration générale et de l'équipement", daf, null);
        utilisateur("dpb", "Pape", "Diallo", "Direction de la programmation budgétaire (ministère des Finances)", null, null);
        utilisateur("bailleur", "Lecteur", "Bailleur", "Partenaire technique et financier", null, null);
        hierarchie("rprog", "cprog");
        hierarchie("raction", "rprog");
        hierarchie("ractivite", "raction");
        hierarchie("agent.physique", "ractivite");
        hierarchie("cg", "cprog");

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
        affecter("cprog", RoleMetier.CPROG, null);
        affecter("cg", RoleMetier.CG, null);
        affecter("cep", RoleMetier.CEP, null);
        affecter("rfim", RoleMetier.RFIM_DAGE, null);
        affecter("dpb", RoleMetier.DPB, null);
        affecter("rprog", RoleMetier.RPROG, p1);
        affecter("bailleur", RoleMetier.LECTEUR_EXTERNE, p1);
        affecter("raction", RoleMetier.RACTION, a12);
        affecter("raction", RoleMetier.RACTION, a11);
        affecter("ractivite", RoleMetier.RACTIVITE, x121);
        affecter("ractivite", RoleMetier.RACTIVITE, x122);
        affecter("ractivite", RoleMetier.RACTIVITE, a11);
        affecter("agent.physique", RoleMetier.AGENT_PHYSIQUE, a12);
        affecter("agent.physique", RoleMetier.AGENT_PHYSIQUE, a11);
        affecter("agent.financier", RoleMetier.AGENT_FINANCIER, a12);
        affecter("agent.financier", RoleMetier.AGENT_FINANCIER, a11);
        affecter("cprog", RoleMetier.RPROG, p2);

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
        if (x.getEmail() == null) x.setEmail(id + "@demo.gar.local");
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
        // AE pluriannuelles : l'engagement couvre aussi la part payée l'exercice suivant.
        b.setAeInitial(BigDecimal.valueOf(budgetM).multiply(M).multiply(new BigDecimal("1.4")));
        b.setAeRevise(b.getAeInitial());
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
            validation(type, id, 1, "ractivite");
        if (statut == StatutDeclaration.VALIDEE || statut == StatutDeclaration.FIGEE)
            validation(type, id, 2, "raction");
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
