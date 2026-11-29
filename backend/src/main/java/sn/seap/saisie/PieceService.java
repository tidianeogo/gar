package sn.seap.saisie;

import io.minio.*;
import io.minio.http.Method;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import sn.seap.acces.PerimetreService;
import sn.seap.acces.RoleMetier.Permission;
import sn.seap.commun.ApiException;
import sn.seap.commun.AuditService;
import sn.seap.commun.TenantContext;
import sn.seap.commun.UtilisateurCourant;
import sn.seap.config.SeapProperties;
import sn.seap.gouvernance.Comite;
import sn.seap.gouvernance.ComiteRepository;
import sn.seap.gouvernance.GouvernanceService;
import sn.seap.gouvernance.Reunion;
import sn.seap.gouvernance.ReunionRepository;
import sn.seap.livrables.Livrable;
import sn.seap.livrables.LivrableRepository;
import sn.seap.livrables.LivrableService;
import sn.seap.resultats.Noeud;
import sn.seap.resultats.NoeudRepository;

import java.io.InputStream;
import java.math.BigDecimal;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Pièces justificatives : fichiers hors de la base, dans MinIO (compatible S3), avec empreinte SHA-256
 * et géolocalisation éventuelle. Clé de stockage : {organisation}/{type}/{déclaration}/{pièce}.
 */
@Service
public class PieceService {
    private static final Logger LOG = LoggerFactory.getLogger(PieceService.class);
    private static final long TAILLE_MAX = 25L * 1024 * 1024;

    private final SeapProperties.Minio cfg;
    private final MinioClient client;
    private final MinioClient clientPublic;
    private final PieceRepository repo;
    private final DeclAvancementRepository declAv;
    private final DeclDecaissementRepository declDec;
    private final NoeudRepository noeuds;
    private final PerimetreService perimetre;
    private final UtilisateurCourant courant;
    private final AuditService audit;
    private final LivrableRepository livrables;
    private final ReunionRepository reunions;
    private final ComiteRepository comites;
    private final GouvernanceService gouvernance;
    private volatile boolean bucketPret;

    public PieceService(SeapProperties props, PieceRepository repo, DeclAvancementRepository declAv,
                        DeclDecaissementRepository declDec, NoeudRepository noeuds, PerimetreService perimetre,
                        UtilisateurCourant courant, AuditService audit, LivrableRepository livrables,
                        ReunionRepository reunions, ComiteRepository comites, GouvernanceService gouvernance) {
        this.cfg = props.minio();
        this.repo = repo; this.declAv = declAv; this.declDec = declDec; this.noeuds = noeuds;
        this.perimetre = perimetre; this.courant = courant; this.audit = audit;
        this.livrables = livrables; this.reunions = reunions; this.comites = comites; this.gouvernance = gouvernance;
        if (cfg != null && cfg.enabled()) {
            this.client = MinioClient.builder().endpoint(cfg.endpoint()).credentials(cfg.accessKey(), cfg.secretKey()).build();
            this.clientPublic = MinioClient.builder().endpoint(cfg.publicEndpoint() == null ? cfg.endpoint() : cfg.publicEndpoint())
                    .region("us-east-1").credentials(cfg.accessKey(), cfg.secretKey()).build();
        } else {
            this.client = null;
            this.clientPublic = null;
        }
    }

    private record Cible(Noeud noeud, String type, boolean agent, boolean editable) {}

    private Cible cible(String type, UUID objetId) {
        if (SaisieService.AVANCEMENT.equals(type)) {
            DeclAvancement d = declAv.findById(objetId).orElseThrow(() -> ApiException.introuvable("Déclaration"));
            Noeud n = noeuds.findById(d.getNoeudId()).orElseThrow();
            boolean agent = perimetre.peut(n, Permission.SAISIR_AVANCEMENT);
            if (!agent && !perimetre.peut(n, Permission.LIRE_SAISIES)) throw ApiException.interdit("Accès refusé");
            return new Cible(n, type, agent, StatutDeclaration.EDITABLES.contains(d.getStatut()));
        }
        if (SaisieService.DECAISSEMENT.equals(type)) {
            DeclDecaissement d = declDec.findById(objetId).orElseThrow(() -> ApiException.introuvable("Déclaration"));
            Noeud n = noeuds.findById(d.getNoeudId()).orElseThrow();
            boolean agent = perimetre.peut(n, Permission.SAISIR_DECAISSEMENT);
            if (!agent && !perimetre.peut(n, Permission.LIRE_SAISIES)) throw ApiException.interdit("Accès refusé");
            return new Cible(n, type, agent, StatutDeclaration.EDITABLES.contains(d.getStatut()));
        }
        if (LivrableService.LIVRABLE.equals(type)) {
            Livrable l = livrables.findById(objetId).orElseThrow(() -> ApiException.introuvable("Livrable"));
            Noeud n = noeuds.findById(l.getNoeudId()).orElseThrow();
            boolean agent = perimetre.peut(n, Permission.PLANIFIER) || perimetre.peut(n, Permission.SAISIR_AVANCEMENT);
            if (!agent && !perimetre.peut(n, Permission.LIRE)) throw ApiException.interdit("Accès refusé");
            return new Cible(n, type, agent, l.modifiable());
        }
        if (GouvernanceService.REUNION.equals(type)) {
            Reunion r = reunions.findById(objetId).orElseThrow(() -> ApiException.introuvable("Réunion"));
            Comite c = comites.findById(r.getComiteId()).orElseThrow();
            Noeud n = noeuds.findById(c.getNoeudId()).orElseThrow();
            boolean agent = perimetre.peut(n, Permission.PLANIFIER);
            if (!agent && !perimetre.peut(n, Permission.LIRE)) throw ApiException.interdit("Accès refusé");
            return new Cible(n, type, agent, !"ANNULEE".equals(r.getStatut()));
        }
        throw ApiException.invalide("Type d'objet inconnu");
    }

    public static SaisieVues.PieceVue vue(Piece x) {
        return new SaisieVues.PieceVue(x.getId(), x.getNomFichier(), x.getTypeMime(), x.getTaille(), x.getEmpreinteSha256(),
                x.getLatitude(), x.getLongitude(), x.getDeposeLe(), x.getCategorie());
    }

    @Transactional
    public Piece deposer(String type, UUID objetId, MultipartFile fichier, BigDecimal lat, BigDecimal lon) {
        return deposer(type, objetId, fichier, lat, lon, null);
    }

    @Transactional
    public Piece deposer(String type, UUID objetId, MultipartFile fichier, BigDecimal lat, BigDecimal lon, String categorie) {
        if (client == null) throw new ApiException(503, "Le stockage des pièces (MinIO) n'est pas configuré");
        Cible c = cible(type, objetId);
        if (!c.agent() || !c.editable()) throw ApiException.interdit(switch (type) {
            case "REUNION" -> "Seul le responsable du nœud peut joindre les documents d'une réunion (non annulée)";
            case "LIVRABLE" -> "Les pièces d'un livrable se joignent avant sa soumission, par le responsable ou l'agent du nœud";
            default -> "Seul l'agent peut joindre une pièce à un brouillon";
        });
        if (GouvernanceService.REUNION.equals(type) && (categorie == null || categorie.isBlank()))
            throw ApiException.invalide("Précisez la nature du document (compte rendu, liste de présence…)");
        if (fichier.isEmpty() || fichier.getSize() > TAILLE_MAX) throw ApiException.invalide("Fichier vide ou supérieur à 25 Mo");
        UUID id = UUID.randomUUID();
        String cle = TenantContext.require() + "/" + type.toLowerCase() + "/" + objetId + "/" + id;
        String sha;
        try {
            preparerBucket();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(fichier.getInputStream(), md)) {
                client.putObject(PutObjectArgs.builder().bucket(cfg.bucket()).object(cle)
                        .stream(in, fichier.getSize(), -1).contentType(typeMime(fichier.getContentType(), fichier.getOriginalFilename())).build());
            }
            sha = HexFormat.of().formatHex(md.digest());
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            LOG.error("Échec du dépôt dans MinIO", e);
            throw new ApiException(502, "Le dépôt du fichier a échoué");
        }
        Piece p = new Piece();
        p.setId(id);
        p.setObjetType(type);
        p.setObjetId(objetId);
        p.setNomFichier(fichier.getOriginalFilename() == null ? "piece" : fichier.getOriginalFilename());
        p.setTypeMime(typeMime(fichier.getContentType(), fichier.getOriginalFilename()));
        p.setTaille(fichier.getSize());
        p.setCleStockage(cle);
        p.setEmpreinteSha256(sha);
        p.setLatitude(lat);
        p.setLongitude(lon);
        p.setDeposePar(courant.id());
        p.setCategorie(categorie == null || categorie.isBlank() ? null : categorie.trim().toUpperCase());
        repo.save(p);
        audit.tracer("PIECE_DEPOSEE", type, objetId, p.getNomFichier() + (p.getCategorie() == null ? "" : " [" + p.getCategorie() + "]") + " sha256=" + sha);
        if (GouvernanceService.REUNION.equals(type)) gouvernance.documentModifie(objetId);
        return p;
    }

    /**
     * Dépôt sans contrôle de droits, réservé au jeu de démonstration : le fichier est envoyé dans MinIO
     * s'il est configuré (sinon seule la fiche est créée).
     */
    @Transactional
    public Piece deposerSysteme(String type, UUID objetId, String categorie, String nom, byte[] contenu,
                                java.time.OffsetDateTime deposeLe, UUID deposePar) {
        UUID id = UUID.randomUUID();
        String cle = TenantContext.require() + "/" + type.toLowerCase() + "/" + objetId + "/" + id;
        String mime = typeMime(null, nom);
        if (client != null) {
            try {
                preparerBucket();
                client.putObject(PutObjectArgs.builder().bucket(cfg.bucket()).object(cle)
                        .stream(new java.io.ByteArrayInputStream(contenu), contenu.length, -1).contentType(mime).build());
            } catch (Exception e) {
                LOG.warn("Pièce de démonstration non envoyée dans MinIO : {}", e.getMessage());
            }
        }
        Piece p = new Piece();
        p.setId(id);
        p.setObjetType(type);
        p.setObjetId(objetId);
        p.setCategorie(categorie);
        p.setNomFichier(nom);
        p.setTypeMime(mime);
        p.setTaille((long) contenu.length);
        p.setCleStockage(cle);
        try {
            p.setEmpreinteSha256(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(contenu)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        p.setDeposePar(deposePar);
        if (deposeLe != null) p.setDeposeLe(deposeLe);
        return repo.save(p);
    }

    /** Lien de téléchargement temporaire (10 minutes), signé pour l'adresse publique de MinIO. */
    @Transactional(readOnly = true)
    public Map<String, String> lien(UUID pieceId) {
        if (clientPublic == null) throw new ApiException(503, "Le stockage des pièces (MinIO) n'est pas configuré");
        Piece p = repo.findById(pieceId).orElseThrow(() -> ApiException.introuvable("Pièce"));
        cible(p.getObjetType(), p.getObjetId());
        try {
            String url = clientPublic.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder().method(Method.GET)
                    .bucket(cfg.bucket()).object(p.getCleStockage()).expiry(10, TimeUnit.MINUTES)
                    // Type et affichage imposés au lien : couvre aussi les pièces stockées en application/octet-stream.
                    .extraQueryParams(Map.of(
                            "response-content-type", typeMime(p.getTypeMime(), p.getNomFichier()),
                            "response-content-disposition", "inline; filename=\"" + p.getNomFichier().replaceAll("[^A-Za-z0-9._-]", "_") + "\""))
                    .build());
            return Map.of("url", url, "nomFichier", p.getNomFichier());
        } catch (Exception e) {
            throw new ApiException(502, "Lien de téléchargement indisponible");
        }
    }

    @Transactional
    public void supprimer(UUID pieceId) {
        Piece p = repo.findById(pieceId).orElseThrow(() -> ApiException.introuvable("Pièce"));
        Cible c = cible(p.getObjetType(), p.getObjetId());
        if (!c.agent() || !c.editable()) throw ApiException.interdit("Pièce d'une déclaration déjà soumise : suppression impossible");
        try {
            client.removeObject(RemoveObjectArgs.builder().bucket(cfg.bucket()).object(p.getCleStockage()).build());
        } catch (Exception e) {
            LOG.warn("Objet MinIO non supprimé : {}", p.getCleStockage());
        }
        repo.delete(p);
        audit.tracer("PIECE_SUPPRIMEE", p.getObjetType(), p.getObjetId(), p.getNomFichier());
        if (GouvernanceService.REUNION.equals(p.getObjetType())) gouvernance.documentModifie(p.getObjetId());
    }

    /** Type MIME fiable : celui du client, sinon déduit de l'extension (le mobile 0.1.0/0.1.1 envoyait application/octet-stream). */
    static String typeMime(String declare, String nom) {
        if (declare != null && !declare.isBlank() && !declare.startsWith("application/octet-stream")) return declare;
        String n = nom == null ? "" : nom.toLowerCase(java.util.Locale.ROOT);
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".heic")) return "image/heic";
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".txt")) return "text/plain; charset=utf-8";
        if (n.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        return "application/octet-stream";
    }

    private void preparerBucket() throws Exception {
        if (bucketPret) return;
        if (!client.bucketExists(BucketExistsArgs.builder().bucket(cfg.bucket()).build()))
            client.makeBucket(MakeBucketArgs.builder().bucket(cfg.bucket()).build());
        bucketPret = true;
    }
}
