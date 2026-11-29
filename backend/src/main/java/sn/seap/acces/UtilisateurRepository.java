package sn.seap.acces;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, UUID> {
    Optional<Utilisateur> findByKeycloakSub(String sub);
    Optional<Utilisateur> findByIdentifiantIgnoreCase(String identifiant);
    List<Utilisateur> findAllByOrderByNomAscPrenomAsc();
    List<Utilisateur> findBySuperieurId(UUID superieurId);
    long countByStatut(String statut);
}
