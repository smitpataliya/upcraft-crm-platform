package com.upcraft.crm.iam.support;

import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;

/**
 * TEST ONLY (lives in src/test, never packaged). Gives the tests a tenant-scoped endpoint to prove
 * that the tenant in the access token reaches the database transaction: it reads memberships with
 * plain SQL, so only Row-Level Security can limit the rows, and one endpoint that fails on purpose
 * to check the generic 500 body.
 */
@RestController
@RequestMapping("/api/v1/test-probe")
@RequiredArgsConstructor
@AnyAuthenticated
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

    /**
     * An endpoint that needs read access to the Leads page; the access tests call it with different roles.
     *
     * @return a fixed text
     */
    @GetMapping("/leads-read")
    @RequiresAccess(page = PageCode.LEADS, level = AccessLevel.READ)
    public String readLeads() {
        return "leads-read-ok";
    }

    /**
     * An endpoint that needs write access to the Leads page; the access tests call it with different roles.
     *
     * @return a fixed text
     */
    @PostMapping("/leads-write")
    @RequiresAccess(page = PageCode.LEADS, level = AccessLevel.WRITE)
    public String writeLeads() {
        return "leads-write-ok";
    }
}
