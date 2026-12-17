package com.upcraft.crm.inquiry.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.inquiry.dto.request.InquiryListQueryDTO;
import com.upcraft.crm.inquiry.entity.InquiryAssigneeView;
import com.upcraft.crm.inquiry.entity.InquiryEntity;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Builds the database condition of the inquiry list from the filters a request gave. Every filter that is given must
 * match. The search text is matched case-insensitively: "contains" on requester name, subject and company, "starts with"
 * on number and requester email. Must run inside a transaction of the current workspace (the status group is read from
 * the master list).
 */
@Component
public class InquiryListFilterFactory {

    private static final String PATTERN_WILDCARD = "%";

    private final MasterItemReferenceService masterItemReferenceService;

    /**
     * Creates the factory.
     *
     * @param masterItemReferenceService turns a status group into its status items
     */
    public InquiryListFilterFactory(MasterItemReferenceService masterItemReferenceService) {
        this.masterItemReferenceService = masterItemReferenceService;
    }

    /**
     * Builds the condition.
     *
     * @param inquiryListQueryDTO the filters
     * @return the condition; matches every inquiry when no filter is given
     */
    public Specification<InquiryEntity> build(InquiryListQueryDTO inquiryListQueryDTO) {
        String containsPattern = ListQuerySupport.toContainsPattern(inquiryListQueryDTO.searchText());
        List<UUID> categoryStatusItemIds = findCategoryStatusItemIds(inquiryListQueryDTO.category());
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (inquiryListQueryDTO.statusItemId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("statusItemId"), inquiryListQueryDTO.statusItemId()));
            }
            if (categoryStatusItemIds != null) {
                predicates.add(categoryStatusItemIds.isEmpty() ? criteriaBuilder.disjunction()
                        : root.get("statusItemId").in(categoryStatusItemIds));
            }
            if (containsPattern != null) {
                predicates.add(buildSearchPredicate(root, criteriaBuilder, containsPattern));
            }
            if (inquiryListQueryDTO.createdFrom() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("createdAt"),
                        inquiryListQueryDTO.createdFrom()));
            }
            if (inquiryListQueryDTO.createdTo() != null) {
                predicates.add(criteriaBuilder.lessThan(root.get("createdAt"), inquiryListQueryDTO.createdTo()));
            }
            if (inquiryListQueryDTO.assigneeUserId() != null) {
                predicates.add(buildAssigneePredicate(root, query.subquery(UUID.class), criteriaBuilder,
                        inquiryListQueryDTO.assigneeUserId()));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /**
     * Reads the status items of a group, or returns null when no group filter was asked for.
     */
    private List<UUID> findCategoryStatusItemIds(String category) {
        if (category == null || category.isBlank()) {
            return null;
        }
        return masterItemReferenceService.findItemIdsByCategory(InquiryConstants.STATUS_LIST_CODE, category.trim());
    }

    /**
     * Matches the search text against the five searched columns.
     */
    private Predicate buildSearchPredicate(Root<InquiryEntity> root, CriteriaBuilder criteriaBuilder,
            String containsPattern) {
        String startsWithPattern = containsPattern.substring(PATTERN_WILDCARD.length());
        List<Predicate> anyColumn = new ArrayList<>();
        for (String propertyName : List.of("requesterName", "subject", "companyName")) {
            anyColumn.add(likeLowered(root, criteriaBuilder, propertyName, containsPattern));
        }
        for (String propertyName : List.of("number", "requesterEmail")) {
            anyColumn.add(likeLowered(root, criteriaBuilder, propertyName, startsWithPattern));
        }
        return criteriaBuilder.or(anyColumn.toArray(Predicate[]::new));
    }

    /**
     * Builds one case-insensitive like condition on a text property.
     */
    private Predicate likeLowered(Root<InquiryEntity> root, CriteriaBuilder criteriaBuilder, String propertyName,
            String pattern) {
        Expression<String> lowered = criteriaBuilder.lower(root.get(propertyName));
        return criteriaBuilder.like(lowered, pattern, ListQuerySupport.likeEscapeCharacter());
    }

    /**
     * Builds "this inquiry has a live assignment for the person": a read-only look at the assignment table.
     */
    private Predicate buildAssigneePredicate(Root<InquiryEntity> root, Subquery<UUID> assignmentSubquery,
            CriteriaBuilder criteriaBuilder, UUID assigneeUserId) {
        Root<InquiryAssigneeView> assignmentRoot = assignmentSubquery.from(InquiryAssigneeView.class);
        assignmentSubquery.select(assignmentRoot.get("id")).where(
                criteriaBuilder.equal(assignmentRoot.get("parentId"), root.get("id")),
                criteriaBuilder.equal(assignmentRoot.get("parentType"), InquiryConstants.PARENT_TYPE),
                criteriaBuilder.equal(assignmentRoot.get("assigneeUserId"), assigneeUserId));
        return criteriaBuilder.exists(assignmentSubquery);
    }
}
