package com.upcraft.crm.common.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * The text must be an {@code http://} or {@code https://} address with a host, no spaces or control characters.
 * Any other scheme (for example {@code javascript:} or {@code data:}) is refused, because the address is later shown
 * as a link. A user name or password inside the address ({@code https://user:secret@host}) is refused too. A null or
 * empty value is valid; combine with {@code @Size} for the length.
 */
@Documented
@Constraint(validatedBy = HttpUrlValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface HttpUrl {

    /**
     * The message returned for the field.
     *
     * @return the message
     */
    String message() default "Must be a web address starting with http:// or https://";

    /**
     * Validation groups (unused).
     *
     * @return the groups
     */
    Class<?>[] groups() default {};

    /**
     * Payload (unused).
     *
     * @return the payload
     */
    Class<? extends Payload>[] payload() default {};
}
