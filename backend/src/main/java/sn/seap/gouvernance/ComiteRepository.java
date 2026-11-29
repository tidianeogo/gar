package sn.seap.gouvernance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface ComiteRepository extends JpaRepository<Comite, UUID> {
    List<Comite> findByNoeudIdOrderByLibelleAsc(UUID noeudId);
    List<Comite> findByNoeudIdIn(Collection<UUID> noeudIds);
    boolean existsByTypeComiteId(UUID typeComiteId);
}
