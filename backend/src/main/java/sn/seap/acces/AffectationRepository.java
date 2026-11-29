package sn.seap.acces;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AffectationRepository extends JpaRepository<Affectation, UUID> {
    List<Affectation> findByUtilisateurId(UUID utilisateurId);
    List<Affectation> findByNoeudId(UUID noeudId);
    List<Affectation> findByNoeudIdIn(java.util.Collection<UUID> ids);
    List<Affectation> findByRole(RoleMetier role);
}
