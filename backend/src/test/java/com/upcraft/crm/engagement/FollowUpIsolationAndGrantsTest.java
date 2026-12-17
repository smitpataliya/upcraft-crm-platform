package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;
import com.upcraft.crm.engagement.support.TestParentLookup;

/**
 * EN-9 and the database rights for the follow-up and conversation tables: nothing of one business reaches another,
 * through the API or through plain SQL as the application role, and the application role can add and change rows but
 * never delete one.
 */
class FollowUpIsolationAndGrantsTest extends AbstractEngagementIntegrationTest {

    private static final String ROW_LEVEL_SECURITY_MESSAGE = "row-level security";
    private static final List<String> NEW_TABLES = List.of("follow_up", "follow_up_contact", "communication_log",
            "communication_log_contact");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The runtime role may read, add and change rows of the four tables, and may not delete any.
    @Test
    void runtimeRole_canAddAndChangeButNeverDelete() {
        for (String tableName : NEW_TABLES) {
            assertThat(hasPrivilege(tableName, "SELECT")).as(tableName + " select").isTrue();
            assertThat(hasPrivilege(tableName, "INSERT")).as(tableName + " insert").isTrue();
            assertThat(hasPrivilege(tableName, "UPDATE")).as(tableName + " update").isTrue();
            assertThat(hasPrivilege(tableName, "DELETE")).as(tableName + " delete").isFalse();
        }
    }

    // Another business gets 404 on every follow-up and conversation endpoint of a parent it does not own.
    @Test
    void otherBusiness_cannotReadOrWriteFollowUpsAndConversations() throws Exception {
        Workspace owner = createSeededWorkspace("Follow-up Isolation Owner");
        Workspace other = createSeededWorkspace("Follow-up Isolation Other");
        UUID parentId = newParent(owner);
        JsonNode followUp = createFollowUp(owner.adminBearer(), parentId,
                followUpFields(owner.tenantId(), Instant.now().plus(Duration.ofDays(1))));
        Map<String, Object> intrusion = followUpFields(other.tenantId(), Instant.now().plus(Duration.ofDays(1)));

        send(getRequest(engagementUrl(parentId, "follow-ups")), other.adminBearer(), null)
                .andExpect(status().isNotFound());
        send(getRequest(engagementUrl(parentId, "communications")), other.adminBearer(), null)
                .andExpect(status().isNotFound());
        send(post(engagementUrl(parentId, "follow-ups")), other.adminBearer(), json(intrusion))
                .andExpect(status().isNotFound());
        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "cancel")), other.adminBearer(),
                json(Map.of("version", followUp.get("version").asLong()))).andExpect(status().isNotFound());

        assertThat(countStoredRows("follow_up", parentId)).isEqualTo(1);
    }

    // Plain SQL as the application role sees only the rows of the bound business, in all four tables.
    @Test
    void plainSql_asApplicationRole_seesOnlyTheBoundBusinessRows() throws Exception {
        Workspace owner = createSeededWorkspace("Follow-up SQL Owner");
        Workspace other = createSeededWorkspace("Follow-up SQL Other");
        UUID parentId = newParent(owner);
        Map<String, Object> followUpBody = followUpFields(owner.tenantId(), Instant.now().plus(Duration.ofDays(1)));
        followUpBody.put("contactIds", List.of(newContactId(owner).toString()));
        createFollowUp(owner.adminBearer(), parentId, followUpBody);
        Map<String, Object> conversationBody = Map.of("typeItemId",
                itemIdOf(owner.tenantId(), "COMMUNICATION_TYPE", "CALL").toString(), "direction", "OUTBOUND",
                "subject", "Call", "startedAt", Instant.now().minus(Duration.ofMinutes(1)).toString(),
                "contactIds", List.of(newContactId(owner).toString()));
        send(post(engagementUrl(parentId, "communications")), owner.adminBearer(), json(conversationBody))
                .andExpect(status().isCreated());

        for (String tableName : NEW_TABLES) {
            assertThat(countVisibleRows(other.tenantId(), tableName)).as(tableName + " other").isZero();
            assertThat(countVisibleRows(owner.tenantId(), tableName)).as(tableName + " owner").isPositive();
        }
    }

    // As the application role bound to business B, writing a follow-up that says it belongs to business A is refused.
    @Test
    void insertForAnotherBusiness_asApplicationRole_isRefusedByRowLevelSecurity() throws Exception {
        Workspace owner = createSeededWorkspace("Follow-up Write Owner");
        Workspace other = createSeededWorkspace("Follow-up Write Other");
        UUID parentId = newParent(owner);
        UUID modeItemId = itemIdOf(owner.tenantId(), "FOLLOW_UP_MODE", "CALL");
        UUID assigneeUserId = newMemberUserId(owner.tenantId());

        assertThatThrownBy(() -> callAsTenant(other.tenantId(), () -> jdbcTemplate.update(
                "insert into follow_up (id, tenant_id, parent_type, parent_id, subject, mode_item_id, scheduled_at, "
                        + "assignee_user_id) values (?, ?, ?, ?, 'x', ?, now(), ?)", UUID.randomUUID(),
                owner.tenantId(), TestParentLookup.TEST_PARENT_TYPE, parentId, modeItemId, assigneeUserId)))
                .rootCause().hasMessageContaining(ROW_LEVEL_SECURITY_MESSAGE);

        assertThat(countStoredRows("follow_up", parentId)).isZero();
    }

    // The database refuses a "completed" follow-up that has no outcome, and an unknown status.
    @Test
    void database_refusesInconsistentFollowUpStates() throws Exception {
        Workspace workspace = createSeededWorkspace("Follow-up Check Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1))));

        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update follow_up set follow_up_status = 'COMPLETED' where id = ?::uuid", followUp.get("id").asString()))
                .hasStackTraceContaining("ck_follow_up_completion");
        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update follow_up set follow_up_status = 'LATER' where id = ?::uuid", followUp.get("id").asString()))
                .hasStackTraceContaining("ck_follow_up_status");
    }

    /**
     * Asks the database whether the connected (runtime) role holds a privilege on a table.
     */
    private boolean hasPrivilege(String tableName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, ?, ?)", Boolean.class, tableName, privilege));
    }

    /**
     * Counts the rows of one table that the application role sees when bound to a business.
     */
    private long countVisibleRows(UUID boundTenantId, String tableName) {
        return callAsTenant(boundTenantId, () -> jdbcTemplate.queryForObject(
                "select count(*) from " + tableName, Long.class));
    }
}
