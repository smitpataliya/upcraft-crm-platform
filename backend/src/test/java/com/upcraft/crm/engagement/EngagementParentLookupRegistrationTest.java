package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.engagement.service.EngagementParentLookup;
import com.upcraft.crm.engagement.service.EngagementParentReference;
import com.upcraft.crm.engagement.service.impl.EngagementParentResolver;
import com.upcraft.crm.iam.access.PageCode;

/**
 * The resolver's start-up and lookup rules, without a database: two lookups for one kind of parent stop the start, a
 * kind with no lookup is "not found", and a lookup that finds nothing is "not found".
 */
class EngagementParentLookupRegistrationTest {

    private static final String INQUIRY_TYPE = "INQUIRY";

    // Two modules claiming the same kind of parent is a programming error and must stop the application.
    @Test
    void constructor_whenTwoLookupsClaimTheSameParentType_failsToStart() {
        EngagementParentLookup firstLookup = lookupFor(INQUIRY_TYPE);
        EngagementParentLookup secondLookup = lookupFor(INQUIRY_TYPE);

        assertThatThrownBy(() -> new EngagementParentResolver(List.of(firstLookup, secondLookup),
                mock(TenantAdvisoryLockRepository.class)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining(INQUIRY_TYPE);
    }

    // A kind of parent nobody registered is "not found", not a server error.
    @Test
    void requireParent_whenNoLookupIsRegisteredForTheType_throwsNotFound() {
        EngagementParentResolver engagementParentResolver = new EngagementParentResolver(List.of(),
                mock(TenantAdvisoryLockRepository.class));

        assertThatThrownBy(() -> engagementParentResolver.requireParent(INQUIRY_TYPE, UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    // A lookup that finds the parent returns it; one that finds nothing gives "not found".
    @Test
    void requireParent_whenLookupAnswers_returnsTheParentOrThrowsNotFound() {
        UUID knownParentId = UUID.randomUUID();
        EngagementParentLookup engagementParentLookup = lookupFor(INQUIRY_TYPE);
        when(engagementParentLookup.findParent(knownParentId)).thenReturn(Optional.of(
                new EngagementParentReference(INQUIRY_TYPE, knownParentId, PageCode.INQUIRIES, true)));
        EngagementParentResolver engagementParentResolver = new EngagementParentResolver(
                List.of(engagementParentLookup), mock(TenantAdvisoryLockRepository.class));

        EngagementParentReference foundParent = engagementParentResolver.requireParent(INQUIRY_TYPE, knownParentId);

        assertThat(foundParent.pageCode()).isEqualTo(PageCode.INQUIRIES);
        assertThatThrownBy(() -> engagementParentResolver.requireParent(INQUIRY_TYPE, UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class);
    }

    /**
     * Builds a lookup double for one kind of parent that finds nothing unless a test says otherwise.
     */
    private EngagementParentLookup lookupFor(String parentType) {
        EngagementParentLookup engagementParentLookup = mock(EngagementParentLookup.class);
        when(engagementParentLookup.parentType()).thenReturn(parentType);
        when(engagementParentLookup.findParent(any(UUID.class))).thenReturn(Optional.empty());
        return engagementParentLookup;
    }
}
