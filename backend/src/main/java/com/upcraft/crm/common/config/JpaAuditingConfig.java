package com.upcraft.crm.common.config;

import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Switches on Spring Data auditing so created_by and updated_by are filled automatically. The
 * auditor is the authenticated user's id; work with no signed-in user (login bookkeeping, jobs)
 * is recorded as "system".
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {

    private static final String SYSTEM_AUDITOR = "system";

    /**
     * Provides the name stored in created_by / updated_by.
     *
     * @return an auditor lookup that reads the current security context
     */
    @Bean
    public AuditorAware<String> auditorAware() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            boolean isSignedIn = authentication != null
                    && authentication.isAuthenticated()
                    && !(authentication instanceof AnonymousAuthenticationToken);
            return Optional.of(isSignedIn ? authentication.getName() : SYSTEM_AUDITOR);
        };
    }
}
