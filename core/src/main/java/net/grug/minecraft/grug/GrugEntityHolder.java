package net.grug.minecraft.grug;

/**
 * A game object that owns one grug entity, which the frame renderer asks for that entity's handle
 * before and after a bounds pass.
 *
 * <p>A block entity's frame pass is the only caller today. It runs the block entity's {@code
 * render_bounds()}, which a script is free to write through, and that pass can remove the block the
 * entity belongs to: a mark that replaces its own block with air destroys its grug entity on every
 * loader. The handle read before the bounds pass is then freed, and handing it to the frame export
 * would turn a deleted arena entry into a reference, which is a use-after-free. So the handle is
 * asked for again, and the entity's answer of 0 skips the pass.
 *
 * <p>The two accessors are separate because asking again must not build the entity the removal just
 * destroyed. On the Ornithe loaders a removed tile resets the state that guards creation, because a
 * chunk that unloads keeps the same Java tile and must build its entity again when it comes back.
 * The initializing accessor is what the render path uses on a tile that has not ticked yet; {@link
 * #liveGrugEntityHandle()} is the liveness check, and it answers only what the tile owns right now.
 */
public interface GrugEntityHolder {

    /**
     * This object's grug entity handle, creating the entity if it has none yet.
     *
     * <p>0 means there is no script to build one from.
     */
    long grugEntityHandle();

    /**
     * The handle of the grug entity this object owns right now, or 0 once it has been destroyed.
     *
     * <p>This never creates one. A tile whose block was removed still answers 0 rather than
     * building the entity the removal destroyed.
     */
    long liveGrugEntityHandle();
}
