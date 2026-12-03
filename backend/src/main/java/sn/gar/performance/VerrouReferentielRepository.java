package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface VerrouReferentielRepository extends JpaRepository<VerrouReferentiel, UUID> {
    Optional<VerrouReferentiel> findByExercice(int exercice);
}
