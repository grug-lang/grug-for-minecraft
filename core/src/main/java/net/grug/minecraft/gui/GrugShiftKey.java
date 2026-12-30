package net.grug.minecraft.gui;

/**
 * The shift key of the screen press being handled, which {@code Player.is_shift_down} reports
 * (#2439).
 */
public final class GrugShiftKey {
    /** Whether a test holds shift down. The runner lets it up when the test ends. */
    public static volatile boolean heldByTest;

    /** Whether the press being dispatched to {@code gui_button} was made with shift held. */
    public static volatile boolean heldAtPress;

    private GrugShiftKey() {}

    /** Whether shift is down for the press being handled. */
    public static boolean down() {
        return heldByTest || heldAtPress;
    }
}
