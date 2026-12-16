package com.upcraft.crm.iam.config;

import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;

/**
 * Switches on method security for {@code @RequiresAccess} (ADR-0012) and the template support that fills the
 * page and level of the annotation into its expression. Kept out of the web filter chain configuration so the
 * provisioning command, which has no web layer, loads the same security beans.
 */
@Configuration
@EnableMethodSecurity
public class AccessConfig {

    /**
     * Lets a custom annotation such as {@code @RequiresAccess(page = ..., level = ...)} carry
     * {@code {page}} and {@code {level}} placeholders in its {@code @PreAuthorize} expression.
     *
     * @return the template defaults, declared static so method security can load them early
     */
    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static AnnotationTemplateExpressionDefaults annotationTemplateExpressionDefaults() {
        return new AnnotationTemplateExpressionDefaults();
    }
}
