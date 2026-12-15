package com.upcraft.crm.iam.support;

import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * TEST ONLY (lives in src/test, never packaged). Gives the tests a tenant-scoped endpoint to prove
 * that the tenant in the access token reaches the database transaction: it reads memberships with
 * plain SQL, so only Row-Level Security can limit the rows, and one endpoint that fails on purpose
 * to check the generic 500 body.
 */
@RestController
@RequestMapping("/api/v1/test-probe")
@RequiredArgsConstructor
public class TenantProbeController {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    /**
     * Lists the distinct business ids that the request's transaction can see in tenant_membership.
     *
     * @return the visible business ids
     */
    @GetMapping("/visible-tenants")
    public List<UUID> listVisibleTenantIds() {
        return transactionTemplate.execute(transactionStatus ->
                jdbcTemplate.queryForList("select distinct tenant_id from tenant_membership", UUID.class));
    }

    /**
     * Always fails, to check that the client gets a generic error without internal details.
     *
     * @return never returns
     */
    @GetMapping("/boom")
    public String failOnPurpose() {
        throw new IllegalStateException("internal-secret-detail com.upcraft.crm.Hidden");
    }
}
