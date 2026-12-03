package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface CampagneCmrRepository extends JpaRepository<CampagneCmr, UUID> {
    Optional<CampagneCmr> findByExercice(int exercice);
    List<CampagneCmr> findAllByOrderByExerciceDesc();
}
