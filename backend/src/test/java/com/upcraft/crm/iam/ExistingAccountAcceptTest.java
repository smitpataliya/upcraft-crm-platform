package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-8 and U-18: a person who already has an account signs in and accepts with the emailed token; every other
 * way of presenting a token is the same 400, and two businesses inviting one new email cannot overwrite a password.
 */
class ExistingAccountAcceptTest extends AbstractMemberIntegrationTest {

    private static final String INVALID_INVITATION_CODE = "INVALID_INVITATION";

    // U-8: the invited account signs in, posts the token, and the member becomes ACTIVE with an audit entry.
    @Test
    void acceptSignedIn_whenTokenBelongsToCaller_activatesTheMember() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Accept Ltd", adminEmail);
        String existingEmail = uniqueEmail();
        createBusinessWithAdmin("Home Ltd", existingEmail);
        UUID membershipId = inviteAndGetMembershipId(signIn(adminEmail), existingEmail, adminRoleIdOf(tenantId));
        String token = latestTokenSentTo(existingEmail);

        MvcResult acceptedResult = acceptSignedIn(signIn(existingEmail), token);

        assertThat(acceptedResult.getResponse().getStatus()).isEqualTo(204);
        assertThat(statusOf(membershipId)).isEqualTo("ACTIVE");
        assertThat(countAudit(tenantId, "INVITATION_ACCEPTED")).isEqualTo(1);
        assertThat(json(getMembers(signIn(adminEmail))).size()).isEqualTo(2);
    }

    // U-8: another account's token, a used token, an expired token and a made-up token are all the same 400.
    @Test
    void acceptSignedIn_whenTokenUnusable_isTheSame400AndMemberStaysInvited() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Refuse Ltd", adminEmail);
        String existingEmail = uniqueEmail();
        createBusinessWithAdmin("Home Ltd", existingEmail);
        String strangerEmail = uniqueEmail();
        createBusinessWithAdmin("Stranger Ltd", strangerEmail);
        UUID membershipId = inviteAndGetMembershipId(signIn(adminEmail), existingEmail, adminRoleIdOf(tenantId));
        String token = latestTokenSentTo(existingEmail);

        MvcResult strangerResult = acceptSignedIn(signIn(strangerEmail), token);
        MvcResult madeUpResult = acceptSignedIn(signIn(existingEmail), "not-a-real-token");
        executeSuperuserUpdate("update invitation set expires_at = now() - interval '1 minute' "
                + "where membership_id = ?", membershipId);
        MvcResult expiredResult = acceptSignedIn(signIn(existingEmail), token);

        for (MvcResult refused : new MvcResult[] {strangerResult, madeUpResult, expiredResult}) {
            assertThat(refused.getResponse().getStatus()).isEqualTo(400);
            assertThat(json(refused).get("code").asString()).isEqualTo(INVALID_INVITATION_CODE);
        }
        assertThat(strangerResult.getResponse().getContentAsString()
                .replaceAll("\"traceId\":\"[^\"]*\"", ""))
                .isEqualTo(madeUpResult.getResponse().getContentAsString().replaceAll("\"traceId\":\"[^\"]*\"", ""));
        assertThat(statusOf(membershipId)).isEqualTo("INVITED");
    }

    // U-8: a token works once; without a sign-in the endpoint is 401.
    @Test
    void acceptSignedIn_whenUsedTwiceOrNotSignedIn_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Once Ltd", adminEmail);
        String existingEmail = uniqueEmail();
        createBusinessWithAdmin("Home Ltd", existingEmail);
        inviteAndGetMembershipId(signIn(adminEmail), existingEmail, adminRoleIdOf(tenantId));
        String token = latestTokenSentTo(existingEmail);
        String bearer = signIn(existingEmail);

        assertThat(acceptSignedIn(bearer, token).getResponse().getStatus()).isEqualTo(204);
        MvcResult secondResult = acceptSignedIn(bearer, token);
        int withoutSignIn = mockMvc.perform(withJson(post(ACCEPT_SIGNED_IN_URL), "{\"token\":\"" + token + "\"}"))
                .andReturn().getResponse().getStatus();

        assertThat(secondResult.getResponse().getStatus()).isEqualTo(400);
        assertThat(withoutSignIn).isEqualTo(401);
    }

    // Security review: a person in two businesses has not chosen one yet (their token names no business); the
    // accept endpoint must still work for them, because the invitation names its own business.
    @Test
    void acceptSignedIn_whenCallerHasNotChosenABusiness_stillWorks() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Third Ltd", adminEmail);
        String travelerEmail = uniqueEmail();
        UUID travelerId = createUserFixture(travelerEmail, PASSWORD);
        createMembershipFixture(createTenantFixture("First Ltd"), travelerId);
        createMembershipFixture(createTenantFixture("Second Ltd"), travelerId);
        UUID membershipId = inviteAndGetMembershipId(signIn(adminEmail), travelerEmail, adminRoleIdOf(tenantId));

        MvcResult acceptedResult = acceptSignedIn(signIn(travelerEmail), latestTokenSentTo(travelerEmail));

        assertThat(acceptedResult.getResponse().getStatus()).isEqualTo(204);
        assertThat(statusOf(membershipId)).isEqualTo("ACTIVE");
    }

    // U-18: two businesses invite the same new email; the first token sets the password, the second cannot
    // overwrite it on the public endpoint but still works signed in.
    @Test
    void twoBusinessesInviteSameNewEmail_secondTokenCannotOverwritePassword() throws Exception {
        String adminAEmail = uniqueEmail();
        UUID tenantA = createBusinessWithAdmin("Twice A", adminAEmail);
        String adminBEmail = uniqueEmail();
        UUID tenantB = createBusinessWithAdmin("Twice B", adminBEmail);
        String buyerEmail = uniqueEmail();
        UUID membershipA = inviteAndGetMembershipId(signIn(adminAEmail), buyerEmail, adminRoleIdOf(tenantA));
        String tokenA = latestTokenSentTo(buyerEmail);
        UUID membershipB = inviteAndGetMembershipId(signIn(adminBEmail), buyerEmail, adminRoleIdOf(tenantB));
        String tokenB = latestTokenSentTo(buyerEmail);
        assertThat(readSuperuserString("select count(*) from app_user where email = ?", buyerEmail)).isEqualTo("1");

        int firstStatus = acceptWithPassword(tokenA);
        String hashAfterFirst = readSuperuserString("select password_hash from app_user where email = ?", buyerEmail);
        int secondStatus = acceptWithPassword(tokenB);

        assertThat(firstStatus).isEqualTo(204);
        assertThat(secondStatus).isEqualTo(400);
        assertThat(readSuperuserString("select password_hash from app_user where email = ?", buyerEmail))
                .isEqualTo(hashAfterFirst);
        assertThat(statusOf(membershipA)).isEqualTo("ACTIVE");
        assertThat(statusOf(membershipB)).isEqualTo("INVITED");

        MvcResult signedInResult = acceptSignedIn(signIn(buyerEmail), tokenB);

        assertThat(signedInResult.getResponse().getStatus()).isEqualTo(204);
        assertThat(statusOf(membershipB)).isEqualTo("ACTIVE");
    }
}
