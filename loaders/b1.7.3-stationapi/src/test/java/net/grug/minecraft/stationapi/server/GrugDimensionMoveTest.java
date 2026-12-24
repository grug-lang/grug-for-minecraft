package net.grug.minecraft.stationapi.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The state machine of the dimension-travel tolerance (#2273, #2395): an armed travel tolerates a
 * bounded run of over-limit moves, {@link GrugDimensionMove#CALM_MILLIS} of in-limit position
 * reports after the landing ends it, a landing echo does not end it while the rest of the spawn
 * burst can still follow, {@link GrugDimensionMove#BUDGET_MILLIS} ends an arm whose still client
 * never reports a position, look-only packets cannot start the calm window, and an unarmed or
 * exhausted guard leaves the game's own disconnect in place. Both bounds are real time, so a client
 * ten times faster reaches them no sooner.
 */
class GrugDimensionMoveTest {

    @Test
    void anUnarmedGuardLeavesTheOrdinaryCheck() {
        GrugDimensionMove move = new GrugDimensionMove();

        assertFalse(move.isArmed());
        assertFalse(
                move.tolerateOverLimit(0), "an ordinary client's over-limit move is still a kick");
        assertEquals(0, move.tolerated());
    }

    @Test
    void anArmedTravelToleratesUntilTheCalmWindowEndsIt() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        assertTrue(move.isArmed());
        assertTrue(move.tolerateOverLimit(0), "the first spawn move is tolerated");
        assertTrue(move.tolerateOverLimit(0), "the rest of the burst is tolerated");
        assertEquals(2, move.tolerated());

        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS - 1);
        assertTrue(
                move.isArmed(),
                "a client inside the limit for less than the window is not the end");

        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS);
        assertFalse(move.isArmed(), "a client settled at the destination ends the tolerance");
        assertEquals(0, move.tolerated());
        assertFalse(
                move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS),
                "the ordinary check is back after the destination");
    }

    @Test
    void aToleratedMoveRestartsTheCalmWindow() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS - 1);
        assertTrue(move.isArmed());
        assertTrue(
                move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS - 1),
                "a spawn move inside the calm window is still tolerated");

        long restarted = GrugDimensionMove.CALM_MILLIS - 1;
        move.moveInLimit(true, restarted + GrugDimensionMove.CALM_MILLIS - 1);
        assertTrue(move.isArmed(), "the window did not run out after the tolerated move");

        move.moveInLimit(true, restarted + GrugDimensionMove.CALM_MILLIS);
        assertFalse(move.isArmed(), "the restarted window ends the tolerance");
    }

    @Test
    void lookOnlyPacketsNeitherCountNorEndTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        for (long now = 1; now < GrugDimensionMove.CALM_MILLIS * 2; now += 50) {
            move.moveInLimit(false, now);
        }
        assertTrue(move.isArmed(), "a look-only packet must not disarm the guard before the burst");
        assertTrue(
                move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS * 2),
                "the burst that follows the idle packets is tolerated");
    }

    @Test
    void anOrdinaryTravelThatNeverRacedStillEnds() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        for (long now = 50; now < GrugDimensionMove.CALM_MILLIS; now += 50) {
            move.moveInLimit(true, now);
        }
        assertTrue(move.isArmed(), "the window has not run out yet");

        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS);
        assertFalse(
                move.isArmed(), "a travel that never raced must not keep tolerating later moves");
        assertFalse(move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS));
    }

    @Test
    void aStillClientEndsTheArmAfterTheBudget() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        for (long now = 1; now < GrugDimensionMove.BUDGET_MILLIS; now += 50) {
            move.observePacket(now);
            move.moveInLimit(false, now);
        }
        assertTrue(
                move.isArmed(),
                "an idle client's look-only packets keep the arm through the burst window");

        move.observePacket(GrugDimensionMove.BUDGET_MILLIS);
        assertFalse(
                move.isArmed(),
                "the budget ends a travel whose still client never reports a position packet");
        assertFalse(
                move.tolerateOverLimit(GrugDimensionMove.BUDGET_MILLIS),
                "the ordinary check is back after the arm's bounded end");
    }

    @Test
    void aToleratedMoveRestartsTheBudget() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        move.observePacket(GrugDimensionMove.BUDGET_MILLIS - 1);
        assertTrue(
                move.tolerateOverLimit(GrugDimensionMove.BUDGET_MILLIS - 1),
                "the burst move is still inside the first budget");

        long restarted = GrugDimensionMove.BUDGET_MILLIS - 1;
        move.observePacket(restarted + GrugDimensionMove.BUDGET_MILLIS - 1);
        assertTrue(move.isArmed(), "the tolerated move started the budget again");

        move.observePacket(restarted + GrugDimensionMove.BUDGET_MILLIS);
        assertFalse(move.isArmed(), "the restarted budget ends the arm");
    }

    @Test
    void theLimitEndsTheToleranceSoTheGameStillKicks() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        for (int i = 0; i < GrugDimensionMove.LIMIT; i++) {
            assertTrue(move.tolerateOverLimit(0), "tolerated move " + (i + 1));
        }
        assertFalse(
                move.tolerateOverLimit(0),
                "a client that never reaches the destination is the game's to kick");
        assertFalse(move.isArmed());
        assertEquals(0, move.tolerated());
    }

    @Test
    void armingAgainStartsFreshBounds() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);
        move.tolerateOverLimit(0);
        move.moveInLimit(true, 1);
        move.observePacket(GrugDimensionMove.BUDGET_MILLIS - 1);
        assertTrue(move.isArmed(), "the first arm still has a millisecond of its budget");

        move.arm(GrugDimensionMove.BUDGET_MILLIS - 1);

        assertEquals(0, move.tolerated());
        move.observePacket(GrugDimensionMove.BUDGET_MILLIS * 2 - 2);
        assertTrue(move.isArmed(), "the new arm must start a full budget");
        move.observePacket(GrugDimensionMove.BUDGET_MILLIS * 2 - 1);
        assertFalse(
                move.isArmed(), "the restarted budget ends the new arm, not the previous count");
    }

    @Test
    void aLandingWithAQueuedMoveLeavesTheCalmWindowToTheReplay() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);
        // The far spawn move is stored by the mixin and never reaches the state machine.
        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS - 1);

        // The mixin skips moveInLimit for the landing that has that stored move, so the window is
        // still one millisecond short and the replay is tolerated rather than handed to the game's
        // check.
        assertTrue(
                move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS - 1),
                "the replay is tolerated under the arm that stored it");
        assertTrue(move.isArmed(), "the landing did not disarm before the replay");
    }

    @Test
    void aToleratedReplaySurvivesItsEchoAndTheRestOfTheBurst() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);

        // The landing echo carried a stored spawn move, which the handler replays under this arm.
        assertEquals(GrugDimensionMove.LandingAction.REPLAY, move.landing(true));
        assertTrue(move.tolerateOverLimit(0), "the replayed move is tolerated");

        // The client answers the resync the tolerated move sent. The rest of its spawn burst is
        // still in flight behind that echo, so the echo is not the end of the travel.
        assertEquals(GrugDimensionMove.LandingAction.CONTINUE, move.landing(false));
        assertTrue(move.isArmed(), "an echo with no queued move is not proof the burst drained");

        // The queued spawn moves that follow the echo are all tolerated under the same arm.
        for (int i = 2; i <= 15; i++) {
            assertTrue(move.tolerateOverLimit(0), "tolerated move " + i);
        }

        // The client settles at the destination, and the calm window ends the arm.
        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS - 1);
        assertTrue(move.isArmed(), "the window has not run out yet");
        move.moveInLimit(true, GrugDimensionMove.CALM_MILLIS);
        assertFalse(move.isArmed(), "the destination's calm window ends the arm");
    }

    @Test
    void aRespawnEndsTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);
        move.tolerateOverLimit(0);
        move.moveInLimit(true, 0);
        move.disarm();

        assertFalse(move.isArmed());
        assertEquals(0, move.tolerated());
        assertFalse(move.tolerateOverLimit(0));
    }

    @Test
    void aHandlerDisarmLeavesTheOrdinaryCheck() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm(0);
        move.tolerateOverLimit(0);
        move.observePacket(GrugDimensionMove.BUDGET_MILLIS - 1);

        move.disarm();

        assertFalse(move.isArmed(), "the handler's disarm ends an arm still open");
        assertFalse(
                move.tolerateOverLimit(GrugDimensionMove.BUDGET_MILLIS - 1),
                "the next test's ordinary over-limit move is still the game's to disconnect");
    }

    /**
     * The test boundary ends the arm the previous test left, as the adapter's per-test reset does
     * (#2395): an arm that outlived its test would answer this test's over-limit move with a resync
     * instead of letting the game's own check kick, and would clear a real fall this test takes.
     */
    @Test
    void aTestBoundaryDisarmEndsTheArmThePreviousTestLeft() {
        GrugDimensionMove move = new GrugDimensionMove();
        // The previous test's own teleport armed the tolerance and answered its spawn burst.
        move.arm(0);
        assertTrue(move.tolerateOverLimit(0));

        move.disarm();

        assertFalse(move.isArmed(), "the previous test's arm must not outlive its test");
        assertFalse(
                move.tolerateOverLimit(GrugDimensionMove.CALM_MILLIS),
                "this test's over-limit move is the game's to disconnect");
    }

    @Test
    void onlyAMoveBeyondTenBlocksIsOverTheLimit() {
        assertFalse(GrugDimensionMove.isOverLimit(0, 0, 0));
        assertFalse(
                GrugDimensionMove.isOverLimit(2.5, 4, -0.5),
                "the stale echo of #3192 is a move the game drops rather than kicks for");
        assertFalse(GrugDimensionMove.isOverLimit(10, 0, 0), "the game allows exactly ten blocks");
        assertTrue(GrugDimensionMove.isOverLimit(10.001, 0, 0));
        assertTrue(GrugDimensionMove.isOverLimit(0, -11, 0));
        assertTrue(GrugDimensionMove.isOverLimit(6, 6, 6));
    }

    @Test
    void onlyAnOverLimitPositionReportIsQueuedForTheLanding() {
        assertEquals(
                "spawn",
                GrugDimensionMove.queuedAfter(null, "spawn", true, 11, 0, 0),
                "a far move is what the landing must answer");
        assertNull(
                GrugDimensionMove.queuedAfter(null, "echo", true, 3, 0, 0),
                "a late echo of an older teleport must not be replayed (#3192)");
        assertEquals("spawn", GrugDimensionMove.queuedAfter("spawn", "echo", true, 3, 0, 0));
        assertEquals("spawn", GrugDimensionMove.queuedAfter("spawn", "look", false, 11, 0, 0));
    }
}
