package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface VersionSuiviRepository extends JpaRepository<VersionSuivi, UUID> {
    List<VersionSuivi> findByExerciceOrderByNumeroAsc(int exercice);
    Optional<VersionSuivi> findByExerciceAndNumero(int exercice, int numero);
    List<VersionSuivi> findAllByOrderByExerciceDescNumeroDesc();
}
