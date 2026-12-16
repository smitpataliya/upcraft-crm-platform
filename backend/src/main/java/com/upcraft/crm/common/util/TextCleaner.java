package com.upcraft.crm.common.util;

import java.util.Locale;

/**
 * Small helpers that make text from a form uniform before it is stored: trimmed, and an empty optional value becomes
 * null (so "not given" is stored one way only).
 */
public final class TextCleaner {

    private TextCleaner() {
    }

    /**
     * Trims a value that must be present.
     *
     * @param value the value, not null
     * @return the trimmed value
     */
    public static String required(String value) {
        return value.trim();
    }

    /**
     * Trims an optional value.
     *
     * @param value the value, or null
     * @return the trimmed value, or null when it was null or only white space
     */
    public static String optional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * Trims an optional value and turns it to lower case (email addresses).
     *
     * @param value the value, or null
     * @return the lower-case trimmed value, or null when it was null or only white space
     */
    public static String optionalLowerCase(String value) {
        String trimmed = optional(value);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
