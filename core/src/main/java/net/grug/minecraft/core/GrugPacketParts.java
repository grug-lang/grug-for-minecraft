package net.grug.minecraft.core;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Cuts a payload that one packet cannot hold into parts, and joins them again on the receiving side
 * (#3184). The parts of one payload have to arrive in order and without another payload for the
 * same receiver between them, which one connection gives parts sent in one go.
 *
 * <p>One instance joins the parts for one receiver.
 */
public final class GrugPacketParts {
    private final ByteArrayOutputStream joined = new ByteArrayOutputStream();
    private int next;

    /** The payload as parts of at most {@code max} bytes, in the order they have to arrive. */
    public static List<byte[]> split(byte[] payload, int max) {
        List<byte[]> parts = new ArrayList<>();
        for (int from = 0; from < payload.length; from += max) {
            parts.add(Arrays.copyOfRange(payload, from, Math.min(payload.length, from + max)));
        }
        return parts;
    }

    /**
     * Takes one part, and answers the whole payload once the last one is in, or null before that. A
     * part that does not follow the one before it, whose earlier parts the receiver never saw, is
     * dropped together with what was joined.
     */
    public byte[] join(int index, int count, byte[] part) {
        if (index == 0) {
            joined.reset();
        } else if (index != next) {
            joined.reset();
            next = 0;
            return null;
        }
        joined.write(part, 0, part.length);
        next = index + 1;
        if (next < count) {
            return null;
        }
        byte[] payload = joined.toByteArray();
        joined.reset();
        next = 0;
        return payload;
    }
}
