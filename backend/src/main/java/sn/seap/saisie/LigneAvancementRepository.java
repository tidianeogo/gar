package sn.seap.saisie;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface LigneAvancementRepository extends JpaRepository<LigneAvancement, UUID> {
    List<LigneAvancement> findByDeclId(UUID declId);
    void deleteByDeclId(UUID declId);
}
