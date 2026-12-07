package net.grug.minecraft.core;

/**
 * What a client answers a settle ask with (#1664), in the three states a server has to tell apart.
 *
 * <p>Two idle frames were once enough to say a client had the server's world, but a joined client's
 * world is its own copy: a block change or a full chunk packet that arrives after a placement can
 * take a block it was sent away, and an idle frame says the renderer had nothing to do rather than
 * that the copy is the server's. The settle ask therefore carries a checksum of the blocks the test
 * placed ({@link GrugBlockRegion}), and the answer has a third value for a client whose frames are
 * idle while that checksum differs. A server that read every not-settled answer as "still draining"
 * would withhold the light region forever and wait out the test's deadline (#1664).
 *
 * <p>The wire value is what the client sends and the server reads, so a value added here is a
 * change to the control protocol.
 */
public enum GrugSettleState {
    /** The client's frames are idle and its copy holds the server's blocks. */
    SETTLED((byte) 1),

    /**
     * The client has not drawn the world yet, so its blocks may still be on the way. Its light
     * region must not be resent: the client's own drain would light it away (#1956).
     */
    DRAINING((byte) 0),

    /**
     * The client's frames are idle but its copy does not hold the server's blocks, which only a
     * resend of those blocks repairs.
     */
    BLOCK_MISMATCH((byte) 2);

    private final byte wire;

    GrugSettleState(byte wire) {
        this.wire = wire;
    }

    /** The value the control wire carries for this state. */
    public byte wire() {
        return wire;
    }

    /** Whether this state is the settled one. */
    public boolean settled() {
        return this == SETTLED;
    }

    /** The state {@code wire} names, or null for a value this build does not know. */
    public static GrugSettleState fromWire(byte wire) {
        for (GrugSettleState state : values()) {
            if (state.wire == wire) {
                return state;
            }
        }
        return null;
    }
}
