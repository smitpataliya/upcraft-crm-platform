package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-7: the history is append-only. The application's database role can add and read history lines (and notes) but can
 * neither change nor remove one, and a try is refused by the database itself, not by application code.
 */
class HistoryAppendOnlyTest extends AbstractEngagementIntegrationTest {

    private static final String PERMISSION_DENIED = "permission denied";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The runtime role holds exactly the rights the design gives on the three tables.
    @Test
    void runtimeRole_hasOnlyTheRightsTheDesignGives() {
        assertThat(hasPrivilege("history_event", "SELECT")).isTrue();
        assertThat(hasPrivilege("history_event", "INSERT")).isTrue();
        assertThat(hasPrivilege("history_event", "UPDATE")).isFalse();
        assertThat(hasPrivilege("history_event", "DELETE")).isFalse();
        assertThat(hasPrivilege("note", "SELECT")).isTrue();
        assertThat(hasPrivilege("note", "INSERT")).isTrue();
        assertThat(hasPrivilege("note", "UPDATE")).isFalse();
        assertThat(hasPrivilege("note", "DELETE")).isFalse();
        assertThat(hasPrivilege("assignment", "SELECT")).isTrue();
        assertThat(hasPrivilege("assignment", "INSERT")).isTrue();
        assertThat(hasPrivilege("assignment", "UPDATE")).isTrue();
        assertThat(hasPrivilege("assignment", "DELETE")).isFalse();
    }

    // EN-7: an UPDATE or a DELETE of a history line, run as the application role inside the right business, is refused.
    @Test
    void updateOrDelete_asApplicationRole_isRefusedAndTheLineStaysUnchanged() throws Exception {
        Workspace workspace = createWorkspace("Append Only Workspace");
        UUID parentId = newParent(workspace);
        addNote(workspace.adminBearer(), parentId, "A line that must stay");

        assertThatThrownBy(() -> callAsTenant(workspace.tenantId(), () -> jdbcTemplate.update(
                "update history_event set summary = 'rewritten' where parent_id = ?", parentId)))
                .rootCause().hasMessageContaining(PERMISSION_DENIED);
        assertThatThrownBy(() -> callAsTenant(workspace.tenantId(), () -> jdbcTemplate.update(
                "delete from history_event where parent_id = ?", parentId)))
                .rootCause().hasMessageContaining(PERMISSION_DENIED);

        assertThat(readSuperuserString("select summary from history_event where parent_id = ?", parentId))
                .isEqualTo("Note added");
        assertThat(countStoredRows("history_event", parentId)).isEqualTo(1);
    }

    /**
     * Asks the database whether the connected (runtime) role holds a privilege on a table.
     */
    private boolean hasPrivilege(String tableName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, ?, ?)", Boolean.class, tableName, privilege));
    }
}
