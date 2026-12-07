package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/** Whether a dedicated server waits for a joined client that is behind (#1802, #2317). */
class GrugSendBufferTest {
    private static final int OVER_THE_MARK = GrugSendBuffer.LOW_WATER_BYTES + 1;

    // What the pace saw when it paused, and what the game's next unpaced tick added, on #2317's
    // three runs. All three fill the space from the mark to the drop exactly, which is why a
    // step's own burst has to be waited out rather than only measured.
    private static final int FIRST_RUN_QUEUED = 1043602;
    private static final int FIRST_RUN_ADDED = 4974;
    private static final int SECOND_RUN_QUEUED = 1024790;
    private static final int SECOND_RUN_ADDED = 23786;
    private static final int THIRD_RUN_QUEUED = 1028269;
    private static final int THIRD_RUN_ADDED = 20307;

    /** Runs a step's worth of ticks and counts them, so a test can see what really ran. */
    private static final class Steps implements Runnable {
        private int ran = 0;

        @Override
        public void run() {
            ran++;
        }
    }

    private static GrugSendBuffer ciRun() {
        return new GrugSendBuffer(name -> "true");
    }

    @Test
    void aRunOutsideCiNeverWaits() {
        GrugSendBuffer buffer = new GrugSendBuffer(name -> null);
        Steps steps = new Steps();

        assertEquals(3, buffer.advance(() -> OVER_THE_MARK, 3, steps));
        assertEquals(3, steps.ran);
    }

    @Test
    void anEmptyBacklogRunsEveryStep() {
        GrugSendBuffer buffer = ciRun();
        Steps steps = new Steps();

        assertEquals(3, buffer.advance(() -> 0, 3, steps));
        assertEquals(3, steps.ran);
    }

    @Test
    void theMarkItselfDoesNotWait() {
        GrugSendBuffer buffer = ciRun();
        Steps steps = new Steps();

        assertEquals(1, buffer.advance(() -> GrugSendBuffer.LOW_WATER_BYTES, 1, steps));
        assertEquals(1, steps.ran);
    }

    @Test
    void aBacklogOverTheMarkStopsTheBatchAndTheNextOneRunsAgain() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(OVER_THE_MARK);
        Steps steps = new Steps();

        assertEquals(0, buffer.advance(queued::get, 3, steps));
        assertEquals(0, steps.ran);
        assertEquals(0, buffer.advance(queued::get, 3, steps));

        queued.set(0);
        assertEquals(3, buffer.advance(queued::get, 3, steps));
        assertEquals(3, steps.ran);
    }

    @Test
    void aBatchStopsAtTheStepTheClientFallsBehindOn() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(0);
        Steps steps = new Steps();

        assertEquals(
                1,
                buffer.advance(
                        queued::get,
                        5,
                        () -> {
                            steps.run();
                            queued.set(OVER_THE_MARK);
                        }));
        assertEquals(1, steps.ran);
    }

    @Test
    void theWaitIsBoundedAndLetsTheWorldThroughAfterwards() {
        GrugSendBuffer buffer = ciRun();
        Steps steps = new Steps();

        for (int tick = 0; tick < GrugSendBuffer.MAX_PAUSE_POLLS; tick++) {
            assertEquals(0, buffer.advance(() -> OVER_THE_MARK, 1, steps), "tick " + tick);
        }
        assertEquals(0, steps.ran);

        assertEquals(1, buffer.advance(() -> OVER_THE_MARK, 1, steps));
        assertEquals(1, steps.ran);
    }

    @Test
    void aWaitThatEndsWithTheBacklogUpKeepsTheBudgetSpentUntilItDrops() {
        GrugSendBuffer buffer = ciRun();
        Steps steps = new Steps();

        for (int tick = 0; tick < GrugSendBuffer.MAX_PAUSE_POLLS; tick++) {
            assertEquals(0, buffer.advance(() -> OVER_THE_MARK, 1, steps), "tick " + tick);
        }
        // The budget is spent and the client is still behind, so the world advances on every
        // call instead of starting another full pause. Starting one per call is the stall this
        // class exists to prevent: one tick per 601 calls never catches a client up.
        for (int advance = 0; advance < 5; advance++) {
            assertEquals(1, buffer.advance(() -> OVER_THE_MARK, 1, steps), "advance " + advance);
        }
        assertEquals(5, steps.ran);

        // Below the mark the next pause starts with its full budget again.
        assertEquals(1, buffer.advance(() -> GrugSendBuffer.LOW_WATER_BYTES, 1, steps));
        assertEquals(6, steps.ran);
        for (int tick = 0; tick < GrugSendBuffer.MAX_PAUSE_POLLS; tick++) {
            assertEquals(
                    0,
                    buffer.advance(() -> OVER_THE_MARK, 1, steps),
                    "tick " + tick + " of the next pause");
        }
        assertEquals(6, steps.ran, "The backlog that dropped below the mark ended the stall.");
    }

    @Test
    void aFinishedWaitGivesTheNextOneItsFullBudget() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(OVER_THE_MARK);
        Steps steps = new Steps();

        for (int tick = 0; tick < GrugSendBuffer.MAX_PAUSE_POLLS; tick++) {
            assertEquals(0, buffer.advance(queued::get, 1, steps));
        }
        assertEquals(1, buffer.advance(queued::get, 1, steps));
        assertEquals(1, steps.ran);

        queued.set(0);
        assertEquals(1, buffer.advance(queued::get, 1, steps));

        queued.set(OVER_THE_MARK);
        for (int tick = 0; tick < GrugSendBuffer.MAX_PAUSE_POLLS; tick++) {
            assertEquals(0, buffer.advance(queued::get, 1, steps), "tick " + tick);
        }
        assertEquals(2, steps.ran);
    }

    @Test
    void theMarkLeavesRoomForABurstUnderTheGamesDrop() {
        assertEquals(1048576, GrugSendBuffer.GAME_DROP_BYTES);
        assertTrue(GrugSendBuffer.LOW_WATER_BYTES < GrugSendBuffer.GAME_DROP_BYTES / 2);
    }

    @Test
    void aStepBurstIsWaitedOutBeforeTheGamesNextUnpacedTick() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(FIRST_RUN_QUEUED);
        AtomicInteger polls = new AtomicInteger();

        boolean drained =
                buffer.drain(
                        queued::get,
                        nanos -> {
                            polls.incrementAndGet();
                            queued.addAndGet(-300000);
                        });

        assertTrue(drained);
        assertEquals(3, polls.get());
        assertTrue(queued.get() <= GrugSendBuffer.LOW_WATER_BYTES);
    }

    @Test
    void aBurstThatNeverDrainsIsLetThroughAfterThePauseBudget() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(SECOND_RUN_QUEUED);
        AtomicInteger polls = new AtomicInteger();

        assertFalse(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));
        assertEquals(GrugSendBuffer.MAX_PAUSE_POLLS, polls.get());

        // The budget is spent, so the next tick runs the world on instead of waiting again.
        assertFalse(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));
        assertEquals(GrugSendBuffer.MAX_PAUSE_POLLS, polls.get());

        // Once the client has read it, the next wait starts with its full budget again.
        queued.set(GrugSendBuffer.LOW_WATER_BYTES);
        assertTrue(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));

        queued.set(SECOND_RUN_QUEUED);
        assertFalse(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));
        assertEquals(GrugSendBuffer.MAX_PAUSE_POLLS * 2, polls.get());
    }

    @Test
    void aDrainSharesThePauseBudgetTheAdvanceAlreadySpent() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(OVER_THE_MARK);
        Steps steps = new Steps();
        AtomicInteger polls = new AtomicInteger();
        int spent = GrugSendBuffer.MAX_PAUSE_POLLS / 2;

        for (int tick = 0; tick < spent; tick++) {
            assertEquals(0, buffer.advance(queued::get, 1, steps), "tick " + tick);
        }

        // The budget belongs to the pause and not to the call: the drain gets what the ticks left,
        // not a full MAX_PAUSE_POLLS of its own.
        assertFalse(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));
        assertEquals(GrugSendBuffer.MAX_PAUSE_POLLS - spent, polls.get());
        assertEquals(0, steps.ran);

        // And it does not hand the budget back half spent: the pause stays over until the backlog
        // drops below the mark.
        assertFalse(buffer.drain(queued::get, nanos -> polls.incrementAndGet()));
        assertEquals(GrugSendBuffer.MAX_PAUSE_POLLS - spent, polls.get());
    }

    @Test
    void aOnePollWaitRunsOnAndSaysOnePoll() {
        GrugSendBuffer buffer = ciRun();
        AtomicInteger queued = new AtomicInteger(OVER_THE_MARK);
        AtomicInteger polls = new AtomicInteger();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream original = System.out;

        try {
            System.setOut(new PrintStream(out, true));
            assertTrue(
                    buffer.drain(
                            queued::get,
                            nanos -> {
                                polls.incrementAndGet();
                                queued.set(GrugSendBuffer.LOW_WATER_BYTES);
                            }));
        } finally {
            System.setOut(original);
        }

        assertEquals(1, polls.get());
        String printed = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(printed.contains("after 1 poll of waiting"), printed);
    }

    @Test
    void theThreeRunsFillTheSpaceBetweenTheMarkAndTheDrop() {
        assertEquals(GrugSendBuffer.GAME_DROP_BYTES, FIRST_RUN_QUEUED + FIRST_RUN_ADDED);
        assertEquals(GrugSendBuffer.GAME_DROP_BYTES, SECOND_RUN_QUEUED + SECOND_RUN_ADDED);
        assertEquals(GrugSendBuffer.GAME_DROP_BYTES, THIRD_RUN_QUEUED + THIRD_RUN_ADDED);
        assertTrue(FIRST_RUN_QUEUED > GrugSendBuffer.LOW_WATER_BYTES);
        assertTrue(SECOND_RUN_QUEUED > GrugSendBuffer.LOW_WATER_BYTES);
        assertTrue(THIRD_RUN_QUEUED > GrugSendBuffer.LOW_WATER_BYTES);
    }

    @Test
    void aDrainedConnectionDoesNotWait() {
        GrugSendBuffer buffer = ciRun();

        assertTrue(buffer.drain(() -> GrugSendBuffer.LOW_WATER_BYTES));
    }

    @Test
    void aRunOutsideCiNeverDrains() {
        GrugSendBuffer buffer = new GrugSendBuffer(name -> null);

        assertTrue(buffer.drain(() -> FIRST_RUN_QUEUED));
    }
}
