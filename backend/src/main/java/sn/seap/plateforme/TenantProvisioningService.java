package sn.seap.plateforme;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import sn.seap.acces.*;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.parametrage.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Mise en service d'une organisation (conception § 7.1) : paramétrage par défaut selon le type
 * d'organisation, arbre organisationnel racine, périodes de l'année et administrateur des accès initial.
 */
@Service
public class TenantProvisioningService {
    private final NiveauRepository niveaux;
    private final ModelePhasageRepository modeles;
    private final PhaseModeleRepository phases;
    private final IncompatibiliteRepository incompatibilites;
    private final UniteOrgRepository unites;
    private final UtilisateurRepository utilisateurs;
    private final PeriodeService periodes;
    private final AuditService audit;
    private final TransactionTemplate nouvelleTx;
    private final sn.seap.gouvernance.TypeComiteRepository typesComites;

    public TenantProvisioningService(NiveauRepository niveaux, ModelePhasageRepository modeles, PhaseModeleRepository phases,
                                     IncompatibiliteRepository incompatibilites, UniteOrgRepository unites,
                                     UtilisateurRepository utilisateurs, PeriodeService periodes, AuditService audit,
                                     PlatformTransactionManager tm, sn.seap.gouvernance.TypeComiteRepository typesComites) {
        this.typesComites = typesComites;
        this.niveaux = niveaux; this.modeles = modeles; this.phases = phases; this.incompatibilites = incompatibilites;
        this.unites = unites; this.utilisateurs = utilisateurs; this.periodes = periodes; this.audit = audit;
        this.nouvelleTx = new TransactionTemplate(tm);
        this.nouvelleTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record AdminInitial(String identifiant, String email, String prenom, String nom, String keycloakSub) {}

    /** Doit être appelé hors transaction de l'organisation (ouvre sa propre transaction dans le contexte de l'organisation). */
    public void provisionner(Tenant t, AdminInitial admin) {
        TenantContext.executer(t.getId(), () -> nouvelleTx.execute(st -> {
            creerNiveaux(t.getType());
            creerModeles();
            creerIncompatibilites();
            creerTypesComites();
            UniteOrg racine = new UniteOrg();
            racine.setId(UUID.randomUUID());
            racine.setCode("RACINE");
            racine.setLibelle(t.getNom());
            racine.setChemin("/" + racine.getId() + "/");
            unites.save(racine);
            int an = LocalDate.now().getYear();
            periodes.generer(an, "TRIMESTRE", 15);
            if (admin != null) {
                Utilisateur u = new Utilisateur();
                u.setIdentifiant(admin.identifiant());
                u.setEmail(admin.email());
                u.setPrenom(admin.prenom());
                u.setNom(admin.nom());
                u.setFonction("Administrateur des accès");
                u.setKeycloakSub(admin.keycloakSub());
                u.setUniteOrgId(racine.getId());
                u.setRolesModules("ADMIN_ACCES");
                utilisateurs.save(u);
            }
            audit.tracer("ORGANISATION_INITIALISEE", "TENANT", t.getId(), "Paramétrage par défaut du type " + t.getType());
            return null;
        }));
    }

    private void creerNiveaux(String type) {
        List<String[]> defs = switch (type == null ? "" : type) {
            case "ENTREPRISE_PRIVEE", "ENTREPRISE_PUBLIQUE" -> List.of(
                    new String[]{"AXE", "Axe stratégique", "Axes stratégiques"},
                    new String[]{"PROJET", "Projet", "Projets"},
                    new String[]{"LOT", "Lot", "Lots"});
            default -> List.of(
                    new String[]{"PROGRAMME", "Programme", "Programmes"},
                    new String[]{"ACTION", "Action", "Actions"},
                    new String[]{"ACTIVITE", "Activité", "Activités"});
        };
        for (int i = 0; i < defs.size(); i++) {
            Niveau n = new Niveau();
            n.setRang(i + 1);
            n.setCode(defs.get(i)[0]);
            n.setLibelle(defs.get(i)[1]);
            n.setLibellePluriel(defs.get(i)[2]);
            n.setPorteSaisie(i == defs.size() - 1);
            niveaux.save(n);
        }
    }

    /** Gouvernance par défaut : pilotage (niveau 1), projet (niveau 2), technique (niveau 3). */
    private void creerTypesComites() {
        typeComite("PILOTAGE", "Comité de pilotage", 1, 6, "CONVOCATION,LISTE_PRESENCE,COMPTE_RENDU,RELEVE_DECISIONS", 15);
        typeComite("PROJET", "Comité projet", 2, 3, "LISTE_PRESENCE,COMPTE_RENDU,RAPPORT_AVANCEMENT", 10);
        typeComite("TECHNIQUE", "Comité technique", 3, 1, "LISTE_PRESENCE,COMPTE_RENDU", 7);
    }

    private void typeComite(String code, String libelle, int rang, int frequence, String documents, int delai) {
        if (typesComites.existsByCode(code)) return;
        sn.seap.gouvernance.TypeComite t = new sn.seap.gouvernance.TypeComite();
        t.setCode(code);
        t.setLibelle(libelle);
        t.setNiveauRang(rang);
        t.setFrequenceMois(frequence);
        t.setDocumentsObligatoires(documents);
        t.setDelaiCrJours(delai);
        typesComites.save(t);
    }

    private void creerModeles() {
        modele("INFRA", "Infrastructure", 10, 5, 70, 15);
        modele("NUMERIQUE", "Transformation numérique", 10, 5, 60, 25);
        modele("ETUDE", "Étude ou réforme", 20, 10, 50, 20);
    }

    private void modele(String code, String libelle, int p1, int p2, int p3, int p4) {
        ModelePhasage m = new ModelePhasage();
        m.setCode(code);
        m.setLibelle(libelle);
        m = modeles.save(m);
        String[][] ph = {
                {"PREPARATION", "P1", "Études préalables, structuration, maturation"},
                {"PREPARATION", "P2", "Planification"},
                {"REALISATION", "P3", "Construction, déploiement (build)"},
                {"REALISATION", "P4", "Opérationnalisation (run)"}};
        int[] poids = {p1, p2, p3, p4};
        for (int i = 0; i < 4; i++) {
            PhaseModele x = new PhaseModele();
            x.setModeleId(m.getId());
            x.setRang(i + 1);
            x.setEtape(ph[i][0]);
            x.setCode(ph[i][1]);
            x.setLibelle(ph[i][2]);
            x.setPoidsDefaut(BigDecimal.valueOf(poids[i]));
            phases.save(x);
        }
    }

    private void creerIncompatibilites() {
        incompat(RoleMetier.AGENT_PHYSIQUE, RoleMetier.AGENT_FINANCIER, "Les deux mesures doivent être saisies par deux agents indépendants");
        incompat(RoleMetier.AGENT_PHYSIQUE, RoleMetier.RESP_ACTIVITE, "Saisie et validation sur le même nœud");
        incompat(RoleMetier.AGENT_FINANCIER, RoleMetier.RESP_ACTIVITE, "Saisie et validation sur le même nœud");
    }

    private void incompat(RoleMetier a, RoleMetier b, String motif) {
        Incompatibilite i = new Incompatibilite();
        i.setRoleA(a);
        i.setRoleB(b);
        i.setPortee("MEME_NOEUD");
        i.setMotif(motif);
        incompatibilites.save(i);
    }
}
