package net.grug.minecraft.core;

import net.grug.minecraft.grug.Grug;

/**
 * The dimension a test player must be in: the one the snap found, kept so the restore can put the
 * player back there (#2302).
 *
 * <p>A test may end outside the dimension it started in, which a travel test that leaves the player
 * in the nether does. The restore puts the position back, but a position alone is inside whatever
 * level the player is in, so without the dimension the next test's room is built in the level the
 * previous test ended in. Both sides keep the dimension: a client records it here at the snap,
 * because its restore runs in the same process, while a dedicated server keeps it in {@link
 * GrugTestPlayerSnap.ServerSave}, because its snap and restore run on the other side.
 *
 * <p>Every restore travels back through the loader's own {@link
 * ModLoaderAdapter#setDimensionForTest}, which is the path a travel test uses and the wait it
 * carries; every adapter answers the dimension the player is already in without moving them, so an
 * ordinary test pays no respawn. A travel that does not take is reported, because the next test's
 * room would otherwise be built around a player still in the level this one left.
 */
public final class GrugTestPlayerDimension {
    private String saved;

    /**
     * Records the client's dimension before a test moves the player, or saves nothing on a
     * dedicated server or a client whose level is not loaded yet.
     */
    public void snap(ModLoaderAdapter adapter) {
        saved = levelDimension(adapter);
    }

    /**
     * Travels the client back to the recorded dimension when it is not there any more, and forgets
     * the record so a later restore does not travel again. A snapshot with nothing recorded, such
     * as one from a dedicated server, travels nowhere.
     */
    public void restore(ModLoaderAdapter adapter) {
        String dimension = saved;
        saved = null;
        if (dimension == null) {
            return;
        }
        String current = levelDimension(adapter);
        if (current == null || current.equals(dimension)) {
            return;
        }
        travelBack(adapter, dimension);
    }

    /**
     * Moves the player to {@code dimension} through the adapter's own {@link
     * ModLoaderAdapter#setDimensionForTest(String, String)}, which is the path a travel test uses
     * and the wait it carries, and answers whether the player is there: true when there was nothing
     * to travel or the travel took, false when it did not. The travel names {@code The test runner}
     * as its caller, because a wait that times out is the restore's, not a test's. A failed travel
     * is reported as well, because the next test's room is built around a player still in the level
     * this one left, so the defect has to fail the run. A snapshot that holds no dimension travels
     * nowhere.
     */
    public static boolean travelBack(ModLoaderAdapter adapter, String dimension) {
        if (dimension == null || adapter.setDimensionForTest(dimension, "The test runner")) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "The test runner: the player did not return to "
                        + dimension
                        + " after a test, so the next test would run in the wrong level.");
        return false;
    }

    /**
     * Whether the restore still has to wait for its client: only when the test's own travel was
     * pending and the restore's travel took. A restore whose travel failed is already reported as
     * an err, and its client is in the level the test left, so there is no destination to wait for
     * (#2302).
     *
     * <p>The two answers are the loader's, but the decision is a pure function of them, so its four
     * combinations are unit-tested rather than left to the one a run happens to take, and a loader
     * needs no branch of its own whose arm no counted run enters.
     */
    public static boolean restoreWaitNeeded(boolean travelPending, boolean restoreTraveled) {
        return travelPending && restoreTraveled;
    }

    /**
     * The client's dimension key, or null on any other side and before a level is loaded. The
     * dedicated adapter's client level throws on a loader whose two sides are different, so the
     * side is asked before the level is.
     */
    private static String levelDimension(ModLoaderAdapter adapter) {
        if (adapter.getSide() != GrugSide.CLIENT) {
            return null;
        }
        Object level = adapter.clientLevel();
        return level == null ? null : adapter.levelDimension(level);
    }
}
