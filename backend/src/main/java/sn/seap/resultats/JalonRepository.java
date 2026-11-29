package sn.seap.resultats;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface JalonRepository extends JpaRepository<Jalon, UUID> {
    List<Jalon> findByPhaseNoeudIdOrderByDatePrevueAscLibelleAsc(UUID phaseId);
    List<Jalon> findByPhaseNoeudIdIn(Collection<UUID> phaseIds);
}
