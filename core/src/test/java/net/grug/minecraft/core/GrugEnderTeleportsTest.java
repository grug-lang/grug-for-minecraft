package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugTestState;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Covers {@link GrugEnderTeleports}: a test run refuses a teleport, and nothing else does. */
class GrugEnderTeleportsTest {

    private final boolean savedTestRunActive = GrugTestState.testRunActive;

    @AfterEach
    void restoreState() {
        GrugTestState.testRunActive = savedTestRunActive;
    }

    @Test
    void aRunRefusesTheTeleportAndCountsIt() {
        GrugTestState.testRunActive = true;
        int before = GrugEnderTeleports.held();

        assertTrue(GrugEnderTeleports.hold());
        assertTrue(GrugEnderTeleports.cancel(true, false));
        assertFalse(GrugEnderTeleports.cancel(false, false));
        assertTrue(GrugEnderTeleports.cancel(false, true));
        assertEquals(before + 2, GrugEnderTeleports.held());
    }

    @Test
    void outsideARunTheTeleportIsLeftAlone() {
        GrugTestState.testRunActive = false;
        int before = GrugEnderTeleports.held();

        assertFalse(GrugEnderTeleports.hold());
        assertFalse(GrugEnderTeleports.cancel(true, false));
        assertTrue(GrugEnderTeleports.cancel(true, true));
        assertEquals(before, GrugEnderTeleports.held());
    }
}
