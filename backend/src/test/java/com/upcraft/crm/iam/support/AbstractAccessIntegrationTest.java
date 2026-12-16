package com.upcraft.crm.iam.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * Shared helpers for the access-matrix tests (docs/plans/16-12-2026 - upcraft-crm-platform_iam-access-matrix_plan.md):
 * build a business with roles, members and matrix rows through superuser fixtures, then sign in through the real
 * login endpoint so every request goes through the real filters, method security and database role.
 */
public abstract class AbstractAccessIntegrationTest extends AbstractTenancyIntegrationTest {

    protected static final String PASSWORD = "correct-horse-battery-staple";
    protected static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    // A new test class instance is created per test method, so every test gets its own address.
    private final String clientAddress = randomAddress();

    /**
     * Gives the invitation links an address, so the member tests can read the token from the recorded emails.
     *
     * @param dynamicPropertyRegistry registry that receives the settings
     */
    @DynamicPropertySource
    static void registerInvitationLinkProperties(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("crm.invitation.accept-url", () -> "https://crm.example.test/accept");
        dynamicPropertyRegistry.add("crm.members.join-url", () -> "https://crm.example.test/join");
    }

    /**
     * Creates a business with one active Admin account and returns the business id.
     *
     * @param businessName the business name
     * @param adminEmail the Admin's email
     * @return the business id
     */
    protected UUID createBusinessWithAdmin(String businessName, String adminEmail) {
        UUID tenantId = createTenantFixture(businessName);
        createMembershipFixture(tenantId, createUserFixture(adminEmail, PASSWORD));
        return tenantId;
    }

    /**
     * Creates an ordinary (non-system) role without any matrix row.
     *
     * @param tenantId the business
     * @param roleName the role name
     * @return the role id
     */
    protected UUID createRoleFixture(UUID tenantId, String roleName) {
        UUID roleId = UUID.randomUUID();
        executeSuperuserUpdate("insert into role (id, tenant_id, name, is_system) values (?, ?, ?, false)",
                roleId, tenantId, roleName);
        return roleId;
    }

    /**
     * Stores one matrix row for a role.
     *
     * @param tenantId the business
     * @param roleId the role
     * @param pageCode the page
     * @param canRead the read right
     * @param canWrite the write right
     */
    protected void grantFixture(UUID tenantId, UUID roleId, String pageCode, boolean canRead, boolean canWrite) {
        executeSuperuserUpdate("insert into role_page_access (id, tenant_id, role_id, page_code, can_read, can_write) "
                + "values (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), tenantId, roleId, pageCode, canRead, canWrite);
    }

    /**
     * Creates an active account that holds the given role in the business.
     *
     * @param tenantId the business
     * @param roleId the role the member holds
     * @param memberEmail the account email
     * @return the account id
     */
    protected UUID createMemberFixture(UUID tenantId, UUID roleId, String memberEmail) {
        UUID userId = createUserFixture(memberEmail, PASSWORD);
        executeSuperuserUpdate("insert into tenant_membership (id, tenant_id, user_id, role_id, membership_status) "
                + "values (?, ?, ?, ?, 'ACTIVE')", UUID.randomUUID(), tenantId, userId, roleId);
        return userId;
    }

    /**
     * Returns the id of the business's system Admin role.
     *
     * @param tenantId the business
     * @return the role id
     */
    protected UUID adminRoleIdOf(UUID tenantId) {
        return UUID.fromString(readSuperuserString("select id::text from role where tenant_id = ? and is_system",
                tenantId));
    }

    /**
     * Signs in through the real login endpoint and returns the Authorization header value.
     *
     * @param email the account email
     * @return "Bearer " followed by the access token
     * @throws Exception when the request fails
     */
    protected String signIn(String email) throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .with(request -> {
                    request.setRemoteAddr(clientAddress);
                    return request;
                })).andReturn();
        return "Bearer " + JSON_MAPPER.readTree(loginResult.getResponse().getContentAsString())
                .get("accessToken").asString();
    }

    /**
     * Returns an email nobody else in the shared test database uses.
     *
     * @return a unique email
     */
    protected String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.test";
    }

    /**
     * Returns an address no other test uses, so the per-address login limits of one test never touch another.
     */
    private static String randomAddress() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "10." + random.nextInt(256) + "." + random.nextInt(256) + "." + (1 + random.nextInt(254));
    }
}
