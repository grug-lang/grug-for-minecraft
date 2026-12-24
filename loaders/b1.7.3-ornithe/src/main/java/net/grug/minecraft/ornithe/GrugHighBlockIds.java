package net.grug.minecraft.ornithe;

/** The full block ids of a multi block change packet (#3196), added to it by a mixin. */
public interface GrugHighBlockIds {
    int grug$blockId(int change);

    /** The high bits of each change, set by the server as it builds the packet. */
    void grug$setHighIds(byte[] high);
}
