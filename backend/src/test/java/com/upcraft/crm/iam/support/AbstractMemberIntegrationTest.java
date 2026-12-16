package com.upcraft.crm.iam.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/**
 * Shared helpers of the member tests (docs/plans/16-12-2026 - upcraft-crm-platform_iam-users-invitations_plan.md):
 * call the member endpoints as an Admin, read the invitation link from the recorded email, accept an invitation
 * through the public endpoint, and read membership state back as the database owner.
 */
public abstract class AbstractMemberIntegrationTest extends AbstractAccessIntegrationTest {

    protected static final String MEMBERS_URL = "/api/v1/members";
    protected static final String ACCEPT_URL = "/api/v1/auth/accept-invitation";
    protected static final String ACCEPT_SIGNED_IN_URL = "/api/v1/auth/accept-invitation/signed-in";

    @Autowired
    protected RecordingInvitationEmailSender recordingInvitationEmailSender;

    /**
     * Adds a JSON body to a request.
     *
     * @param requestBuilder the request
     * @param jsonBody the body
     * @return the request with the body and content type
     */
    protected MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder requestBuilder, String jsonBody) {
        return requestBuilder.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
    }

    /**
     * Builds an invite request body.
     *
     * @param email the invitee
     * @param roleId the role
     * @return the JSON text
     */
    protected String inviteBody(String email, UUID roleId) {
        return "{\"email\":\"" + email + "\",\"fullName\":\"Invitee Person\",\"roleId\":\"" + roleId + "\"}";
    }

    /**
     * Sends an invite as the signed-in caller and returns the raw result (the caller asserts the status).
     *
     * @param bearer the Authorization header value
     * @param email the invitee
     * @param roleId the role
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult postInvite(String bearer, String email, UUID roleId) throws Exception {
        return mockMvc.perform(withJson(post(MEMBERS_URL), inviteBody(email, roleId))
                .header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Invites someone, requires 201, and returns the new membership id.
     *
     * @param bearer the Authorization header value
     * @param email the invitee
     * @param roleId the role
     * @return the membership id
     * @throws Exception when the request fails or the status is not 201
     */
    protected UUID inviteAndGetMembershipId(String bearer, String email, UUID roleId) throws Exception {
        MvcResult invitedResult = postInvite(bearer, email, roleId);
        if (invitedResult.getResponse().getStatus() != 201) {
            throw new IllegalStateException("Invite did not give 201: " + invitedResult.getResponse().getStatus()
                    + " " + invitedResult.getResponse().getContentAsString());
        }
        return UUID.fromString(json(invitedResult).get("member").get("id").asString());
    }

    /**
     * Sends a PATCH to a member.
     *
     * @param bearer the Authorization header value
     * @param membershipId the member
     * @param jsonBody the change
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult patchMember(String bearer, UUID membershipId, String jsonBody) throws Exception {
        return mockMvc.perform(withJson(patch(MEMBERS_URL + "/" + membershipId), jsonBody)
                .header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Sends a resend-invite request.
     *
     * @param bearer the Authorization header value
     * @param membershipId the member
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult postResend(String bearer, UUID membershipId) throws Exception {
        return mockMvc.perform(post(MEMBERS_URL + "/" + membershipId + "/resend-invite")
                .header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Sends a revoke-invitation request.
     *
     * @param bearer the Authorization header value
     * @param membershipId the member
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult deleteInvitation(String bearer, UUID membershipId) throws Exception {
        return mockMvc.perform(delete(MEMBERS_URL + "/" + membershipId + "/invitation")
                .header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Lists the members as the signed-in caller.
     *
     * @param bearer the Authorization header value
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult getMembers(String bearer) throws Exception {
        return mockMvc.perform(get(MEMBERS_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Accepts an invitation through the public endpoint, choosing the shared test password, and returns the status.
     *
     * @param token the token from the link
     * @return the HTTP status
     * @throws Exception when the request fails
     */
    protected int acceptWithPassword(String token) throws Exception {
        String callerAddress = "10." + ThreadLocalRandom.current().nextInt(256) + "."
                + ThreadLocalRandom.current().nextInt(256) + "." + (1 + ThreadLocalRandom.current().nextInt(254));
        return mockMvc.perform(withJson(post(ACCEPT_URL),
                        "{\"token\":\"" + token + "\",\"password\":\"" + PASSWORD + "\"}")
                .with(request -> {
                    request.setRemoteAddr(callerAddress);
                    return request;
                })).andReturn().getResponse().getStatus();
    }

    /**
     * Accepts an invitation as a signed-in account.
     *
     * @param bearer the Authorization header value
     * @param token the token from the link
     * @return the result
     * @throws Exception when the request fails
     */
    protected MvcResult acceptSignedIn(String bearer, String token) throws Exception {
        return mockMvc.perform(withJson(post(ACCEPT_SIGNED_IN_URL), "{\"token\":\"" + token + "\"}")
                .header(HttpHeaders.AUTHORIZATION, bearer)).andReturn();
    }

    /**
     * Returns the token of the newest email sent to an address.
     *
     * @param email the invitee
     * @return the token
     */
    protected String latestTokenSentTo(String email) {
        return RecordingInvitationEmailSender.tokenOf(recordingInvitationEmailSender.latestTo(email));
    }

    /**
     * Parses a response body.
     *
     * @param result the result
     * @return the JSON tree
     * @throws Exception when the body is not JSON
     */
    protected JsonNode json(MvcResult result) throws Exception {
        return JSON_MAPPER.readTree(result.getResponse().getContentAsString());
    }

    /**
     * Reads the membership status of a member as the database owner.
     *
     * @param membershipId the member
     * @return INVITED, ACTIVE or DISABLED
     */
    protected String statusOf(UUID membershipId) {
        return readSuperuserString("select membership_status from tenant_membership where id = ?", membershipId);
    }

    /**
     * Reads the membership id of an email in a business as the database owner.
     *
     * @param tenantId the business
     * @param email the member's email
     * @return the membership id
     */
    protected UUID membershipIdOf(UUID tenantId, String email) {
        return UUID.fromString(readSuperuserString("select m.id::text from tenant_membership m "
                + "join app_user u on u.id = m.user_id where m.tenant_id = ? and lower(u.email) = lower(?)",
                tenantId, email));
    }

    /**
     * Reads the current version of a membership as the database owner.
     *
     * @param membershipId the member
     * @return the version
     */
    protected long versionOf(UUID membershipId) {
        return Long.parseLong(readSuperuserString("select version::text from tenant_membership where id = ?",
                membershipId));
    }

    /**
     * Makes the invitations of a member look older, so the resend cooldown and the daily window no longer apply.
     *
     * @param membershipId the member
     */
    protected void backdateInvitations(UUID membershipId) {
        executeSuperuserUpdate("update invitation set created_at = now() - interval '2 days' where membership_id = ?",
                membershipId);
    }

    /**
     * Counts audit rows of an action in a business as the database owner.
     *
     * @param tenantId the business
     * @param action the action name
     * @return the count
     */
    protected int countAudit(UUID tenantId, String action) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from audit_log where tenant_id = ? and action = ?", tenantId, action));
    }
}
