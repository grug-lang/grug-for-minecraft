package net.grug.minecraft.stationapi.client;

/**
 * Whether StationAPI's flattened chunk handler may apply a packet to the client's world (#2386).
 *
 * <p>StationAPI registers its own handler for the flattened chunk packets, and that handler reads
 * {@code Minecraft.world} when the packet is applied instead of holding a world of its own. A
 * disconnect clears that field: the client's {@code onDisconnect} (a kick packet) and {@code
 * onDisconnected} (a closed socket) both call {@code Minecraft.setWorld(null)}. The connection
 * keeps applying its read queue after the clear, because {@code Connection.tick} drains a batch of
 * packets each tick and the disconnect is one of them, so a chunk packet already in that queue
 * reached the handler with a null world and the client crashed with a {@code NullPointerException}
 * instead of showing the screen that says why it left.
 *
 * <p>Vanilla's own client handler never has this case: it keeps the world in a field of its own,
 * which a disconnect does not clear, so the same queued packet is applied to the world the client
 * is throwing away and nothing renders it any more. StationAPI has no such field, so skipping the
 * packet is what vanilla effectively does. Nothing is kept for a replay: the world is only null
 * here once the client is leaving the world or replacing it, and the server that sent the chunk is
 * either gone or has not sent any chunk to the connection that replaces it.
 */
public final class GrugClientChunkGate {
    private GrugClientChunkGate() {}

    /**
     * Whether a chunk packet can be applied to the client's world: a live world takes it, and null
     * cannot. It is typed {@code Object} because the guard never reads the world and a unit test
     * can answer both sides without constructing one, which needs a storage and a chunk source.
     */
    public static boolean canApply(Object world) {
        return world != null;
    }
}
