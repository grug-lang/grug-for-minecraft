package net.minecraft.src;

/**
 * Reads a block's protected drop damage, which BuildCraft 2.2.14's {@code
 * BuildCraftBlockUtil.getItemStackFromBlock} reads as {@code block.c(meta)}.
 *
 * <p>{@code damageDropped} is protected, so a class in the game's own package is the one place the
 * loader can call it from, the same way {@code GrugTorchFlicker} reads fields the renderer keeps to
 * its package.
 */
public final class GrugBlockDropAccess {
    private GrugBlockDropAccess() {}

    /** The damage the block's drop carries for this metadata: {@code damageDropped(meta)}. */
    public static int damageDropped(Block block, int metadata) {
        return block.damageDropped(metadata);
    }
}
