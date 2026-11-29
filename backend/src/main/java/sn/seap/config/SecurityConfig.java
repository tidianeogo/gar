package sn.seap.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtIssuerAuthenticationManagerResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import sn.seap.plateforme.TenantRealmFilter;
import sn.seap.plateforme.TenantRegistry;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sécurité : Keycloak authentifie (un realm par organisation), la plateforme autorise.
 * <ul>
 *   <li>les jetons de plusieurs realms sont acceptés, à condition que le realm soit
 *       celui de la plateforme ou celui d'une organisation enregistrée ;</li>
 *   <li>les rôles de realm Keycloak donnent accès aux modules (administration, plateforme) ;</li>
 *   <li>le périmètre fin sur l'arbre des résultats est calculé par la plateforme (affectations).</li>
 * </ul>
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
                                           AuthenticationManagerResolver<String> issuerResolver,
                                           TenantRealmFilter tenantRealmFilter) throws Exception {
        http
            .csrf(c -> c.disable())
            .cors(c -> {})
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/**").permitAll()
                .requestMatchers("/api/plateforme/**").hasRole("SUPER_ADMIN")
                // le référentiel des rôles sert aussi au paramétrage des incompatibilités
                .requestMatchers(HttpMethod.GET, "/api/admin/acces/roles").hasAnyRole("ADMIN_ACCES", "ADMIN_FONCTIONNEL")
                .requestMatchers("/api/admin/acces/**").hasRole("ADMIN_ACCES")
                .requestMatchers("/api/admin/parametrage/**").hasRole("ADMIN_FONCTIONNEL")
                .requestMatchers("/api/admin/audit/**").hasAnyRole("AUDITEUR", "ADMIN_ACCES", "ADMIN_FONCTIONNEL")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.authenticationManagerResolver(
                    new JwtIssuerAuthenticationManagerResolver(issuerResolver)))
            .addFilterAfter(tenantRealmFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Résout, pour chaque émetteur de jeton, un gestionnaire d'authentification. Les clés sont
     * récupérées sur l'URL interne de Keycloak, mais l'émetteur attendu est l'URL publique.
     */
    @Bean
    public AuthenticationManagerResolver<String> issuerResolver(SeapProperties props, TenantRegistry registry) {
        Map<String, AuthenticationManager> cache = new ConcurrentHashMap<>();
        String publicBase = trimSlash(props.keycloak().publicUrl()) + "/realms/";
        String internalBase = trimSlash(props.keycloak().internalUrl()) + "/realms/";
        return issuer -> {
            if (issuer == null || !issuer.startsWith(publicBase)) return null;
            String realm = issuer.substring(publicBase.length());
            if (!realm.equals(props.keycloak().platformRealm()) && registry.parRealm(realm).isEmpty()) return null;
            return cache.computeIfAbsent(issuer, iss -> {
                NimbusJwtDecoder decoder = NimbusJwtDecoder
                        .withJwkSetUri(internalBase + realm + "/protocol/openid-connect/certs").build();
                decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefault(),
                        jwt -> iss.equals(jwt.getClaimAsString("iss"))
                                ? OAuth2TokenValidatorResult.success()
                                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Émetteur inattendu", null))));
                JwtAuthenticationProvider provider = new JwtAuthenticationProvider(decoder);
                provider.setJwtAuthenticationConverter(new KeycloakRolesConverter());
                return provider::authenticate;
            });
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(SeapProperties props) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOriginPatterns(Arrays.stream(props.cors().allowedOrigins().split(",")).map(String::trim).toList());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("*"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
        src.registerCorsConfiguration("/**", cfg);
        return src;
    }

    private static String trimSlash(String s) { return s.endsWith("/") ? s.substring(0, s.length() - 1) : s; }

    /** Transforme les rôles de realm Keycloak (realm_access.roles) en autorités ROLE_xxx. */
    public static class KeycloakRolesConverter implements Converter<Jwt, AbstractAuthenticationToken> {
        @Override
        @SuppressWarnings("unchecked")
        public AbstractAuthenticationToken convert(Jwt jwt) {
            Set<GrantedAuthority> autorites = new HashSet<>();
            Object ra = jwt.getClaim("realm_access");
            if (ra instanceof Map<?, ?> m && m.get("roles") instanceof Collection<?> roles) {
                for (Object r : roles) autorites.add(new SimpleGrantedAuthority("ROLE_" + r.toString().toUpperCase()));
            }
            String nom = Optional.ofNullable(jwt.getClaimAsString("preferred_username")).orElse(jwt.getSubject());
            return new JwtAuthenticationToken(jwt, autorites, nom);
        }
    }
}
