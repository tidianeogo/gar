package sn.seap.acces;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UniteOrgRepository extends JpaRepository<UniteOrg, UUID> {
    List<UniteOrg> findAllByOrderByCheminAsc();
    List<UniteOrg> findByCheminStartingWith(String prefixe);
    boolean existsByParentId(UUID parentId);
}
