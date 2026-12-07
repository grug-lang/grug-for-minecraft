package net.grug.minecraft.stationapi.client;

import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Whether StationAPI's client packet handlers may apply a packet to the client's world (#2386).
 *
 * <p>StationAPI's flattened chunk handler and its item entity spawn handler read {@code
 * Minecraft.world} when the packet is applied instead of holding a world of their own. A disconnect
 * clears that field: the client's {@code onDisconnect} (a kick packet) and {@code onDisconnected}
 * (a closed socket) both call {@code Minecraft.setWorld(null)}. The connection keeps applying its
 * read queue after the clear, because {@code Connection.tick} drains a batch of packets each tick
 * and the disconnect is one of them, so a chunk or item spawn packet already in that queue reached
 * its handler with a null world and the client crashed with a {@code NullPointerException} instead
 * of showing the screen that says why it left.
 *
 * <p>Vanilla's own client handler never has this case: it keeps the world in a field of its own,
 * which a disconnect does not clear, so the same queued packet is applied to the world the client
 * is throwing away and nothing renders it any more. The StationAPI handlers have no such field, so
 * skipping the packet is what vanilla effectively does. Nothing is kept for a replay: the world is
 * only null here once the client is leaving the world or replacing it, and the server that sent the
 * packet is either gone or has not sent any packet to the connection that replaces it.
 *
 * <p>The decision and the cancellation are exercised by unit tests, including the {@code
 * CallbackInfo} the handler is injected with. What no unit test can reach is the game-instance
 * lookup the handlers use to find the world, because a unit-test JVM has no game; the game runs
 * prove that side.
 */
public final class GrugClientChunkGate {
    private GrugClientChunkGate() {}

    /**
     * Whether a packet can be applied to the client's world: a live world takes it, and null
     * cannot. It is typed {@code Object} because the guard never reads the world and a unit test
     * can answer both sides without constructing one, which needs a storage and a chunk source.
     */
    public static boolean canApply(Object world) {
        return world != null;
    }

    /**
     * Cancels the packet handler when the client has no world, so the handler never reads it.
     *
     * <p>Taking the {@code CallbackInfo} here rather than in the mixin is what lets a unit test
     * construct one and assert the cancel: Mixin is not applied in a unit-test JVM, so the injected
     * method itself cannot run there.
     */
    public static void skipWhenNoWorld(Object world, CallbackInfo ci) {
        if (!canApply(world)) {
            ci.cancel();
        }
    }
}
