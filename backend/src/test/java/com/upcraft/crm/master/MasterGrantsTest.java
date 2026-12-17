package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * Least privilege of the master tables (V8): the runtime role reads the two global tables and cannot change them; it
 * adds, reads and changes list items but can never remove a row.
 */
class MasterGrantsTest extends AbstractMasterIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The application role cannot alter the list definitions or the seed, and cannot delete items.
    @Test
    void runtimeRole_hasOnlyTheRightsTheDesignGives() {
        assertThat(hasPrivilege("master_type", "SELECT")).isTrue();
        assertThat(hasPrivilege("master_type", "INSERT")).isFalse();
        assertThat(hasPrivilege("master_type", "UPDATE")).isFalse();
        assertThat(hasPrivilege("master_type", "DELETE")).isFalse();
        assertThat(hasPrivilege("master_type_default_item", "SELECT")).isTrue();
        assertThat(hasPrivilege("master_type_default_item", "INSERT")).isFalse();
        assertThat(hasPrivilege("master_type_default_item", "UPDATE")).isFalse();
        assertThat(hasPrivilege("master_type_default_item", "DELETE")).isFalse();
        assertThat(hasPrivilege("master_item", "SELECT")).isTrue();
        assertThat(hasPrivilege("master_item", "INSERT")).isTrue();
        assertThat(hasPrivilege("master_item", "UPDATE")).isTrue();
        assertThat(hasPrivilege("master_item", "DELETE")).isFalse();
    }

    /**
     * Asks the database whether the connected (runtime) role holds a privilege on a table.
     */
    private boolean hasPrivilege(String tableName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, ?, ?)", Boolean.class, tableName, privilege));
    }
}
