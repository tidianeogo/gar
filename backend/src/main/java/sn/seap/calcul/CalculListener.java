package sn.seap.calcul;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskExecutor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import sn.seap.commun.TenantContext;

/** Déclenche le recalcul en tâche de fond une fois la saisie ou la validation enregistrée. */
@Component
public class CalculListener {
    private static final Logger LOG = LoggerFactory.getLogger(CalculListener.class);
    private final ConsolidationService service;
    private final TaskExecutor executor;
    private final TransactionTemplate tx;

    public CalculListener(ConsolidationService service, @Qualifier("calculExecutor") TaskExecutor executor,
                          PlatformTransactionManager tm) {
        this.service = service;
        this.executor = executor;
        this.tx = new TransactionTemplate(tm);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void surDemande(CalculDemande d) {
        executor.execute(() -> TenantContext.executer(d.tenantId(), () -> {
            try {
                tx.executeWithoutResult(st -> service.recalculer(d.noeudId(), d.periodeId()));
            } catch (Exception e) {
                LOG.error("Échec du recalcul du nœud {} pour la période {}", d.noeudId(), d.periodeId(), e);
            }
            return null;
        }));
    }
}
