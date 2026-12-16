package com.upcraft.crm.common.util;

import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;

/**
 * Turns the paging and sorting parameters of a list request into a safe {@link Pageable}: a size cap, a sort field
 * taken from an allow-list (an unknown field is refused, never passed to the database), and a stable tie-break on the
 * id so a page boundary never repeats or skips a row. Also prepares search text for a {@code like} query.
 */
public final class ListQuerySupport {

    /** The most rows one page may hold (doc 05). */
    public static final int MAXIMUM_PAGE_SIZE = 100;

    private static final String ID_PROPERTY = "id";
    private static final char LIKE_ESCAPE = '\\';

    private ListQuerySupport() {
    }

    /**
     * Builds the page request.
     *
     * @param page the zero-based page number
     * @param size the page size, 1 to {@link #MAXIMUM_PAGE_SIZE}
     * @param sortBy the public sort name, or null for the default
     * @param sortDirection ASC or DESC (any letter case), or null for the default
     * @param allowedSortProperties public sort name to entity property
     * @param defaultSortName the public sort name used when none is given
     * @param defaultDirection the direction used when none is given
     * @return the page request
     * @throws BadRequestException when a value is out of range or unknown
     */
    public static Pageable buildPageable(int page, int size, String sortBy, String sortDirection,
            Map<String, String> allowedSortProperties, String defaultSortName, Sort.Direction defaultDirection) {
        if (page < 0 || size < 1 || size > MAXIMUM_PAGE_SIZE) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Paging out of range");
        }
        String sortName = sortBy == null || sortBy.isBlank() ? defaultSortName : sortBy;
        String sortProperty = allowedSortProperties.get(sortName);
        if (sortProperty == null) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Unknown sort field");
        }
        Sort.Direction direction = defaultDirection;
        if (sortDirection != null && !sortDirection.isBlank()) {
            try {
                direction = Sort.Direction.valueOf(sortDirection.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException unknownDirection) {
                throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Unknown sort direction");
            }
        }
        return PageRequest.of(page, size, Sort.by(direction, sortProperty).and(Sort.by(direction, ID_PROPERTY)));
    }

    /**
     * Prepares search text for a case-insensitive "contains" match: trimmed, lower case, and with the characters
     * that mean something inside {@code like} (percent, underscore, backslash) escaped, then wrapped in percents.
     *
     * @param searchText the text the user typed, or null
     * @return the pattern to use with {@link #likeEscapeCharacter()}, or null when there is nothing to search for
     */
    public static String toContainsPattern(String searchText) {
        if (searchText == null || searchText.isBlank()) {
            return null;
        }
        String escaped = searchText.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /**
     * The escape character used by {@link #toContainsPattern(String)}.
     *
     * @return the escape character
     */
    public static char likeEscapeCharacter() {
        return LIKE_ESCAPE;
    }
}
