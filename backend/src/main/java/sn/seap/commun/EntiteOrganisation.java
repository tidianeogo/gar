package sn.seap.commun;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import org.hibernate.annotations.TenantId;

import java.util.UUID;

/**
 * Base de toute entité appartenant à une organisation. Le champ tenantId est
 * renseigné et filtré automatiquement par Hibernate.
 */
@MappedSuperclass
public abstract class EntiteOrganisation {

    @Id
    protected UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    protected UUID tenantId;

    @PrePersist
    protected void avantCreation() {
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public UUID getTenantId() { return tenantId; }
}
