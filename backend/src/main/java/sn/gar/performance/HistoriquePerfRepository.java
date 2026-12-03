package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface HistoriquePerfRepository extends JpaRepository<HistoriquePerf, UUID> {
    List<HistoriquePerf> findByObjetAndExerciceOrderByCreeLeDesc(String objet, int exercice);
}
