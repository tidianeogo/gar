package sn.seap.config;

import org.hibernate.cfg.AvailableSettings;
import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import sn.seap.commun.TenantContext;

import java.util.UUID;

/**
 * Isolement des organisations : chaque entité annotée @TenantId est automatiquement
 * filtrée et renseignée par Hibernate avec l'organisation de l'utilisateur connecté.
 */
@Configuration
public class HibernateTenantConfig {

    @Bean
    public CurrentTenantIdentifierResolver<UUID> currentTenantIdentifierResolver() {
        return new CurrentTenantIdentifierResolver<>() {
            @Override
            public UUID resolveCurrentTenantIdentifier() {
                UUID id = TenantContext.get();
                return id != null ? id : TenantContext.AUCUN;
            }

            @Override
            public boolean validateExistingCurrentSessions() {
                return false;
            }
        };
    }

    @Bean
    public HibernatePropertiesCustomizer tenantCustomizer(CurrentTenantIdentifierResolver<UUID> resolver) {
        return props -> props.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
    }
}
