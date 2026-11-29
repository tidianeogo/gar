package sn.seap.saisie;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DeclDecaissementRepository extends JpaRepository<DeclDecaissement, UUID> {
    List<DeclDecaissement> findByNoeudIdAndPeriodeIdOrderByCreeLeDesc(UUID noeudId, UUID periodeId);
    List<DeclDecaissement> findByNoeudIdOrderByCreeLeDesc(UUID noeudId);
    List<DeclDecaissement> findByAgentIdOrderByModifieLeDesc(UUID agentId);
    List<DeclDecaissement> findByStatutIn(Collection<StatutDeclaration> s);

    interface Cumul { BigDecimal getEngage(); BigDecimal getLiquide(); BigDecimal getPaye(); }

    /** Cumul des décaissements retenus jusqu'à la fin d'une période. */
    @Query("""
        select coalesce(sum(d.montantEngage),0) as engage, coalesce(sum(d.montantLiquide),0) as liquide,
               coalesce(sum(d.montantPaye),0) as paye
        from DeclDecaissement d, sn.seap.parametrage.Periode p
        where d.periodeId = p.id and d.noeudId = ?1 and d.statut in ?3 and p.fin <= ?2""")
    Cumul cumulJusqua(UUID noeudId, LocalDate fin, Collection<StatutDeclaration> statuts);
}
