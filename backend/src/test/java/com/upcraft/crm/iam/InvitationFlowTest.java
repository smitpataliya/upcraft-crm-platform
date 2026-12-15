package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * Invitation contract tests (docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md, P-4
 * to P-8 and P-12): the full HTTP path from the public accept endpoint through the filters, the service
 * and a real PostgreSQL database, followed by the normal login.
 */
class InvitationFlowTest extends AbstractTenancyIntegrationTest {

    private static final String PASSWORD = "a-long-enough-first-password";
    private static final String ACCEPT_PATH = "/api/v1/auth/accept-invitation";
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @Autowired
    private ProvisioningService provisioningService;

    // A new test class instance is created per test method, so every test gets its own address.
    private final String clientAddress = randomAddress();

    // P-4: accepting sets the password, activates account and membership, and the buyer can then sign in as Admin.
    @Test
    void accept_whenTokenValid_activatesAndLoginWorks() throws Exception {
        String buyerEmail = uniqueEmail();
        ProvisionedBusiness provisionedBusiness = provision(buyerEmail);
        mockMvc.perform(loginRequest(buyerEmail, PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        MvcResult acceptResult = mockMvc.perform(
                        acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isNoContent())
                .andReturn();

        assertThat(acceptResult.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        assertThat(readSuperuserString("select account_status || '|' || (password_hash is not null) "
                + "from app_user where id = ?", provisionedBusiness.userId())).isEqualTo("ACTIVE|true");
        assertThat(readSuperuserString("select membership_status from tenant_membership where id = ?",
                provisionedBusiness.membershipId())).isEqualTo("ACTIVE");
        assertThat(readSuperuserString("select (accepted_at is not null)::text from invitation where tenant_id = ?",
                provisionedBusiness.tenantId())).isEqualTo("true");
        MvcResult loginResult = mockMvc.perform(loginRequest(buyerEmail, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenant.id").value(provisionedBusiness.tenantId().toString()))
                .andExpect(jsonPath("$.tenant.name").value("Invited Co"))
                .andReturn();
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(buyerEmail));
    }

    // The public endpoint ignores an Authorization header, like login: a stale token must not block a new buyer.
    @Test
    void accept_whenStaleBearerTokenSent_stillWorks() throws Exception {
        ProvisionedBusiness provisionedBusiness = provision(uniqueEmail());

        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-real-token"))
                .andExpect(status().isNoContent());
    }

    // P-5: unknown, used, expired and revoked tokens all get the same answer, and nothing changes.
    @Test
    void accept_whenTokenNotUsable_isRefusedIdentically() throws Exception {
        ProvisionedBusiness usedBusiness = provision(uniqueEmail());
        mockMvc.perform(acceptRequest(randomAddress(), usedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isNoContent());
        String firstPasswordHash = readSuperuserString("select password_hash from app_user where id = ?",
                usedBusiness.userId());
        ProvisionedBusiness expiredBusiness = provision(uniqueEmail());
        executeSuperuserUpdate("update invitation set expires_at = now() - interval '1 hour' where tenant_id = ?",
                expiredBusiness.tenantId());
        ProvisionedBusiness revokedBusiness = provision(uniqueEmail());
        executeSuperuserUpdate("update invitation set revoked_at = now() where tenant_id = ?",
                revokedBusiness.tenantId());

        MvcResult unknownResult = mockMvc.perform(acceptRequest(randomAddress(), "no-such-token-at-all", PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INVITATION"))
                .andReturn();
        MvcResult usedResult = mockMvc.perform(
                        acceptRequest(randomAddress(), usedBusiness.invitationToken(), "another-long-password-1"))
                .andExpect(status().isBadRequest()).andReturn();
        MvcResult expiredResult = mockMvc.perform(
                        acceptRequest(randomAddress(), expiredBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isBadRequest()).andReturn();
        MvcResult revokedResult = mockMvc.perform(
                        acceptRequest(randomAddress(), revokedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isBadRequest()).andReturn();

        String expectedProblem = problemWithoutTraceId(unknownResult);
        assertThat(problemWithoutTraceId(usedResult)).isEqualTo(expectedProblem);
        assertThat(problemWithoutTraceId(expiredResult)).isEqualTo(expectedProblem);
        assertThat(problemWithoutTraceId(revokedResult)).isEqualTo(expectedProblem);
        assertThat(readSuperuserString("select account_status from app_user where id = ?", expiredBusiness.userId()))
                .isEqualTo("INVITED");
        assertThat(readSuperuserString("select account_status from app_user where id = ?", revokedBusiness.userId()))
                .isEqualTo("INVITED");
        assertThat(readSuperuserString("select password_hash from app_user where id = ?", usedBusiness.userId()))
                .as("the used invitation must not change the first password").isEqualTo(firstPasswordHash);
    }

    // P-6: a too-short password is refused with the field problem and the invitation stays usable.
    @Test
    void accept_whenPasswordWeak_keepsInvitationUsable() throws Exception {
        ProvisionedBusiness provisionedBusiness = provision(uniqueEmail());

        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), "short-pw-11"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("password"));

        assertThat(readSuperuserString("select account_status from app_user where id = ?",
                provisionedBusiness.userId())).isEqualTo("INVITED");
        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isNoContent());
    }

    // Review finding 7: a password that is the buyer's own email is refused, and the invitation stays usable.
    @Test
    void accept_whenPasswordIsTheEmail_isRefusedAndKeepsInvitationUsable() throws Exception {
        String buyerEmail = uniqueEmail();
        ProvisionedBusiness provisionedBusiness = provision(buyerEmail);

        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), buyerEmail.toUpperCase()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PASSWORD_NOT_ALLOWED"));

        assertThat(readSuperuserString("select account_status from app_user where id = ?",
                provisionedBusiness.userId())).isEqualTo("INVITED");
        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isNoContent());
    }

    // Review finding 1: after a re-invite the old link is dead and the new one works.
    @Test
    void accept_afterReinvite_onlyTheNewLinkWorks() throws Exception {
        ProvisionedBusiness provisionedBusiness = provision(uniqueEmail());
        String slug = readSuperuserString("select slug from tenant where id = ?", provisionedBusiness.tenantId());
        ProvisionedBusiness renewedBusiness = provisioningService.reinviteBuyer(slug);

        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INVITATION"));
        mockMvc.perform(acceptRequest(clientAddress, renewedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isNoContent());

        assertThat(renewedBusiness.userId()).isEqualTo(provisionedBusiness.userId());
    }

    // P-7: two requests with the same token at the same moment: exactly one wins.
    @Test
    void accept_whenTwoRequestsRace_exactlyOneWins() throws Exception {
        ProvisionedBusiness provisionedBusiness = provision(uniqueEmail());
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService racers = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> outcomes = new ArrayList<>();
            for (int racerIndex = 0; racerIndex < 2; racerIndex++) {
                String racerAddress = randomAddress();
                Callable<Integer> racer = () -> {
                    startSignal.await();
                    return mockMvc.perform(acceptRequest(racerAddress, provisionedBusiness.invitationToken(), PASSWORD))
                            .andReturn().getResponse().getStatus();
                };
                outcomes.add(racers.submit(racer));
            }
            startSignal.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> outcome : outcomes) {
                statuses.add(outcome.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(204, 400);
        } finally {
            racers.shutdownNow();
        }
        assertThat(readSuperuserString("select account_status from app_user where id = ?",
                provisionedBusiness.userId())).isEqualTo("ACTIVE");
    }

    // P-8: an account that is ACTIVE but whose membership is still INVITED cannot enter any business.
    @Test
    void login_whenMembershipStillInvited_isRefusedWithNoActiveBusiness() throws Exception {
        String email = uniqueEmail();
        UUID tenantId = createTenantFixture("Waiting Co");
        createMembershipFixtureWithStatus(tenantId, createUserFixture(email, PASSWORD), "INVITED");

        mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NO_ACTIVE_BUSINESS"));
    }

    // P-12: repeated bad tokens from one address are refused with 429 before more attempts are processed.
    @Test
    void accept_whenAddressFailsRepeatedly_isThrottled() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            mockMvc.perform(acceptRequest(clientAddress, "wrong-token-" + attempt, PASSWORD))
                    .andExpect(status().isBadRequest());
        }
        ProvisionedBusiness provisionedBusiness = provision(uniqueEmail());

        mockMvc.perform(acceptRequest(clientAddress, provisionedBusiness.invitationToken(), PASSWORD))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
        assertThat(readSuperuserString("select account_status from app_user where id = ?",
                provisionedBusiness.userId())).isEqualTo("INVITED");
    }

    /**
     * Provisions a business named "Invited Co" for the given buyer email.
     */
    private ProvisionedBusiness provision(String buyerEmail) {
        return provisioningService.provisionBusiness(new ProvisionBusinessRequest("Invited Co",
                "inv-" + UUID.randomUUID().toString().substring(0, 18), "Invited Buyer", buyerEmail));
    }

    /**
     * Builds an accept request that appears to come from the given address.
     */
    private MockHttpServletRequestBuilder acceptRequest(String address, String token, String password) {
        return post(ACCEPT_PATH).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}")
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                });
    }

    /**
     * Builds the login request from this test's own client address.
     */
    private MockHttpServletRequestBuilder loginRequest(String email, String password) {
        return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .with(request -> {
                    request.setRemoteAddr(clientAddress);
                    return request;
                });
    }

    /**
     * Returns an address no other test uses, so the per-address limits of one test never touch another.
     */
    private String randomAddress() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "10." + random.nextInt(256) + "." + random.nextInt(256) + "." + (1 + random.nextInt(254));
    }

    /**
     * Returns "Bearer <token>" from a session response.
     */
    private String bearer(MvcResult sessionResult) throws Exception {
        return "Bearer " + JSON_MAPPER.readTree(sessionResult.getResponse().getContentAsString())
                .get("accessToken").asString();
    }

    /**
     * Returns the problem body with the per-request trace id removed, so two answers can be compared.
     */
    private String problemWithoutTraceId(MvcResult problemResult) throws Exception {
        JsonNode problemNode = JSON_MAPPER.readTree(problemResult.getResponse().getContentAsString());
        return problemNode.get("status") + "|" + problemNode.get("code") + "|" + problemNode.get("title");
    }

    /**
     * Returns an email nobody else in the shared test database uses.
     */
    private String uniqueEmail() {
        return "buyer-" + UUID.randomUUID() + "@example.test";
    }
}
