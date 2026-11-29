package sn.seap.parametrage;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModelePhasageRepository extends JpaRepository<ModelePhasage, UUID> {
    List<ModelePhasage> findAllByOrderByLibelleAsc();
    Optional<ModelePhasage> findByCode(String code);
}
