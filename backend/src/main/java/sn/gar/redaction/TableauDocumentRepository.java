package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface TableauDocumentRepository extends JpaRepository<TableauDocument, UUID> {
    List<TableauDocument> findBySectionIdOrderByOrdreAsc(UUID sectionId);
    List<TableauDocument> findBySectionIdIn(Collection<UUID> sections);
}
