package com.upcraft.crm.common.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * The text may not contain control characters (so no hidden line breaks, tabs or escape codes in a name or an
 * address). With {@code allowLineBreaks} a free-text field such as remarks may contain line breaks, nothing else
 * of that kind. A null value is valid; combine with {@code @NotBlank} when the field is required.
 */
@Documented
@Constraint(validatedBy = PlainTextValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface PlainText {

    /**
     * The message returned for the field.
     *
     * @return the message
     */
    String message() default "Must not contain control characters";

    /**
     * Whether line breaks (carriage return and line feed) are allowed.
     *
     * @return true for free-text fields
     */
    boolean allowLineBreaks() default false;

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
