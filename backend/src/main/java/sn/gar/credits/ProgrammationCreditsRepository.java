package sn.gar.credits;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface ProgrammationCreditsRepository extends JpaRepository<ProgrammationCredits, UUID> {
    List<ProgrammationCredits> findByActionIdInAndExerciceIn(Collection<UUID> actions, Collection<Integer> exercices);
    Optional<ProgrammationCredits> findByActionIdAndExercice(UUID actionId, int exercice);
}
