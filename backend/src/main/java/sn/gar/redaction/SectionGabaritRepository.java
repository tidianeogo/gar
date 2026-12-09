package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface SectionGabaritRepository extends JpaRepository<SectionGabarit, UUID> {
    List<SectionGabarit> findByGabaritIdOrderByOrdreAsc(UUID gabaritId);
}
