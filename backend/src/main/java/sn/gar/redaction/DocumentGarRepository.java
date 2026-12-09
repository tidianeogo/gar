package sn.gar.redaction;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface DocumentGarRepository extends JpaRepository<DocumentGar, UUID> {
    List<DocumentGar> findByCampagneOrderByTypeDocumentAscCodeAsc(int campagne);
    List<DocumentGar> findByCampagneAndTypeDocument(int campagne, String type);
    Optional<DocumentGar> findByCampagneAndTypeDocumentAndProgrammeIdIsNull(int campagne, String type);
    Optional<DocumentGar> findByCampagneAndTypeDocumentAndProgrammeId(int campagne, String type, UUID programmeId);
    List<DocumentGar> findAllByOrderByCampagneDesc();
}
