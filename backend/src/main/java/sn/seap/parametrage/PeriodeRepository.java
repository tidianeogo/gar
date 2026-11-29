package sn.seap.parametrage;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PeriodeRepository extends JpaRepository<Periode, UUID> {
    List<Periode> findAllByOrderByDebutAsc();
    List<Periode> findByStatutOrderByDebutAsc(String statut);
    Optional<Periode> findByCode(String code);
    List<Periode> findByFinLessThanEqualOrderByFinAsc(LocalDate fin);
    boolean existsByCode(String code);
}
