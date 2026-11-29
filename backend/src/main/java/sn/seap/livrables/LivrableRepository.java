package sn.seap.livrables;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LivrableRepository extends JpaRepository<Livrable, UUID> {
    List<Livrable> findByNoeudIdOrderByEcheanceAscLibelleAsc(UUID noeudId);
    List<Livrable> findByNoeudIdIn(Collection<UUID> noeudIds);
    List<Livrable> findByStatut(String statut);
}
