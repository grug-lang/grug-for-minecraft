package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Covers {@link GrugLightBatch}'s box accumulation, which every incremental loader's {@code
 * endBatch} settles. The loaders' own writes only report whether they changed a cell.
 */
class GrugLightBatchTest {

    @Test
    void anOpenBatchStaysOpenUntilItEndsAndAnEmptyOneTouchesNothing() {
        GrugLightBatch.begin();

        assertTrue(GrugLightBatch.isOpen());
        assertFalse(GrugLightBatch.touched());

        GrugLightBatch.end();

        assertFalse(GrugLightBatch.isOpen());
        assertFalse(GrugLightBatch.touched());
    }

    @Test
    void writesThatChangeNothingExtendNoBox() {
        GrugLightBatch.begin();

        GrugLightBatch.wrote(false, 40, 50, 60);

        assertFalse(GrugLightBatch.touched());

        // The one real write is the whole box, so the false write above cannot have moved it.
        GrugLightBatch.wrote(true, 1, 2, 3);

        assertTrue(GrugLightBatch.touched());
        assertEquals(1, GrugLightBatch.minX());
        assertEquals(2, GrugLightBatch.minY());
        assertEquals(3, GrugLightBatch.minZ());
        assertEquals(1, GrugLightBatch.maxX());
        assertEquals(2, GrugLightBatch.maxY());
        assertEquals(3, GrugLightBatch.maxZ());
    }

    @Test
    void theBoxIsTheBoundingBoxOfEveryChangedCellIncludingNegativeOnes() {
        GrugLightBatch.begin();

        GrugLightBatch.wrote(true, 5, -8, 3);
        GrugLightBatch.wrote(true, -11, 6, 40);
        GrugLightBatch.wrote(true, 0, 0, 0);

        assertEquals(-11, GrugLightBatch.minX());
        assertEquals(-8, GrugLightBatch.minY());
        assertEquals(0, GrugLightBatch.minZ());
        assertEquals(5, GrugLightBatch.maxX());
        assertEquals(6, GrugLightBatch.maxY());
        assertEquals(40, GrugLightBatch.maxZ());
    }

    @Test
    void aWriteOutsideABatchIsNotRecorded() {
        GrugLightBatch.begin();
        GrugLightBatch.wrote(true, 1, 1, 1);
        GrugLightBatch.end();

        GrugLightBatch.wrote(true, 100, 100, 100);

        assertEquals(1, GrugLightBatch.minX());
        assertEquals(1, GrugLightBatch.maxX());
    }

    @Test
    void theBoxOfTheBatchThatJustEndedStaysReadableUntilTheNextOneBegins() {
        GrugLightBatch.begin();
        GrugLightBatch.wrote(true, 4, 5, 6);
        GrugLightBatch.end();

        // endBatch reads the corners after it has dropped the flag.
        assertTrue(GrugLightBatch.touched());
        assertEquals(4, GrugLightBatch.minX());
        assertEquals(6, GrugLightBatch.maxZ());

        GrugLightBatch.begin();

        assertFalse(GrugLightBatch.touched());
    }
}
