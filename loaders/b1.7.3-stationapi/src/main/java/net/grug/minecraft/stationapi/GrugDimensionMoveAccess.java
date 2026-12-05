package net.grug.minecraft.stationapi;

/**
 * The dimension-travel tolerance the StationAPI server handler carries, which a {@code net.grug}
 * class drives without depending on mixin-only members.
 *
 * <p>A mixin implements this and merges the methods into {@code ServerPlayNetworkHandler}, so the
 * test travel can arm its guard and a respawn can clear it (#2273).
 */
public interface GrugDimensionMoveAccess {
    /** Arms the guard right before a test travel's dimension change. */
    void grug$armDimensionMove();

    /** Ends the tolerance, as the handler's player respawning does. */
    void grug$disarmDimensionMove();
}
