package sn.seap.commun;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface JournalAuditRepository extends JpaRepository<JournalAudit, Long> {
    @Query("select j from JournalAudit j where j.tenantId = ?1 order by j.id desc")
    List<JournalAudit> derniers(UUID tenantId, Pageable page);

    @Query("select j from JournalAudit j where j.tenantId is null order by j.id desc")
    List<JournalAudit> derniersPlateforme(Pageable page);

    Optional<JournalAudit> findFirstByTenantIdOrderByIdDesc(UUID tenantId);
    Optional<JournalAudit> findFirstByTenantIdIsNullOrderByIdDesc();

    @Query("select j from JournalAudit j where j.tenantId = ?1 order by j.id asc")
    List<JournalAudit> tousDansOrdre(UUID tenantId);
}
