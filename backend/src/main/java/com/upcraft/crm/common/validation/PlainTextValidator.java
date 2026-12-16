package com.upcraft.crm.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Checks {@link PlainText}: no control characters, except line breaks where the field allows them.
 */
public class PlainTextValidator implements ConstraintValidator<PlainText, String> {

    private boolean allowLineBreaks;

    /**
     * Reads the settings of the annotation.
     *
     * @param plainText the annotation on the field
     */
    @Override
    public void initialize(PlainText plainText) {
        this.allowLineBreaks = plainText.allowLineBreaks();
    }

    /**
     * Tells whether the text is acceptable.
     *
     * @param value the text, or null
     * @param context the validation context
     * @return true when the text is null or has no forbidden control character
     */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }
        return value.chars().noneMatch(character -> Character.isISOControl(character)
                && !(allowLineBreaks && (character == '\n' || character == '\r')));
    }
}
