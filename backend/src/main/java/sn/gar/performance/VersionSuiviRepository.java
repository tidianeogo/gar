package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface VersionSuiviRepository extends JpaRepository<VersionSuivi, UUID> {
    List<VersionSuivi> findByProgrammeIdAndExerciceOrderByNumeroAsc(UUID programmeId, int exercice);
    List<VersionSuivi> findByExerciceOrderByNumeroAsc(int exercice);
    List<VersionSuivi> findAllByOrderByExerciceDescNumeroDesc();
}
