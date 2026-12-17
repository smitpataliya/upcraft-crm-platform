package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;
import com.upcraft.crm.engagement.support.TestParentLookup;

/**
 * EN-9: nothing of one business reaches another, through the API and through the database itself. The database part
 * runs plain SQL as the application role, so only Row-Level Security can be the reason the rows are not seen or
 * written.
 */
class EngagementIsolationTest extends AbstractEngagementIntegrationTest {

    private static final String ROW_LEVEL_SECURITY_MESSAGE = "row-level security";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Another business gets 404 on a parent it does not own, for reads and writes, and stores nothing.
    @Test
    void otherBusiness_cannotReadOrWriteTheEngagementOfAParent() throws Exception {
        Workspace ownerWorkspace = createWorkspace("Isolation Owner Workspace");
        Workspace otherWorkspace = createWorkspace("Isolation Other Workspace");
        UUID parentId = newParent(ownerWorkspace);
        addNote(ownerWorkspace.adminBearer(), parentId, "Private to the owner");

        send(getRequest(engagementUrl(parentId, "notes")), otherWorkspace.adminBearer(), null)
                .andExpect(status().isNotFound());
        send(getRequest(engagementUrl(parentId, "timeline")), otherWorkspace.adminBearer(), null)
                .andExpect(status().isNotFound());
        send(getRequest(engagementUrl(parentId, "assignments")), otherWorkspace.adminBearer(), null)
                .andExpect(status().isNotFound());
        send(post(engagementUrl(parentId, "notes")), otherWorkspace.adminBearer(), json(Map.of("body", "intrusion")))
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("note", parentId)).isEqualTo(1);
        assertThat(countStoredRows("history_event", parentId)).isEqualTo(1);
    }

    // Plain SQL as the application role sees only the rows of the bound business, in all three tables.
    @Test
    void plainSql_asApplicationRole_seesOnlyTheBoundBusinessRows() throws Exception {
        Workspace ownerWorkspace = createWorkspace("Isolation SQL Owner Workspace");
        Workspace otherWorkspace = createWorkspace("Isolation SQL Other Workspace");
        UUID parentId = newParent(ownerWorkspace);
        addNote(ownerWorkspace.adminBearer(), parentId, "Row for the owner");
        UUID memberUserId = newMemberUserId(ownerWorkspace.tenantId());
        send(post(engagementUrl(parentId, "assignments")), ownerWorkspace.adminBearer(),
                json(Map.of("assigneeUserId", memberUserId.toString()))).andExpect(status().isCreated());

        for (String tableName : new String[] {"note", "history_event", "assignment"}) {
            assertThat(countVisibleRows(otherWorkspace.tenantId(), tableName, parentId)).isZero();
            assertThat(countVisibleRows(ownerWorkspace.tenantId(), tableName, parentId)).isPositive();
        }
    }

    // As the application role bound to business B, writing a row that says it belongs to business A is refused.
    @Test
    void insertForAnotherBusiness_asApplicationRole_isRefusedByRowLevelSecurity() throws Exception {
        Workspace ownerWorkspace = createWorkspace("Isolation Write Owner Workspace");
        Workspace otherWorkspace = createWorkspace("Isolation Write Other Workspace");
        UUID parentId = newParent(ownerWorkspace);

        assertThatThrownBy(() -> callAsTenant(otherWorkspace.tenantId(), () -> jdbcTemplate.update(
                "insert into note (id, tenant_id, parent_type, parent_id, body) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), ownerWorkspace.tenantId(), TestParentLookup.TEST_PARENT_TYPE, parentId, "x")))
                .rootCause().hasMessageContaining(ROW_LEVEL_SECURITY_MESSAGE);

        assertThat(countStoredRows("note", parentId)).isZero();
    }

    /**
     * Counts the rows of one table for a parent that the application role sees when bound to a business.
     */
    private long countVisibleRows(UUID boundTenantId, String tableName, UUID parentId) {
        return callAsTenant(boundTenantId, () -> jdbcTemplate.queryForObject(
                "select count(*) from " + tableName + " where parent_id = ?", Long.class, parentId));
    }
}
