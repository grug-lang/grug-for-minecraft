package net.grug.minecraft.stationapi;

/**
 * The entity member the stationapi server hold needs that a plain {@code net.grug.*} class cannot
 * call directly: the fall distance, which Beta keeps {@code protected}.
 *
 * <p>A mixin implements this and merges the method into {@code Entity}, so {@link
 * net.grug.minecraft.stationapi.server.GrugServerRun} can clear a fall the harness did not cause.
 */
public interface GrugEntityFallAccess {
    /** Clears the distance this entity has fallen since its last landing. */
    void grug$resetFallDistance();
}
