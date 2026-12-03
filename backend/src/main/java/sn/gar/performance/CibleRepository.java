package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface CibleRepository extends JpaRepository<Cible, UUID> {
    List<Cible> findByIndicateurIdInAndCampagne(Collection<UUID> indicateurs, int campagne);
    Optional<Cible> findByIndicateurIdAndCampagne(UUID indicateurId, int campagne);
    List<Cible> findByCampagne(int campagne);
}
