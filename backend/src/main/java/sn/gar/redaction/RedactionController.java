package sn.gar.redaction;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import sn.gar.commun.ApiException;
import sn.gar.performance.HabilitationsPerf;
import sn.gar.acces.RoleMetier.Permission;

import java.nio.charset.StandardCharsets;
import java.util.*;

/** API du module Rédaction des documents (préfixe /api/redaction) : écrans E-DOC-01 à 03 et E-ADM-01. */
@RestController
@RequestMapping("/api/redaction")
public class RedactionController {
    private final RedactionService redaction;
    private final GabaritService gabarits;
    private final ExportDocument export;
    private final HabilitationsPerf hab;

    public RedactionController(RedactionService redaction, GabaritService gabarits, ExportDocument export, HabilitationsPerf hab) {
        this.redaction = redaction; this.gabarits = gabarits; this.export = export; this.hab = hab;
    }

    // ---------------------------------------------------------------- documents

    @GetMapping("/documents")
    public RedactionService.Documents documents(@RequestParam(required = false) Integer campagne) { return redaction.lister(campagne); }

    /** Ouverture manuelle des documents d'une campagne par la DPB (sinon automatique au passage en Version initiale). */
    @PostMapping("/documents/ouvrir")
    @Transactional
    public RedactionService.Ouverture ouvrir(@RequestParam int campagne) {
        if (!hab.peutGlobal(Permission.PILOTER_CAMPAGNE)) throw ApiException.interdit("La DPB ouvre les documents d'une campagne");
        return redaction.ouvrirDocuments(campagne);
    }

    @GetMapping("/documents/{id}")
    public RedactionService.DocumentVue document(@PathVariable UUID id) { return redaction.lire(id); }

    public record MotifForm(String motif) {}

    /** soumettre, valider, retourner, generer (recueil), transmettre */
    @PostMapping("/documents/{id}/{quoi:soumettre|valider|retourner|generer|transmettre}")
    public RedactionService.DocumentVue transition(@PathVariable UUID id, @PathVariable String quoi, @RequestBody(required = false) MotifForm f) {
        return redaction.transition(id, quoi, f == null ? null : f.motif());
    }

    @GetMapping("/documents/{id}/export")
    public ResponseEntity<byte[]> exporter(@PathVariable UUID id, @RequestParam(defaultValue = "pdf") String format) {
        RedactionService.DocumentVue d = redaction.pourExport(id);
        List<RedactionService.DocumentVue> paps = RedactionService.RECUEIL.equals(d.typeDocument()) ? redaction.papsDuRecueil(id) : List.of();
        boolean word = "docx".equalsIgnoreCase(format) || "word".equalsIgnoreCase(format);
        byte[] b = word ? export.word(d, paps) : export.pdf(d, paps);
        String nom = d.code() + "-" + d.statut().toLowerCase(Locale.ROOT) + (word ? ".docx" : ".pdf");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nom, StandardCharsets.UTF_8).build().toString())
                .contentType(word ? MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                        : MediaType.APPLICATION_PDF)
                .body(b);
    }

    public record CommentaireForm(UUID sectionId, String texte) {}

    @PostMapping("/documents/{id}/commentaires")
    public void commenter(@PathVariable UUID id, @RequestBody CommentaireForm f) {
        redaction.commenter(id, new RedactionService.CommentaireForm(f.sectionId(), f.texte()));
    }

    @PostMapping("/commentaires/{id}/traiter")
    public void traiter(@PathVariable UUID id) { redaction.traiterCommentaire(id); }

    // ---------------------------------------------------------------- sections

    @PutMapping("/sections/{id}")
    public void enregistrerSection(@PathVariable UUID id, @RequestBody RedactionService.SectionForm f) { redaction.enregistrerSection(id, f); }

    /** soumettre (rédacteur d'une section action), integrer, renvoyer (RPROG) */
    @PostMapping("/sections/{id}/{quoi:soumettre|integrer|renvoyer}")
    public void transitionSection(@PathVariable UUID id, @PathVariable String quoi, @RequestBody(required = false) MotifForm f) {
        redaction.transitionSection(id, quoi, f == null ? null : f.motif());
    }

    public record RedacteurForm(UUID utilisateurId) {}

    @PutMapping("/sections/{id}/redacteur")
    public void reattribuer(@PathVariable UUID id, @RequestBody RedacteurForm f) { redaction.reattribuer(id, f.utilisateurId()); }

    @PostMapping("/sections/{id}/tableaux")
    public void ajouterTableau(@PathVariable UUID id, @RequestBody RedactionService.TableauForm f) { redaction.ajouterTableau(id, f); }

    @DeleteMapping("/tableaux/{id}")
    public void retirerTableau(@PathVariable UUID id) { redaction.retirerTableau(id); }

    // ---------------------------------------------------------------- gabarits (E-ADM-01)

    @GetMapping("/gabarits")
    public GabaritService.Gabarits gabarits() { return gabarits.lister(); }

    @PostMapping("/gabarits")
    public GabaritService.GabaritVue nouvelleVersion(@RequestParam String type) { return gabarits.nouvelleVersion(type); }

    public record GabaritForm(Integer campagneDebut, List<GabaritService.SectionForm> sections) {}

    @PutMapping("/gabarits/{id}")
    public GabaritService.GabaritVue modifier(@PathVariable UUID id, @RequestBody GabaritForm f) {
        return gabarits.modifierSections(id, f.campagneDebut(), f.sections());
    }

    @PostMapping("/gabarits/{id}/activer")
    public GabaritService.GabaritVue activer(@PathVariable UUID id) { return gabarits.activer(id); }
}
