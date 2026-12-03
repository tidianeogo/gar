package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface ObjectifPerfRepository extends JpaRepository<ObjectifPerf, UUID> {
    List<ObjectifPerf> findAllByOrderByTypeAscCodeAsc();
    List<ObjectifPerf> findByProgrammeId(UUID programmeId);
    boolean existsByCode(String code);
}
