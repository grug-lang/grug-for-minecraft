package net.grug.minecraft.stationapi.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Which packets StationAPI's client handlers may apply, and the cancel that stops them (#2386).
 *
 * <p>The handlers read {@code Minecraft.world} when a packet is applied, and a disconnect clears
 * that field while the connection can still have packets queued behind the disconnect. A packet
 * that finds no world must be skipped, because there is nothing left for it to change; the other
 * answer applies every packet of a joined client, which is the game's ordinary path.
 *
 * <p>Both answers are reachable here without a game, and so is the cancel itself: {@link
 * CallbackInfo} has a public constructor, so a test builds the callback the mixin would be given
 * and asserts the handler is cancelled or not. The record of the last call's answer is tested
 * beside them, because that record is what the game test reads when it asks whether a packet
 * applied with no world was cancelled. The one thing no unit test can reach is the game-instance
 * lookup that finds the world, because a unit-test JVM has no game.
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

    @Test
    void aPacketWithNoWorldCancelsItsHandler() {
        CallbackInfo ci = new CallbackInfo("onMapChunk", true);

        GrugClientChunkGate.skipWhenNoWorld(null, ci);

        assertTrue(ci.isCancelled(), "the handler must not read a world that is not there");
    }

    @Test
    void aPacketWithAWorldLeavesItsHandlerRunning() {
        CallbackInfo ci = new CallbackInfo("onMapChunk", true);

        GrugClientChunkGate.skipWhenNoWorld(new Object(), ci);

        assertFalse(ci.isCancelled(), "a joined client applies every packet of its world");
    }

    @Test
    void aCancelledPacketIsTheRecordedAnswer() {
        GrugClientChunkGate.clearLastCallCancelledForTest();

        GrugClientChunkGate.skipWhenNoWorld(null, new CallbackInfo("onBlockChange", true));

        assertTrue(
                GrugClientChunkGate.lastCallCancelledForTest(),
                "the game test learns that a packet with no world was skipped from this record");
    }

    @Test
    void aPacketWithAWorldReplacesAnEarlierCancel() {
        GrugClientChunkGate.skipWhenNoWorld(null, new CallbackInfo("onBlockChange", true));

        GrugClientChunkGate.skipWhenNoWorld(new Object(), new CallbackInfo("onBlockChange", true));

        assertFalse(
                GrugClientChunkGate.lastCallCancelledForTest(),
                "a packet a live world took leaves no cancel, so the earlier one is not its"
                        + " answer");
    }

    @Test
    void clearingForgetsTheRecordedAnswer() {
        GrugClientChunkGate.skipWhenNoWorld(null, new CallbackInfo("onBlockChange", true));

        GrugClientChunkGate.clearLastCallCancelledForTest();

        assertFalse(
                GrugClientChunkGate.lastCallCancelledForTest(),
                "a guard that never ran must not answer with an earlier packet's cancel");
    }
}
