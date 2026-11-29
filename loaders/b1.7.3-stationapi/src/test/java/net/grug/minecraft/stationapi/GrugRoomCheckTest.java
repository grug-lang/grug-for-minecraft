package net.grug.minecraft.stationapi;

import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

/**
 * Which class answers whether a room's cells still hold the blocks the room is built from (#1956).
 *
 * <p>The room build leaves a room that is already whole in place, and only a loader that answers
 * {@code ModLoaderAdapter#isBlock} earns that: the interface's default denies every cell, so a
 * loader that loses this override clears and rebuilds the whole room on every tick of a test that
 * waits for the world to settle. What a cell answers needs the game, so this pins the shape that
 * makes the answer reachable, as {@code GrugRoomBuildTest} pins the room build's path.
 */
class GrugRoomCheckTest {
    @Test
    void theAdapterAnswersWhetherARoomCellHoldsItsBlock() throws NoSuchMethodException {
        Method isBlock =
                StationApiAdapter.class.getMethod(
                        "isBlock",
                        Object.class,
                        double.class,
                        double.class,
                        double.class,
                        String.class);

        assertSame(
                StationApiAdapter.class,
                isBlock.getDeclaringClass(),
                "a loader that keeps the interface default rebuilds its room every tick");
    }
}
