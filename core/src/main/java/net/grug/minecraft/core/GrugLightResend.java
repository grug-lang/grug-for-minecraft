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

    /**
     * How far from a box a change may be and still grow it. A change farther off starts a box of
     * its own, so that a test writing sixty chunks away does not make one box, and the light sweep
     * over it, span the world in between.
     */
    private static final int JOIN = 32;

    private final List<int[]> owed = new ArrayList<>();
    private boolean waited;
    private List<int[]> sent = new ArrayList<>();

    /**
     * Records that the block at this position changed, and with it the light of the blocks around
     * it. Starts the wait over, because a change made now is flushed to the client at the end of
     * the tick and the region has to follow that.
     */
    public synchronized void noteBlock(int x, int y, int z) {
        waited = false;
        for (int[] box : owed) {
            if (x >= box[0] - JOIN
                    && x <= box[3] + JOIN
                    && z >= box[2] - JOIN
                    && z <= box[5] + JOIN) {
                box[0] = Math.min(box[0], x - 1);
                box[1] = Math.min(box[1], y - 1);
                box[2] = Math.min(box[2], z - 1);
                box[3] = Math.max(box[3], x + 1);
                box[4] = Math.max(box[4], y + 1);
                box[5] = Math.max(box[5], z + 1);
                return;
            }
        }
        owed.add(new int[] {x - 1, y - 1, z - 1, x + 1, y + 1, z + 1});
    }

    /** Whether a region is still owed to the client, for a settle answer that must say no. */
    public synchronized boolean pending() {
        return !owed.isEmpty();
    }

    /**
     * The boxes {@code {minX, minY, minZ, maxX, maxY, maxZ}} the changes last sent touched, empty
     * before one has been sent. The loader recomputes its light over each before it sends, so the
     * light that goes out is the field the final blocks define and not the one the order of the
     * placements left. The regions themselves are cut from the whole sections each box falls in,
     * which reach up to fifteen blocks past it and are inside the box that recompute settles, since
     * {@link GrugLightSweep} grows a box by its reach.
     */
    public synchronized List<int[]> lastBoxes() {
        return new ArrayList<>(sent);
    }

    /**
     * The regions to send the client now, one per chunk and box the changes touched, each as {@code
     * {x, y, z, sizeX, sizeY, sizeZ}} in blocks, or an empty list while nothing is owed or the tick
     * that made the change has not ended. Clears what it returns.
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
        if (owed.isEmpty()) {
            return new ArrayList<>();
        }
        if (!waited) {
            waited = true;
            return new ArrayList<>();
        }
        waited = false;
        sent = new ArrayList<>(owed);
        owed.clear();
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
