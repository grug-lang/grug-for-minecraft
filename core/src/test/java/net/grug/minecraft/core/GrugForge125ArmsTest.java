package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** The decisions of the 1.2.5 dedicated server's glue, as pure functions. */
class GrugForge125ArmsTest {
    @Test
    void aReferenceGivesWhatItHoldsAndNothingWhenMissingOrCleared() {
        String held = "player";
        assertSame(held, GrugForge125Arms.referent(new WeakReference<>(held)));
        assertNull(GrugForge125Arms.referent((WeakReference<String>) null));
        WeakReference<String> cleared = new WeakReference<>(held);
        cleared.clear();
        assertNull(GrugForge125Arms.referent(cleared));
    }

    @Test
    void bothKnownNeedsBoth() {
        assertTrue(GrugForge125Arms.bothKnown("a", "b"));
        assertFalse(GrugForge125Arms.bothKnown(null, "b"));
        assertFalse(GrugForge125Arms.bothKnown("a", null));
        assertFalse(GrugForge125Arms.bothKnown(null, null));
    }

    @Test
    void onlyIfKeepsTheValueWhenTheConditionHolds() {
        assertEquals("v", GrugForge125Arms.onlyIf(true, "v"));
        assertNull(GrugForge125Arms.onlyIf(false, "v"));
    }

    @Test
    void bothIsAnAnd() {
        assertTrue(GrugForge125Arms.both(true, true));
        assertFalse(GrugForge125Arms.both(true, false));
        assertFalse(GrugForge125Arms.both(false, true));
        assertFalse(GrugForge125Arms.both(false, false));
    }

    @Test
    void requiredThrowsOnlyForNull() {
        assertEquals("x", GrugForge125Arms.required("x", "missing"));
        IllegalStateException thrown =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugForge125Arms.required(null, "missing"));
        assertEquals("missing", thrown.getMessage());
    }

    @Test
    void orElseGetAsksTheOtherOnlyForAnUnknownFirst() {
        AtomicInteger asked = new AtomicInteger();
        assertEquals("a", GrugForge125Arms.orElseGet("a", () -> "b" + asked.incrementAndGet()));
        assertEquals(0, asked.get());
        assertEquals("b1", GrugForge125Arms.orElseGet(null, () -> "b" + asked.incrementAndGet()));
    }

    @Test
    void theRunTicksOnlyWhileNotDoneNotAdvancingAndInCi() {
        assertTrue(GrugForge125Arms.runs(false, false, true));
        assertFalse(GrugForge125Arms.runs(true, false, true));
        assertFalse(GrugForge125Arms.runs(false, true, true));
        assertFalse(GrugForge125Arms.runs(false, false, false));
    }

    @Test
    void guardedHandsAThrowableToTheFailureAndNothingOtherwise() {
        List<Throwable> failed = new ArrayList<>();
        GrugForge125Arms.guarded(() -> {}, failed::add);
        assertTrue(failed.isEmpty());
        RuntimeException boom = new RuntimeException("boom");
        GrugForge125Arms.guarded(
                () -> {
                    throw boom;
                },
                failed::add);
        assertEquals(Collections.singletonList(boom), failed);
    }

    @Test
    void thePlayerIsLostWhenDeadOrWithoutHealthOrReplaced() {
        // Every combination, and health 0 counts even before the game sets isDead: a lethal fall
        // is processed as a death in the same tick, and a runner that healed first would hide it
        // (#2516).
        assertFalse(GrugForge125Arms.playerLost(false, 20, true));
        assertFalse(GrugForge125Arms.playerLost(false, 1, true));
        assertTrue(GrugForge125Arms.playerLost(false, 0, true));
        assertTrue(GrugForge125Arms.playerLost(false, -3, true));
        assertTrue(GrugForge125Arms.playerLost(false, 20, false));
        assertTrue(GrugForge125Arms.playerLost(false, 1, false));
        assertTrue(GrugForge125Arms.playerLost(false, 0, false));
        assertTrue(GrugForge125Arms.playerLost(false, -3, false));
        assertTrue(GrugForge125Arms.playerLost(true, 20, true));
        assertTrue(GrugForge125Arms.playerLost(true, 1, true));
        assertTrue(GrugForge125Arms.playerLost(true, 0, true));
        assertTrue(GrugForge125Arms.playerLost(true, -3, true));
        assertTrue(GrugForge125Arms.playerLost(true, 20, false));
        assertTrue(GrugForge125Arms.playerLost(true, 1, false));
        assertTrue(GrugForge125Arms.playerLost(true, 0, false));
        assertTrue(GrugForge125Arms.playerLost(true, -3, false));
    }

    @Test
    void healedIsTheMissingHealthAndNeverNegative() {
        assertEquals(5, GrugForge125Arms.healed(15, 20));
        assertEquals(0, GrugForge125Arms.healed(20, 20));
        assertEquals(0, GrugForge125Arms.healed(25, 20));
    }

    @Test
    void theStartHeightHoldRunsForAHeldZeroAndSkipsAfterTheFloorHold() {
        assertTrue(GrugForge125Arms.holdsStartHeight(false, -0.5, 0.0, 0.25));
        assertFalse(GrugForge125Arms.holdsStartHeight(true, 60.0, 70.0, 0.25));
        assertFalse(GrugForge125Arms.holdsStartHeight(false, 69.9, 70.0, 0.25));
    }

    @Test
    void aMoveIsAnsweredUnderTheHeldFeetOnlyForTheTestPlayerWithAPosition() {
        // Every combination of the three questions the loader asks about a move, with a Y far
        // under the hold so the height itself is never the reason an arm answers false.
        for (int mask = 0; mask < 8; mask++) {
            boolean holds = (mask & 1) != 0;
            boolean testPlayer = (mask & 2) != 0;
            boolean carriesPosition = (mask & 4) != 0;
            assertEquals(
                    holds && testPlayer && carriesPosition,
                    GrugForge125Arms.answersBelowHold(
                            holds, testPlayer, carriesPosition, 20.0, 26.0, 0.25));
        }
        // The tolerance is the start-height hold's: standing on the held feet is never answered,
        // and neither is a fall the hold would leave alone.
        assertFalse(GrugForge125Arms.answersBelowHold(true, true, true, 26.0, 26.0, 0.25));
        assertFalse(GrugForge125Arms.answersBelowHold(true, true, true, 25.8, 26.0, 0.25));
        assertFalse(GrugForge125Arms.answersBelowHold(true, true, true, 25.75, 26.0, 0.25));
        assertTrue(GrugForge125Arms.answersBelowHold(true, true, true, 25.7, 26.0, 0.25));
        assertTrue(GrugForge125Arms.answersBelowHold(true, true, true, 11.5, 26.0, 0.25));
    }

    @Test
    void theTravelSeatUsesTheFloorUnderAnArrivalLeftAboveIt() {
        // A portal leaves the player half a block above its floor, and a stalled travel can leave
        // them forty blocks above the floor they will land on (#2516).
        assertEquals(65.0, GrugForge125Arms.travelSeatFeet(65.5, 65.0));
        assertEquals(26.5, GrugForge125Arms.travelSeatFeet(65.5, 26.5));
        // Already landed, or inside the ground, which the floor hold lifts: the arrival is kept.
        assertEquals(65.5, GrugForge125Arms.travelSeatFeet(65.5, 65.5));
        assertEquals(65.5, GrugForge125Arms.travelSeatFeet(65.5, 66.0));
        // No floor under the arrival, such as over the void: there is nothing to seat on.
        assertEquals(65.5, GrugForge125Arms.travelSeatFeet(65.5, Double.NEGATIVE_INFINITY));
        assertEquals(65.5, GrugForge125Arms.travelSeatFeet(65.5, Double.NaN));
    }

    @Test
    void theRunStartsOnlyForAFoundStarterWhoseWorldIsReady() {
        assertTrue(GrugForge125Arms.ready(true, true, true, () -> true));
        assertFalse(GrugForge125Arms.ready(true, true, true, () -> false));
        assertFalse(GrugForge125Arms.ready(false, true, true, () -> true));
        assertFalse(GrugForge125Arms.ready(true, false, true, () -> true));
        assertFalse(
                GrugForge125Arms.ready(
                        true,
                        true,
                        false,
                        () -> {
                            throw new AssertionError("asked about a starter that is not found");
                        }));
    }

    @Test
    void thePlayerIsGoneWhenNobodyIsHereOrTheyAreNotAmongThem() {
        assertFalse(GrugForge125Arms.playerGone(Arrays.asList("a", "b"), "b"));
        assertTrue(GrugForge125Arms.playerGone(Arrays.asList("a", "b"), "c"));
        assertTrue(GrugForge125Arms.playerGone(Collections.emptyList(), "a"));
    }

    @Test
    void theWaitBeginsAtTheFirstCallAndKeepsItsTime() {
        assertEquals(500, GrugForge125Arms.startedAt(0, 500));
        assertEquals(500, GrugForge125Arms.startedAt(500, 900));
    }

    @Test
    void aForwardedRequestAnswersOrReportsItsReason() throws Exception {
        java.util.List<String> failed = new java.util.ArrayList<>();
        assertEquals("a", GrugForge125Arms.forwarded(() -> "a", "x", failed::add, "b"));
        assertEquals(
                "b",
                GrugForge125Arms.forwarded(
                        () -> {
                            throw new GrugControlServer.ControlException("no");
                        },
                        "x",
                        failed::add,
                        "b"));
        assertEquals(Arrays.asList("x: no"), failed);
    }

    @Test
    void aSettlePollIsSettledByTheClientAndTheOwedRegion() {
        assertTrue(GrugForge125Arms.settled(false, null));
        assertTrue(GrugForge125Arms.settled(false, GrugSettleState.SETTLED));
        assertFalse(GrugForge125Arms.settled(false, GrugSettleState.DRAINING));
        assertFalse(GrugForge125Arms.settled(false, GrugSettleState.BLOCK_MISMATCH));
        assertFalse(GrugForge125Arms.settled(true, null));
        assertFalse(GrugForge125Arms.settled(true, GrugSettleState.SETTLED));
        assertFalse(GrugForge125Arms.settled(true, GrugSettleState.DRAINING));
    }

    @Test
    void aSettledAnswerClearsTheOwedRegionAndOtherAnswersKeepIt() {
        GrugBlockRegion region = new GrugBlockRegion();
        region.note(1, 2, 3);
        GrugForge125Arms.heldIfSettled(null, region);
        GrugForge125Arms.heldIfSettled(GrugSettleState.DRAINING, region);
        GrugForge125Arms.heldIfSettled(GrugSettleState.BLOCK_MISMATCH, region);
        assertFalse(region.ask((x, y, z) -> 1, (cx, cz) -> true).isEmpty());
        GrugForge125Arms.heldIfSettled(GrugSettleState.SETTLED, region);
        assertEquals("", region.ask((x, y, z) -> 1, (cx, cz) -> true));
    }

    @Test
    void aSettlePollNamesTheOneResendAnAnswerAllows() {
        GrugForge125Arms.SettlePoll blocks = GrugForge125Arms.SettlePoll.RESEND_BLOCKS;
        GrugForge125Arms.SettlePoll light = GrugForge125Arms.SettlePoll.RESEND_LIGHT;
        GrugForge125Arms.SettlePoll settled = GrugForge125Arms.SettlePoll.SETTLED;
        GrugForge125Arms.SettlePoll wait = GrugForge125Arms.SettlePoll.WAIT;

        // A mismatch resends the blocks and not the light, whose own rule waits for a settled
        // client (#1664, #1956).
        assertEquals(blocks, GrugForge125Arms.settlePoll(GrugSettleState.BLOCK_MISMATCH, true));
        assertEquals(blocks, GrugForge125Arms.settlePoll(GrugSettleState.BLOCK_MISMATCH, false));
        assertFalse(blocks.settled());

        // A draining client gets neither resend, whatever it owes.
        assertEquals(wait, GrugForge125Arms.settlePoll(GrugSettleState.DRAINING, true));
        assertEquals(wait, GrugForge125Arms.settlePoll(GrugSettleState.DRAINING, false));
        assertFalse(wait.settled());

        // A settled poll that owes the region sends it and answers false; one that owes nothing
        // settles.
        assertEquals(light, GrugForge125Arms.settlePoll(GrugSettleState.SETTLED, true));
        assertFalse(light.settled());
        assertEquals(settled, GrugForge125Arms.settlePoll(GrugSettleState.SETTLED, false));
        assertTrue(settled.settled());

        // A failed ask still lets the light out, so the run is not held to its deadline for it.
        assertEquals(light, GrugForge125Arms.settlePoll(null, true));
        assertEquals(settled, GrugForge125Arms.settlePoll(null, false));
    }

    @Test
    void aChunkReachesTheClientOnlyWhenLoadedAndListenedTo() {
        java.util.List<String> listening = Arrays.asList("c");
        assertFalse(GrugForge125Arms.chunkReaches(null, true, "c"));
        assertFalse(GrugForge125Arms.chunkReaches(listening, false, "c"));
        assertFalse(GrugForge125Arms.chunkReaches(listening, true, "d"));
        assertTrue(GrugForge125Arms.chunkReaches(listening, true, "c"));
    }

    @Test
    void aTravelDrainsOnlyAQueuedChunkTheClientWillGet() {
        assertTrue(GrugForge125Arms.drainsChunk(true, true));
        assertFalse(GrugForge125Arms.drainsChunk(false, true));
        assertFalse(GrugForge125Arms.drainsChunk(true, false));
        assertFalse(GrugForge125Arms.drainsChunk(false, false));
    }

    @Test
    void aCaptureReportsABadRectangleOrAFailedAsk() {
        java.util.List<String> failed = new java.util.ArrayList<>();
        assertNull(GrugForge125Arms.captured("bad", () -> "a", failed::add));
        assertEquals("a", GrugForge125Arms.captured(null, () -> "a", failed::add));
        assertNull(
                GrugForge125Arms.captured(
                        null,
                        () -> {
                            throw new GrugControlServer.ControlException("n");
                        },
                        failed::add));
        assertEquals(Arrays.asList("Screenshot.capture: bad", "Screenshot.capture: n"), failed);
    }

    @Test
    void presentValuesAreUsedAndAbsentOnesReported() {
        java.util.List<String> failed = new java.util.ArrayList<>();
        java.util.List<String> used = new java.util.ArrayList<>();
        assertNull(GrugForge125Arms.map(null, Object::toString));
        assertEquals("1", GrugForge125Arms.map(1, Object::toString));
        GrugForge125Arms.ifPresent("v", used::add, failed::add, "m");
        GrugForge125Arms.ifPresent((String) null, used::add, failed::add, "m");
        assertEquals(Arrays.asList("v"), used);
        assertEquals(Arrays.asList("m"), failed);
    }

    @Test
    void theSecondAnswerIsAskedOnlyWhenItCanChangeTheResult() {
        assertTrue(GrugForge125Arms.allOf(true, () -> true));
        assertFalse(GrugForge125Arms.allOf(true, () -> false));
        assertFalse(
                GrugForge125Arms.allOf(
                        false,
                        () -> {
                            throw new AssertionError("asked");
                        }));
        assertTrue(
                GrugForge125Arms.answered(
                        true,
                        () -> {
                            throw new AssertionError("asked");
                        }));
        assertTrue(GrugForge125Arms.answered(false, () -> true));
        assertFalse(GrugForge125Arms.answered(false, () -> false));
    }

    @Test
    void aFallbackRunsOnlyWhenTheWorkWasNotDone() {
        int[] ran = {0};
        GrugForge125Arms.unlessDone(true, 5, n -> ran[0] += n);
        assertEquals(0, ran[0]);
        GrugForge125Arms.unlessDone(false, 5, n -> ran[0] += n);
        assertEquals(5, ran[0]);
    }

    @Test
    void theSectionMaskCoversTheSectionsABoxSpans() {
        assertEquals(0b1, GrugForge125Arms.sectionMask(0, 16));
        assertEquals(0b11, GrugForge125Arms.sectionMask(8, 16));
        assertEquals(0b1, GrugForge125Arms.sectionMask(-5, 10));
        assertEquals(0b10000000, GrugForge125Arms.sectionMask(120, 100));
        assertEquals(0, GrugForge125Arms.sectionMask(200, 4));
    }

    @Test
    void noStarterAnswersTrueWithoutAskingAndAStarterAsks() {
        assertTrue(
                GrugForge125Arms.noStarterOr(
                        false,
                        () -> {
                            throw new AssertionError("asked");
                        }));
        assertTrue(GrugForge125Arms.noStarterOr(true, () -> true));
        assertFalse(GrugForge125Arms.noStarterOr(true, () -> false));
    }
}
