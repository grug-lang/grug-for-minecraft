package net.grug.minecraft.grug;

import java.util.HashSet;
import java.util.Set;

/**
 * The part of the games' mob caps that does not depend on a loader's mappings (#1252). The game's
 * spawner lets a category spawn while the world's count of it is at most {@code cap * chunks / 256}
 * in integer arithmetic, where {@code chunks} is the number of distinct chunks within 8 chunks of
 * any player, and {@code cap} is 70 for hostile mobs, 15 for passive ones and 5 for water ones.
 */
public final class GrugMobCap {
    private GrugMobCap() {}

    /** The category names a mod passes, in the order of the game's own enum. */
    public static final String[] CATEGORIES = {"hostile", "passive", "water"};

    /** The game's cap of each category in {@link #CATEGORIES} order, before the chunk scaling. */
    private static final int[] BASE_CAPS = {70, 15, 5};

    /** The index of the category in {@link #CATEGORIES}, or -1 when the name is not one. */
    public static int indexOf(String category) {
        for (int i = 0; i < CATEGORIES.length; i++) {
            if (CATEGORIES[i].equals(category)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * The number of distinct chunks within 8 chunks, square, of any of the players, whose chunk
     * coordinates are {@code chunkXs[i], chunkZs[i]}: two players near one another share chunks.
     */
    public static int eligibleChunks(int[] chunkXs, int[] chunkZs) {
        return eligibleChunks(chunkXs, chunkZs, null);
    }

    /**
     * {@link #eligibleChunks(int[], int[])} over the players whose {@code dead} entry is false, or
     * every player when {@code dead} is null. That is not the game's own rule: b1.7.3's {@code
     * World.tick} -> {@code NaturalSpawner.tick} adds every {@code world.players} entry without
     * checking {@code dead}. A joined client's own level keeps a dead copy of its player after a
     * dimension change, and its overlay reads that level, while the dedicated server's list never
     * holds the stale copy. Skipping the dead entry is therefore what makes the client's answer the
     * one the server's spawner gives (#2158).
     */
    public static int eligibleChunks(int[] chunkXs, int[] chunkZs, boolean[] dead) {
        Set<Long> chunks = new HashSet<>();
        for (int i = 0; i < chunkXs.length; i++) {
            if (dead != null && dead[i]) {
                continue;
            }
            for (int dx = -8; dx <= 8; dx++) {
                for (int dz = -8; dz <= 8; dz++) {
                    chunks.add(
                            ((long) (chunkXs[i] + dx) << 32) | ((chunkZs[i] + dz) & 0xFFFFFFFFL));
                }
            }
        }
        return chunks.size();
    }

    /**
     * 1.20.6's cap of a category: {@code NaturalSpawner.SpawnState.canSpawnForCategory} lets a
     * category spawn only while its count is below {@code perChunk * chunks / 289}, in integer
     * arithmetic, where {@code perChunk} is {@code MobCategory.getMaxInstancesPerChunk}, 70 for
     * monsters, 10 for creatures and 5 for water creatures, and 289 is 17 squared. 1.12.2 is the
     * same formula, and 1.7.10 has the same caps over 256.
     */
    public static int cap(int perChunk, int eligibleChunks, int divisor) {
        return perChunk * eligibleChunks / divisor;
    }

    /**
     * Whether 1.20.6's {@code NaturalSpawner.createState} counts an entity of the category: a mob
     * that must persist, or that is riding something, is skipped, and every other entity counts
     * toward its own category.
     */
    public static boolean counted(boolean persistent, boolean inCategory) {
        return !persistent && inCategory;
    }

    /** The cap of the category at the index, for that many eligible chunks. */
    public static int cap(int categoryIndex, int eligibleChunks) {
        return BASE_CAPS[categoryIndex] * eligibleChunks / 256;
    }

    /**
     * Alpha 1.1.2_01's cap of a category, or 0 for the one it has no mobs of. The game builds its
     * two {@code NaturalSpawner}s with flat caps, 200 for the monsters ({@code Monster}, which
     * zombies, skeletons, creepers, spiders and slimes implement) and 15 for the animals ({@code
     * AnimalEntity}), and lets one spawn only while the world's count is below it. They do not
     * scale with the players, and there is no spawner for water mobs.
     */
    public static int alphaCap(String category) {
        if ("hostile".equals(category)) {
            return 200;
        }
        return "passive".equals(category) ? 15 : 0;
    }
}
