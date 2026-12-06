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
 * <p>A travel whose burst raced ends once the client has echoed a tolerated answer and no queued
 * move is left behind it: the echo is the client at the destination, so the packet handler disarms
 * there. A travel that never raced has no such echo, and a client standing still sends only
 * look-only packets, which cannot end a run of position packets. {@link #BUDGET} therefore bounds
 * every arm inside one test by counting every move packet, look-only ones included. {@link #CALM}
 * ends an arm that settled into position packets, {@link #LIMIT} bounds how many over-limit moves
 * one arm tolerates, and a respawn clears it. The hard bound is the test boundary: the adapter's
 * per-test reset disarms the guard, so an arm never outlives its test, and a later test's ordinary
 * portal travel and real over-limit moves keep the game's check. Only {@code set_dimension}'s test
 * travel arms it.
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

    /**
     * How many move packets one arm handles before it ends on its own. A joined client sends a move
     * packet every tick, a look-only one included, so this ends a travel that never raced even
     * though its look-only packets can never start the calm run. The count restarts at every
     * tolerated move, because the queued burst around it is what the remaining budget is for; the
     * test boundary, not this count, is what keeps an arm from outliving its test.
     */
    public static final int BUDGET = 100;

    private boolean armed;
    private int tolerated;
    private int calm;
    private int packets;

    /** Arms the guard for one test travel and starts its counts again. */
    public void arm() {
        armed = true;
        tolerated = 0;
        calm = 0;
        packets = 0;
    }

    /** Ends the tolerance, as a respawn does. */
    public void disarm() {
        armed = false;
        tolerated = 0;
        calm = 0;
        packets = 0;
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
     * starting the calm run and the packet budget again, because the rest of the burst can arrive
     * after it. The test boundary is what bounds the arm, not this reset. False leaves the game's
     * own disconnect in place, which is what an unarmed guard and an exhausted one both answer.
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
        packets = 0;
        return true;
    }

    /**
     * One move packet handled while the guard is armed, look-only or not. The {@link #BUDGET}-th
     * packet since the arm or the last tolerated move ends the tolerance, so an arm cannot outlive
     * the travel's burst when the client never reports a position packet. The packet handler calls
     * this only while the guard is armed, so it needs no armed check of its own.
     */
    public void observePacket() {
        packets++;
        if (packets >= BUDGET) {
            disarm();
        }
    }

    /**
     * One packet inside the limit: a position packet counts toward {@link #CALM}, while a look-only
     * packet does nothing here, so a client reporting only its look cannot settle the travel. The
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
