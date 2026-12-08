package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Covers the server-tick rule in {@link GrugServerTick}. */
class GrugServerTickTest {

    @Test
    void servesOnlyTheEndOfADedicatedServersTick() {
        assertTrue(GrugServerTick.servesRun(true, true));
    }

    @Test
    void doesNotServeTheStartOfTheTick() {
        assertFalse(GrugServerTick.servesRun(false, true));
    }

    @Test
    void doesNotServeAClientsIntegratedServer() {
        assertFalse(GrugServerTick.servesRun(true, false));
    }

    @Test
    void doesNotServeAStartOnAClientsIntegratedServer() {
        assertFalse(GrugServerTick.servesRun(false, false));
    }
}
