package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.Test;

/** Covers every transition of {@link GrugTravelMoveGuard}. */
class GrugTravelMoveGuardTest {
    @Test
    void anIdleGuardLeavesEveryMoveToTheGame() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();

        assertFalse(guard.armed());
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());
        assertFalse(guard.calmMove(true));
        assertFalse(guard.armed());
    }

    @Test
    void twentyInLimitMovesDisarmATravelThatNeverRaced() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        // The travel's own teleport answer and the client's ordinary moves are all in limit. The
        // count has to run before the first far move too, or a travel that never raced stays armed.
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove(true));
            assertTrue(guard.armed());
        }
        assertTrue(guard.calmMove(true));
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
            assertFalse(guard.calmMove(true));
        }
        assertTrue(guard.calmMove(true));
        assertFalse(guard.armed());
    }

    @Test
    void inLimitMovesDuringAWaitDoNotDisarm() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        // A calm run already under way when the wait starts must not be finished by it: the client
        // sends that many times as many moves for the same wait, and they are its convergence, not
        // its end. Without the reset in endWait, the run below would count its first post-wait move
        // toward this one and disarm a move early.
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove(true));
        }
        guard.beginWait();

        // The wait's own moves are skipped, however many of them the client sends.
        int moves = (int) (GrugTravelMoveGuard.CALM * ModLoaderAdapter.CLIENT_TICKS_PER_FRAME);
        for (int move = 0; move < moves; move++) {
            assertFalse(guard.calmMove(true));
            assertTrue(guard.armed());
        }

        // The wait's end starts the run afresh, so the calm moves after it disarm the travel.
        guard.endWait();
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove(true));
        }
        assertTrue(guard.calmMove(true));
        assertFalse(guard.armed());
    }

    @Test
    void aFarMoveDuringAWaitIsStillAnswered() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();
        guard.beginWait();

        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        guard.endWait();
        // A second wait starts, and the calm moves of the first wait never spent the budget.
        guard.beginWait();
        assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        guard.endWait();
        assertTrue(guard.armed());
    }

    @Test
    void aFarMoveRestartsTheInLimitRun() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        for (int move = 0; move < GrugTravelMoveGuard.CALM - 1; move++) {
            guard.calmMove(true);
        }
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        // The far move reset the run, so the next in-limit move starts a new one.
        assertFalse(guard.calmMove(true));
        for (int move = 1; move < GrugTravelMoveGuard.CALM - 1; move++) {
            assertFalse(guard.calmMove(true));
        }
        assertTrue(guard.calmMove(true));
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
            assertFalse(travelled.calmMove(true));
            assertTrue(travelled.armed());
        }
        assertTrue(travelled.calmMove(true));
        assertFalse(travelled.armed());
    }

    @Test
    void aSnapOrRestoreTeleportUsesTheSameBudgetAndCalmRun() {
        // The adapter arms before the runner's snap, its restore and a test's own position move,
        // which have no destination wait and no failure path (#2407). This covers the state it
        // puts the guard in. The wiring itself is the loader's, and no committed test can drive the
        // 15 ms move burst that makes it necessary.
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        for (int move = 1; move < GrugTravelMoveGuard.MOVES; move++) {
            assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        }
        // Past the budget the game's own distance check and kick apply, exactly as for a travel.
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());

        // The ordinary moves after the burst disarm the tolerance, so a later desync still kicks.
        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove(true));
        }
        assertTrue(guard.calmMove(true));
        assertFalse(guard.armed());
        assertEquals(GrugTravelMoveGuard.Answer.NONE, guard.farMove());
    }

    @Test
    void aSecondArmStartsTheTravelOver() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();
        guard.farMove();
        for (int move = 0; move < GrugTravelMoveGuard.CALM - 1; move++) {
            guard.calmMove(true);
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
            guard.calmMove(true);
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
        assertFalse(guard.calmMove(true));
        assertEquals(GrugTravelMoveGuard.Answer.FIRST_DESTINATION, guard.farMove());
        assertFalse(guard.calmMove(true));
        assertEquals(GrugTravelMoveGuard.Answer.DESTINATION, guard.farMove());
        assertFalse(guard.calmMove(true));
        for (int move = 1; move < GrugTravelMoveGuard.CALM - 1; move++) {
            assertFalse(guard.calmMove(true));
        }
        assertTrue(guard.calmMove(true));
        assertFalse(guard.armed());
    }

    @Test
    void aMoveWithoutAPositionDoesNotAdvanceTheCalmRun() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        // The game's own check reads a packet without a position against the player itself, so it
        // is in limit, but it cannot show that the client's position has caught up. A restore
        // boundary can send many of them before its burst, and counting them ended the travel
        // before the burst arrived (#2407).
        for (int move = 0; move < GrugTravelMoveGuard.CALM * 2; move++) {
            assertFalse(guard.calmMove(false));
            assertTrue(guard.armed());
        }

        // The run is still empty rather than one move from its end, so the first position-reporting
        // in-limit move starts it instead of finishing it.
        assertFalse(guard.calmMove(true));
        assertTrue(guard.armed());
    }

    @Test
    void twentyPositionReportingInLimitMovesStillDisarm() {
        GrugTravelMoveGuard guard = new GrugTravelMoveGuard();
        guard.arm();

        for (int move = 1; move < GrugTravelMoveGuard.CALM; move++) {
            assertFalse(guard.calmMove(true));
            assertTrue(guard.armed());
        }
        assertTrue(guard.calmMove(true));
        assertFalse(guard.armed());
    }
}
