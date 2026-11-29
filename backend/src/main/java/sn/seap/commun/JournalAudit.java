package sn.seap.commun;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "journal_audit")
public class JournalAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID tenantId;
    private String acteur;
    private String action;
    private String objetType;
    private String objetId;
    @Column(columnDefinition = "text")
    private String details;
    private OffsetDateTime horodatage;
    private String hashPrecedent;
    private String hashChaine;

    protected JournalAudit() {}

    public JournalAudit(UUID tenantId, String acteur, String action, String objetType, String objetId,
                        String details, OffsetDateTime horodatage, String hashPrecedent, String hashChaine) {
        this.tenantId = tenantId; this.acteur = acteur; this.action = action; this.objetType = objetType;
        this.objetId = objetId; this.details = details; this.horodatage = horodatage;
        this.hashPrecedent = hashPrecedent; this.hashChaine = hashChaine;
    }

    public Long getId() { return id; }
    public UUID getTenantId() { return tenantId; }
    public String getActeur() { return acteur; }
    public String getAction() { return action; }
    public String getObjetType() { return objetType; }
    public String getObjetId() { return objetId; }
    public String getDetails() { return details; }
    public OffsetDateTime getHorodatage() { return horodatage; }
    public String getHashPrecedent() { return hashPrecedent; }
    public String getHashChaine() { return hashChaine; }
}
