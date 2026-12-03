package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface ComplementIndicateurRepository extends JpaRepository<ComplementIndicateur, UUID> {
    List<ComplementIndicateur> findByIndicateurIdInAndExercice(Collection<UUID> indicateurs, int exercice);
    Optional<ComplementIndicateur> findByIndicateurIdAndExerciceAndType(UUID indicateurId, int exercice, String type);
}
