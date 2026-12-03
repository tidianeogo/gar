package sn.gar.performance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface EtatSaisiePerfRepository extends JpaRepository<EtatSaisiePerf, UUID> {
    Optional<EtatSaisiePerf> findByObjetAndActionIdAndExerciceAndVersion(String objet, UUID actionId, int exercice, int version);
    List<EtatSaisiePerf> findByObjetAndExerciceAndVersion(String objet, int exercice, int version);
    List<EtatSaisiePerf> findByEtat(String etat);
}
