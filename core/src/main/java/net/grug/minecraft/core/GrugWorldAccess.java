package net.grug.minecraft.core;

/**
 * The world reads and writes that {@link ModLoaderAdapter} did not have before AE2 (#2439). A
 * loader answers {@link ModLoaderAdapter#worldAccess()} with one of these, and the host functions
 * report a call on a loader that has none. A level, block entity, item and player are the game's
 * own objects, and a coordinate is floored to its block by the loader.
 */
public interface GrugWorldAccess {
    /** Whether the item places a full opaque block with no block entity and no random ticks. */
    boolean isPlainOpaqueBlock(Object item);

    /** The block the item forms, as a mod names it, or an empty string for none. */
    String itemBlock(Object item, int damage);

    /** Breaks the block as the game does, drops and hooks included. */
    void breakBlock(Object level, double x, double y, double z);

    double blockHardness(Object level, double x, double y, double z);

    double explosionResistance(Object level, double x, double y, double z);

    int blockMetadata(Object level, double x, double y, double z);

    void setBlockMetadata(Object level, double x, double y, double z, int metadata);

    /** Writes a block by name without breaking what was there, removing its block entity. */
    boolean swapInBlock(Object level, double x, double y, double z, String name);

    int groundLevel(Object level);

    int height(Object level, double x, double z);

    /** The item entity at {@code index} among those within the radius, or null past the last. */
    Object itemEntityAt(Object level, double x, double y, double z, double radius, int index);

    /** The online player in the level with that name, or null. */
    Object player(Object level, String name);

    int redstoneOutput(Object level, double x, double y, double z, int face);

    int redstoneSignal(Object level, double x, double y, double z);

    boolean isSideSolid(Object level, double x, double y, double z, int face);

    void setLight(Object blockEntity, int light);

    /**
     * Plays a sound at a position for the players near enough, given the game's current sound event
     * id without its {@code minecraft:} namespace. False when this loader has none to play.
     */
    default boolean playSound(
            Object level, double x, double y, double z, String path, float volume, float pitch) {
        return false;
    }

    void setRedstoneOutput(Object blockEntity, int face, int strength);
}
