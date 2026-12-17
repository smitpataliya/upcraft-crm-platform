package com.upcraft.crm.engagement.service.impl;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;

/**
 * The position of the last line a timeline page showed: its time and id. The next page starts just after it, so the
 * timeline can be read page by page without a page number (a page number would repeat or skip lines when new events
 * arrive). The client treats the text form as opaque.
 *
 * @param occurredAt when the last line happened
 * @param eventId the id of the last line, which breaks a tie between lines of the same instant
 */
record TimelineCursor(Instant occurredAt, UUID eventId) {

    private static final String SEPARATOR = "|";
    private static final int MAXIMUM_CURSOR_LENGTH = 200;

    /**
     * Turns the position into the text a client sends back.
     *
     * @return the opaque cursor text (URL-safe, no padding)
     */
    String encode() {
        String plainText = occurredAt + SEPARATOR + eventId;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plainText.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Reads a cursor a client sent back.
     *
     * @param cursorText the text of an earlier answer
     * @return the position
     * @throws BadRequestException when the text is not a cursor this service made
     */
    static TimelineCursor decode(String cursorText) {
        try {
            if (cursorText.length() > MAXIMUM_CURSOR_LENGTH) {
                throw new IllegalArgumentException("Cursor too long");
            }
            String plainText = new String(Base64.getUrlDecoder().decode(cursorText), StandardCharsets.UTF_8);
            int separatorIndex = plainText.indexOf(SEPARATOR);
            return new TimelineCursor(Instant.parse(plainText.substring(0, separatorIndex)),
                    UUID.fromString(plainText.substring(separatorIndex + 1)));
        } catch (IllegalArgumentException | IndexOutOfBoundsException | DateTimeParseException unusableCursor) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Unusable timeline cursor");
        }
    }
}
