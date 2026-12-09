package net.grug.minecraft.core;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.LongUnaryOperator;

/**
 * Which of a travel's resent saved-data packets the joined client has not applied yet (#3101).
 *
 * <p>A travel of the older loaders resends the destination room's grug block entities once the
 * client holds the room's chunks, and waits for the client's own answer that it applied them. The
 * answer is per block position, because a packet can be dropped for a block the client does not
 * hold yet, and a number recorded at one position says nothing about another's: a wait that reads
 * one sequence for the whole level can be satisfied by a packet for a different block entity while
 * the one the test reads never arrived.
 *
 * <p>So each position is sent its own sequence and asked for it, and only the positions whose own
 * answer reached their own sequence are done. The ones that did not are sent again, under new
 * sequences, and the wait is bounded by its deadline rather than by a count. The decision is here
 * so every combination is a unit test where the coverage gate counts it.
 */
public final class GrugSavedDataAck {
    private GrugSavedDataAck() {}

    /**
     * The key one block position's applied sequence is recorded and asked under, so a level's
     * record is a map from position to sequence.
     *
     * <p>One long holds the coordinates a block can have: the game's own origin bound is 26 bits
     * for x and z and a block's height is 8 bits, which leaves the top four bits unused.
     */
    public static long position(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 34 | ((long) z & 0x3FFFFFFL) << 8 | (y & 0xFFL);
    }

    /** The block x coordinate {@link #position} was given. */
    public static int x(long position) {
        return signExtend((int) (position >> 34));
    }

    /** The block z coordinate {@link #position} was given. */
    public static int z(long position) {
        return signExtend((int) (position >> 8));
    }

    /** The block y coordinate {@link #position} was given. */
    public static int y(long position) {
        return (int) (position & 0xFFL);
    }

    /** A coordinate held in 26 bits, with the sign bit the position's own field carries. */
    private static int signExtend(int field) {
        return field << 6 >> 6;
    }

    /**
     * The positions of {@code required} whose client answer is below the sequence sent for them,
     * each with the sequence it still owes.
     *
     * <p>{@code appliedAt} answers the sequence the client applied at one position, 0 when it
     * applied none. The answer is compared with that position's own sequence, so a later packet for
     * another block entity cannot stand in for one this position never applied.
     */
    public static Map<Long, Long> unconfirmed(
            Map<Long, Long> required, LongUnaryOperator appliedAt) {
        Map<Long, Long> missing = new LinkedHashMap<>();
        for (Map.Entry<Long, Long> one : required.entrySet()) {
            if (appliedAt.applyAsLong(one.getKey()) < one.getValue()) {
                missing.put(one.getKey(), one.getValue());
            }
        }
        return missing;
    }
}
