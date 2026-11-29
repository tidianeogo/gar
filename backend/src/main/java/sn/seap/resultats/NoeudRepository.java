package sn.seap.resultats;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface NoeudRepository extends JpaRepository<Noeud, UUID> {
    List<Noeud> findByParentIdOrderByCodeAsc(UUID parentId);
    List<Noeud> findByParentIdIsNullOrderByCodeAsc();
    List<Noeud> findByCheminStartingWithOrderByCheminAsc(String prefixe);
    List<Noeud> findByIdInOrderByProfondeurAscCodeAsc(Collection<UUID> ids);
    List<Noeud> findByNiveauId(UUID niveauId);
    boolean existsByParentId(UUID parentId);
    boolean existsByNiveauId(UUID niveauId);
    boolean existsByCode(String code);
    long countByParentId(UUID parentId);
    java.util.Optional<Noeud> findByCode(String code);
}
