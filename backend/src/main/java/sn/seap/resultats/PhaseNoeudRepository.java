package sn.seap.resultats;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface PhaseNoeudRepository extends JpaRepository<PhaseNoeud, UUID> {
    List<PhaseNoeud> findByNoeudIdOrderByRangAsc(UUID noeudId);
    List<PhaseNoeud> findByNoeudIdIn(Collection<UUID> ids);
}
