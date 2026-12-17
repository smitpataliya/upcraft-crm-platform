package com.upcraft.crm.engagement.dto.response;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.modulith.NamedInterface;

/**
 * One page of the history timeline, newest first. The timeline is read by position, not by page number, so a page never
 * repeats or skips a line when new events arrive while the user scrolls.
 *
 * @param content the events of this page
 * @param nextCursor the value to send as {@code cursor} to read the next (older) page; null on the last page
 * @param pageSize the page size that was used
 */
@NamedInterface("api")
public record TimelinePageResponseDTO(List<TimelineEventResponseDTO> content,
        @Schema(nullable = true) String nextCursor, int pageSize) {
}
