package net.grug.minecraft.grug;

/**
 * The state machine that lets a test's dimension travel answer the joined client's queued moves
 * instead of letting the game kick it (#2242, #2241).
 *
 * <p>A dimension change sends a respawn and a teleport. The client replaces its player at the new
 * level's world spawn, and the moves it reports while it does are farther than the game's own
 * distance limit from the teleport target. Arming a travel lets the loader answer up to {@value
 * #MOVES} such moves with the destination again, the same resync the game's own path sends, so the
 * burst converges instead of ending in a kick.
 *
 * <p>{@value #CALM} in-limit moves in a row disarm the travel, whether or not a far move was
 * answered. The count runs from the moment of arming, not only after the first answer, so a travel
 * whose client never raced is disarmed by its ordinary moves instead of staying armed and masking a
 * later desync; a far move restarts the run. The loader also disarms a travel that fails before the
 * client reaches the destination, so a failed exit cannot leave the guard armed either, and a
 * client that sends no moves at all never triggers the guard, so a silent client answers nothing.
 * The answer to the travel's own teleport is an in-limit move, and a racing client's queued spawn
 * moves follow it, so one in-limit move cannot end the travel. The loader's exit calls {@link
 * #disarmUnless(boolean)} on every path, and the condition it applies is unit-tested here.
 *
 * <p>The transitions are pure so core's unit test covers every combination, and the game-state
 * reading and the teleport stay in each loader's move handler.
 */
public final class GrugTravelMoveGuard {
    /** Far moves one travel may answer before the game's own distance check and kick apply. */
    public static final int MOVES = 20;

    /** In-limit moves in a row that prove the burst is over. */
    public static final int CALM = 20;

    /** What a caller does with a move over the distance limit. */
    public enum Answer {
        /** The travel is idle or out of budget: let the game's own distance check decide. */
        NONE,
        /** Answer the move with the destination again. */
        DESTINATION,
        /** Answer it with the destination again, and log the travel's first such answer. */
        FIRST_DESTINATION
    }

    private boolean armed;
    private int budget;
    private int calm;
    private boolean answered;

    /** Arms the guard for one travel. A second call starts the travel over. */
    public void arm() {
        armed = true;
        budget = MOVES;
        calm = 0;
        answered = false;
    }

    /** Whether a travel is armed, which is the only time a caller reads the move. */
    public boolean armed() {
        return armed;
    }

    /**
     * Disarms the travel at once. The loader calls this when a travel fails before the client
     * reaches the destination, so an arm that nothing will answer does not outlive the travel.
     */
    public void disarm() {
        armed = false;
        budget = 0;
        calm = 0;
        answered = false;
    }

    /**
     * Ends the travel on the loader's exit, disarming it unless it reached the destination. The
     * loader calls this unconditionally, so a successful travel stays armed for the client's queued
     * moves while a failed one drops the tolerance at once and the condition is the unit-tested
     * one.
     */
    public void disarmUnless(boolean travelled) {
        if (!travelled) {
            disarm();
        }
    }

    /**
     * Records a move over the distance limit and answers what the caller does with it. One the
     * guard answers spends a move of the travel's budget and restarts its run of in-limit moves.
     */
    public Answer farMove() {
        if (!armed || budget <= 0) {
            return Answer.NONE;
        }
        budget--;
        calm = 0;
        if (answered) {
            return Answer.DESTINATION;
        }
        answered = true;
        return Answer.FIRST_DESTINATION;
    }

    /**
     * Records a move within the distance limit and answers whether it disarmed the travel. The
     * count runs whenever a travel is armed, including before the first far move was answered.
     */
    public boolean calmMove() {
        if (!armed) {
            return false;
        }
        calm++;
        if (calm < CALM) {
            return false;
        }
        armed = false;
        budget = 0;
        calm = 0;
        return true;
    }
}
