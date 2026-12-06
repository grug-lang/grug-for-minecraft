package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers every transition of {@link GrugTravelMoveGuard}. */
class GrugTravelMoveGuardTest {
    @Test
    void anIdleGuardLeavesEveryMoveToTheGame() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();

        assertFalse(guard.armed());
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());
        assertFalse(guard.calmMove());
        assertFalse(guard.armed());
    }

    @Test
    void twentyInLimitMovesDisarmATravelThatNeverRaced() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        // The travel's own teleport answer and the client's ordinary moves are all in limit. The
        // count has to run before the first far move too, or a travel that never raced stays armed.
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove());
            assertTrue(guard.armed());
        }
        assertTrue(guard.calmMove());
        assertFalse(guard.armed());
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());
    }

    @Test
    void oneTravelAnswersAtMostItsBudgetOfFarMoves() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        for (int move = 1; move < GrugTravelMoveGuard.MOVES; move++) {
            assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        }
        // Past the budget the game's own distance check and kick apply again.
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());
        assertTrue(guard.armed());
    }

    @Test
    void aCalmRunAfterAnAnswerDisarmsTheTravel() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();
        guard.farMove();

        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove());
        }
        assertTrue(guard.calmMove());
        assertFalse(guard.armed());
    }

    @Test
    void aFarMoveRestartsTheInLimitRun() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        for (int move = 0; move < GrugTravelMoveGuard.CALM - 1; move++) {
            guard.calmMove();
        }
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        // The far move reset the run, so the next in-limit move starts a new one.
        assertFalse(guard.calmMove());
        for (int move = 1; move < GrugTravelMoveGuard.CALM - 1; move++) {
            assertFalse(guard.calmMove());
        }
        assertTrue(guard.calmMove());
        assertFalse(guard.armed());
    }

    @Test
    void theLoaderDisarmsOnlyATravelThatFailed() {
        // A failed exit (the wrong dimension, a wait timeout or an exception) is disarmed by the
        // loader through disarmUnless(false), so its far moves go back to the game's own check.
        GrugTravelMoveGuard failed = new GrugTravelMoveGuard();
        failed.arm();
        assertTrue(failed.armed());
        failed.disarmUnless(false);
        assertFalse(failed.armed());
        assertEquals(GrugTravelMoveGuard.Answer.NONE, failed.farMove());

        // A travel that reached the destination is left armed by disarmUnless(true) until its calm
        // run disarms it.
        GrugTravelMoveGuard travelled = new GrugTravelMoveGuard();
        travelled.arm();
        travelled.disarmUnless(true);
        assertTrue(travelled.armed());
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, travelled.farMove());
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(travelled.calmMove());
            assertTrue(travelled.armed());
        }
        assertTrue(travelled.calmMove());
        assertFalse(travelled.armed());
    }

    @Test
    void aSecondArmStartsTheTravelOver() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();
        guard.farMove();
        for (int move = 0; move < GrugTravelMoveGuard.CALM - 1; move++) {
            guard.calmMove();
        }

        guard.arm();
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        assertTrue(guard.armed());
    }

    @Test
    void theFirstAnswerOfEachTravelIsTheLoggedOne() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        for (int move = 0; move < GrugTravelMoveGuard.CALM; move++) {
            guard.calmMove();
        }
        assertFalse(guard.armed());

        guard.arm();
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
    }

    @Test
    void aMixedBurstConvergesOnTheDestination() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        // The teleport answer, a spawn move, another answer, a look move, then the calm run.
        assertFalse(guard.calmMove());
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        assertFalse(guard.calmMove());
        assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        assertFalse(guard.calmMove());
        for (int move = 1; move < GrugTravelMoveGuard.CALM - 1; move++) {
            assertFalse(guard.calmMove());
        }
        assertTrue(guard.calmMove());
        assertFalse(guard.armed());
    }
}
