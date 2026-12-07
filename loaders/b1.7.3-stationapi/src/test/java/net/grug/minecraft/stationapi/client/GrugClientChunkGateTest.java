package net.grug.minecraft.stationapi.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Which flattened chunk packets StationAPI's client handler may apply (#2386).
 *
 * <p>The handler reads {@code Minecraft.world} when the packet is applied, and a disconnect clears
 * that field while the connection can still have chunk packets queued behind the disconnect. A
 * packet that finds no world must be skipped, because there is nothing left for it to change; the
 * other answer applies every packet of a joined client, which is the game's ordinary path.
 *
 * <p>The decision is a pure function, so both answers are reachable here without a game. The
 * null-world answer needs a client that has disconnected with a packet still queued, which no
 * committed test can time, and {@code Minecraft.world} cannot be handed to a unit test as a value
 * because constructing a world needs a storage and a chunk source.
 */
class GrugClientChunkGateTest {

    @Test
    void aChunkIsSkippedWhenTheClientHasNoWorld() {
        assertFalse(GrugClientChunkGate.canApply(null));
    }

    @Test
    void aChunkIsAppliedWhenTheClientHasAWorld() {
        // The gate only asks whether the client has a world, so any value stands in for one.
        assertTrue(GrugClientChunkGate.canApply(new Object()));
    }
}
