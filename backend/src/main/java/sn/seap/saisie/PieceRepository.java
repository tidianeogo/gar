package sn.seap.saisie;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface PieceRepository extends JpaRepository<Piece, UUID> {
    List<Piece> findByObjetIdOrderByDeposeLeAsc(UUID objetId);
    long countByObjetId(UUID objetId);
    List<Piece> findByObjetIdIn(java.util.Collection<UUID> objetIds);
}
