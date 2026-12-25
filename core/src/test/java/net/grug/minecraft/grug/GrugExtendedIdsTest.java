package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GrugExtendedIdsTest {
    private static final int CELLS = 16 * 16 * 128;

    @Test
    void onlyABlockRaisesTheBlockIdLimit() {
        Object[] blocks = {null, "stone"};
        assertEquals(2, GrugExtendedIds.blockIdLimit(blocks, 1, 1));
        assertEquals(1, GrugExtendedIds.blockIdLimit(blocks, 0, 1));
        assertEquals(1, GrugExtendedIds.blockIdLimit(blocks, -1, 1));
        assertEquals(1, GrugExtendedIds.blockIdLimit(blocks, 2, 1));
    }

    @Test
    void aChunkWithoutHighIdsHasNoSecondArray() {
        byte[] blocks = new byte[CELLS];
        assertNull(GrugExtendedIds.set(blocks, null, 3, 255));
        assertEquals(255, GrugExtendedIds.id(blocks, null, 3));
    }

    @Test
    void onlyAnArrayWithASetBitIsSaved() {
        byte[] blocks = new byte[CELLS];
        assertNull(GrugExtendedIds.toSave(null));
        byte[] high = GrugExtendedIds.set(blocks, null, CELLS - 1, 2304);
        assertSame(high, GrugExtendedIds.toSave(high));
        GrugExtendedIds.set(blocks, high, CELLS - 1, 1);
        assertNull(GrugExtendedIds.toSave(high));
    }

    @Test
    void highIdsOfNeighbouringCellsDoNotOverlap() {
        byte[] blocks = new byte[CELLS];
        byte[] high = GrugExtendedIds.set(blocks, null, 6, 2304);
        assertSame(high, GrugExtendedIds.set(blocks, high, 7, 4095));
        assertEquals(2304, GrugExtendedIds.id(blocks, high, 6));
        assertEquals(4095, GrugExtendedIds.id(blocks, high, 7));
        GrugExtendedIds.set(blocks, high, 6, 1);
        assertEquals(1, GrugExtendedIds.id(blocks, high, 6));
        assertEquals(4095, GrugExtendedIds.id(blocks, high, 7));
    }

    @Test
    void onlyUnknownIdsAreCleared() {
        byte[] blocks = new byte[CELLS];
        byte[] high = GrugExtendedIds.set(blocks, null, 0, 2304);
        high = GrugExtendedIds.set(blocks, high, 1, 2305);
        high = GrugExtendedIds.set(blocks, high, 2, 1);
        GrugExtendedIds.clearUnknown(blocks, high, id -> id == 2304 || id == 1);
        assertEquals(2304, GrugExtendedIds.id(blocks, high, 0));
        assertEquals(0, GrugExtendedIds.id(blocks, high, 1));
        assertEquals(1, GrugExtendedIds.id(blocks, high, 2));
    }

    @Test
    void aRegionSurvivesPackingAndUnpacking() {
        byte[] blocks = new byte[CELLS];
        int cell = 5 << 11 | 6 << 7 | 71;
        byte[] high = GrugExtendedIds.set(blocks, null, cell, 3000);
        byte[] data = new byte[1 + 2 * 3 * 4];
        int end = GrugExtendedIds.pack(high, data, 1, 4, 68, 5, 6, 76, 8);
        assertEquals(data.length, end);
        byte[] received = GrugExtendedIds.unpack(null, CELLS, data, 1, 4, 68, 5, 6, 76, 8);
        assertEquals(3000, GrugExtendedIds.id(blocks, received, cell));
        assertArrayEquals(high, received);
    }

    @Test
    void aRegionWithoutHighIdsClearsThemAndAllocatesNothing() {
        byte[] data = new byte[2 * 3 * 4];
        data[0] = 1;
        GrugExtendedIds.pack(null, data, 0, 4, 68, 5, 6, 76, 8);
        assertArrayEquals(new byte[data.length], data);
        assertNull(GrugExtendedIds.unpack(null, CELLS, data, 0, 4, 68, 5, 6, 76, 8));

        byte[] blocks = new byte[CELLS];
        int cell = 4 << 11 | 5 << 7 | 68;
        byte[] high = GrugExtendedIds.set(blocks, null, cell, 3000);
        assertSame(high, GrugExtendedIds.unpack(high, CELLS, data, 0, 4, 68, 5, 6, 76, 8));
        assertEquals(0, GrugExtendedIds.high(high, cell));
    }

    @Test
    void anArrowCountsAsStuckOnlyInTheRequestedBlock() {
        byte in = 1;
        byte out = 0;
        assertTrue(GrugExtendedIds.arrowStayedStuck(350, 350, in, in));
        assertFalse(GrugExtendedIds.arrowStayedStuck(1, 350, in, in));
        assertFalse(GrugExtendedIds.arrowStayedStuck(350, 350, out, in));
        assertFalse(GrugExtendedIds.arrowStayedStuck(350, 350, in, out));
    }
}
