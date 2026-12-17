package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-7: nothing of one workspace's inquiries reaches another, through the API and through the database itself. The
 * database part runs plain SQL as the application role, so only Row-Level Security and the grants can be the reason.
 */
class InquiryIsolationTest extends AbstractInquiryIntegrationTest {

    private static final String ROW_LEVEL_SECURITY_MESSAGE = "row-level security";

    private static final String PERMISSION_DENIED_MESSAGE = "permission denied";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Another workspace gets 404 on every read and change of an inquiry it does not own, and nothing changes.
    @Test
    void otherWorkspace_cannotReadOrChangeAnInquiry() throws Exception {
        Workspace ownerWorkspace = createSeededWorkspace("Inquiry Isolation Owner");
        Workspace otherWorkspace = createSeededWorkspace("Inquiry Isolation Other");
        JsonNode ownedInquiry = newInquiry(ownerWorkspace);
        UUID inquiryId = idOf(ownedInquiry);
        String otherBearer = otherWorkspace.adminBearer();

        send(getRequest(inquiryUrl(inquiryId, "")), otherBearer, null).andExpect(status().isNotFound());
        send(patchRequest(inquiryUrl(inquiryId, "")), otherBearer,
                json(updateInquiryFields(ownedInquiry, null, "Intrusion"))).andExpect(status().isNotFound());
        send(post(inquiryUrl(inquiryId, "status")), otherBearer, json(Map.of("statusItemId",
                itemIdOf(otherWorkspace.tenantId(), STATUS_LIST, "IN_PROGRESS").toString(), "version", 0)))
                .andExpect(status().isNotFound());
        send(post(inquiryUrl(inquiryId, "assign")), otherBearer,
                json(Map.of("assigneeUserId", newMemberUserId(otherWorkspace.tenantId()).toString())))
                .andExpect(status().isNotFound());
        send(post(inquiryUrl(inquiryId, "close")), otherBearer, json(Map.of("reason", "Intrusion", "version", 0)))
                .andExpect(status().isNotFound());

        JsonNode storedInquiry = readBody(send(getRequest(inquiryUrl(inquiryId, "")), ownerWorkspace.adminBearer(),
                null).andExpect(status().isOk()).andReturn());
        assertThat(storedInquiry.get("version").asLong()).isEqualTo(ownedInquiry.get("version").asLong());
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
    }

    // A status item of another workspace cannot be used on an inquiry.
    @Test
    void createInquiry_withAnotherWorkspacesQueryType_answers400() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Foreign Item Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Inquiry Foreign Item Other");
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("queryTypeItemId", itemIdOf(otherWorkspace.tenantId(), QUERY_TYPE_LIST, "GENERAL").toString());

        send(post(INQUIRIES_URL), workspace.adminBearer(), json(fields)).andExpect(status().isBadRequest());

        assertThat(countStoredInquiries(workspace.tenantId())).isZero();
    }

    // Plain SQL as the application role sees only the rows of the bound workspace, in both tables.
    @Test
    void plainSql_asApplicationRole_seesOnlyTheBoundWorkspaceRows() throws Exception {
        Workspace ownerWorkspace = createSeededWorkspace("Inquiry SQL Owner");
        Workspace otherWorkspace = createSeededWorkspace("Inquiry SQL Other");
        newInquiry(ownerWorkspace);

        for (String tableName : new String[] {"inquiry", "inquiry_number_seq"}) {
            assertThat(countVisibleRows(otherWorkspace.tenantId(), tableName)).isZero();
            assertThat(countVisibleRows(ownerWorkspace.tenantId(), tableName)).isEqualTo(1);
        }
    }

    // Bound to workspace B, writing a counter row or changing one of workspace A is refused or changes nothing.
    @Test
    void writesForAnotherWorkspace_asApplicationRole_areRefusedByRowLevelSecurity() throws Exception {
        Workspace ownerWorkspace = createSeededWorkspace("Inquiry Write Owner");
        Workspace otherWorkspace = createSeededWorkspace("Inquiry Write Other");
        newInquiry(ownerWorkspace);

        assertThatThrownBy(() -> callAsTenant(otherWorkspace.tenantId(), () -> jdbcTemplate.update(
                "insert into inquiry_number_seq (tenant_id, next_value) values (?, 500)",
                ownerWorkspace.tenantId()))).rootCause()
                .hasMessageContaining(ROW_LEVEL_SECURITY_MESSAGE);
        int changedRows = callAsTenant(otherWorkspace.tenantId(), () -> jdbcTemplate.update(
                "update inquiry_number_seq set next_value = 500 where tenant_id = ?", ownerWorkspace.tenantId()));

        assertThat(changedRows).isZero();
        assertThat(newInquiry(ownerWorkspace).get("number").asString()).isEqualTo("INQ-000002");
    }

    // The application role cannot delete an inquiry or a counter row, whatever the workspace.
    @Test
    void deleteAsApplicationRole_isRefusedByGrants() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Grants Workspace");
        newInquiry(workspace);

        for (String tableName : new String[] {"inquiry", "inquiry_number_seq"}) {
            assertThatThrownBy(() -> callAsTenant(workspace.tenantId(),
                    () -> jdbcTemplate.update("delete from " + tableName + " where tenant_id = ?",
                            workspace.tenantId()))).rootCause().hasMessageContaining(PERMISSION_DENIED_MESSAGE);
        }

        assertThat(countStoredInquiries(workspace.tenantId())).isEqualTo(1);
    }

    /**
     * Counts the rows of one table that the application role sees when bound to a workspace.
     */
    private long countVisibleRows(UUID boundTenantId, String tableName) {
        return callAsTenant(boundTenantId,
                () -> jdbcTemplate.queryForObject("select count(*) from " + tableName, Long.class));
    }
}
