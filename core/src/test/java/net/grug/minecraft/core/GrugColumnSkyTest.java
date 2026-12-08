package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.grug.minecraft.core.GrugColumnSky.Blocks;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

/** Covers the sky start a column's blocks define, in {@link GrugColumnSky}. */
class GrugColumnSkyTest {
    /** The highest layer a 1.2.5 world can hold a block in. */
    private static final int TOP = 255;

    /** A column that holds a sky-blocking block at the named layers and air everywhere else. */
    private static final class Column implements Blocks {
        private final Set<Integer> opaque = new HashSet<Integer>();

        Column(int... layers) {
            for (int y : layers) {
                this.opaque.add(Integer.valueOf(y));
            }
        }

        @Override
        public int opacity(int y) {
            return this.opaque.contains(Integer.valueOf(y)) ? 255 : 0;
        }
    }

    @Test
    void allAirColumnStartsAtZeroSoEveryHeightSeesTheSky() {
        assertEquals(0, GrugColumnSky.start(TOP, new Column()));
    }

    @Test
    void blockInTheTopLayerIsLeftOutAndTheColumnStaysOpen() {
        assertEquals(0, GrugColumnSky.start(TOP, new Column(TOP)));
    }

    @Test
    void blockBelowTheTopLayerStartsTheSkyOneAboveIt() {
        assertEquals(70, GrugColumnSky.start(TOP, new Column(69)));
        assertEquals(255, GrugColumnSky.start(TOP, new Column(TOP - 1)));
        assertEquals(255, GrugColumnSky.start(TOP, new Column(TOP, TOP - 1)));
    }

    @Test
    void highestBlockDecidesAndLowerOnesChangeNothing() {
        assertEquals(70, GrugColumnSky.start(TOP, new Column(0, 32, 69)));
    }

    @Test
    void bottomLayerStartsTheSkyAtOne() {
        assertEquals(1, GrugColumnSky.start(TOP, new Column(0)));
    }

    @Test
    void aLowerWorldTopReadsItsOwnLayerBelow() {
        assertEquals(0, GrugColumnSky.start(127, new Column(127)));
        assertEquals(127, GrugColumnSky.start(127, new Column(126)));
    }
}
