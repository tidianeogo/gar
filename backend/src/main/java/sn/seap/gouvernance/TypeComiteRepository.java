package sn.seap.gouvernance;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TypeComiteRepository extends JpaRepository<TypeComite, UUID> {
    List<TypeComite> findAllByOrderByNiveauRangAscCodeAsc();
    Optional<TypeComite> findByCode(String code);
    boolean existsByCode(String code);
}
