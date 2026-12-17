package com.upcraft.crm.master.service.impl;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.master.entity.MasterTypeEntity;

/**
 * The checks on a list item's fields that depend on its list: the workflow category and the colour. Kept apart from
 * the service so the rules can be read in one place.
 */
@Component
class MasterItemRules {

    private static final Pattern NON_CODE_CHARACTERS = Pattern.compile("[^A-Z0-9]+");
    private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");
    private static final Pattern VALID_CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");
    private static final int MAX_CODE_LENGTH = 60;

    /**
     * Refuses a category or a colour the list does not allow.
     *
     * @param masterTypeEntity the list
     * @param category the cleaned category, or null
     * @param color the cleaned colour, or null
     * @throws BadRequestException when a required category is missing, a category is not one of the list's, a category
     *         is given to a list without categories, or a colour is given to a list that shows none
     */
    void validateCategoryAndColor(MasterTypeEntity masterTypeEntity, String category, String color) {
        if (masterTypeEntity.isCategoryRequired()) {
            if (category == null || !masterTypeEntity.getCategories().contains(category)) {
                throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Category missing or not allowed. type="
                        + masterTypeEntity.getCode());
            }
        } else if (category != null) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED,
                    "This list has no categories. type=" + masterTypeEntity.getCode());
        }
        if (color != null && !masterTypeEntity.isSupportsColor()) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED,
                    "This list has no colours. type=" + masterTypeEntity.getCode());
        }
    }

    /**
     * Trims a colour and writes it in capital letters, so "#2563eb" and "#2563EB" are one value.
     *
     * @param color the colour from the request, or null
     * @return the cleaned colour, or null when none was given
     */
    String cleanColor(String color) {
        String trimmedColor = TextCleaner.optional(color);
        return trimmedColor == null ? null : trimmedColor.toUpperCase(Locale.ROOT);
    }

    /**
     * Returns the code to store: the one given, or one made from the label ("In progress" becomes IN_PROGRESS).
     *
     * @param givenCode the code from the request, or null
     * @param label the label
     * @return the code
     * @throws BadRequestException when no valid code can be made from the label
     */
    String resolveCode(String givenCode, String label) {
        if (givenCode != null && !givenCode.isBlank()) {
            return givenCode.trim();
        }
        String derivedCode = EDGE_UNDERSCORES.matcher(
                NON_CODE_CHARACTERS.matcher(label.trim().toUpperCase(Locale.ROOT)).replaceAll("_")).replaceAll("");
        if (derivedCode.length() > MAX_CODE_LENGTH) {
            derivedCode = derivedCode.substring(0, MAX_CODE_LENGTH);
        }
        if (!VALID_CODE.matcher(derivedCode).matches()) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED,
                    "A code cannot be made from this label; give a code");
        }
        return derivedCode;
    }
}
