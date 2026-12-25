package net.grug.minecraft.core;

/**
 * What a block entity was told to give off through {@code BlockEntity.set_light} and {@code
 * BlockEntity.set_redstone_output} (#2439), plus the name of a block placed from a renamed item.
 * The light and the signals are not saved, so a block sets them again from its tick.
 */
public final class GrugBlockOutputs {
    private int light;
    private final int[] redstone = new int[6];
    private String customName;

    public int light() {
        return light;
    }

    /** Sets the light and answers whether that changed it. */
    public boolean setLight(int value) {
        boolean changed = light != value;
        light = value;
        return changed;
    }

    /** The signal sent out of the face, 0 down, 1 up, 2 north, 3 south, 4 west and 5 east. */
    public int redstone(int face) {
        return redstone[face];
    }

    /** Sets the signal out of one face and answers whether that changed it. */
    public boolean setRedstone(int face, int strength) {
        boolean changed = redstone[face] != strength;
        redstone[face] = strength;
        return changed;
    }

    /** Whether any face sends a signal. */
    public boolean emits() {
        for (int strength : redstone) {
            if (strength > 0) {
                return true;
            }
        }
        return false;
    }

    public String customName() {
        return customName;
    }

    public void setCustomName(String name) {
        customName = name;
    }
}
