package net.grug.minecraft.core;

/**
 * Whether a server tick drives the test run (#2438).
 *
 * <p>FML posts each server tick's event twice, at the start and at the end, and the run drives the
 * runner from the end so the world has already moved. The same event also fires on a client's
 * integrated server, where the client's own path runs the tests, so only a dedicated server drives
 * the suite. The rule is a pure function its unit test covers on both sides, instead of a loader
 * carrying a comparison whose other side the run's leg never reaches.
 */
public final class GrugServerTick {
    private GrugServerTick() {}

    /** Whether the end-of-tick event of a dedicated server drives the run. */
    public static boolean servesRun(boolean tickEnd, boolean dedicated) {
        return tickEnd && dedicated;
    }
}
