package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface GabaritRepository extends JpaRepository<Gabarit, UUID> {
    List<Gabarit> findAllByOrderByTypeDocumentAscVersionDesc();
    List<Gabarit> findByTypeDocumentOrderByVersionDesc(String type);
    Optional<Gabarit> findFirstByTypeDocumentAndStatut(String type, String statut);
    boolean existsByCode(String code);
}
