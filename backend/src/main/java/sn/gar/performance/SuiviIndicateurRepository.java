package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface SuiviIndicateurRepository extends JpaRepository<SuiviIndicateur, UUID> {
    List<SuiviIndicateur> findByIndicateurIdInAndExercice(Collection<UUID> indicateurs, int exercice);
    Optional<SuiviIndicateur> findByIndicateurIdAndExerciceAndTrimestre(UUID indicateurId, int exercice, int trimestre);
    List<SuiviIndicateur> findByExercice(int exercice);
}
