package sn.seap.calcul;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlerteRepository extends JpaRepository<Alerte, UUID> {
    Optional<Alerte> findByNoeudIdAndPeriodeIdAndCodeRegle(UUID noeudId, UUID periodeId, String code);
    List<Alerte> findByNoeudIdAndPeriodeId(UUID noeudId, UUID periodeId);
    List<Alerte> findByStatutInOrderByCreeLeDesc(Collection<String> statuts);
    List<Alerte> findByPeriodeIdAndNoeudIdInAndStatutIn(UUID periodeId, Collection<UUID> noeuds, Collection<String> statuts);
}
