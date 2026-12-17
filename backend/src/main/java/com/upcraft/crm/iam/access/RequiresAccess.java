package com.upcraft.crm.iam.access;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.modulith.NamedInterface;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Declares which page, and which level on it, a controller method needs (doc 10 section 5). Spring
 * Security's method security evaluates it before the method runs, through {@link AccessGuard}; a caller
 * without the right gets 403 {@code ACCESS_DENIED}. The placeholders are filled from the attributes, so
 * the page is a compile-time constant. Every endpoint must carry this, {@link AnyAuthenticated} or
 * {@link PublicEndpoint}: {@code EndpointAccessGuard} stops the application from starting otherwise.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@NamedInterface("api")
@PreAuthorize("@accessGuard.isAllowed('{page}', '{level}')")
public @interface RequiresAccess {

    /**
     * The page the endpoint belongs to.
     *
     * @return the page
     */
    PageCode page();

    /**
     * The level the endpoint needs on that page.
     *
     * @return READ for reading, WRITE for anything that changes data
     */
    AccessLevel level();
}
