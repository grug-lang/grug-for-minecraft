package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugTestState;

/**
 * Holds every enderman where it is while a test run is going (#3091).
 *
 * <p>An enderman teleports to a random block up to 32 away when it is hurt, gets wet or stands in
 * daylight under open sky, and that move goes through walls. The test room is sealed and cleared
 * before each test, but an enderman that the world around it holds can still land inside it while
 * the test runs, and then stands in a capture. No test can depend on where a random teleport goes,
 * so the run refuses them all. Nothing else about the mob changes, and the world is left as it was.
 */
public final class GrugEnderTeleports {
    private GrugEnderTeleports() {}

    /** How many teleports were refused since the game started. */
    private static volatile int held;

    /** Whether to refuse the teleport about to happen, counting it when so. */
    public static boolean hold() {
        if (!GrugTestState.testRunActive) {
            return false;
        }
        held++;
        return true;
    }

    /**
     * What a loader's teleport event should be cancelled to. Forge posts it for more than endermen,
     * and only theirs is refused; an event another mod already cancelled stays cancelled.
     */
    public static boolean cancel(boolean enderman, boolean alreadyCancelled) {
        return enderman && hold() || alreadyCancelled;
    }

    /** The count a test reads to know a teleport was refused. */
    public static int held() {
        return held;
    }
}
