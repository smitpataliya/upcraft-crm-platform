package com.upcraft.crm.platform.tenancy;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Wires the two tenancy hooks into Spring and Hibernate: the tenant resolver for {@code @TenantId}
 * and the transaction manager that binds the tenant to each database transaction.
 */
@Configuration
public class TenancyConfig {

    /**
     * Registers the tenant resolver with Hibernate.
     *
     * @param tenantIdentifierResolver resolver that reads the tenant of the current thread
     * @return a customizer that adds the resolver to the Hibernate settings
     */
    @Bean
    public HibernatePropertiesCustomizer tenantResolverCustomizer(TenantIdentifierResolver tenantIdentifierResolver) {
        return hibernateProperties ->
                hibernateProperties.put(AvailableSettings.MULTI_TENANT_IDENTIFIER_RESOLVER, tenantIdentifierResolver);
    }

    /**
     * Replaces the default JPA transaction manager so every transaction gets the tenant binding.
     *
     * @param entityManagerFactory the JPA entity manager factory
     * @return the tenant-aware transaction manager
     */
    @Bean
    public PlatformTransactionManager transactionManager(EntityManagerFactory entityManagerFactory) {
        return new TenantAwareJpaTransactionManager(entityManagerFactory);
    }
}
