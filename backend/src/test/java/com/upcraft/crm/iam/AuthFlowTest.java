package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * Login contract tests (docs/plans/15-12-2026 - upcraft-crm-platform_iam-login_plan.md, L-1 to L-5
 * and L-7): the full HTTP path through the filters, the controllers, the services and a real
 * PostgreSQL database that the application reaches as the non-owner role.
 */
class AuthFlowTest extends AbstractTenancyIntegrationTest {

    private static final String PASSWORD = "correct-horse-battery-staple";
    private static final String WRONG_PASSWORD = "definitely-not-the-password";
    private static final String COOKIE_NAME = "crm_refresh";
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    // A new test class instance is created per test method, so every test gets its own address.
    private final String clientAddress = randomAddress();

    // L-1: a correct login returns a token for the only business and a hardened refresh cookie.
    @Test
    void login_whenCredentialsCorrect_returnsTokenAndHardenedCookie() throws Exception {
        String email = uniqueEmail();
        UUID tenantId = createTenantFixture("Acme");
        createMembershipFixture(tenantId, createUserFixture(email, PASSWORD));

        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.tenant.id").value(tenantId.toString()))
                .andExpect(jsonPath("$.tenantSelectionRequired").value(false))
                .andReturn();

        String setCookie = loginResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains(COOKIE_NAME + "=", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth");
        assertThat(loginResult.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.tenant.name").value("Acme"));
    }

    // AC-11 / L-2: five wrong passwords lock the account; even the right password is then refused with the same answer.
    @Test
    void login_afterFiveWrongPasswords_refusesEvenCorrectPasswordWithSameAnswer() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Lock Inc"), createUserFixture(email, PASSWORD));

        String wrongPasswordBody = null;
        for (int attempt = 1; attempt <= 5; attempt++) {
            MvcResult wrongResult = mockMvc.perform(loginRequest(email, WRONG_PASSWORD))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                    .andReturn();
            wrongPasswordBody = problemWithoutTraceId(wrongResult);
        }
        MvcResult lockedResult = mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isUnauthorized())
                .andReturn();
        MvcResult unknownEmailResult = mockMvc.perform(loginRequest(uniqueEmail(), PASSWORD))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertThat(problemWithoutTraceId(lockedResult)).isEqualTo(wrongPasswordBody);
        assertThat(problemWithoutTraceId(unknownEmailResult)).isEqualTo(wrongPasswordBody);
    }

    // A valid password for an account with no active business is refused with a distinct 403.
    @Test
    void login_whenAccountHasNoBusiness_returnsForbiddenNoActiveBusiness() throws Exception {
        String email = uniqueEmail();
        createUserFixture(email, PASSWORD);

        mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NO_ACTIVE_BUSINESS"));
    }

    // AC-12 / L-3: using a refresh token twice revokes the whole session, including the newest token.
    @Test
    void refresh_whenTokenIsReused_revokesTheWholeFamily() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Reuse Ltd"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andExpect(status().isOk()).andReturn();
        Cookie firstCookie = refreshCookieOf(loginResult);

        MvcResult firstRefresh = mockMvc.perform(post("/api/v1/auth/refresh").cookie(firstCookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie secondCookie = refreshCookieOf(firstRefresh);
        assertThat(secondCookie.getValue()).isNotEqualTo(firstCookie.getValue());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(firstCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(secondCookie))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    // Logout revokes the session: the cookie no longer refreshes, and logout without a cookie still succeeds.
    @Test
    void logout_afterLogout_refreshTokenNoLongerWorks() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Bye Co"), createUserFixture(email, PASSWORD));
        Cookie cookie = refreshCookieOf(mockMvc.perform(loginRequest(email, PASSWORD)).andReturn());

        mockMvc.perform(post("/api/v1/auth/logout").cookie(cookie)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isNoContent());
    }

    // AC-13 / L-4: a user in two businesses must choose; afterwards the database sees only the chosen business.
    @Test
    void selectTenant_whenUserHasTwoBusinesses_bindsDatabaseTransactionToChosenOne() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixture(email, PASSWORD);
        UUID firstTenantId = createTenantFixture("Alpha Traders");
        UUID secondTenantId = createTenantFixture("Beta Traders");
        createMembershipFixture(firstTenantId, userId);
        createMembershipFixture(secondTenantId, userId);
        createMembershipFixture(secondTenantId, createUserFixture(uniqueEmail(), PASSWORD));

        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantSelectionRequired").value(true))
                .andExpect(jsonPath("$.tenant").doesNotExist())
                .andExpect(jsonPath("$.tenants.length()").value(2))
                .andReturn();
        mockMvc.perform(get("/api/v1/test-probe/visible-tenants").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("TENANT_NOT_SELECTED"));

        MvcResult selectResult = mockMvc.perform(post("/api/v1/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult))
                        .cookie(refreshCookieOf(loginResult))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + firstTenantId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenant.id").value(firstTenantId.toString()))
                .andReturn();

        mockMvc.perform(get("/api/v1/test-probe/visible-tenants").header(HttpHeaders.AUTHORIZATION, bearer(selectResult)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0]").value(firstTenantId.toString()));
    }

    // Choosing a business the user does not belong to is refused.
    @Test
    void selectTenant_whenUserIsNotAMember_returnsForbiddenNotAMember() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Mine"), createUserFixture(email, PASSWORD));
        UUID foreignTenantId = createTenantFixture("Not Mine");
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andExpect(status().isOk()).andReturn();

        mockMvc.perform(post("/api/v1/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult))
                        .cookie(refreshCookieOf(loginResult))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + foreignTenantId + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_A_MEMBER"));
    }

    // L-5: no token gives a 401 problem+json with a trace id; a tampered token is refused too.
    @Test
    void protectedEndpoint_withoutOrWithBadToken_returnsProblemJsonUnauthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    // L-7: invalid input gives a 400 problem with field errors; an unexpected failure gives a generic 500.
    @Test
    void errors_whenInputInvalidOrServerFails_useProblemJsonWithoutInternalDetails() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andExpect(jsonPath("$.errors.length()").value(2));

        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Boom Ltd"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        MvcResult boomResult = mockMvc.perform(get("/api/v1/test-probe/boom")
                        .header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andReturn();
        assertThat(boomResult.getResponse().getContentAsString())
                .doesNotContain("internal-secret-detail", "IllegalStateException", "com.upcraft");
    }

    // Review finding 2: wrong guesses from one address never lock the real owner out from another address.
    @Test
    void login_whenAnotherAddressGuessedWrong_ownerCanStillSignIn() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Owner Co"), createUserFixture(email, PASSWORD));
        for (int attempt = 1; attempt <= 6; attempt++) {
            mockMvc.perform(loginRequestFrom(clientAddress, email, WRONG_PASSWORD)).andExpect(status().isUnauthorized());
        }

        mockMvc.perform(loginRequestFrom(randomAddress(), email, PASSWORD)).andExpect(status().isOk());
    }

    // Review finding 1: an address that failed too often gets 429 with Retry-After before any password check.
    @Test
    void login_whenAddressFailedTooOften_isRefusedWith429() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Busy Co"), createUserFixture(email, PASSWORD));
        for (int attempt = 1; attempt <= 10; attempt++) {
            mockMvc.perform(loginRequest(uniqueEmail(), WRONG_PASSWORD)).andExpect(status().isUnauthorized());
        }

        mockMvc.perform(loginRequest(email, PASSWORD))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
    }

    // An old bcrypt hash still logs in and is replaced by an Argon2id hash (was not tested before).
    @Test
    void login_whenHashIsBcrypt_upgradesStoredHashToArgon2() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixtureWithHash(email, "{bcrypt}" + new BCryptPasswordEncoder().encode(PASSWORD));
        createMembershipFixture(createTenantFixture("Old Hash Ltd"), userId);

        mockMvc.perform(loginRequest(email, PASSWORD)).andExpect(status().isOk());

        assertThat(readSuperuserString("select password_hash from app_user where id = ?", userId))
                .startsWith("{argon2}");
        mockMvc.perform(loginRequest(email, PASSWORD)).andExpect(status().isOk());
    }

    // Review finding 4: logout stops the access token at once, not after its 15 minutes.
    @Test
    void accessToken_afterLogout_isRefused() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Out Co"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout").cookie(refreshCookieOf(loginResult)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    // Review finding 4: a disabled account is refused on its next request, token still unexpired.
    @Test
    void accessToken_afterAccountDisabled_isRefused() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixture(email, PASSWORD);
        createMembershipFixture(createTenantFixture("Disabled Co"), userId);
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();

        executeSuperuserUpdate("update app_user set account_status = 'DISABLED' where id = ?", userId);

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isUnauthorized());
    }

    // Review finding 4: a user removed from the business loses access at once.
    @Test
    void accessToken_afterMembershipRemoved_isRefused() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixture(email, PASSWORD);
        UUID removedTenantId = createTenantFixture("Removed Co");
        createMembershipFixture(removedTenantId, userId);
        // A business must keep one active Admin (V6 trigger), so another Admin stays when this member is removed.
        createMembershipFixture(removedTenantId, createUserFixture(uniqueEmail(), PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        mockMvc.perform(get("/api/v1/test-probe/visible-tenants").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isOk());

        executeSuperuserUpdate("update tenant_membership set deleted_at = now() where user_id = ?", userId);

        mockMvc.perform(get("/api/v1/test-probe/visible-tenants").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isUnauthorized());
    }

    // Review finding 4: when reuse of a refresh token revokes the session, its access tokens stop too.
    @Test
    void accessToken_afterRefreshTokenReuse_isRefused() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Replay Co"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        Cookie firstCookie = refreshCookieOf(loginResult);
        MvcResult refreshResult = mockMvc.perform(post("/api/v1/auth/refresh").cookie(firstCookie))
                .andExpect(status().isOk())
                .andReturn();
        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(refreshResult)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(firstCookie)).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, bearer(refreshResult)))
                .andExpect(status().isUnauthorized());
    }

    // Review finding 3: the framework's own errors keep their status and use the problem+json body.
    @Test
    void frameworkErrors_unknownUrlWrongMethodWrongContentType_keepTheirOwnStatus() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Scanner Co"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();

        mockMvc.perform(get("/api/v1/does-not-exist").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        mockMvc.perform(get("/api/v1/auth/login").header(HttpHeaders.AUTHORIZATION, bearer(loginResult)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().exists(HttpHeaders.ALLOW))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    // Review finding 5: a huge body on a public auth endpoint is refused before it is read.
    @Test
    void authEndpoint_whenBodyTooLarge_isRefusedWith413() throws Exception {
        String hugeBody = "{\"email\":\"" + "a".repeat(10_000) + "@example.test\",\"password\":\"x\"}";

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(hugeBody))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
    }

    // Review finding 6: an old or invalid Bearer header must not stop a refresh that has a valid cookie.
    @Test
    void refresh_whenExpiredBearerHeaderIsSent_stillWorksFromTheCookie() throws Exception {
        String email = uniqueEmail();
        createMembershipFixture(createTenantFixture("Stale Co"), createUserFixture(email, PASSWORD));
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.garbage")
                        .cookie(refreshCookieOf(loginResult)))
                .andExpect(status().isOk());
    }

    // Review finding 7: a session older than the absolute lifetime cannot be renewed any more.
    @Test
    void refresh_whenSessionOlderThanAbsoluteLifetime_isRefused() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixture(email, PASSWORD);
        createMembershipFixture(createTenantFixture("Old Session Co"), userId);
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        executeSuperuserUpdate("update refresh_token set created_at = now() - interval '31 days', "
                + "expires_at = now() + interval '1 day' where user_id = ?", userId);

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookieOf(loginResult)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    // Review finding 7: renewing near the end of the lifetime never extends past the absolute end.
    @Test
    void refresh_whenNearAbsoluteEnd_newTokenNeverOutlivesTheSession() throws Exception {
        String email = uniqueEmail();
        UUID userId = createUserFixture(email, PASSWORD);
        createMembershipFixture(createTenantFixture("Almost Over Co"), userId);
        MvcResult loginResult = mockMvc.perform(loginRequest(email, PASSWORD)).andReturn();
        executeSuperuserUpdate("update refresh_token set created_at = now() - interval '29 days', "
                + "expires_at = now() + interval '1 day' where user_id = ?", userId);

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookieOf(loginResult))).andExpect(status().isOk());

        assertThat(readSuperuserString("select case when max(expires_at) <= min(created_at) + interval '30 days' "
                + "then 'yes' else 'no' end from refresh_token where user_id = ?", userId)).isEqualTo("yes");
    }

    // Review finding 9: using someone else's cookie with your own token is refused and does not hurt the cookie's owner.
    @Test
    void selectTenant_whenCookieBelongsToAnotherAccount_isRefusedAndOwnerSessionSurvives() throws Exception {
        String firstEmail = uniqueEmail();
        String secondEmail = uniqueEmail();
        createMembershipFixture(createTenantFixture("First Co"), createUserFixture(firstEmail, PASSWORD));
        UUID secondTenantId = createTenantFixture("Second Co");
        createMembershipFixture(secondTenantId, createUserFixture(secondEmail, PASSWORD));
        MvcResult firstLogin = mockMvc.perform(loginRequest(firstEmail, PASSWORD)).andReturn();
        MvcResult secondLogin = mockMvc.perform(loginRequest(secondEmail, PASSWORD)).andReturn();

        mockMvc.perform(post("/api/v1/auth/select-tenant")
                        .header(HttpHeaders.AUTHORIZATION, bearer(secondLogin))
                        .cookie(refreshCookieOf(firstLogin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"" + secondTenantId + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));

        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookieOf(firstLogin))).andExpect(status().isOk());
    }

    /**
     * Builds the login request from this test's own client address.
     */
    private MockHttpServletRequestBuilder loginRequest(String email, String password) {
        return loginRequestFrom(clientAddress, email, password);
    }

    /**
     * Builds a login request that appears to come from the given address.
     */
    private MockHttpServletRequestBuilder loginRequestFrom(String address, String email, String password) {
        return post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .with(request -> {
                    request.setRemoteAddr(address);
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
     * Extracts the refresh cookie from a response so the next request can send it.
     */
    private Cookie refreshCookieOf(MvcResult sessionResult) {
        String setCookie = sessionResult.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String cookieValue = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        return new Cookie(COOKIE_NAME, cookieValue);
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
        return "user-" + UUID.randomUUID() + "@example.test";
    }
}
