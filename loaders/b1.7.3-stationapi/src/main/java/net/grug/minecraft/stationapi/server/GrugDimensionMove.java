package net.grug.minecraft.stationapi.server;

/**
 * The tolerance a test server teleport arms for the moves a joined Beta 1.7.3 client leaves queued
 * (#2273, #2407).
 *
 * <p>The travel sends the respawn and then the destination while the client's own move packets are
 * still on their way, and the client can report one of them from the new level's world spawn, far
 * from the destination the server answered. The game reads such a move as a hack and disconnects
 * the player. While this guard is armed, an over-limit move is answered by resending the server's
 * position, which the client adopts, and the offending move is dropped.
 *
 * <p>A travel that raced is not over when the client echoes a tolerated answer: that echo can be
 * the client answering the resync the tolerated move sent, while the travel's spawn moves are still
 * in flight behind it (#2273). {@link #CALM_MILLIS} of in-limit position reports is what proves the
 * client settled at the destination. A travel that never raced has no tolerated answer, and a
 * client standing still sends only look-only packets, which cannot end that run, so {@link
 * #BUDGET_MILLIS} also bounds an arm whose still client never reports a position. {@link #LIMIT}
 * bounds how many over-limit moves one arm tolerates, and a respawn clears it.
 *
 * <p>Both bounds are real time rather than packet or tick counts (#2395). A dedicated leg's joined
 * client runs up to ten times faster than the server, so a count that is a burst at real time is
 * reached ten times sooner and the arm ended before the travel's spawn moves arrived. Arming every
 * teleport the test adapter makes, a dimension travel, a set-position, a snap and a restore, keeps
 * a burst in flight at a test boundary tolerated too (#2407). The test adapter's per-test reset
 * disarms an arm the previous test's restore left, and the snap the runner makes after that reset
 * arms its own, so the arm open when the joined client's burst is next read belongs to a teleport.
 * The calm window and the budget bound an arm between teleports, and a respawn still ends it at
 * once.
 */
public final class GrugDimensionMove {
    /** How many over-limit moves one travel tolerates before the game's own check answers. */
    public static final int LIMIT = 20;

    /**
     * How long the client must keep reporting in-limit positions before the tolerance ends. This is
     * real time, because the client's tick rate follows the test speed and a packet count would
     * follow it too: twenty packets are a second at real time and a tenth of one at 10x, which is
     * shorter than the burst a travel leaves queued (#2395). The stationapi travel tests hold a 2.5
     * second window for that burst, and its comment puts the queued move about a second after the
     * travel (#2273).
     */
    public static final long CALM_MILLIS = 3000;

    /**
     * How long one arm lasts without a tolerated move, in real time. A joined client sends a move
     * packet every tick, a look-only one included, so a count would end at 10x before a burst that
     * is still queued (#2395). This is the bound for an arm whose client never reports a position
     * packet, and the next teleport the adapter makes starts the arm again anyway.
     */
    public static final long BUDGET_MILLIS = 10_000;

    private boolean armed;
    private int tolerated;
    private long calmSinceMillis;
    private long budgetSinceMillis;

    /** The game's own limit on how far one move may report, ten blocks, squared. */
    private static final double LIMIT_DISTANCE_SQUARED = 100.0;

    /**
     * Whether a report this far from the server's position is one the game would disconnect for.
     * Only such a report is answered by this guard, and only such a report is kept for the replay:
     * the game drops any other report that has not reached the teleport target, and playing one
     * back would move the player to where an older teleport put them (#3192).
     */
    public static boolean isOverLimit(double dx, double dy, double dz) {
        return dx * dx + dy * dy + dz * dz > LIMIT_DISTANCE_SQUARED;
    }

    /**
     * The move to play back after the landing, given the one already queued and a move that reached
     * the server before it. Only an over-limit position report replaces the queued one. A nearer one
     * can be the client's late echo of an older teleport, which a replay would apply after the newer
     * one (#3192).
     */
    public static <T> T queuedAfter(
            T queued, T move, boolean hasPosition, double dx, double dy, double dz) {
        return hasPosition && isOverLimit(dx, dy, dz) ? move : queued;
    }

    /** Arms the guard for one server teleport of the joined test player and starts its bounds. */
    public void arm(long nowMillis) {
        armed = true;
        tolerated = 0;
        calmSinceMillis = nowMillis;
        budgetSinceMillis = nowMillis;
    }

    /** Ends the tolerance, as a respawn does. */
    public void disarm() {
        armed = false;
        tolerated = 0;
        calmSinceMillis = 0;
        budgetSinceMillis = 0;
    }

    /** Whether a travel is still being tolerated. */
    public boolean isArmed() {
        return armed;
    }

    /** How many over-limit moves this arm has tolerated so far. */
    public int tolerated() {
        return tolerated;
    }

    /** What the packet handler does with a landing packet after the game has handled it. */
    public enum LandingAction {
        /** A stored move is waiting: play it back under this arm. */
        REPLAY,
        /** Nothing is waiting: the arm continues. */
        CONTINUE
    }

    /**
     * What a landing packet leaves the handler to do. A stored move must be played back under the
     * arm that stored it. With nothing behind it the arm continues rather than ending: the echo can
     * be the client answering the resync a tolerated move sent, while the travel's spawn moves are
     * still in flight, so it is not proof the burst is over (#2273). {@link #CALM_MILLIS} and
     * {@link #BUDGET_MILLIS} are what end an arm.
     */
    public LandingAction landing(boolean hasQueuedMove) {
        return hasQueuedMove ? LandingAction.REPLAY : LandingAction.CONTINUE;
    }

    /**
     * Answers whether an over-limit move is tolerated, counting it against {@link #LIMIT} and
     * starting the calm window and the budget again, because the rest of the burst can arrive after
     * it. False leaves the game's own disconnect in place, which is what an unarmed guard and an
     * exhausted one both answer.
     */
    public boolean tolerateOverLimit(long nowMillis) {
        if (!armed) {
            return false;
        }
        if (tolerated >= LIMIT) {
            disarm();
            return false;
        }
        tolerated++;
        calmSinceMillis = nowMillis;
        budgetSinceMillis = nowMillis;
        return true;
    }

    /**
     * One move packet handled while the guard is armed, look-only or not. The budget measured from
     * the arm or from the last tolerated move ends the tolerance, so an arm cannot outlive the
     * travel's burst when the client never reports a position packet. The packet handler calls this
     * only while the guard is armed, so it needs no armed check of its own.
     */
    public void observePacket(long nowMillis) {
        if (nowMillis - budgetSinceMillis >= BUDGET_MILLIS) {
            disarm();
        }
    }

    /**
     * One packet inside the limit: a position packet continues the calm window, while a look-only
     * packet does nothing here, so a client reporting only its look cannot settle the travel. The
     * window runs from the arm or from the last tolerated move, and reaching {@link #CALM_MILLIS}
     * ends the tolerance. The packet handler calls this only while the guard is armed, so it needs
     * no armed check of its own.
     */
    public void moveInLimit(boolean hasPosition, long nowMillis) {
        if (!hasPosition) {
            return;
        }
        if (nowMillis - calmSinceMillis >= CALM_MILLIS) {
            disarm();
        }
    }
}
