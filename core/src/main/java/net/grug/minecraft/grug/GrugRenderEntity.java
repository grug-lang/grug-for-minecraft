package net.grug.minecraft.grug;

/**
 * A block entity as the render path sees it: the identity a kept bounds answer belongs to, and the
 * grug entity handle that answers for it right now.
 *
 * <p>A loader's block entity is what knows both, so it is handed to {@link GrugBlockGeometry}
 * instead of a bare handle. A handle is not the entity: a removed entity's handle can be reused by
 * a new one, and a {@code render_bounds()} that replaces its own block tears the block entity down
 * synchronously on a loader that does that, so the handle a pass started with can be gone before
 * the frame pass that follows it. That frame pass asks {@link #getCurrentGrugEntityHandle()} rather
 * than trusting the handle it was given, and skips itself when that answers zero (#3098).
 */
public interface GrugRenderEntity {

    /**
     * This block entity's grug entity handle, creating its script entity when this block entity has
     * never made one.
     *
     * <p>The render path runs before the block entity's first tick, so this is the read that makes
     * the entity rather than the tick. A loader answers it from the same method its other paths
     * use, so the entity a kept bounds answer is keyed on and the handle a pass starts with are one
     * read.
     */
    long getGrugEntityHandle();

    /**
     * The handle this block entity has right now, without creating an entity, or 0 when it has
     * none.
     *
     * <p>A {@code render_bounds()} that replaces its own block makes the game tear the block entity
     * down, which destroys its grug entity, before the frame pass that follows it runs. The frame
     * pass asks this after the bounds pass, so a handle freed then is not handed to the engine,
     * where it would be a pointer into memory that no longer holds an entity.
     */
    long getCurrentGrugEntityHandle();
}
