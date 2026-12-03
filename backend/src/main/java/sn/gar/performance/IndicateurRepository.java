package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface IndicateurRepository extends JpaRepository<Indicateur, UUID> {
    List<Indicateur> findAllByOrderByCodeAsc();
    List<Indicateur> findByResultatAttenduIdInOrderByCodeAsc(Collection<UUID> resultats);
    boolean existsByCode(String code);
}
