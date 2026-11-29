package sn.seap.saisie;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DeclAvancementRepository extends JpaRepository<DeclAvancement, UUID> {
    List<DeclAvancement> findByNoeudIdAndPeriodeIdOrderByVersionDesc(UUID noeudId, UUID periodeId);
    List<DeclAvancement> findByNoeudIdOrderByCreeLeDesc(UUID noeudId);
    List<DeclAvancement> findByAgentIdOrderByModifieLeDesc(UUID agentId);
    List<DeclAvancement> findByStatutInAndNoeudIdIn(Collection<StatutDeclaration> s, Collection<UUID> noeuds);
    List<DeclAvancement> findByStatutIn(Collection<StatutDeclaration> s);

    /** Dernière déclaration retenue à la fin d'une période (cumul). */
    @Query("""
        select d from DeclAvancement d, sn.seap.parametrage.Periode p
        where d.periodeId = p.id and d.noeudId = ?1 and d.statut in ?3 and p.fin <= ?2
        order by p.fin desc, d.version desc""")
    List<DeclAvancement> retenuesJusqua(UUID noeudId, LocalDate fin, Collection<StatutDeclaration> statuts);
}
