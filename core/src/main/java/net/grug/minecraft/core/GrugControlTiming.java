package net.grug.minecraft.core;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * Measurement-only instrumentation of one control-wire round trip (#2391), enabled by {@code
 * GRUG_CI_CONTROL_TIMING}. It is deleted before any pull request: it exists to say what the ~263 ms
 * of one call on a dedicated leg is made of, not to ship.
 *
 * <p>A dedicated leg runs its server and its joined client on one host, and on Linux {@link
 * System#nanoTime()} is {@code CLOCK_MONOTONIC}, one clock for every process on that host, so the
 * stamps of one request line up across the server's log and the client's. Each stamp prints one
 * line naming the request id, so the legs are computed by reading the two logs together:
 *
 * <ul>
 *   <li>{@code s <id> <shape> sent} is the server, just before the request reaches its transport.
 *   <li>{@code c <id> <shape> read} is the client's reader thread, when the frame was read.
 *   <li>{@code c <id> <shape> handled} is the client's game thread, when its tick handled it.
 *   <li>{@code c <id> <shape> replied} is the client, when it handed its answer to its transport.
 *   <li>{@code s <id> <shape> answered} is the server, when its wait for the answer returned.
 * </ul>
 */
public final class GrugControlTiming {
    static final boolean ENABLED = System.getenv("GRUG_CI_CONTROL_TIMING") != null;

    /** Every this many answers gets a totals line, so a run's log stays small. */
    private static final long TOTALS_EVERY = 50;

    private static final Object LOCK = new Object();

    /** When the server handed the request to its transport, by request id. */
    private static final Map<Long, Long> SENT = new HashMap<>();

    /** When the client's reader thread read the request, by request id. */
    private static final Map<Long, Long> READ = new HashMap<>();

    /** When the client's game thread handled the request, by request id. */
    private static final Map<Long, Long> HANDLED = new HashMap<>();

    /** What shape each request id is, so a client stamp can name it. */
    private static final Map<Long, String> SHAPES = new HashMap<>();

    /** Per shape: count, summed total, summed client tick wait, summed client work. */
    private static final Map<String, long[]> TOTALS = new HashMap<>();

    private GrugControlTiming() {}

    /** The shape a request names, or null for a message that is not a request. */
    static String shape(byte[] bytes) {
        if (bytes.length < 10) return null;
        byte type = bytes[0];
        if (type == GrugControlWire.CAPTURE_REQUEST) return "capture";
        if (type == GrugControlWire.CALL_REQUEST) {
            return bytes[9] == GrugControlWire.CALL_WORLD_SETTLED ? "world_settled" : "call";
        }
        return null;
    }

    /** The request id a message carries, which every request and answer puts after its type. */
    static long id(byte[] bytes) {
        if (bytes.length < 9) return -1;
        return ByteBuffer.wrap(bytes).getLong(1);
    }

    /** The server, just before it hands the request to its transport. */
    public static void sent(long id, String shape) {
        if (!ENABLED) return;
        long now = System.nanoTime();
        synchronized (LOCK) {
            SENT.put(id, now);
            SHAPES.put(id, shape);
        }
        System.out.println("[GRUG CONTROL] timing s " + id + " " + shape + " sent " + now);
    }

    /**
     * Either end's reader thread, when it read one frame. {@code side} is {@code s} on the server,
     * where the frame is the answer, and {@code c} on the client, where it is the request.
     */
    public static void read(String side, byte[] bytes) {
        if (!ENABLED) return;
        long now = System.nanoTime();
        long id = id(bytes);
        String shape = shape(bytes);
        if (shape != null) {
            synchronized (LOCK) {
                READ.put(id, now);
                SHAPES.put(id, shape);
            }
        }
        System.out.println(
                "[GRUG CONTROL] timing " + side + " " + id + " " + shape + " read " + now);
    }

    /** The client's game thread, when the tick handled the request. */
    public static void handled(long id) {
        if (!ENABLED) return;
        long now = System.nanoTime();
        long read;
        String shape;
        synchronized (LOCK) {
            Long stamp = READ.get(id);
            read = stamp == null ? now : stamp;
            shape = SHAPES.get(id);
            HANDLED.put(id, now);
        }
        System.out.println(
                "[GRUG CONTROL] timing c "
                        + id
                        + " "
                        + shape
                        + " handled "
                        + now
                        + " waited "
                        + (now - read) / 1_000_000L);
    }

    /** The client, when it handed one answer frame to its transport. */
    public static void replied(byte[] bytes) {
        if (!ENABLED) return;
        long now = System.nanoTime();
        long id = id(bytes);
        long handled;
        String shape;
        synchronized (LOCK) {
            Long stamp = HANDLED.get(id);
            handled = stamp == null ? now : stamp;
            shape = SHAPES.get(id);
        }
        System.out.println(
                "[GRUG CONTROL] timing c "
                        + id
                        + " "
                        + shape
                        + " replied "
                        + now
                        + " worked "
                        + (now - handled) / 1_000_000L);
    }

    /** The server, after the answer completed the wait. */
    public static void answered(long id) {
        if (!ENABLED) return;
        long now = System.nanoTime();
        long sent;
        String shape;
        long count;
        long total;
        long tick;
        long work;
        synchronized (LOCK) {
            Long stamp = SENT.get(id);
            sent = stamp == null ? now : stamp;
            shape = String.valueOf(SHAPES.get(id));
            Long read = READ.get(id);
            Long handled = HANDLED.get(id);
            tick = handled == null ? 0 : handled - (read == null ? handled : read);
            work = handled == null ? 0 : now - handled;
            long[] sums = TOTALS.computeIfAbsent(shape, key -> new long[5]);
            sums[0]++;
            sums[1] += now - sent;
            sums[2] += now - (read == null ? sent : read);
            sums[3] += tick;
            sums[4] += work;
            count = sums[0];
            total = sums[1];
        }
        System.out.println(
                "[GRUG CONTROL] timing s "
                        + id
                        + " "
                        + shape
                        + " answered "
                        + now
                        + " total "
                        + (now - sent) / 1_000_000L);
        if (count % TOTALS_EVERY == 0) {
            synchronized (LOCK) {
                long[] sums = TOTALS.get(shape);
                System.out.println(
                        "[GRUG CONTROL] timing totals "
                                + shape
                                + " n="
                                + sums[0]
                                + " total="
                                + (sums[1] / sums[0]) / 1_000_000L
                                + " back="
                                + (sums[2] / sums[0]) / 1_000_000L
                                + " tick="
                                + (sums[3] / sums[0]) / 1_000_000L
                                + " work="
                                + (sums[4] / sums[0]) / 1_000_000L);
            }
        }
    }
}
