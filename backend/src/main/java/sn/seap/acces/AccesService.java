package sn.seap.acces;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.plateforme.KeycloakAdminClient;
import sn.seap.plateforme.Tenant;
import sn.seap.plateforme.TenantRepository;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;

import java.time.LocalDate;
import java.util.*;

/**
 * Administration des accès : comptes, arbre organisationnel, affectations et contrôle
 * des incompatibilités. Ne peut ni paramétrer, ni saisir, ni valider.
 */
@Service
public class AccesService {
    private final UtilisateurRepository utilisateurs;
    private final UniteOrgRepository unites;
    private final AffectationRepository affectations;
    private final IncompatibiliteRepository incompatibilites;
    private final NoeudRepository noeuds;
    private final TenantRepository tenants;
    private final KeycloakAdminClient keycloak;
    private final PerimetreService perimetre;
    private final AuditService audit;
    private final UtilisateurCourant courant;

    public AccesService(UtilisateurRepository utilisateurs, UniteOrgRepository unites, AffectationRepository affectations,
                        IncompatibiliteRepository incompatibilites, NoeudRepository noeuds, TenantRepository tenants,
                        KeycloakAdminClient keycloak, PerimetreService perimetre, AuditService audit, UtilisateurCourant courant) {
        this.utilisateurs = utilisateurs; this.unites = unites; this.affectations = affectations;
        this.incompatibilites = incompatibilites; this.noeuds = noeuds; this.tenants = tenants; this.keycloak = keycloak;
        this.perimetre = perimetre; this.audit = audit; this.courant = courant;
    }

    private Tenant tenant() {
        return tenants.findById(TenantContext.require()).orElseThrow(() -> ApiException.introuvable("Organisation"));
    }

    // ------------------------------------------------------------------ unités organisationnelles

    @Transactional
    public UniteOrg creerUnite(UUID parentId, String code, String libelle) {
        UniteOrg u = new UniteOrg();
        u.setId(UUID.randomUUID());
        u.setCode(code.trim().toUpperCase());
        u.setLibelle(libelle.trim());
        String prefixe = "/";
        if (parentId != null) {
            UniteOrg p = unites.findById(parentId).orElseThrow(() -> ApiException.introuvable("Unité parente"));
            u.setParentId(parentId);
            prefixe = p.getChemin();
        }
        u.setChemin(prefixe + u.getId() + "/");
        unites.save(u);
        audit.tracer("UNITE_CREEE", "UNITE_ORG", u.getId(), u.getCode() + " " + u.getLibelle());
        return u;
    }

    @Transactional
    public UniteOrg modifierUnite(UUID id, String code, String libelle) {
        UniteOrg u = unites.findById(id).orElseThrow(() -> ApiException.introuvable("Unité"));
        if (code != null) u.setCode(code.trim().toUpperCase());
        if (libelle != null) u.setLibelle(libelle.trim());
        audit.tracer("UNITE_MODIFIEE", "UNITE_ORG", id, u.getCode() + " " + u.getLibelle());
        return unites.save(u);
    }

    @Transactional
    public void supprimerUnite(UUID id) {
        UniteOrg u = unites.findById(id).orElseThrow(() -> ApiException.introuvable("Unité"));
        if (u.getParentId() == null) throw ApiException.invalide("L'unité racine ne peut pas être supprimée");
        if (unites.existsByParentId(id)) throw ApiException.conflit("L'unité contient des sous-unités");
        if (utilisateurs.findAll().stream().anyMatch(x -> id.equals(x.getUniteOrgId())))
            throw ApiException.conflit("Des utilisateurs sont rattachés à cette unité");
        unites.delete(u);
        audit.tracer("UNITE_SUPPRIMEE", "UNITE_ORG", id, u.getCode());
    }

    // ------------------------------------------------------------------ comptes

    public record DonneesUtilisateur(String identifiant, String email, String prenom, String nom, String fonction,
                                     UUID uniteOrgId, UUID superieurId, Set<String> modules, String statut) {}

    public record CompteCree(Utilisateur utilisateur, String motDePasseTemporaire) {}

    @Transactional
    public CompteCree creerUtilisateur(DonneesUtilisateur d) {
        Tenant t = tenant();
        if (utilisateurs.count() >= t.getQuotaUtilisateurs())
            throw ApiException.conflit("Quota d'utilisateurs atteint (" + t.getQuotaUtilisateurs() + ")");
        if (utilisateurs.findByIdentifiantIgnoreCase(d.identifiant()).isPresent())
            throw ApiException.conflit("Cet identifiant est déjà utilisé");
        Set<String> modules = modulesValides(d.modules());
        Utilisateur u = new Utilisateur();
        u.setIdentifiant(d.identifiant().trim().toLowerCase());
        appliquer(u, d);
        u.setRolesModules(String.join(",", modules));
        u.setStatut("ACTIF");
        String mdp = motDePasse();
        Set<String> roles = new HashSet<>(modules);
        roles.add("UTILISATEUR");
        u.setKeycloakSub(keycloak.creerUtilisateur(t.getRealmKeycloak(), u.getIdentifiant(), u.getEmail(),
                u.getPrenom(), u.getNom(), mdp, roles));
        utilisateurs.save(u);
        audit.tracer("COMPTE_CREE", "UTILISATEUR", u.getId(), u.getIdentifiant() + " modules=" + modules);
        return new CompteCree(u, keycloak.actif() ? mdp : null);
    }

    @Transactional
    public Utilisateur modifierUtilisateur(UUID id, DonneesUtilisateur d) {
        Utilisateur u = utilisateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Utilisateur"));
        boolean soiMeme = u.getId().equals(courant.id());
        appliquer(u, d);
        if (d.modules() != null) {
            Set<String> modules = modulesValides(d.modules());
            if (!modules.equals(u.modules())) {
                if (soiMeme) throw ApiException.interdit("Vous ne pouvez pas modifier vos propres droits d'administration");
                if (modules.contains("ADMIN_ACCES") && !affectations.findByUtilisateurId(id).isEmpty())
                    throw ApiException.conflit("Un administrateur des accès ne peut détenir aucun rôle métier : retirez d'abord ses affectations");
                Set<String> roles = new HashSet<>(modules);
                roles.add("UTILISATEUR");
                if (u.getKeycloakSub() != null) keycloak.definirRoles(tenant().getRealmKeycloak(), u.getKeycloakSub(), roles);
                audit.tracer("MODULES_MODIFIES", "UTILISATEUR", id, u.modules() + " → " + modules);
                u.setRolesModules(String.join(",", modules));
            }
        }
        if (d.statut() != null && !d.statut().equals(u.getStatut())) {
            if (!List.of("ACTIF", "DESACTIVE", "EN_ATTENTE").contains(d.statut())) throw ApiException.invalide("Statut inconnu");
            if (soiMeme) throw ApiException.interdit("Vous ne pouvez pas désactiver votre propre compte");
            if (u.getKeycloakSub() != null) keycloak.activer(tenant().getRealmKeycloak(), u.getKeycloakSub(), "ACTIF".equals(d.statut()));
            audit.tracer("COMPTE_STATUT", "UTILISATEUR", id, u.getStatut() + " → " + d.statut());
            u.setStatut(d.statut());
        }
        audit.tracer("COMPTE_MODIFIE", "UTILISATEUR", id, u.getIdentifiant());
        return utilisateurs.save(u);
    }

    @Transactional
    public String reinitialiserMotDePasse(UUID id) {
        Utilisateur u = utilisateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Utilisateur"));
        if (u.getKeycloakSub() == null) throw ApiException.invalide("Ce compte n'est pas encore relié à Keycloak");
        String mdp = motDePasse();
        keycloak.reinitialiserMotDePasse(tenant().getRealmKeycloak(), u.getKeycloakSub(), mdp);
        audit.tracer("MOT_DE_PASSE_REINITIALISE", "UTILISATEUR", id, u.getIdentifiant());
        return keycloak.actif() ? mdp : null;
    }

    private void appliquer(Utilisateur u, DonneesUtilisateur d) {
        if (d.email() != null) u.setEmail(d.email().trim());
        if (d.prenom() != null) u.setPrenom(d.prenom().trim());
        if (d.nom() != null) u.setNom(d.nom().trim());
        if (d.fonction() != null) u.setFonction(d.fonction().trim());
        if (d.uniteOrgId() != null) {
            unites.findById(d.uniteOrgId()).orElseThrow(() -> ApiException.introuvable("Unité"));
            u.setUniteOrgId(d.uniteOrgId());
        }
        if (d.superieurId() != null) {
            if (d.superieurId().equals(u.getId())) throw ApiException.invalide("Un utilisateur ne peut pas être son propre supérieur");
            // pas de cycle dans la hiérarchie
            UUID x = d.superieurId();
            int garde = 0;
            while (x != null && garde++ < 100) {
                if (x.equals(u.getId())) throw ApiException.invalide("Cette hiérarchie créerait une boucle");
                x = utilisateurs.findById(x).map(Utilisateur::getSuperieurId).orElse(null);
            }
            u.setSuperieurId(d.superieurId());
        }
    }

    private static Set<String> modulesValides(Set<String> m) {
        if (m == null) return new TreeSet<>();
        Set<String> res = new TreeSet<>();
        for (String s : m) {
            if (!KeycloakAdminClient.ROLES_MODULES.contains(s) || "UTILISATEUR".equals(s))
                throw ApiException.invalide("Module inconnu : " + s);
            res.add(s);
        }
        return res;
    }

    // ------------------------------------------------------------------ affectations

    public record DonneesAffectation(UUID utilisateurId, RoleMetier role, UUID noeudId, Boolean inclutDescendants,
                                     LocalDate debut, LocalDate fin) {}

    @Transactional
    public Affectation affecter(DonneesAffectation d) {
        Utilisateur u = utilisateurs.findById(d.utilisateurId()).orElseThrow(() -> ApiException.introuvable("Utilisateur"));
        if (u.getId().equals(courant.id())) throw ApiException.interdit("Vous ne pouvez pas vous attribuer un rôle métier");
        if (u.modules().contains("ADMIN_ACCES"))
            throw ApiException.conflit("Incompatibilité : un administrateur des accès ne peut détenir aucun rôle métier");
        if (d.role() == null) throw ApiException.invalide("Rôle requis");
        if (d.noeudId() != null) noeuds.findById(d.noeudId()).orElseThrow(() -> ApiException.introuvable("Nœud"));
        controlerIncompatibilites(u, d.role(), d.noeudId());
        Affectation a = new Affectation();
        a.setUtilisateurId(u.getId());
        a.setRole(d.role());
        a.setNoeudId(d.noeudId());
        a.setInclutDescendants(d.inclutDescendants() == null || d.inclutDescendants());
        if (d.debut() != null) a.setDebut(d.debut());
        a.setFin(d.fin());
        affectations.save(a);
        perimetre.invalider(u.getId());
        audit.tracer("AFFECTATION_CREEE", "AFFECTATION", a.getId(), u.getIdentifiant() + " " + d.role() + " sur " + (d.noeudId() == null ? "toute l'organisation" : d.noeudId()));
        return a;
    }

    /** Contrôle bloquant des paires de rôles incompatibles (conception § 2.6 et § 4.3). */
    void controlerIncompatibilites(Utilisateur u, RoleMetier role, UUID noeudId) {
        List<Affectation> existantes = affectations.findByUtilisateurId(u.getId()).stream()
                .filter(a -> a.estActive(LocalDate.now())).toList();
        for (Incompatibilite inc : incompatibilites.findAll()) {
            for (Affectation a : existantes) {
                if (!inc.concerne(role, a.getRole())) continue;
                boolean memeNoeud = Objects.equals(a.getNoeudId(), noeudId);
                if ("GLOBAL".equals(inc.getPortee()) || memeNoeud)
                    throw ApiException.conflit("Incompatibilité : " + u.nomComplet() + " est déjà "
                            + a.getRole().getLibelle() + (memeNoeud ? " sur ce nœud" : "") + ". " + Optional.ofNullable(inc.getMotif()).orElse(""));
            }
        }
        if (existantes.stream().anyMatch(a -> a.getRole() == role && Objects.equals(a.getNoeudId(), noeudId)))
            throw ApiException.conflit("Cette affectation existe déjà");
    }

    @Transactional
    public void retirerAffectation(UUID id) {
        Affectation a = affectations.findById(id).orElseThrow(() -> ApiException.introuvable("Affectation"));
        affectations.delete(a);
        perimetre.invalider(a.getUtilisateurId());
        audit.tracer("AFFECTATION_RETIREE", "AFFECTATION", id, a.getRole() + " sur " + a.getNoeudId());
    }

    /** Nœuds de saisie sans agent physique ou sans agent financier. */
    @Transactional(readOnly = true)
    public Map<String, List<Noeud>> noeudsSansAgent(Collection<Noeud> feuilles) {
        Map<UUID, Set<RoleMetier>> parNoeud = new HashMap<>();
        Set<UUID> ids = new HashSet<>();
        feuilles.forEach(f -> ids.add(f.getId()));
        List<Affectation> toutes = affectations.findAll().stream().filter(a -> a.estActive(LocalDate.now())).toList();
        for (Noeud f : feuilles) {
            Set<UUID> couverts = new HashSet<>(f.ancetres());
            Set<RoleMetier> r = EnumSet.noneOf(RoleMetier.class);
            for (Affectation a : toutes) {
                if (Objects.equals(a.getNoeudId(), f.getId()) || (a.isInclutDescendants() && couverts.contains(a.getNoeudId())))
                    r.add(a.getRole());
            }
            parNoeud.put(f.getId(), r);
        }
        Map<String, List<Noeud>> res = new LinkedHashMap<>();
        res.put("sansAgentPhysique", feuilles.stream().filter(f -> !parNoeud.get(f.getId()).contains(RoleMetier.AGENT_PHYSIQUE)).toList());
        res.put("sansAgentFinancier", feuilles.stream().filter(f -> !parNoeud.get(f.getId()).contains(RoleMetier.AGENT_FINANCIER)).toList());
        return res;
    }

    static String motDePasse() {
        String a = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder("Seap-");
        for (int i = 0; i < 10; i++) sb.append(a.charAt(r.nextInt(a.length())));
        return sb.append(r.nextInt(10)).toString();
    }
}
