package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface SectionDocumentRepository extends JpaRepository<SectionDocument, UUID> {
    List<SectionDocument> findByDocumentIdOrderByOrdreAsc(UUID documentId);
    List<SectionDocument> findByStatut(String statut);
}
