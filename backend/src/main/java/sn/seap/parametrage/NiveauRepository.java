package sn.seap.parametrage;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NiveauRepository extends JpaRepository<Niveau, UUID> {
    List<Niveau> findAllByOrderByRangAsc();
    Optional<Niveau> findByRang(int rang);
}
