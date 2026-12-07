package net.grug.minecraft.stationapi;

/**
 * The server-teleport tolerance the StationAPI server handler carries, which a {@code net.grug}
 * class drives without depending on mixin-only members.
 *
 * <p>A mixin implements this and merges the methods into {@code ServerPlayNetworkHandler}, so the
 * test adapter can arm its guard around every teleport it makes of the joined player and a respawn
 * can clear it (#2273, #2407).
 */
public interface GrugDimensionMoveAccess {
    /**
     * Arms the guard right before a server teleport of the joined test player: a dimension travel,
     * a set-position, a snap or a restore.
     */
    void grug$armServerTeleport();

    /** Ends the tolerance, as the handler's player respawning does. */
    void grug$disarmDimensionMove();
}
