package net.grug.minecraft.ornithe;

/**
 * A server handler that tolerates the move packets a dimension travel leaves queued (#2242).
 *
 * <p>The test travel arms it, and the handler answers a move that is far from the teleport target
 * with the destination until the client has reached it, instead of disconnecting the player. A
 * travel that fails before that (the wrong dimension, a wait timeout or an exception) is disarmed
 * by the loader again. See {@link net.grug.minecraft.ornithe.mixin.ServerTravelMoveMixin}.
 */
public interface GrugServerTravelArmed {
    void grug$armDimensionTravel();

    /**
     * Ends the travel: disarms it unless {@code travelled} says the client reached the destination.
     * The loader calls this on every exit, so a failed exit cannot leave the tolerance armed.
     */
    void grug$disarmDimensionTravel(boolean travelled);
}
