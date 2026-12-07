package net.grug.minecraft.grug;

/**
 * The state machine that lets a server teleport of the joined test player answer the moves it left
 * queued instead of letting the game kick it (#2242, #2241, #2407).
 *
 * <p>A dimension change sends a respawn and a teleport. The client replaces its player at the new
 * level's world spawn, and the moves it reports while it does are farther than the game's own
 * distance limit from the teleport target. The runner's snap before a test and its restore after
 * one teleport the joined player the same way from the handler's side, and a joined client at the
 * test speed still has moves in flight when they land (#2407). Arming a teleport lets the loader
 * answer up to {@value #MOVES} such moves with the destination again, the same resync the game's
 * own path sends, so the burst converges instead of ending in a kick.
 *
 * <p>{@value #CALM} position-reporting in-limit moves in a row disarm the travel, whether or not a
 * far move was answered, so a travel whose client never raced is disarmed by its ordinary moves
 * instead of staying armed and masking a later desync; a far move restarts the run, and a move
 * without a position does not count, because it cannot report where the client is ({@link
 * #calmMove(boolean)}). The skip while the loader waits for the client ({@link #beginWait()} to
 * {@link #endWait()}) is defensive: it is there for a loader whose connection is ticked during the
 * wait. In this loader the server thread blocks inside the wait, so the client's moves drain only
 * after {@link #endWait()} and are counted then. The positionless rule is the whole fix for the
 * false calm run that #2407 found; {@link #endWait()} still starts the run afresh, so the burst the
 * wait leaves queued is what the run begins after. The loader also disarms a travel that fails
 * before the client reaches the destination, so a failed exit cannot leave the guard armed either,
 * and a client that sends no moves at all never triggers the guard, so a silent client answers
 * nothing. The answer to the travel's own teleport is an in-limit move, and a racing client's
 * queued spawn moves follow it, so one in-limit move cannot end the travel. The loader's exit calls
 * {@link #disarmUnless(boolean)} on every path, and the condition it applies is unit-tested here. A
 * snap or restore teleport has no destination wait and no failure path, so it relies on the budget
 * and the calm run alone (#2407).
 *
 * <p>The transitions are pure so core's unit test covers every combination, and the game-state
 * reading and the teleport stay in each loader's move handler.
 */
public final class GrugTravelMoveGuard {
    /**
     * Far moves one travel may answer before the game's own distance check and kick apply. The
     * count is the burst the travel leaves queued, which is a fixed number of moves and not a rate,
     * so it does not follow the client's clock: #2395's 10x legs answer their far moves within the
     * same twenty, and a budget that grew with the speed would only hide a desync at real time.
     */
    public static final int MOVES = 20;

    /** Position-reporting in-limit moves in a row that prove the burst is over. */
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
    private boolean waiting;
    /** Throwaway #2407 diagnostic: the calm run the last disarm reached. */
    private int lastDisarmCalm;

    /**
     * Arms the guard for one server teleport of the joined test player. A second call starts it
     * over.
     */
    public void arm() {
        armed = true;
        budget = MOVES;
        calm = 0;
        answered = false;
        waiting = false;
        lastDisarmCalm = 0;
    }

    /** Whether a travel is armed, which is the only time a caller reads the move. */
    public boolean armed() {
        return armed;
    }

    /**
     * Marks the loader starting its wait for the client to reach the destination. The wait's own
     * in-limit moves are not evidence that the travel is over, so the calm run does not count them.
     */
    public void beginWait() {
        waiting = true;
    }

    /**
     * Marks the loader's wait returning, so the calm run starts afresh: the burst the wait leaves
     * queued follows it, and the first calm move after the burst is what begins to end the travel.
     */
    public void endWait() {
        waiting = false;
        calm = 0;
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
        waiting = false;
        lastDisarmCalm = 0;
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
     * Records a move within the distance limit that reports the client's position, and answers
     * whether it disarmed the travel. A move without a position is in limit under the game's own
     * check because it is compared with the player itself, but it says nothing about where the
     * client is, so it neither advances the run nor resets it: on the restore boundary the client's
     * queued moves can follow several of them, and counting them disarmed the guard before the
     * burst arrived (#2407), and that positionless rule is the whole fix for that false calm run.
     * The count runs whenever a travel is armed and the loader is not waiting, including before the
     * first far move was answered. A move that arrives while the loader waits for the client is
     * skipped, which is defensive: this loader's server thread blocks inside the wait, so the
     * connection's moves drain after it and are counted then, and the skip only matters for a
     * loader whose connection is ticked during the wait (#2395).
     *
     * @param positioned whether the packet carries the client's position
     */
    public boolean calmMove(boolean positioned) {
        if (!armed || waiting || !positioned) {
            return false;
        }
        calm++;
        if (calm < CALM) {
            return false;
        }
        lastDisarmCalm = calm;
        armed = false;
        budget = 0;
        calm = 0;
        return true;
    }

    /**
     * A one-line snapshot for the #2407 diagnostic on a throwaway branch: the state the guard holds
     * at an arm, an answer and a disarm.
     */
    public String debugState() {
        return "armed=" + armed
                + " budget=" + budget
                + " calm=" + calm
                + " answered=" + answered
                + " waiting=" + waiting
                + " lastDisarmCalm=" + lastDisarmCalm;
    }
}
