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
 * <p>The guard ends at the first move inside the limit after the packet that lands on the teleport
 * target, because that landing is the client adopting the destination. {@link #LIMIT} bounds how
 * many over-limit moves one arm tolerates, so a client that never reaches the destination falls
 * back to the game's own disconnect. Only {@code set_dimension}'s test travel arms it, so an
 * ordinary portal travel and a real over-limit move keep the game's check.
 */
public final class GrugDimensionMove {
    /** How many over-limit moves one travel tolerates before the game's own check answers. */
    public static final int LIMIT = 20;

    private boolean armed;
    private int tolerated;

    /** Arms the guard for one test travel and starts its count again. */
    public void arm() {
        armed = true;
        tolerated = 0;
    }

    /** Ends the tolerance, as a respawn or an ordinary move does. */
    public void disarm() {
        armed = false;
        tolerated = 0;
    }

    /** Whether a travel is still being tolerated. */
    public boolean isArmed() {
        return armed;
    }

    /** How many over-limit moves this arm has tolerated so far. */
    public int tolerated() {
        return tolerated;
    }

    /**
     * Answers whether an over-limit move is tolerated, counting it against {@link #LIMIT}. False
     * leaves the game's own disconnect in place, which is what an unarmed guard and an exhausted
     * one both answer.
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
        return true;
    }

    /** Ends the tolerance at the first move inside the limit after the landing packet. */
    public void moveInLimit() {
        disarm();
    }
}
