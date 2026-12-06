package net.grug.minecraft.stationapi.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The state machine of the dimension-travel tolerance (#2273): an armed travel tolerates a bounded
 * run of over-limit moves, a run of in-limit position packets after the landing ends it, a landing
 * echo does not end it while the rest of the spawn burst can still follow, a packet budget ends an
 * arm whose still client never sends a position packet, look-only packets cannot start the calm
 * run, and an unarmed or exhausted guard leaves the game's own disconnect in place.
 */
class GrugDimensionMoveTest {

    @Test
    void anUnarmedGuardLeavesTheOrdinaryCheck() {
        GrugDimensionMove move = new GrugDimensionMove();

        assertFalse(move.isArmed());
        assertFalse(
                move.tolerateOverLimit(), "an ordinary client's over-limit move is still a kick");
        assertEquals(0, move.tolerated());
    }

    @Test
    void anArmedTravelToleratesUntilACalmRunEndsIt() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        assertTrue(move.isArmed());
        assertTrue(move.tolerateOverLimit(), "the first spawn move is tolerated");
        assertTrue(move.tolerateOverLimit(), "the rest of the burst is tolerated");
        assertEquals(2, move.tolerated());

        for (int i = 0; i < GrugDimensionMove.CALM - 1; i++) {
            move.moveInLimit(true);
        }
        assertTrue(move.isArmed(), "a short run inside the limit is not the destination yet");

        move.moveInLimit(true);
        assertFalse(move.isArmed(), "a run of position packets at the destination ends it");
        assertEquals(0, move.tolerated());
        assertFalse(move.tolerateOverLimit(), "the ordinary check is back after the destination");
    }

    @Test
    void aToleratedMoveResetsTheCalmCount() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 0; i < GrugDimensionMove.CALM - 1; i++) {
            move.moveInLimit(true);
        }
        assertTrue(move.tolerateOverLimit(), "a spawn move inside the calm run is still tolerated");
        assertEquals(0, move.calm(), "the tolerated move starts the run again");

        for (int i = 0; i < GrugDimensionMove.CALM - 1; i++) {
            move.moveInLimit(true);
        }
        assertTrue(move.isArmed(), "the run did not reach its length after the reset");

        move.moveInLimit(true);
        assertFalse(move.isArmed());
    }

    @Test
    void lookOnlyPacketsNeitherCountNorEndTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 0; i < GrugDimensionMove.CALM * 2; i++) {
            move.moveInLimit(false);
        }
        assertEquals(0, move.calm(), "an idle client's look packets do not count");
        assertTrue(move.isArmed(), "a look-only packet must not disarm the guard before the burst");
        assertTrue(
                move.tolerateOverLimit(), "the burst that follows the idle packets is tolerated");
    }

    @Test
    void anOrdinaryTravelThatNeverRacedStillEnds() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 0; i < GrugDimensionMove.CALM; i++) {
            move.moveInLimit(true);
        }
        assertFalse(
                move.isArmed(), "a travel that never raced must not keep tolerating later moves");
        assertFalse(move.tolerateOverLimit());
    }

    @Test
    void aStillClientEndsTheArmAfterThePacketBudget() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
            move.moveInLimit(false);
        }
        assertTrue(
                move.isArmed(),
                "an idle client's look-only packets keep the arm through the burst window");

        move.observePacket();
        assertFalse(
                move.isArmed(),
                "the budget ends a travel whose still client never reports a position packet");
        assertFalse(
                move.tolerateOverLimit(), "the ordinary check is back after the arm's bounded end");
    }

    @Test
    void aToleratedMoveRestartsThePacketBudget() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
        }
        assertTrue(move.tolerateOverLimit(), "the burst move is still inside the first budget");

        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
        }
        assertTrue(move.isArmed(), "the tolerated move started the budget again");

        move.observePacket();
        assertFalse(move.isArmed(), "the restarted budget ends the arm");
    }

    @Test
    void theLimitEndsTheToleranceSoTheGameStillKicks() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        for (int i = 0; i < GrugDimensionMove.LIMIT; i++) {
            assertTrue(move.tolerateOverLimit(), "tolerated move " + (i + 1));
        }
        assertFalse(
                move.tolerateOverLimit(),
                "a client that never reaches the destination is the game's to kick");
        assertFalse(move.isArmed());
        assertEquals(0, move.tolerated());
    }

    @Test
    void armingAgainStartsAFreshCount() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();
        move.tolerateOverLimit();
        move.moveInLimit(true);
        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
        }
        assertTrue(move.isArmed(), "the first arm still has one packet of its budget");

        move.arm();

        assertEquals(0, move.tolerated());
        assertEquals(0, move.calm());
        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
        }
        assertTrue(move.isArmed(), "the new arm must start a full packet budget");
        move.observePacket();
        assertFalse(
                move.isArmed(), "the restarted budget ends the new arm, not the previous count");
    }

    @Test
    void aLandingWithAQueuedMoveLeavesTheCalmRunToTheReplay() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();
        // The far spawn move is stored by the mixin and never reaches the state machine.
        for (int i = 0; i < GrugDimensionMove.CALM - 1; i++) {
            move.moveInLimit(true);
        }

        // The mixin skips moveInLimit for the landing that has that stored move, so the run is
        // still one short and the replay is tolerated rather than handed to the game's check.
        assertTrue(
                move.tolerateOverLimit(), "the replay is tolerated under the arm that stored it");
        assertTrue(move.isArmed(), "the landing did not disarm before the replay");
        assertEquals(0, move.calm());
    }

    @Test
    void aToleratedReplaySurvivesItsEchoAndTheRestOfTheBurst() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        // The landing echo carried a stored spawn move, which the handler replays under this arm.
        assertEquals(GrugDimensionMove.LandingAction.REPLAY, move.landing(true));
        assertTrue(move.tolerateOverLimit(), "the replayed move is tolerated");

        // The client answers the resync the tolerated move sent. The rest of its spawn burst is
        // still in flight behind that echo, so the echo is not the end of the travel.
        assertEquals(GrugDimensionMove.LandingAction.CONTINUE, move.landing(false));
        assertTrue(move.isArmed(), "an echo with no queued move is not proof the burst drained");

        // The queued spawn moves that follow the echo are all tolerated under the same arm.
        for (int i = 2; i <= 15; i++) {
            assertTrue(move.tolerateOverLimit(), "tolerated move " + i);
        }

        // The client settles at the destination, and a run of position packets ends the arm.
        for (int i = 0; i < GrugDimensionMove.CALM; i++) {
            move.moveInLimit(true);
        }
        assertFalse(move.isArmed(), "the destination's calm run ends the arm");
    }

    @Test
    void aRespawnEndsTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();
        move.tolerateOverLimit();
        move.moveInLimit(true);
        move.disarm();

        assertFalse(move.isArmed());
        assertEquals(0, move.tolerated());
        assertEquals(0, move.calm());
        assertFalse(move.tolerateOverLimit());
    }

    @Test
    void aTestBoundaryDisarmLeavesTheOrdinaryCheck() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();
        move.tolerateOverLimit();
        for (int i = 1; i < GrugDimensionMove.BUDGET; i++) {
            move.observePacket();
        }

        move.disarm();

        assertFalse(move.isArmed(), "the test boundary ends an arm still open from the last test");
        assertFalse(
                move.tolerateOverLimit(),
                "the next test's ordinary over-limit move is still the game's to disconnect");
    }
}
