package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface CommentaireDocumentRepository extends JpaRepository<CommentaireDocument, UUID> {
    List<CommentaireDocument> findByDocumentIdOrderByCreeLeAsc(UUID documentId);
}
