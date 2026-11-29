package sn.seap.gouvernance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ReunionRepository extends JpaRepository<Reunion, UUID> {
    List<Reunion> findByComiteIdOrderByDatePrevueDesc(UUID comiteId);
    List<Reunion> findByComiteIdIn(Collection<UUID> comiteIds);
}
