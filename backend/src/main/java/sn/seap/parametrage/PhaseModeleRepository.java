package sn.seap.parametrage;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface PhaseModeleRepository extends JpaRepository<PhaseModele, UUID> {
    List<PhaseModele> findByModeleIdOrderByRangAsc(UUID modeleId);
    void deleteByModeleId(UUID modeleId);
}
