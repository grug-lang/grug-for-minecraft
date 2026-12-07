package net.grug.minecraft.ornithe;

/**
 * A server handler that tolerates the move packets a server teleport of the joined test player
 * leaves queued (#2242, #2407).
 *
 * <p>The runner teleports the joined player before a test, after one and when a test moves it, and
 * a dimension travel teleports it through the game. Each is the same situation: the server's
 * position changes at once while the moves the client already sent arrive against the old one, so
 * the handler answers a move far from the teleport target with the destination until the client has
 * converged. A travel that fails before the client reaches its destination is disarmed by the
 * loader again; a snap or restore has no wait and relies on the guard's own budget and calm run.
 * See {@link net.grug.minecraft.ornithe.mixin.ServerTravelMoveMixin}.
 */
public interface GrugServerTravelArmed {
    void grug$armServerTeleport(String caller);

    /**
     * Marks the loader starting its wait for the client to reach the destination, so the client's
     * ordinary moves during the wait do not disarm the travel (#2395).
     */
    void grug$beginDimensionTravelWait();

    /**
     * Marks the loader's wait returning, so the calm run starts afresh: the queued burst follows
     * it, and the first calm move after it begins to end the travel.
     */
    void grug$endDimensionTravelWait();

    /**
     * Ends the travel: disarms it unless {@code travelled} says the client reached the destination.
     * The loader calls this on every exit, so a failed exit cannot leave the tolerance armed.
     */
    void grug$disarmDimensionTravel(boolean travelled);
}
