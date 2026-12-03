package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface ResultatAttenduRepository extends JpaRepository<ResultatAttendu, UUID> {
    List<ResultatAttendu> findAllByOrderByCodeAsc();
    List<ResultatAttendu> findByActionIdInOrderByCodeAsc(Collection<UUID> actions);
    boolean existsByCode(String code);
}
