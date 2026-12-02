package com.sericulture.masterdata.configaudit;

import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** SV-017: registers the scheme-config audit interceptor with Hibernate and the edit guard with Spring MVC. */
@Configuration
public class ConfigAuditConfiguration implements WebMvcConfigurer {

    private final ConfigEditGuard guard;

    public ConfigAuditConfiguration(ConfigEditGuard guard) {
        this.guard = guard;
    }

    @Bean
    public HibernatePropertiesCustomizer configAuditHibernateCustomizer(ConfigAuditWriter writer) {
        ConfigAuditInterceptor interceptor = new ConfigAuditInterceptor(writer);
        return props -> props.put("hibernate.session_factory.interceptor", interceptor);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(guard).addPathPatterns(
                ConfigEditGuard.RULES.stream().map(r -> r.prefix() + "**").toArray(String[]::new));
    }
}
