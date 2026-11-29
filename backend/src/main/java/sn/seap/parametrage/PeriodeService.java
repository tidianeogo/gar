package sn.seap.parametrage;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Génération et cycle de vie des périodes de saisie. */
@Service
public class PeriodeService {
    private final PeriodeRepository repo;
    private final AuditService audit;

    public PeriodeService(PeriodeRepository repo, AuditService audit) {
        this.repo = repo;
        this.audit = audit;
    }

    /** Crée les périodes manquantes d'une année selon la périodicité (MOIS, TRIMESTRE, SEMESTRE). */
    @Transactional
    public List<Periode> generer(int annee, String periodicite, int joursLimite) {
        int mois = switch (periodicite) { case "MOIS" -> 1; case "SEMESTRE" -> 6; case "ANNEE" -> 12; default -> 3; };
        String prefixe = switch (periodicite) { case "MOIS" -> "M"; case "SEMESTRE" -> "S"; case "ANNEE" -> "A"; default -> "T"; };
        String[] noms = {"janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre"};
        List<Periode> creees = new ArrayList<>();
        LocalDate auj = LocalDate.now();
        for (int i = 0; i < 12 / mois; i++) {
            LocalDate debut = LocalDate.of(annee, i * mois + 1, 1);
            LocalDate fin = debut.plusMonths(mois).minusDays(1);
            String code = mois == 12 ? String.valueOf(annee) : annee + "-" + prefixe + (mois == 1 ? String.format("%02d", i + 1) : String.valueOf(i + 1));
            if (repo.existsByCode(code)) continue;
            Periode p = new Periode();
            p.setType(periodicite);
            p.setCode(code);
            p.setLibelle(switch (periodicite) {
                case "MOIS" -> noms[i].substring(0, 1).toUpperCase() + noms[i].substring(1) + " " + annee;
                case "SEMESTRE" -> (i + 1) + (i == 0 ? "er" : "e") + " semestre " + annee;
                case "ANNEE" -> "Année " + annee;
                default -> "T" + (i + 1) + " " + annee;
            });
            p.setDebut(debut);
            p.setFin(fin);
            p.setLimiteSaisie(fin.plusDays(joursLimite));
            p.setStatut(debut.isAfter(auj) ? "PREVUE" : (p.getLimiteSaisie().isBefore(auj) ? "CLOTUREE" : "OUVERTE"));
            creees.add(repo.save(p));
        }
        if (!creees.isEmpty()) audit.tracer("PERIODES_GENEREES", "PERIODE", annee, periodicite + " : " + creees.size() + " période(s)");
        return creees;
    }

    @Transactional
    public Periode changerStatut(java.util.UUID id, String statut) {
        if (!List.of("PREVUE", "OUVERTE", "EN_VALIDATION", "CLOTUREE").contains(statut))
            throw ApiException.invalide("Statut de période inconnu");
        Periode p = repo.findById(id).orElseThrow(() -> ApiException.introuvable("Période"));
        String avant = p.getStatut();
        p.setStatut(statut);
        audit.tracer("PERIODE_STATUT", "PERIODE", p.getCode(), avant + " → " + statut);
        return repo.save(p);
    }

    /** Période courante : la plus récente déjà commencée. */
    public Periode courante() {
        LocalDate auj = LocalDate.now();
        List<Periode> toutes = repo.findAllByOrderByDebutAsc();
        Periode res = null;
        for (Periode p : toutes) if (!p.getDebut().isAfter(auj)) res = p;
        if (res == null && !toutes.isEmpty()) res = toutes.get(0);
        return res;
    }
}
