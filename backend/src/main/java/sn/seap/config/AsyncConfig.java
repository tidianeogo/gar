package sn.seap.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * File de calcul : les recalculs de consolidation s'exécutent en tâche de fond, sans
 * ralentir l'enregistrement des saisies. En test, ils peuvent être rendus synchrones.
 */
@Configuration
public class AsyncConfig {
    @Bean(name = "calculExecutor")
    public TaskExecutor calculExecutor(@Value("${seap.calcul.synchrone:false}") boolean synchrone) {
        if (synchrone) return new SyncTaskExecutor();
        ThreadPoolTaskExecutor ex = new ThreadPoolTaskExecutor();
        ex.setCorePoolSize(2);
        ex.setMaxPoolSize(4);
        ex.setQueueCapacity(10_000);
        ex.setThreadNamePrefix("calcul-");
        ex.initialize();
        return ex;
    }
}
