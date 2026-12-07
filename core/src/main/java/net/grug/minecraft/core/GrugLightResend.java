package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The blocks a dedicated server changed whose light a joined client has to be sent again, because
 * the client lights its own copy incrementally and the server's light is the one a capture's golden
 * was made from.
 *
 * <p>A Beta server sends a chunk's changes as a block-change packet while few blocks changed and as
 * a region packet that carries light once ten or more did. A client applies a block-change packet
 * by changing the block and lighting its own copy from that change alone, so a chunk a room touches
 * with a handful of blocks is lit without the light that the room's other chunks spill into it, and
 * the light of such an edge differs by a level from the server's, whose engine saw every change.
 * The client-only run, whose world is one copy, lit it as the server did, so a server-driven
 * capture shows a lighter or darker band at the edge that the client-only golden does not (#1092).
 *
 * <p>A chunk packet is the only carrier of light this version has, so the loader sends the box the
 * changes touched again once the server's light has settled. The server flushes a tick's block
 * changes to its clients at the end of the tick, and a region sent before that flush would be
 * overwritten by the client's own relight of the block-change packet that follows it. {@link #due}
 * therefore answers nothing for the poll that follows a change and the region on the next one.
 *
 * <p>Pure, so that its unit test covers the box, the wait and the split into chunks, none of which
 * a dispatch can pin down.
 */
public final class GrugLightResend {
    /** The height of this version's world, in blocks. */
    private static final int WORLD_HEIGHT = 128;

    private boolean owed;
    private boolean waited;
    private int minX;
    private int minY;
    private int minZ;
    private int maxX;
    private int maxY;
    private int maxZ;
    private int[] sent = new int[0];

    /**
     * Records that the block at this position changed, and with it the light of the blocks around
     * it. Starts the wait over, because a change made now is flushed to the client at the end of
     * the tick and the region has to follow that.
     */
    public synchronized void noteBlock(int x, int y, int z) {
        if (owed) {
            minX = Math.min(minX, x - 1);
            minY = Math.min(minY, y - 1);
            minZ = Math.min(minZ, z - 1);
            maxX = Math.max(maxX, x + 1);
            maxY = Math.max(maxY, y + 1);
            maxZ = Math.max(maxZ, z + 1);
        } else {
            owed = true;
            minX = x - 1;
            minY = y - 1;
            minZ = z - 1;
            maxX = x + 1;
            maxY = y + 1;
            maxZ = z + 1;
        }
        waited = false;
    }

    /** Whether a region is still owed to the client, for a settle answer that must say no. */
    public synchronized boolean pending() {
        return owed;
    }

    /**
     * Runs {@code send} unless the joined client answered that its world is still draining: its own
     * drain lights the region away on the way in, and the field that drain computed is the one the
     * client would keep (#1956). A client that did not answer at all had its failure reported
     * already, and a client whose blocks differ has drawn its frames, so the region goes out to
     * repair them and the run is not held to its deadline (#1664).
     *
     * <p>The three answers a settle ask gives are the loader's to read and this rule's to apply, so
     * the rule lives here where a unit test settles each of them, rather than in the adapter, where
     * only a game run could reach the answer that is not settled.
     */
    public static void sendUnlessNotSettled(GrugSettleState settled, Runnable send) {
        if (settled == null || settled != GrugSettleState.DRAINING) {
            send.run();
        }
    }

    /**
     * The box {@code {minX, minY, minZ, maxX, maxY, maxZ}} the changes last sent touched, or an
     * empty array before one has been sent. The loader recomputes its light over this box before it
     * sends, so the light that goes out is the field the final blocks define and not the one the
     * order of the placements left. The regions themselves are cut from the whole sections this box
     * falls in, which reach up to fifteen blocks past it and are inside the box that recompute
     * settles, since {@link GrugLightSweep} grows a box by its reach.
     */
    public synchronized int[] lastBox() {
        return sent.clone();
    }

    /**
     * The regions to send the client now, one per chunk the changes touched, each as {@code {x, y,
     * z, sizeX, sizeY, sizeZ}} in blocks, or an empty list while nothing is owed or the tick that
     * made the change has not ended. Clears what it returns.
     *
     * <p>A region is cut to the whole sixteen-block sections the changed box falls in, not to the
     * box itself, because a client keeps its light per section and applies a packet only to the
     * cells the packet names: the rest of each section keeps the light its own engine lit from the
     * block changes, which is a level off this server's swept field at the room's edge, and a test
     * that reads that section then compares unequal forever (#1956). The loaders whose carrier can
     * only name sections already send the whole section, and this is the same box for the ones that
     * can name cells.
     */
    public synchronized List<int[]> due() {
        List<int[]> regions = new ArrayList<>();
        if (!owed) {
            return regions;
        }
        if (!waited) {
            waited = true;
            return regions;
        }
        owed = false;
        waited = false;
        sent = new int[] {minX, minY, minZ, maxX, maxY, maxZ};
        return sections(sent);
    }

    /**
     * The regions to send the client for every box in {@code boxes}, each cut to the whole
     * sixteen-block sections it falls in, clamped to this version's height, and one per chunk. A
     * box is cut on its own, so two distant placements do not make the region reach the chunks
     * between them.
     *
     * <p>Pure, so that a resend of blocks a client lost covers the same sections {@link #due} would
     * (#1664).
     */
    public static List<int[]> sections(List<int[]> boxes) {
        List<int[]> regions = new ArrayList<>();
        for (int[] box : boxes) {
            regions.addAll(sections(box));
        }
        return regions;
    }

    /**
     * The regions to send the client for the box {@code {minX, minY, minZ, maxX, maxY, maxZ}}, each
     * as {@code {x, y, z, sizeX, sizeY, sizeZ}} in blocks, one per chunk and cut to the whole
     * sixteen-block sections the box falls in.
     */
    private static List<int[]> sections(int[] box) {
        List<int[]> regions = new ArrayList<>();
        int fromY = Math.max(box[1], 0);
        int toY = Math.min(box[4], WORLD_HEIGHT - 1);
        if (fromY > toY) {
            return regions;
        }
        // The whole section each corner falls in: a client keeps its light per section and applies
        // a packet only to the cells the packet names, so the section is what it stores its light
        // in and not the cells that changed (#1956).
        int fromX = box[0] & ~15;
        int fromZ = box[2] & ~15;
        int lowY = fromY & ~15;
        // The last section of the world ends at 127, the highest value `toY | 15` can take for a
        // toY inside the world, so the section needs no clamp of its own.
        int highY = toY | 15;
        for (int chunkX = fromX >> 4; chunkX <= box[3] >> 4; chunkX++) {
            for (int chunkZ = fromZ >> 4; chunkZ <= box[5] >> 4; chunkZ++) {
                regions.add(new int[] {chunkX << 4, lowY, chunkZ << 4, 16, highY - lowY + 1, 16});
            }
        }
        return regions;
    }
}
