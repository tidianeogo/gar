package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface PrevisionBudgetRepository extends JpaRepository<PrevisionBudget, UUID> {
    List<PrevisionBudget> findByActionIdAndExercice(UUID actionId, int exercice);
    Optional<PrevisionBudget> findByActionIdAndExerciceAndTrimestreAndCategorie(UUID actionId, int exercice, int trimestre, String categorie);
    List<PrevisionBudget> findByExercice(int exercice);
}
