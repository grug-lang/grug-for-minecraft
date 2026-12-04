package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers the test-only switch that makes a block entity read as unloaded. */
class GrugUnloadedBlockEntitiesTest {

    @Test
    void aBlockEntityReadsUnloadedOnlyWhileTheSwitchIsOn() {
        Object marker = new Object();

        assertFalse(GrugUnloadedBlockEntities.isUnloaded(marker));
        GrugUnloadedBlockEntities.set(marker, true);
        assertTrue(GrugUnloadedBlockEntities.isUnloaded(marker));
        GrugUnloadedBlockEntities.set(marker, false);
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(marker));
    }

    @Test
    void anotherBlockEntityIsNotHiddenByOneThatIs() {
        Object first = new Object();
        Object second = new Object();

        GrugUnloadedBlockEntities.set(first, true);
        GrugUnloadedBlockEntities.set(second, false);

        assertTrue(GrugUnloadedBlockEntities.isUnloaded(first));
        assertFalse(GrugUnloadedBlockEntities.isUnloaded(second));
    }
}
