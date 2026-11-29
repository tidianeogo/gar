package sn.seap.saisie;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface ValidationRepository extends JpaRepository<Validation, UUID> {
    List<Validation> findByObjetIdOrderByHorodatageAsc(UUID objetId);
}
