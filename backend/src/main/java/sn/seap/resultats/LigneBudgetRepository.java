package sn.seap.resultats;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface LigneBudgetRepository extends JpaRepository<LigneBudget, UUID> {
    List<LigneBudget> findByNoeudIdOrderByExerciceAscLibelleAsc(UUID noeudId);
}
