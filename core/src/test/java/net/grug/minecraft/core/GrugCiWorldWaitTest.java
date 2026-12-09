package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCiWorldWait.Decision;

import org.junit.jupiter.api.Test;

/**
 * The CI world-ready deadline. The first test is the shape of #3151: a client that requested its
 * world and then never joined it, so every tick of the wait had no player. The code that hang came
 * from armed its deadline only inside a {@code player != null} branch, so those playerless ticks
 * ran no deadline at all and the leg sat until the job's run cap. Here the same ticks arm the
 * deadline and the timeout fires on them.
 */
class GrugCiWorldWaitTest {

    private static final long T0 = 1_000_000L;

    @Test
    void aWorldThatNeverArrivesFailsTheRunOnPlayerlessTicks() {
        GrugCiWorldWait wait = GrugCiWorldWait.create();

        // The first wait tick has no player: the world was requested but the client has not joined.
        // This is the tick the old code skipped, so it armed nothing.
        assertEquals(Decision.KEEP_WAITING, wait.decide(false, T0));
        assertEquals(Decision.KEEP_WAITING, wait.decide(false, T0 + 59_999L));
        // One millisecond past the deadline, still with no player, the run fails instead of waiting
        // for the job's cap.
        assertEquals(
                Decision.FAIL_TIMEOUT, wait.decide(false, T0 + GrugCiWorldWait.TIMEOUT_MILLIS));
    }

    @Test
    void theDeadlineDoesNotFireBeforeItPasses() {
        GrugCiWorldWait wait = GrugCiWorldWait.create();

        assertEquals(Decision.KEEP_WAITING, wait.decide(false, T0));
        assertEquals(
                Decision.KEEP_WAITING,
                wait.decide(false, T0 + GrugCiWorldWait.TIMEOUT_MILLIS - 1L));
    }

    @Test
    void aReadyWorldStartsTheTestsAndReportsTheWait() {
        GrugCiWorldWait wait = GrugCiWorldWait.create();

        assertEquals(Decision.KEEP_WAITING, wait.decide(false, T0));
        assertEquals(Decision.KEEP_WAITING, wait.decide(false, T0 + 1_000L));
        assertEquals(Decision.START_TESTS, wait.decide(true, T0 + 1_076L));
        assertEquals(1_076L, wait.elapsedMillis(T0 + 1_076L));
    }

    @Test
    void aWorldAlreadyReadyOnTheFirstTickStartsAtOnce() {
        GrugCiWorldWait wait = GrugCiWorldWait.create();

        assertEquals(Decision.START_TESTS, wait.decide(true, T0));
        assertEquals(0L, wait.elapsedMillis(T0));
    }

    @Test
    void elapsedIsZeroBeforeTheFirstTick() {
        GrugCiWorldWait wait = GrugCiWorldWait.create();

        assertTrue(wait.elapsedMillis(T0 + 123L) == 0L);
    }
}
