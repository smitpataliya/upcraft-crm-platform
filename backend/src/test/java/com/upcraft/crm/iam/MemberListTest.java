package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-21: the member list shows each member with a role name and a status, never a password hash or a token, and shows
 * a name only for people who have joined.
 */
class MemberListTest extends AbstractMemberIntegrationTest {

    // The list is ordered by email, carries the role name, and hides names and secrets as designed.
    @Test
    void listMembers_whenAdminAsks_showsRolesStatusesAndNoSecrets() throws Exception {
        String adminEmail = "a-" + uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("List Ltd", adminEmail);
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        String activeEmail = "b-" + uniqueEmail();
        createMemberFixture(tenantId, readerRoleId, activeEmail);
        String waitingEmail = "c-" + uniqueEmail();
        String bearer = signIn(adminEmail);
        inviteAndGetMembershipId(bearer, waitingEmail, readerRoleId);
        String token = latestTokenSentTo(waitingEmail);

        MvcResult listedResult = getMembers(bearer);

        assertThat(listedResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(listedResult.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        JsonNode members = json(listedResult);
        List<String> emails = new ArrayList<>();
        members.forEach(member -> emails.add(member.get("email").asString()));
        assertThat(emails).containsExactly(adminEmail, activeEmail, waitingEmail);
        assertThat(members.get(0).get("roleName").asString()).isEqualTo("ADMIN");
        assertThat(members.get(1).get("roleName").asString()).isEqualTo("Reader");
        assertThat(members.get(1).get("status").asString()).isEqualTo("ACTIVE");
        assertThat(members.get(1).get("fullName").asString()).isEqualTo("Test " + activeEmail);
        assertThat(members.get(1).get("invitationExpiresAt").isNull()).isTrue();
        assertThat(members.get(2).get("status").asString()).isEqualTo("INVITED");
        assertThat(members.get(2).get("fullName").isNull()).isTrue();
        assertThat(members.get(2).get("invitationExpiresAt").isNull()).isFalse();
        String body = listedResult.getResponse().getContentAsString();
        assertThat(body).doesNotContain(token).doesNotContainIgnoringCase("password").doesNotContainIgnoringCase("hash");
    }

    // An expired invitation no longer shows an expiry, so the screen can offer "resend".
    @Test
    void listMembers_whenInvitationExpired_showsNoExpiry() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Expired List Ltd", adminEmail);
        String waitingEmail = uniqueEmail();
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, waitingEmail, adminRoleIdOf(tenantId));
        executeSuperuserUpdate("update invitation set expires_at = now() - interval '1 minute' "
                + "where membership_id = ?", membershipId);

        JsonNode members = json(getMembers(bearer));

        JsonNode waiting = null;
        for (JsonNode member : members) {
            if (member.get("email").asString().equals(waitingEmail)) {
                waiting = member;
            }
        }
        assertThat(waiting).isNotNull();
        assertThat(waiting.get("status").asString()).isEqualTo("INVITED");
        assertThat(waiting.get("invitationExpiresAt").isNull()).isTrue();
    }
}
