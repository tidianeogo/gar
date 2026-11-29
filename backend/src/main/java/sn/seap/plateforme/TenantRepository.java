package sn.seap.plateforme;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {
    Optional<Tenant> findByRealmKeycloak(String realm);
    Optional<Tenant> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCase(String code);
}
