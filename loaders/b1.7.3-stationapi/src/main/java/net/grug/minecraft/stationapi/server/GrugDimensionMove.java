package net.grug.minecraft.stationapi.server;

/**
 * The tolerance a test dimension travel arms for the moves a joined Beta 1.7.3 client leaves queued
 * (#2273).
 *
 * <p>The travel sends the respawn and then the destination while the client's own move packets are
 * still on their way, and the client can report one of them from the new level's world spawn, far
 * from the destination the server answered. The game reads such a move as a hack and disconnects
 * the player. While this guard is armed, an over-limit move is answered by resending the server's
 * position, which the client adopts, and the offending move is dropped.
 *
 * <p>The guard ends after {@link #CALM} position packets in a row inside the limit, because that
 * run is the client settled at the destination rather than a queued spawn move. A look-only packet
 * neither counts nor ends it: a client that stands still after the travel sends those every tick,
 * and ending the tolerance on one of them let the burst that follows kick the player (#2273). A
 * tolerated over-limit move starts the run again, so the count ends the travel only once the burst
 * has stopped. {@link #LIMIT} bounds how many over-limit moves one arm tolerates, so a client that
 * never reaches the destination falls back to the game's own disconnect. Only {@code
 * set_dimension}'s test travel arms it, so an ordinary portal travel and a real over-limit move
 * keep the game's check.
 */
public final class GrugDimensionMove {
    /** How many over-limit moves one travel tolerates before the game's own check answers. */
    public static final int LIMIT = 20;

    /**
     * How many position packets in a row inside the limit end the tolerance. It mirrors the
     * accepted 1.2.5 design (#2241): the answer to the travel's teleport is inside the limit, the
     * queued spawn moves follow it hundreds of milliseconds later, and a run of in-limit position
     * packets is the client settled at the destination.
     */
    public static final int CALM = 20;

    private boolean armed;
    private int tolerated;
    private int calm;

    /** Arms the guard for one test travel and starts its counts again. */
    public void arm() {
        armed = true;
        tolerated = 0;
        calm = 0;
    }

    /** Ends the tolerance, as a respawn does. */
    public void disarm() {
        armed = false;
        tolerated = 0;
        calm = 0;
    }

    /** Whether a travel is still being tolerated. */
    public boolean isArmed() {
        return armed;
    }

    /** How many over-limit moves this arm has tolerated so far. */
    public int tolerated() {
        return tolerated;
    }

    /** How many in-limit position packets this arm has seen in a row. */
    public int calm() {
        return calm;
    }

    /**
     * Answers whether an over-limit move is tolerated, counting it against {@link #LIMIT} and
     * starting the calm run again. False leaves the game's own disconnect in place, which is what
     * an unarmed guard and an exhausted one both answer.
     */
    public boolean tolerateOverLimit() {
        if (!armed) {
            return false;
        }
        if (tolerated >= LIMIT) {
            disarm();
            return false;
        }
        tolerated++;
        calm = 0;
        return true;
    }

    /**
     * One packet inside the limit: a position packet counts toward {@link #CALM}, while a look-only
     * packet does nothing, so a client reporting only its look cannot settle or end the travel. The
     * {@link #CALM}-th position packet in a row ends the tolerance. The packet handler calls this
     * only while the guard is armed, so it needs no armed check of its own.
     */
    public void moveInLimit(boolean hasPosition) {
        if (!hasPosition) {
            return;
        }
        calm++;
        if (calm >= CALM) {
            disarm();
        }
    }
}
