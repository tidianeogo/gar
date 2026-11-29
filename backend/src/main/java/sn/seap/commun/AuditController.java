package sn.seap.commun;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Exploitation et audit : consultation du journal et vérification de son intégrité. */
@RestController
@RequestMapping("/api/admin/audit")
public class AuditController {
    private final AuditService audit;

    public AuditController(AuditService audit) { this.audit = audit; }

    @GetMapping("/journal")
    public List<JournalAudit> journal(@RequestParam(defaultValue = "200") int n) {
        return audit.derniers(Math.min(n, 1000));
    }

    @GetMapping("/verifier")
    public Map<String, Object> verifier() {
        Long altere = audit.verifierChaine(TenantContext.require());
        return altere == null ? Map.of("integre", true) : Map.of("integre", false, "premiereEntreeAlteree", altere);
    }
}
