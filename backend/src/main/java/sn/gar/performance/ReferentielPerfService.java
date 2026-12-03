package sn.gar.performance;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.gar.acces.RoleMetier.Permission;
import sn.gar.commun.ApiException;
import sn.gar.commun.AuditService;
import sn.gar.resultats.Noeud;
import sn.gar.resultats.NoeudRepository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;

import static sn.gar.performance.HabilitationsPerf.*;

/**
 * Référentiel du cadre de performance (UC-PERF-01, écran E-01) : objectifs généraux et spécifiques,
 * rattachement des actions, résultats attendus et indicateurs. Les programmes et les actions sont les
 * nœuds de rang 1 et 2 de l'arbre. Aucun élément n'est supprimé : il est rendu obsolète (PERF-06).
 */
@Service
public class ReferentielPerfService {
    public static final Set<String> FORMATS = Set.of("NOMBRE", "POURCENTAGE", "DATE");
    public static final Set<String> SENS = Set.of("HAUSSE", "BAISSE");
    public static final Set<String> PERIODICITES = Set.of("TRIMESTRIELLE", "SEMESTRIELLE");

    private final ObjectifPerfRepository objectifs;
    private final ActionObjectifRepository rattachements;
    private final ResultatAttenduRepository resultats;
    private final IndicateurRepository indicateurs;
    private final NoeudRepository noeuds;
    private final HabilitationsPerf hab;
    private final AuditService audit;
    private final VerrouReferentielRepository verrous;

    public ReferentielPerfService(ObjectifPerfRepository objectifs, ActionObjectifRepository rattachements,
                                  ResultatAttenduRepository resultats, IndicateurRepository indicateurs,
                                  NoeudRepository noeuds, HabilitationsPerf hab, AuditService audit,
                                  VerrouReferentielRepository verrous) {
        this.objectifs = objectifs; this.rattachements = rattachements; this.resultats = resultats;
        this.indicateurs = indicateurs; this.noeuds = noeuds; this.hab = hab; this.audit = audit; this.verrous = verrous;
    }

    // ================================================================ vues

    /** valider : franchir l'étape en attente de l'élément (validation sectorielle ou centrale). */
    public record Droits(boolean ecrire, boolean valider, boolean retourner) {}
    public record ElementVue(UUID id, String type, String code, String libelle, String statut, Integer anneeFinValidite,
                             String etat, String motif, UUID parentId, Droits droits, Map<String, Object> details,
                             String prochaineEtape) {}
    public record VerrouVue(int exercice, boolean verrouille, String motif, OffsetDateTime modifieLe, boolean peutModifier) {}
    public record ProgrammeVue(UUID id, String code, String libelle, List<ActionVue> actions, Droits droits) {}
    public record ActionVue(UUID id, String code, String libelle, UUID objectifSpecifiqueId) {}
    public record Referentiel(List<ProgrammeVue> programmes, List<ElementVue> objectifs, List<ElementVue> resultats,
                              List<ElementVue> indicateurs, Droits droitsMinistere, VerrouVue verrou) {}

    @Transactional(readOnly = true)
    public Referentiel lire() {
        List<ProgrammeVue> progs = new ArrayList<>();
        Set<UUID> actionsVisibles = new HashSet<>();
        Set<UUID> progsVisibles = new HashSet<>();
        for (Noeud p : noeuds.findByParentIdIsNullOrderByCodeAsc()) {
            if (!hab.peutVoir(p)) continue;
            progsVisibles.add(p.getId());
            List<ActionVue> acts = new ArrayList<>();
            for (Noeud a : noeuds.findByParentIdOrderByCodeAsc(p.getId())) {
                if (!hab.peutVoir(a)) continue;
                actionsVisibles.add(a.getId());
                acts.add(new ActionVue(a.getId(), a.getCode(), a.getLibelle(),
                        rattachements.findByActionId(a.getId()).map(ActionObjectif::getObjectifId).orElse(null)));
            }
            progs.add(new ProgrammeVue(p.getId(), p.getCode(), p.getLibelle(), acts, droits(p)));
        }
        List<ElementVue> obj = new ArrayList<>();
        for (ObjectifPerf o : objectifs.findAllByOrderByTypeAscCodeAsc()) {
            if (o.getProgrammeId() != null && !progsVisibles.contains(o.getProgrammeId())) continue;
            obj.add(vue(o));
        }
        List<ResultatAttendu> ras = resultats.findByActionIdInOrderByCodeAsc(actionsVisibles);
        Map<UUID, ResultatAttendu> raParId = new HashMap<>();
        ras.forEach(r -> raParId.put(r.getId(), r));
        List<ElementVue> res = ras.stream().map(this::vue).toList();
        List<ElementVue> ind = indicateurs.findByResultatAttenduIdInOrderByCodeAsc(raParId.keySet()).stream()
                .map(i -> vue(i, raParId.get(i.getResultatAttenduId()))).toList();
        Droits m = new Droits(hab.peutGlobal(Permission.ECRIRE_REFERENTIEL), false, hab.peutGlobal(Permission.RETOURNER_PERF));
        return new Referentiel(progs, obj, res, ind, m, verrou(exerciceCourant()));
    }

    private Droits droits(Noeud n) {
        return new Droits(hab.peut(n, Permission.ECRIRE_REFERENTIEL), false, hab.peut(n, Permission.RETOURNER_PERF));
    }

    /** Droits sur un élément : la validation dépend de l'étape en attente (RPROG / DAGE puis DGB / DPB). */
    private Droits droits(Noeud n, ElementReferentiel e) {
        boolean avancer = Circuit.REFERENTIEL.etape(e.getEtat()).map(x -> hab.peut(n, x.permission())).orElse(false);
        return new Droits(hab.peut(n, Permission.ECRIRE_REFERENTIEL), avancer, hab.peut(n, Permission.RETOURNER_PERF) || avancer);
    }

    private static String prochaine(ElementReferentiel e) {
        return Circuit.REFERENTIEL.etape(e.getEtat()).map(x -> x.libelle() + " (" + x.acteur() + ")").orElse(null);
    }

    // ================================================================ verrouillage (PO-PERF-01/02)

    private static int exerciceCourant() { return java.time.LocalDate.now().getYear(); }

    public VerrouVue verrou(int exercice) {
        VerrouReferentiel v = verrous.findByExercice(exercice).orElse(null);
        return new VerrouVue(exercice, v != null && v.isVerrouille(), v == null ? null : v.getMotif(),
                v == null ? null : v.getModifieLe(), hab.peutGlobal(Permission.VALIDER_CENTRAL));
    }

    /** La DGB / DPB verrouille (ou déverrouille, motif requis) le référentiel d'un exercice. */
    @Transactional
    public VerrouVue verrouiller(int exercice, boolean verrouille, String motif) {
        hab.exiger(null, Permission.VALIDER_CENTRAL, "verrouiller le référentiel (DGB / DPB)");
        if (!verrouille && (motif == null || motif.isBlank())) throw ApiException.invalide("Motif du déverrouillage requis");
        VerrouReferentiel v = verrous.findByExercice(exercice).orElseGet(() -> {
            VerrouReferentiel n = new VerrouReferentiel();
            n.setExercice(exercice);
            return n;
        });
        v.setVerrouille(verrouille);
        v.setMotif(motif == null || motif.isBlank() ? null : motif.trim());
        v.setModifiePar(hab.moi());
        v.setModifieLe(OffsetDateTime.now());
        verrous.save(v);
        audit.tracer(verrouille ? "REFERENTIEL_VERROUILLE" : "REFERENTIEL_DEVERROUILLE", "REFERENTIEL", null,
                "Exercice " + exercice + (v.getMotif() != null ? " ; motif : " + v.getMotif() : ""));
        return verrou(exercice);
    }

    private void exigerNonVerrouille(String quoi) {
        if (verrous.findByExercice(exerciceCourant()).map(VerrouReferentiel::isVerrouille).orElse(false))
            throw ApiException.conflit("Référentiel " + exerciceCourant() + " verrouillé par la DGB / DPB : impossible de " + quoi
                    + " en cours d'exercice (déverrouillage motivé requis)");
    }

    private ElementVue vue(ObjectifPerf o) {
        Noeud p = o.getProgrammeId() == null ? null : noeuds.findById(o.getProgrammeId()).orElse(null);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("programmeId", o.getProgrammeId());
        d.put("objectifGeneralId", o.getObjectifGeneralId());
        d.put("actions", rattachements.findByObjectifId(o.getId()).stream().map(ActionObjectif::getActionId).toList());
        return new ElementVue(o.getId(), o.getType(), o.getCode(), o.getLibelle(), o.getStatut(), o.getAnneeFinValidite(),
                o.getEtat(), o.getMotif(), "SPECIFIQUE".equals(o.getType()) ? o.getObjectifGeneralId() : null, droits(p, o), d, prochaine(o));
    }

    private ElementVue vue(ResultatAttendu r) {
        Noeud a = noeuds.findById(r.getActionId()).orElse(null);
        return new ElementVue(r.getId(), "RESULTAT", r.getCode(), r.getLibelle(), r.getStatut(), r.getAnneeFinValidite(),
                r.getEtat(), r.getMotif(), r.getActionId(), droits(a, r), Map.of(), prochaine(r));
    }

    private ElementVue vue(Indicateur i, ResultatAttendu r) {
        Noeud a = r == null ? null : noeuds.findById(r.getActionId()).orElse(null);
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("descriptionLongue", i.getDescriptionLongue());
        d.put("format", i.getFormat());
        d.put("unite", i.getUnite());
        d.put("sensSouhaite", i.getSensSouhaite());
        d.put("periodiciteMesure", i.getPeriodiciteMesure());
        d.put("poids", i.getPoids());
        d.put("actionId", r == null ? null : r.getActionId());
        return new ElementVue(i.getId(), "INDICATEUR", i.getCode(), i.getLibelle(), i.getStatut(), i.getAnneeFinValidite(),
                i.getEtat(), i.getMotif(), i.getResultatAttenduId(), droits(a, i), d, prochaine(i));
    }

    // ================================================================ écriture

    public record ObjectifForm(String type, String code, String libelle, UUID programmeId, UUID objectifGeneralId, List<UUID> actions) {}
    public record ResultatForm(String code, String libelle, UUID actionId) {}
    public record IndicateurForm(String code, String libelle, String descriptionLongue, String format, String unite,
                                 String sensSouhaite, String periodiciteMesure, BigDecimal poids, UUID resultatAttenduId) {}

    @Transactional
    public ObjectifPerf creerObjectif(ObjectifForm f) {
        exigerNonVerrouille("créer un objectif");
        ObjectifPerf o = new ObjectifPerf();
        o.setType("SPECIFIQUE".equals(f.type()) ? "SPECIFIQUE" : "GENERAL");
        appliquer(o, f);
        o.setCode(codeLibre(f.code(), "SPECIFIQUE".equals(o.getType())
                ? "OS-" + hab.noeud(o.getProgrammeId()).getCode() : "OG", objectifs::existsByCode));
        o.setAuteurId(hab.moi());
        objectifs.save(o);
        rattacher(o, f.actions());
        audit.tracer("OBJECTIF_CREE", "OBJECTIF_PERF", o.getId(), o.getCode() + " « " + o.getLibelle() + " »");
        return o;
    }

    @Transactional
    public void modifierObjectif(UUID id, ObjectifForm f) {
        ObjectifPerf o = objectif(id);
        avantModification(o, programme(o));
        appliquer(o, f);
        objectifs.save(o);
        if (f.actions() != null) rattacher(o, f.actions());
        audit.tracer("OBJECTIF_MODIFIE", "OBJECTIF_PERF", o.getId(), o.getCode() + " « " + o.getLibelle() + " »");
    }

    private void appliquer(ObjectifPerf o, ObjectifForm f) {
        if (f.libelle() == null || f.libelle().isBlank()) throw ApiException.invalide("Libellé de l'objectif requis");
        if (f.libelle().length() > 250) throw ApiException.invalide("Libellé limité à 250 caractères");
        o.setLibelle(f.libelle().trim());
        if ("SPECIFIQUE".equals(o.getType())) {
            if (f.programmeId() == null) throw ApiException.invalide("Programme requis pour un objectif spécifique");
            Noeud p = hab.noeud(f.programmeId());
            if (p.getParentId() != null) throw ApiException.invalide("Un objectif spécifique se rattache à un programme");
            hab.exiger(p, Permission.ECRIRE_REFERENTIEL, "modifier le référentiel");
            if (f.objectifGeneralId() != null) {
                ObjectifPerf og = objectif(f.objectifGeneralId());
                if (!"GENERAL".equals(og.getType())) throw ApiException.invalide("L'objectif de rattachement doit être un objectif général");
            }
            o.setProgrammeId(p.getId());
            o.setObjectifGeneralId(f.objectifGeneralId());
        } else {
            hab.exiger(null, Permission.ECRIRE_REFERENTIEL, "modifier le référentiel du ministère");
        }
    }

    /** Les actions portées par l'objectif spécifique appartiennent à son programme (contrôle de la chaîne). */
    private void rattacher(ObjectifPerf o, List<UUID> actions) {
        if (actions == null || !"SPECIFIQUE".equals(o.getType())) return;
        for (ActionObjectif r : rattachements.findByObjectifId(o.getId()))
            if (!actions.contains(r.getActionId())) rattachements.delete(r);
        for (UUID aid : actions) {
            Noeud a = hab.noeud(aid);
            if (!o.getProgrammeId().equals(a.getParentId()))
                throw ApiException.invalide("L'action " + a.getCode() + " n'appartient pas au programme de l'objectif");
            ActionObjectif r = rattachements.findByActionId(aid).orElseGet(ActionObjectif::new);
            r.setActionId(aid);
            r.setObjectifId(o.getId());
            rattachements.save(r);
        }
    }

    @Transactional
    public ResultatAttendu creerResultat(ResultatForm f) {
        exigerNonVerrouille("créer un résultat attendu");
        ResultatAttendu r = new ResultatAttendu();
        appliquer(r, f);
        r.setCode(codeLibre(f.code(), "RA-" + hab.noeud(r.getActionId()).getCode(), resultats::existsByCode));
        r.setAuteurId(hab.moi());
        resultats.save(r);
        audit.tracer("RESULTAT_CREE", "RESULTAT_ATTENDU", r.getId(), r.getCode() + " « " + r.getLibelle() + " »");
        return r;
    }

    @Transactional
    public void modifierResultat(UUID id, ResultatForm f) {
        ResultatAttendu r = resultat(id);
        avantModification(r, hab.noeud(r.getActionId()));
        appliquer(r, f);
        resultats.save(r);
        audit.tracer("RESULTAT_MODIFIE", "RESULTAT_ATTENDU", r.getId(), r.getCode() + " « " + r.getLibelle() + " »");
    }

    private void appliquer(ResultatAttendu r, ResultatForm f) {
        if (f.libelle() == null || f.libelle().isBlank()) throw ApiException.invalide("Libellé du résultat attendu requis");
        if (f.actionId() == null) throw ApiException.invalide("Action requise pour un résultat attendu");
        Noeud a = hab.noeud(f.actionId());
        if (a.getProfondeur() != 1) throw ApiException.invalide("Un résultat attendu se rattache à une action");
        hab.exiger(a, Permission.ECRIRE_REFERENTIEL, "modifier le référentiel");
        r.setLibelle(f.libelle().trim());
        r.setActionId(a.getId());
    }

    @Transactional
    public Indicateur creerIndicateur(IndicateurForm f) {
        exigerNonVerrouille("créer un indicateur");
        Indicateur i = new Indicateur();
        ResultatAttendu r = appliquer(i, f);
        i.setCode(codeLibre(f.code(), "IND-" + hab.noeud(r.getActionId()).getCode(), indicateurs::existsByCode));
        i.setAuteurId(hab.moi());
        indicateurs.save(i);
        audit.tracer("INDICATEUR_CREE", "INDICATEUR", i.getId(), i.getCode() + " « " + i.getLibelle() + " »");
        return i;
    }

    @Transactional
    public void modifierIndicateur(UUID id, IndicateurForm f) {
        Indicateur i = indicateur(id);
        avantModification(i, action(i));
        appliquer(i, f);
        indicateurs.save(i);
        audit.tracer("INDICATEUR_MODIFIE", "INDICATEUR", i.getId(), i.getCode() + " « " + i.getLibelle() + " »");
    }

    private ResultatAttendu appliquer(Indicateur i, IndicateurForm f) {
        if (f.libelle() == null || f.libelle().isBlank()) throw ApiException.invalide("Libellé de l'indicateur requis");
        if (f.resultatAttenduId() == null) throw ApiException.invalide("Résultat attendu requis pour un indicateur");
        if (!FORMATS.contains(f.format())) throw ApiException.invalide("Format : NOMBRE, POURCENTAGE ou DATE");
        if ("NOMBRE".equals(f.format()) && (f.unite() == null || f.unite().isBlank()))
            throw ApiException.invalide("Unité requise pour un indicateur de format nombre");
        if (!SENS.contains(f.sensSouhaite())) throw ApiException.invalide("Sens d'amélioration : HAUSSE ou BAISSE");
        String per = f.periodiciteMesure() == null ? "TRIMESTRIELLE" : f.periodiciteMesure();
        if (!PERIODICITES.contains(per)) throw ApiException.invalide("Périodicité : TRIMESTRIELLE ou SEMESTRIELLE");
        if (f.poids() != null && f.poids().signum() <= 0) throw ApiException.invalide("La pondération doit être positive");
        ResultatAttendu r = resultat(f.resultatAttenduId());
        hab.exiger(hab.noeud(r.getActionId()), Permission.ECRIRE_REFERENTIEL, "modifier le référentiel");
        i.setLibelle(f.libelle().trim());
        i.setDescriptionLongue(f.descriptionLongue());
        i.setFormat(f.format());
        i.setUnite("POURCENTAGE".equals(f.format()) ? "%" : f.unite());
        i.setSensSouhaite(f.sensSouhaite());
        i.setPeriodiciteMesure(per);
        if (f.poids() != null) i.setPoids(f.poids());
        i.setResultatAttenduId(r.getId());
        return r;
    }

    /** Un élément soumis est figé ; un élément validé modifié repasse en brouillon et doit être revalidé. */
    private void avantModification(ElementReferentiel e, Noeud n) {
        hab.exiger(n, Permission.ECRIRE_REFERENTIEL, "modifier le référentiel");
        if (Circuit.REFERENTIEL.enCircuit(e.getEtat()))
            throw ApiException.conflit("Élément en cours de validation : il doit être validé ou renvoyé avant toute modification");
        if ("OBSOLETE".equals(e.getStatut())) throw ApiException.conflit("Élément obsolète : il n'est plus modifiable");
        if (VALIDE.equals(e.getEtat())) {
            exigerNonVerrouille("modifier un élément publié");
            e.setEtat(BROUILLON);
            e.setValidePar(null);
            e.setValideLe(null);
        }
    }

    // ================================================================ workflow et cycle de vie

    public record TransitionForm(String motif, Integer anneeFinValidite) {}

    @Transactional
    public void transition(String type, UUID id, String action, TransitionForm f) {
        ElementReferentiel e = element(type, id);
        Noeud n = porteur(e);
        String av = e.getEtat();
        switch (action) {
            case "soumettre" -> {
                hab.exiger(n, Permission.ECRIRE_REFERENTIEL, "soumettre le référentiel");
                hab.exigerEtat(e.getEtat(), BROUILLON, "Seul un élément en brouillon peut être soumis");
                controlerChaine(e);
                e.setEtat(SOUMIS);
                e.setSoumisLe(OffsetDateTime.now());
                e.setAuteurId(hab.moi());
                e.setMotif(null);
                e.setValidePar(null);
                e.setValideLe(null);
            }
            case "valider", "rejeter" -> {
                Circuit.Etape x = Circuit.REFERENTIEL.etape(e.getEtat()).orElseThrow(() -> ApiException.conflit(
                        "Aucune étape de validation en attente (état " + e.getEtat() + ")"));
                if (!hab.peut(n, x.permission()))
                    throw ApiException.interdit("L'étape « " + x.libelle() + " » revient à : " + x.acteur());
                hab.exigerAutreQueAuteur(e.getAuteurId());
                if ("valider".equals(action)) {
                    hab.exigerAutreQueValideurPrecedent(e.getValidePar());
                    e.setEtat(x.vers());
                    e.setValidePar(hab.moi());
                    e.setValideLe(OffsetDateTime.now());
                } else {
                    exigerMotif(f);
                    e.setEtat(BROUILLON);
                    e.setMotif(f.motif());
                    e.setValidePar(null);
                    e.setValideLe(null);
                }
            }
            case "retourner" -> {
                boolean avancer = Circuit.REFERENTIEL.etape(e.getEtat()).map(x -> hab.peut(n, x.permission())).orElse(false);
                if (!hab.peut(n, Permission.RETOURNER_PERF) && !avancer)
                    throw ApiException.interdit("Votre profil ne permet pas de renvoyer pour correction");
                if (BROUILLON.equals(e.getEtat())) throw ApiException.conflit("L'élément est déjà en brouillon");
                if (VALIDE.equals(e.getEtat())) exigerNonVerrouille("renvoyer un élément publié");
                exigerMotif(f);
                e.setEtat(BROUILLON);
                e.setMotif(f.motif());
                e.setValidePar(null);
                e.setValideLe(null);
            }
            case "obsolete" -> {
                exigerNonVerrouille("rendre obsolète un élément");
                hab.exiger(n, Permission.ECRIRE_REFERENTIEL, "rendre obsolète un élément du référentiel");
                if (f == null || f.anneeFinValidite() == null) throw ApiException.invalide("Dernière année de validité requise");
                e.setStatut("OBSOLETE");
                e.setAnneeFinValidite(f.anneeFinValidite());
            }
            case "reactiver" -> {
                hab.exiger(n, Permission.ECRIRE_REFERENTIEL, "réactiver un élément du référentiel");
                e.setStatut("ACTIF");
                e.setAnneeFinValidite(null);
            }
            default -> throw ApiException.invalide("Action inconnue : " + action);
        }
        enregistrer(e);
        audit.tracer("REFERENTIEL_" + action.toUpperCase(Locale.ROOT), type.toUpperCase(Locale.ROOT), id,
                e.getCode() + " : " + av + " → " + e.getEtat() + " ; statut " + e.getStatut()
                        + (e.getMotif() != null ? " ; motif : " + e.getMotif() : ""));
    }

    private static void exigerMotif(TransitionForm f) {
        if (f == null || f.motif() == null || f.motif().isBlank()) throw ApiException.invalide("Motif requis");
    }

    /** SA-1 : chaque objectif spécifique a son programme et son objectif général, chaque résultat son action, chaque indicateur son résultat. */
    private void controlerChaine(ElementReferentiel e) {
        if (e instanceof ObjectifPerf o && "SPECIFIQUE".equals(o.getType())) {
            if (o.getObjectifGeneralId() == null) throw ApiException.invalide("Rattachement manquant : objectif général de " + o.getCode());
            if (rattachements.findByObjectifId(o.getId()).isEmpty())
                throw ApiException.invalide("Rattachement manquant : aucune action ne porte l'objectif " + o.getCode());
        }
        if (e instanceof ResultatAttendu r && rattachements.findByActionId(r.getActionId()).isEmpty())
            throw ApiException.invalide("Rattachement manquant : l'action de " + r.getCode() + " ne répond à aucun objectif spécifique");
        if (e instanceof Indicateur i && resultats.findById(i.getResultatAttenduId()).isEmpty())
            throw ApiException.invalide("Rattachement manquant : résultat attendu de " + i.getCode());
    }

    // ================================================================ accès

    private ElementReferentiel element(String type, UUID id) {
        return switch (type) {
            case "objectifs" -> objectif(id);
            case "resultats" -> resultat(id);
            case "indicateurs" -> indicateur(id);
            default -> throw ApiException.invalide("Type inconnu : " + type);
        };
    }

    private void enregistrer(ElementReferentiel e) {
        if (e instanceof ObjectifPerf o) objectifs.save(o);
        else if (e instanceof ResultatAttendu r) resultats.save(r);
        else if (e instanceof Indicateur i) indicateurs.save(i);
    }

    private Noeud porteur(ElementReferentiel e) {
        if (e instanceof ObjectifPerf o) return programme(o);
        if (e instanceof ResultatAttendu r) return hab.noeud(r.getActionId());
        return action((Indicateur) e);
    }

    private Noeud programme(ObjectifPerf o) { return o.getProgrammeId() == null ? null : hab.noeud(o.getProgrammeId()); }

    public Noeud action(Indicateur i) { return hab.noeud(resultat(i.getResultatAttenduId()).getActionId()); }

    public ObjectifPerf objectif(UUID id) { return objectifs.findById(id).orElseThrow(() -> ApiException.introuvable("Objectif")); }
    public ResultatAttendu resultat(UUID id) { return resultats.findById(id).orElseThrow(() -> ApiException.introuvable("Résultat attendu")); }
    public Indicateur indicateur(UUID id) { return indicateurs.findById(id).orElseThrow(() -> ApiException.introuvable("Indicateur")); }

    /** Indicateurs actifs d'une action pour un exercice (un indicateur obsolète reste proposé jusqu'à sa dernière année). */
    public List<Indicateur> indicateursAction(UUID actionId, int exercice) {
        List<UUID> ras = resultats.findByActionIdInOrderByCodeAsc(List.of(actionId)).stream()
                .filter(r -> actif(r, exercice)).map(ResultatAttendu::getId).toList();
        return indicateurs.findByResultatAttenduIdInOrderByCodeAsc(ras).stream().filter(i -> actif(i, exercice)).toList();
    }

    public List<ResultatAttendu> resultatsAction(UUID actionId, int exercice) {
        return resultats.findByActionIdInOrderByCodeAsc(List.of(actionId)).stream().filter(r -> actif(r, exercice)).toList();
    }

    public static boolean actif(ElementReferentiel e, int exercice) {
        return !"OBSOLETE".equals(e.getStatut()) || (e.getAnneeFinValidite() != null && e.getAnneeFinValidite() >= exercice);
    }

    private static String codeLibre(String demande, String prefixe, java.util.function.Predicate<String> existe) {
        if (demande != null && !demande.isBlank()) {
            if (existe.test(demande.trim())) throw ApiException.conflit("Le code " + demande.trim() + " existe déjà");
            return demande.trim();
        }
        for (int k = 1; ; k++) {
            String c = prefixe + "-" + String.format("%02d", k);
            if (!existe.test(c)) return c;
        }
    }
}
