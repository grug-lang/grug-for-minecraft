package net.grug.minecraft.ornithe;

/**
 * A server handler that tolerates the move packets a dimension travel leaves queued (#2242).
 *
 * <p>The test travel arms it, and the handler answers a move that is far from the teleport target
 * with the destination until the client has reached it, instead of disconnecting the player. See
 * {@link net.grug.minecraft.ornithe.mixin.ServerTravelMoveMixin}.
 */
public interface GrugServerTravelArmed {
    void grug$armDimensionTravel();
}
