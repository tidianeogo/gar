package sn.seap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Propriétés applicatives SEAP (préfixe "seap").
 */
@ConfigurationProperties(prefix = "seap")
public record SeapProperties(Keycloak keycloak, Minio minio, Cors cors) {

    /**
     * @param publicUrl   URL de Keycloak vue par le navigateur (figure dans le champ iss des jetons)
     * @param internalUrl URL de Keycloak vue par le backend (récupération des clés, API d'administration)
     * @param platformRealm realm des super-administrateurs de la plateforme
     * @param adminRealm  realm portant le compte technique d'administration (master)
     * @param adminClientId client utilisé pour l'API d'administration
     * @param adminUsername compte technique (dev) ; en production, préférer un compte de service
     * @param adminPassword mot de passe du compte technique
     * @param provisioningEnabled crée réellement les realms et comptes dans Keycloak
     * @param frontendUrl URL du portail, déclarée comme redirection autorisée des clients créés
     */
    public record Keycloak(String publicUrl, String internalUrl, String platformRealm,
                           String adminRealm, String adminClientId, String adminUsername,
                           String adminPassword, boolean provisioningEnabled, String frontendUrl) {}

    public record Minio(boolean enabled, String endpoint, String publicEndpoint, String accessKey,
                        String secretKey, String bucket) {}

    public record Cors(String allowedOrigins) {}
}
