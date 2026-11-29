package sn.seap.plateforme;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/** Annuaire en cache des organisations, indexé par realm Keycloak. */
@Component
public class TenantRegistry {
    private final TenantRepository repo;
    private final Cache<String, Optional<Tenant>> parRealm = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5)).maximumSize(10_000).build();

    public TenantRegistry(TenantRepository repo) { this.repo = repo; }

    public Optional<Tenant> parRealm(String realm) {
        return parRealm.get(realm, repo::findByRealmKeycloak);
    }

    public void invalider() { parRealm.invalidateAll(); }
}
