package sn.seap.saisie;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/pieces")
public class PieceController {
    private final PieceService service;

    public PieceController(PieceService service) { this.service = service; }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> deposer(@RequestParam String objetType, @RequestParam UUID objetId,
                                       @RequestParam("fichier") MultipartFile fichier,
                                       @RequestParam(required = false) BigDecimal latitude,
                                       @RequestParam(required = false) BigDecimal longitude,
                                       @RequestParam(required = false) String categorie) {
        Piece p = service.deposer(objetType, objetId, fichier, latitude, longitude, categorie);
        return Map.of("id", p.getId(), "nomFichier", p.getNomFichier(), "empreinteSha256", p.getEmpreinteSha256());
    }

    @GetMapping("/{id}/lien")
    public Map<String, String> lien(@PathVariable UUID id) { return service.lien(id); }

    @DeleteMapping("/{id}")
    public void supprimer(@PathVariable UUID id) { service.supprimer(id); }
}
