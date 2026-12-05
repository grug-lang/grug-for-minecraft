package net.grug.minecraft.stationapi.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The state machine of the dimension-travel tolerance (#2273): an armed travel tolerates a bounded
 * run of over-limit moves, the first move inside the limit after the landing ends it, and an
 * unarmed or exhausted guard leaves the game's own disconnect in place.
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
    void anArmedTravelToleratesUntilAnOrdinaryMoveEndsIt() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        assertTrue(move.isArmed());
        assertTrue(move.tolerateOverLimit(), "the first spawn move is tolerated");
        assertTrue(move.tolerateOverLimit(), "the rest of the burst is tolerated");
        assertEquals(2, move.tolerated());

        move.moveInLimit();
        assertFalse(move.isArmed(), "reaching the destination ends the tolerance");
        assertEquals(0, move.tolerated());
        assertFalse(move.tolerateOverLimit(), "the ordinary check is back after the destination");
    }

    @Test
    void anOrdinaryMoveBeforeABurstStillEndsTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();

        move.moveInLimit();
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
        move.arm();

        assertEquals(0, move.tolerated());
        assertTrue(move.tolerateOverLimit());
    }

    @Test
    void aRespawnEndsTheTolerance() {
        GrugDimensionMove move = new GrugDimensionMove();
        move.arm();
        move.tolerateOverLimit();
        move.disarm();

        assertFalse(move.isArmed());
        assertEquals(0, move.tolerated());
        assertFalse(move.tolerateOverLimit());
    }
}
