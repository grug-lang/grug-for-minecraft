package net.grug.minecraft.ornithe;

/** A chunk's high block id bits (#3196), added to {@code WorldChunk} by a mixin. */
public interface GrugHighBlocks {
    /** One nibble per cell, or null when the chunk holds no block above 255. */
    byte[] grug$getHighBlocks();

    void grug$setHighBlocks(byte[] high);
}
