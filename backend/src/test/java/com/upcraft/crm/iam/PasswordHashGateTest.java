package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.iam.security.PasswordHashGate;
import com.upcraft.crm.iam.support.TestSecurityProperties;

/**
 * Review finding 1: only the configured number of password hashes run at once; the next one gets
 * 429 after the wait instead of piling up, and the slot is returned afterwards.
 */
class PasswordHashGateTest {

    private static final long WAIT_FOR_THREAD_SECONDS = 5L;

    private final PasswordHashGate passwordHashGate = new PasswordHashGate(
            TestSecurityProperties.with(10, 5, 1, Duration.ofMillis(100), Duration.ofSeconds(15)));

    // While the only slot is held, another hash is refused; once released, it works again.
    @Test
    void callBounded_whenAllSlotsBusy_refusesThenWorksAfterRelease() throws Exception {
        CountDownLatch slotHeld = new CountDownLatch(1);
        CountDownLatch releaseSlot = new CountDownLatch(1);
        ExecutorService executorService = Executors.newSingleThreadExecutor();
        try {
            Future<String> holder = executorService.submit(() -> passwordHashGate.callBounded(() -> {
                slotHeld.countDown();
                awaitQuietly(releaseSlot);
                return "done";
            }));
            assertThat(slotHeld.await(WAIT_FOR_THREAD_SECONDS, TimeUnit.SECONDS)).isTrue();

            assertThatThrownBy(() -> passwordHashGate.callBounded(() -> "never runs"))
                    .isInstanceOf(TooManyRequestsException.class);

            releaseSlot.countDown();
            assertThat(holder.get(WAIT_FOR_THREAD_SECONDS, TimeUnit.SECONDS)).isEqualTo("done");
            assertThat(passwordHashGate.callBounded(() -> "ran")).isEqualTo("ran");
        } finally {
            executorService.shutdownNow();
        }
    }

    // A slot is given back even when the hashing work fails.
    @Test
    void callBounded_whenWorkFails_stillReleasesTheSlot() {
        assertThatThrownBy(() -> passwordHashGate.callBounded(() -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(passwordHashGate.callBounded(() -> "ran")).isEqualTo("ran");
    }

    /**
     * Waits for a latch inside a task, restoring the interrupt flag if interrupted.
     */
    private void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(WAIT_FOR_THREAD_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
