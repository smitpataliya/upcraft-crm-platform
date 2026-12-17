package com.upcraft.crm.common.dto;

import java.util.List;

import org.springframework.data.domain.Page;

/**
 * One page of a list (ADR-0010, doc 05 section 1).
 *
 * @param content the rows of this page
 * @param totalElements how many rows match in all pages
 * @param totalPages how many pages there are at this page size
 * @param currentPage the zero-based number of this page
 * @param pageSize the page size that was used
 * @param <ContentType> the type of one row
 */
public record PageResponseDTO<ContentType>(List<ContentType> content, long totalElements, int totalPages,
        int currentPage, int pageSize) {

    /**
     * Wraps a Spring Data page whose rows are already converted.
     *
     * @param page the page
     * @param content the converted rows of the page
     * @param <ContentType> the type of one converted row
     * @return the response page
     */
    public static <ContentType> PageResponseDTO<ContentType> of(Page<?> page, List<ContentType> content) {
        return new PageResponseDTO<>(content, page.getTotalElements(), page.getTotalPages(), page.getNumber(),
                page.getSize());
    }
}
