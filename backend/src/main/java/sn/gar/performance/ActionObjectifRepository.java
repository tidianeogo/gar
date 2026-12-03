package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface ActionObjectifRepository extends JpaRepository<ActionObjectif, UUID> {
    Optional<ActionObjectif> findByActionId(UUID actionId);
    List<ActionObjectif> findByObjectifId(UUID objectifId);
}
