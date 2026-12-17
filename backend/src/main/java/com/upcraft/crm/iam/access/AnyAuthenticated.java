package com.upcraft.crm.iam.access;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.modulith.NamedInterface;

/**
 * Marks an endpoint that needs a signed-in caller but no page right (for example "who am I" and "what may I do").
 * It is an explicit, reviewable decision: an endpoint with no marker at all stops the application from starting.
 * The security filter chain still requires authentication for it.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@NamedInterface("api")
public @interface AnyAuthenticated {
}
