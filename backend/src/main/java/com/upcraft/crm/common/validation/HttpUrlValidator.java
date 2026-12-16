package com.upcraft.crm.common.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Checks {@link HttpUrl}.
 */
public class HttpUrlValidator implements ConstraintValidator<HttpUrl, String> {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    /**
     * Tells whether the text is an http or https address with a host and no user name or password in it
     * (an address such as {@code https://trusted.example@evil.example} is refused: it looks like another site).
     *
     * @param value the text, or null
     * @param context the validation context
     * @return true when the text is null, empty, or a plain http(s) address
     */
    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }
        String trimmed = value.trim();
        if (trimmed.chars().anyMatch(character -> Character.isISOControl(character) || Character.isWhitespace(character))) {
            return false;
        }
        try {
            URI address = new URI(trimmed);
            String scheme = address.getScheme() == null ? "" : address.getScheme().toLowerCase(Locale.ROOT);
            return ALLOWED_SCHEMES.contains(scheme) && address.getHost() != null && !address.getHost().isEmpty()
                    && address.getUserInfo() == null;
        } catch (URISyntaxException malformedAddress) {
            return false;
        }
    }
}
