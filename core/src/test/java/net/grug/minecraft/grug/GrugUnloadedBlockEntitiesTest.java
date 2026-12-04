package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Covers the test-only switch that makes a position read as unloaded, and the check its setter runs
 * on the position.
 */
class GrugUnloadedBlockEntitiesTest {

    @AfterEach
    void clearTheSwitch() {
        GrugUnloadedBlockEntities.clear();
    }

    @Test
    void aPositionReadsUnloadedOnlyWhileTheSwitchIsOn() {
        Object level = new Object();

        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
        GrugUnloadedBlockEntities.set(level, 1, 2, 3, true);
        assertTrue(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 4));
        GrugUnloadedBlockEntities.set(level, 1, 2, 3, false);
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
    }

    @Test
    void releasingOnePositionLeavesAnotherHidden() {
        Object level = new Object();

        GrugUnloadedBlockEntities.set(level, 1, 2, 3, true);
        GrugUnloadedBlockEntities.set(level, 4, 5, 6, true);
        GrugUnloadedBlockEntities.set(level, 1, 2, 3, false);
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
        assertTrue(GrugUnloadedBlockEntities.isUnloaded(level, 4, 5, 6));
    }

    @Test
    void anotherLevelIsNotHiddenByOneThatIs() {
        Object first = new Object();
        Object second = new Object();

        GrugUnloadedBlockEntities.set(first, 1, 2, 3, true);
        assertTrue(GrugUnloadedBlockEntities.isUnloaded(first, 1, 2, 3));
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(second, 1, 2, 3));
    }

    @Test
    void clearingForgetsEveryPosition() {
        Object level = new Object();

        GrugUnloadedBlockEntities.set(level, 1, 2, 3, true);
        GrugUnloadedBlockEntities.clear();
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
    }

    @Test
    void releasingAPositionALevelNeverMarkedMarksNothing() {
        Object level = new Object();

        GrugUnloadedBlockEntities.set(level, 1, 2, 3, false);
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));

        // A fractional position is the cell its floor names, and the release above left the level
        // unmarked, so this mark is the first one.
        GrugUnloadedBlockEntities.set(level, 1.75, 2.25, 3.5, true);
        assertTrue(GrugUnloadedBlockEntities.isUnloaded(level, 1, 2, 3));
    }

    @Test
    void everyPositionHasToBeFinite() {
        assertNull(HostFunctions.blockEntityPositionProblem("call", 1, 2, 3));
        assertNotNull(HostFunctions.blockEntityPositionProblem("call", Double.NaN, 2, 3));
        assertNotNull(
                HostFunctions.blockEntityPositionProblem("call", 1, Double.POSITIVE_INFINITY, 3));
        assertNotNull(
                HostFunctions.blockEntityPositionProblem("call", 1, 2, Double.NEGATIVE_INFINITY));
    }
}
