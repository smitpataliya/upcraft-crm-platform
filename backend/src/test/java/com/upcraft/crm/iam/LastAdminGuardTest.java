package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-13 and U-14: a business always keeps one active Admin. Sequential cases go through the endpoints; the concurrent
 * case sends two demotions at the same moment and checks the outcome.
 */
class LastAdminGuardTest extends AbstractMemberIntegrationTest {

    private static final long CONCURRENT_WAIT_SECONDS = 30;

    // U-13: the only active Admin cannot be disabled, demoted or moved to another role; nothing changes.
    @Test
    void sequential_whenOnlyAdmin_isRefusedEveryWay() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Only Admin Ltd", adminEmail);
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID adminMembershipId = membershipIdOf(tenantId, adminEmail);
        long versionBefore = versionOf(adminMembershipId);
        String bearer = signIn(adminEmail);

        MvcResult disable = patchMember(bearer, adminMembershipId,
                "{\"status\":\"DISABLED\",\"version\":" + versionBefore + "}");
        MvcResult demote = patchMember(bearer, adminMembershipId,
                "{\"roleId\":\"" + salesRoleId + "\",\"version\":" + versionBefore + "}");
        MvcResult both = patchMember(bearer, adminMembershipId, "{\"roleId\":\"" + salesRoleId
                + "\",\"status\":\"DISABLED\",\"version\":" + versionBefore + "}");

        for (MvcResult refused : new MvcResult[] {disable, demote, both}) {
            assertThat(refused.getResponse().getStatus()).isEqualTo(409);
            assertThat(json(refused).get("code").asString()).isEqualTo("LAST_ADMIN_REQUIRED");
        }
        assertThat(versionOf(adminMembershipId)).isEqualTo(versionBefore);
        assertThat(statusOf(adminMembershipId)).isEqualTo("ACTIVE");
        assertThat(readSuperuserString("select role_id::text from tenant_membership where id = ?",
                adminMembershipId)).isEqualTo(adminRoleIdOf(tenantId).toString());
    }

    // U-13: a second Admin who is only INVITED does not count; once active, the first may step down.
    @Test
    void sequential_whenSecondAdminIsOnlyInvited_stillRefusedUntilTheyJoin() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Second Admin Ltd", adminEmail);
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID adminMembershipId = membershipIdOf(tenantId, adminEmail);
        String bearer = signIn(adminEmail);
        String secondEmail = uniqueEmail();
        inviteAndGetMembershipId(bearer, secondEmail, adminRoleIdOf(tenantId));

        MvcResult whileInvited = patchMember(bearer, adminMembershipId, "{\"roleId\":\"" + salesRoleId
                + "\",\"version\":" + versionOf(adminMembershipId) + "}");
        assertThat(acceptWithPassword(latestTokenSentTo(secondEmail))).isEqualTo(204);
        MvcResult afterJoin = patchMember(bearer, adminMembershipId, "{\"roleId\":\"" + salesRoleId
                + "\",\"version\":" + versionOf(adminMembershipId) + "}");

        assertThat(whileInvited.getResponse().getStatus()).isEqualTo(409);
        assertThat(afterJoin.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(afterJoin).get("roleName").asString()).isEqualTo("Sales");
    }

    // U-14: two Admins demote each other at the same moment; exactly one request succeeds, one Admin remains.
    @Test
    void concurrent_whenTwoAdminsDemoteEachOther_exactlyOneSucceeds() throws Exception {
        String firstEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Concurrent Ltd", firstEmail);
        String secondEmail = uniqueEmail();
        createMemberFixture(tenantId, adminRoleIdOf(tenantId), secondEmail);
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID firstMembershipId = membershipIdOf(tenantId, firstEmail);
        UUID secondMembershipId = membershipIdOf(tenantId, secondEmail);
        String firstBearer = signIn(firstEmail);
        String secondBearer = signIn(secondEmail);
        String firstBody = "{\"roleId\":\"" + salesRoleId + "\",\"version\":" + versionOf(secondMembershipId) + "}";
        String secondBody = "{\"roleId\":\"" + salesRoleId + "\",\"version\":" + versionOf(firstMembershipId) + "}";
        CountDownLatch startSignal = new CountDownLatch(1);
        ExecutorService executorService = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> firstDemotesSecond = executorService.submit(
                    demotionAfter(startSignal, firstBearer, secondMembershipId, firstBody));
            Future<Integer> secondDemotesFirst = executorService.submit(
                    demotionAfter(startSignal, secondBearer, firstMembershipId, secondBody));
            startSignal.countDown();

            List<Integer> statuses = List.of(firstDemotesSecond.get(CONCURRENT_WAIT_SECONDS, TimeUnit.SECONDS),
                    secondDemotesFirst.get(CONCURRENT_WAIT_SECONDS, TimeUnit.SECONDS));

            // The loser is 409 when it passed the access check before the winner committed, and 403 when the winner
            // had already taken its Admin role away: both mean "refused", and exactly one request may succeed.
            assertThat(statuses.stream().filter(status -> status == 200).count()).isEqualTo(1);
            assertThat(statuses.stream().filter(status -> status == 409 || status == 403).count()).isEqualTo(1);
        } finally {
            executorService.shutdownNow();
        }
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ? "
                + "and role_id = ? and membership_status = 'ACTIVE'", tenantId, adminRoleIdOf(tenantId)))
                .isEqualTo("1");
    }

    /**
     * Builds a task that waits for the start signal and then sends one demotion, returning the HTTP status.
     */
    private Callable<Integer> demotionAfter(CountDownLatch startSignal, String bearer, UUID targetMembershipId,
            String jsonBody) {
        return () -> {
            startSignal.await();
            return patchMember(bearer, targetMembershipId, jsonBody).getResponse().getStatus();
        };
    }
}
