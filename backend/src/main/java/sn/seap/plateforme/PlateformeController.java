package sn.seap.plateforme;

import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.JournalAudit;

import java.security.SecureRandom;
import java.util.*;

/**
 * Console plateforme (super-administration) : organisations, mode d'isolement, quotas, supervision.
 * Ne donne accès à aucune donnée métier des organisations.
 */
@RestController
@RequestMapping("/api/plateforme")
public class PlateformeController {
    private final TenantRepository tenants;
    private final TenantRegistry registry;
    private final TenantProvisioningService provisioning;
    private final KeycloakAdminClient keycloak;
    private final AuditService audit;
    private final EntityManager em;
    private final TransactionTemplate tx;

    public PlateformeController(TenantRepository tenants, TenantRegistry registry, TenantProvisioningService provisioning,
                                KeycloakAdminClient keycloak, AuditService audit, EntityManager em,
                                PlatformTransactionManager tm) {
        this.tenants = tenants; this.registry = registry; this.provisioning = provisioning;
        this.keycloak = keycloak; this.audit = audit; this.em = em;
        this.tx = new TransactionTemplate(tm);
    }

    public record OrganisationVue(UUID id, String code, String nom, String type, String modeIsolement, String realm,
                                  UUID tenantParentId, String devise, String statut, int quotaUtilisateurs,
                                  long nbUtilisateurs, long nbNoeuds, String creeLe) {}

    public record NouvelleOrganisation(@NotBlank @Pattern(regexp = "[a-z0-9-]{2,30}", message = "minuscules, chiffres et tirets") String code,
                                       @NotBlank String nom,
                                       @NotBlank @Pattern(regexp = "ADMINISTRATION_PUBLIQUE|ENTREPRISE_PUBLIQUE|ENTREPRISE_PRIVEE|ONG") String type,
                                       @Pattern(regexp = "MUTUALISE|BASE_DEDIEE|INSTANCE_DEDIEE") String modeIsolement,
                                       @Size(min = 3, max = 3) String devise, UUID tenantParentId, Integer quotaUtilisateurs,
                                       @NotBlank String adminIdentifiant, @Email String adminEmail,
                                       String adminPrenom, String adminNom) {}

    public record Creation(OrganisationVue organisation, String motDePasseTemporaire) {}

    @GetMapping("/organisations")
    @Transactional(readOnly = true)
    public List<OrganisationVue> lister() {
        Map<UUID, long[]> stats = new HashMap<>();
        // Requêtes natives : seuls des comptages sortent, jamais de données métier.
        for (Object[] r : rows("select tenant_id, count(*) from utilisateur group by tenant_id"))
            stats.computeIfAbsent((UUID) r[0], k -> new long[2])[0] = ((Number) r[1]).longValue();
        for (Object[] r : rows("select tenant_id, count(*) from noeud group by tenant_id"))
            stats.computeIfAbsent((UUID) r[0], k -> new long[2])[1] = ((Number) r[1]).longValue();
        return tenants.findAll().stream().sorted(Comparator.comparing(Tenant::getNom))
                .map(t -> vue(t, stats.getOrDefault(t.getId(), new long[2]))).toList();
    }

    @SuppressWarnings("unchecked")
    private List<Object[]> rows(String sql) { return em.createNativeQuery(sql).getResultList(); }

    @PostMapping("/organisations")
    public Creation creer(@Valid @RequestBody NouvelleOrganisation d) {
        if (tenants.existsByCodeIgnoreCase(d.code())) throw ApiException.conflit("Ce code d'organisation existe déjà");
        final Tenant t0 = new Tenant();
        Tenant t = t0;
        t.setCode(d.code());
        t.setNom(d.nom());
        t.setType(d.type());
        t.setModeIsolement(d.modeIsolement() == null ? "MUTUALISE" : d.modeIsolement());
        t.setRealmKeycloak("seap-" + d.code());
        t.setDevise(d.devise() == null ? "XOF" : d.devise().toUpperCase());
        t.setTenantParentId(d.tenantParentId());
        if (d.quotaUtilisateurs() != null) t.setQuotaUtilisateurs(d.quotaUtilisateurs());

        // 1. Realm Keycloak et administrateur des accès initial
        keycloak.creerRealm(t.getRealmKeycloak(), d.nom());
        String mdp = motDePasse();
        String sub = keycloak.creerUtilisateur(t.getRealmKeycloak(), d.adminIdentifiant(), d.adminEmail(),
                d.adminPrenom(), d.adminNom(), mdp, List.of("UTILISATEUR", "ADMIN_ACCES"));
        // 2. Organisation et paramétrage par défaut
        final Tenant enr = enregistrer(t0);
        provisioning.provisionner(enr, new TenantProvisioningService.AdminInitial(d.adminIdentifiant(), d.adminEmail(),
                d.adminPrenom(), d.adminNom(), sub));
        registry.invalider();
        return new Creation(vue(enr, new long[]{1, 0}), keycloak.actif() ? mdp : null);
    }

    private Tenant enregistrer(Tenant t) {
        return tx.execute(st -> {
            Tenant s = tenants.save(t);
            audit.tracer("ORGANISATION_CREEE", "TENANT", s.getId(), s.getCode() + " (" + s.getType() + ", " + s.getModeIsolement() + ")");
            return s;
        });
    }

    public record Modification(String nom, @Pattern(regexp = "ACTIF|SUSPENDU") String statut,
                               @Pattern(regexp = "MUTUALISE|BASE_DEDIEE|INSTANCE_DEDIEE") String modeIsolement,
                               Integer quotaUtilisateurs, UUID tenantParentId) {}

    @PatchMapping("/organisations/{id}")
    @Transactional
    public OrganisationVue modifier(@PathVariable UUID id, @Valid @RequestBody Modification m) {
        Tenant t = tenants.findById(id).orElseThrow(() -> ApiException.introuvable("Organisation"));
        if (m.nom() != null) t.setNom(m.nom());
        if (m.statut() != null) t.setStatut(m.statut());
        if (m.modeIsolement() != null) t.setModeIsolement(m.modeIsolement());
        if (m.quotaUtilisateurs() != null) t.setQuotaUtilisateurs(m.quotaUtilisateurs());
        if (m.tenantParentId() != null) {
            if (m.tenantParentId().equals(id)) throw ApiException.invalide("Une organisation ne peut pas être sa propre tutelle");
            t.setTenantParentId(m.tenantParentId());
        }
        audit.tracer("ORGANISATION_MODIFIEE", "TENANT", id, m.toString());
        registry.invalider();
        return vue(tenants.save(t), new long[2]);
    }

    @GetMapping("/journal")
    public List<JournalAudit> journal(@RequestParam(defaultValue = "100") int n) {
        return audit.derniers(Math.min(n, 500));
    }

    @GetMapping("/sante")
    public Map<String, Object> sante() {
        Runtime rt = Runtime.getRuntime();
        return Map.of(
                "organisations", tenants.count(),
                "memoireUtiliseeMo", (rt.totalMemory() - rt.freeMemory()) / 1_048_576,
                "memoireMaxMo", rt.maxMemory() / 1_048_576,
                "processeurs", rt.availableProcessors(),
                "provisionnementKeycloak", keycloak.actif());
    }

    private static OrganisationVue vue(Tenant t, long[] s) {
        return new OrganisationVue(t.getId(), t.getCode(), t.getNom(), t.getType(), t.getModeIsolement(), t.getRealmKeycloak(),
                t.getTenantParentId(), t.getDevise(), t.getStatut(), t.getQuotaUtilisateurs(), s[0], s[1],
                t.getCreeLe() == null ? null : t.getCreeLe().toString());
    }

    static String motDePasse() {
        String a = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder("Seap-");
        for (int i = 0; i < 10; i++) sb.append(a.charAt(r.nextInt(a.length())));
        return sb.append(r.nextInt(10)).toString();
    }
}
