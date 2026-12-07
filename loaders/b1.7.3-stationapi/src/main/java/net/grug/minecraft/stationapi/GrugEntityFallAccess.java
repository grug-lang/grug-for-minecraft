package net.grug.minecraft.stationapi;

/**
 * The entity member the stationapi harness needs that a plain {@code net.grug.*} class cannot call
 * directly: the fall distance, which Beta keeps {@code protected}.
 *
 * <p>A mixin implements this and merges the method into {@code Entity}, so the server hold can
 * clear a fall the harness did not cause and the client handler can clear one a teleport would
 * carry into the client's own fall damage (#2395).
 */
public interface GrugEntityFallAccess {
    /** Clears the distance this entity has fallen since its last landing. */
    void grug$resetFallDistance();
}
