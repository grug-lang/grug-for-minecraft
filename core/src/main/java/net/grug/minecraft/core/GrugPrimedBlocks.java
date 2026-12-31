package net.grug.minecraft.core;

import net.grug.minecraft.grug.Vec3;

/** A loader's primed blocks, and the dispenser and arrow a test stands in for (#2439). */
public interface GrugPrimedBlocks {
    /** A primed block not yet in the level, or null when no grug block has the name. */
    Object create(Object level, String blockName, double x, double y, double z, int fuse);

    /** Puts it into the level, answering false for one already spawned or discarded. */
    boolean spawn(Object primed);

    /** The middle of its box. */
    Vec3 position(Object primed);

    /** Removes it, answering false for one already discarded. */
    boolean discard(Object primed);

    /** The spawned primed blocks of the block whose middle is within the radius of the point. */
    double count(Object level, String blockName, double x, double y, double z, double radius);

    /** What a dispenser at the cell facing the side does with the test player's held stack. */
    void dispense(Object level, double x, double y, double z, int face);

    /** Hits the block with an arrow. */
    void shootArrow(Object level, double x, double y, double z, boolean burning);
}
