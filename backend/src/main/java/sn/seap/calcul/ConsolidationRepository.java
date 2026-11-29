package sn.seap.calcul;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConsolidationRepository extends JpaRepository<Consolidation, UUID> {
    Optional<Consolidation> findByNoeudIdAndPeriodeId(UUID noeudId, UUID periodeId);
    List<Consolidation> findByPeriodeIdAndNoeudIdIn(UUID periodeId, Collection<UUID> noeuds);
    List<Consolidation> findByNoeudId(UUID noeudId);
}
