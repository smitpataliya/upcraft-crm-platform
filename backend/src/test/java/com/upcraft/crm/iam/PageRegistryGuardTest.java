package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * A-1: the {@code PageCode} list in the code and the {@code page} table in the database are the same list, down to
 * group, name, description, order and the admin-only flag. A page added on one side only fails the build here.
 */
class PageRegistryGuardTest extends AbstractTenancyIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The two lists agree on every column, in menu order.
    @Test
    void pageRegistry_whenCodeAndTableAreCompared_areIdentical() {
        List<String> tablePages = jdbcTemplate.queryForList(
                "select code || '|' || page_group || '|' || name || '|' || description || '|' || sort_order || '|' "
                        + "|| admin_only from page order by sort_order", String.class);
        List<String> codePages = Arrays.stream(PageCode.values())
                .map(pageCode -> pageCode.name() + "|" + pageCode.getPageGroup().name() + "|"
                        + pageCode.getDisplayName() + "|" + pageCode.getDescription() + "|"
                        + pageCode.getSortOrder() + "|" + pageCode.isAdminOnly())
                .sorted((first, second) -> Integer.compare(sortOrderOf(first), sortOrderOf(second)))
                .toList();

        assertThat(tablePages).isEqualTo(codePages);
    }

    // Only the three pages named in doc 10 are admin-only, and every sort order is different.
    @Test
    void pageRegistry_whenAdminOnlyAndOrderAreChecked_matchDoc10() {
        List<String> adminOnlyCodes = Arrays.stream(PageCode.values()).filter(PageCode::isAdminOnly)
                .map(PageCode::name).toList();
        long distinctSortOrders = Arrays.stream(PageCode.values()).map(PageCode::getSortOrder).distinct().count();

        assertThat(adminOnlyCodes).containsExactlyInAnyOrder("USERS", "ROLES_AND_ACCESS", "API_KEYS");
        assertThat(distinctSortOrders).isEqualTo(PageCode.values().length);
    }

    /**
     * Reads the sort order, the fifth field, out of a joined page text.
     */
    private int sortOrderOf(String joinedPage) {
        return Integer.parseInt(joinedPage.split("\\|")[4]);
    }
}
