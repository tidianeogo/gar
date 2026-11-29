package sn.seap.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import sn.seap.plateforme.TenantRealmFilter;

/** Le filtre d'organisation ne s'exécute que dans la chaîne de sécurité, pas en double dans la chaîne servlet. */
@Configuration
public class FilterRegistrationConfig {
    @Bean
    public FilterRegistrationBean<TenantRealmFilter> desactiverEnregistrementAuto(TenantRealmFilter f) {
        FilterRegistrationBean<TenantRealmFilter> reg = new FilterRegistrationBean<>(f);
        reg.setEnabled(false);
        return reg;
    }
}
