package net.grug.minecraft.stationapi.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The state machine of the dimension-travel tolerance (#2273): an armed travel tolerates a bounded
 * run of over-limit moves, a run of in-limit position packets after the landing ends it, look-only
 * packets neither count nor end it, and an unarmed or exhausted guard leaves the game's own
 * disconnect in place.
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
        move.arm();

        assertEquals(0, move.tolerated());
        assertEquals(0, move.calm());
        assertTrue(move.tolerateOverLimit());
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
}
