package com.upcraft.crm.iam.access;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an endpoint that anyone may call without signing in (login, refresh, logout, accept-invitation). The path
 * must also be listed as public in the security filter chain; this marker only records the decision on the
 * method so the start-up check can tell it apart from a forgotten annotation.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface PublicEndpoint {
}
