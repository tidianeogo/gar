package sn.seap.plateforme;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import sn.seap.commun.ApiException;
import sn.seap.config.SeapProperties;

import java.net.URI;
import java.util.*;

/**
 * Pilotage de Keycloak par son API d'administration. Seul le service des comptes et la
 * console plateforme l'utilisent (conception § 3.1). Si le provisionnement est désactivé
 * (tests, démonstration hors ligne), les appels sont simulés et journalisés.
 */
@Component
public class KeycloakAdminClient {
    private static final Logger LOG = LoggerFactory.getLogger(KeycloakAdminClient.class);
    public static final List<String> ROLES_MODULES = List.of("UTILISATEUR", "ADMIN_ACCES", "ADMIN_FONCTIONNEL", "AUDITEUR");

    private final SeapProperties.Keycloak cfg;
    private final RestClient http;

    public KeycloakAdminClient(SeapProperties props) {
        this.cfg = props.keycloak();
        this.http = RestClient.builder().baseUrl(trim(cfg.internalUrl())).build();
    }

    public boolean actif() { return cfg.provisioningEnabled(); }

    private String jeton() {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("grant_type", "password");
        f.add("client_id", cfg.adminClientId());
        f.add("username", cfg.adminUsername());
        f.add("password", cfg.adminPassword());
        Map<?, ?> r = http.post().uri("/realms/{r}/protocol/openid-connect/token", cfg.adminRealm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(f).retrieve().body(Map.class);
        return (String) Objects.requireNonNull(r).get("access_token");
    }

    /** Crée le realm d'une organisation avec ses rôles de modules et le client du portail. */
    public void creerRealm(String realm, String nomAffiche) {
        if (!actif()) { LOG.info("[simulation] création du realm {}", realm); return; }
        String front = trim(cfg.frontendUrl());
        Map<String, Object> client = new LinkedHashMap<>();
        client.put("clientId", "seap-portail");
        client.put("name", "Portail SEAP");
        client.put("publicClient", true);
        client.put("standardFlowEnabled", true);
        client.put("directAccessGrantsEnabled", false);
        // + retour de connexion de l'application mobile SEAP Terrain (flutter_appauth)
        client.put("redirectUris", List.of(front + "/*", "sn.seap.terrain:/oauth2redirect"));
        client.put("webOrigins", List.of(front));
        client.put("attributes", Map.of("pkce.code.challenge.method", "S256", "post.logout.redirect.uris", front + "/*##sn.seap.terrain:/oauth2redirect"));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("realm", realm);
        body.put("displayName", nomAffiche);
        body.put("enabled", true);
        body.put("internationalizationEnabled", true);
        body.put("supportedLocales", List.of("fr", "en"));
        body.put("defaultLocale", "fr");
        body.put("bruteForceProtected", true);
        body.put("passwordPolicy", "length(10) and digits(1) and upperCase(1) and notUsername");
        body.put("roles", Map.of("realm", ROLES_MODULES.stream().map(r -> Map.of("name", r)).toList()));
        body.put("clients", List.of(client));
        appel(() -> http.post().uri("/admin/realms").header("Authorization", "Bearer " + jeton())
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity());
    }

    /** Crée un compte et renvoie son identifiant Keycloak (le « sub » des jetons). */
    public String creerUtilisateur(String realm, String identifiant, String email, String prenom, String nom,
                                   String motDePasseTemporaire, Collection<String> roles) {
        if (!actif()) {
            LOG.info("[simulation] création du compte {} dans {}", identifiant, realm);
            return UUID.randomUUID().toString();
        }
        String tk = jeton();
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("username", identifiant);
        u.put("email", email);
        u.put("firstName", prenom);
        u.put("lastName", nom);
        u.put("enabled", true);
        u.put("emailVerified", email != null);
        if (motDePasseTemporaire != null)
            u.put("credentials", List.of(Map.of("type", "password", "value", motDePasseTemporaire, "temporary", true)));
        ResponseEntity<Void> r = appel(() -> http.post().uri("/admin/realms/{r}/users", realm)
                .header("Authorization", "Bearer " + tk).contentType(MediaType.APPLICATION_JSON)
                .body(u).retrieve().toBodilessEntity());
        URI loc = r.getHeaders().getLocation();
        String id = loc.getPath().substring(loc.getPath().lastIndexOf('/') + 1);
        definirRoles(realm, id, roles);
        return id;
    }

    /** Aligne les rôles de modules d'un compte sur l'ensemble demandé. */
    @SuppressWarnings("unchecked")
    public void definirRoles(String realm, String userId, Collection<String> roles) {
        if (!actif()) { LOG.info("[simulation] rôles {} pour {} dans {}", roles, userId, realm); return; }
        String tk = jeton();
        List<Map<String, Object>> actuels = http.get().uri("/admin/realms/{r}/users/{u}/role-mappings/realm", realm, userId)
                .header("Authorization", "Bearer " + tk).retrieve().body(List.class);
        Set<String> deja = new HashSet<>();
        if (actuels != null) actuels.forEach(m -> deja.add((String) m.get("name")));
        List<Map<String, Object>> ajouts = new ArrayList<>(), retraits = new ArrayList<>();
        for (String r : ROLES_MODULES) {
            boolean veut = roles.contains(r);
            if (veut == deja.contains(r)) continue;
            Map<String, Object> rep = http.get().uri("/admin/realms/{r}/roles/{n}", realm, r)
                    .header("Authorization", "Bearer " + tk).retrieve().body(Map.class);
            (veut ? ajouts : retraits).add(rep);
        }
        if (!ajouts.isEmpty()) appel(() -> http.post().uri("/admin/realms/{r}/users/{u}/role-mappings/realm", realm, userId)
                .header("Authorization", "Bearer " + tk).contentType(MediaType.APPLICATION_JSON).body(ajouts).retrieve().toBodilessEntity());
        if (!retraits.isEmpty()) appel(() -> http.method(org.springframework.http.HttpMethod.DELETE)
                .uri("/admin/realms/{r}/users/{u}/role-mappings/realm", realm, userId)
                .header("Authorization", "Bearer " + tk).contentType(MediaType.APPLICATION_JSON).body(retraits).retrieve().toBodilessEntity());
    }

    public void activer(String realm, String userId, boolean actif) {
        if (!actif()) { LOG.info("[simulation] compte {} actif={}", userId, actif); return; }
        String tk = jeton();
        appel(() -> http.put().uri("/admin/realms/{r}/users/{u}", realm, userId).header("Authorization", "Bearer " + tk)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", actif)).retrieve().toBodilessEntity());
    }

    public void reinitialiserMotDePasse(String realm, String userId, String temporaire) {
        if (!actif()) { LOG.info("[simulation] réinitialisation du mot de passe de {}", userId); return; }
        String tk = jeton();
        appel(() -> http.put().uri("/admin/realms/{r}/users/{u}/reset-password", realm, userId).header("Authorization", "Bearer " + tk)
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("type", "password", "value", temporaire, "temporary", true))
                .retrieve().toBodilessEntity());
    }

    private <T> T appel(java.util.function.Supplier<T> s) {
        try {
            return s.get();
        } catch (RestClientResponseException e) {
            HttpStatusCode st = e.getStatusCode();
            LOG.warn("Keycloak a répondu {} : {}", st, e.getResponseBodyAsString());
            if (st.value() == 409) throw ApiException.conflit("Keycloak : l'élément existe déjà");
            throw new ApiException(502, "Keycloak a refusé l'opération (" + st.value() + ")");
        } catch (org.springframework.web.client.ResourceAccessException e) {
            throw new ApiException(503, "Keycloak est injoignable");
        }
    }

    private static String trim(String s) { return s.endsWith("/") ? s.substring(0, s.length() - 1) : s; }
}
