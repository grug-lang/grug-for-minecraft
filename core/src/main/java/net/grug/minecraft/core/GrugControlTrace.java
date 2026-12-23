package net.grug.minecraft.core;

import java.nio.ByteBuffer;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Keeps where a control request got to (#3138), and prints it only when something is wrong, so a
 * healthy run adds nothing to its log:
 *
 * <ul>
 *   <li>the server, when a request goes unanswered, prints the last id its connection wrote and the
 *       thread that wrote it;
 *   <li>the client prints an id that does not follow the one it read before (a lost or repeated
 *       request, or a new run);
 *   <li>the client, when a request it read is not performed within {@link #STALL_MILLIS}, prints
 *       the game thread's state and stack while the server is still waiting;
 *   <li>the client prints a message it cannot decode, with id 0 when it is no request.
 * </ul>
 *
 * <p>So for an unanswered request N: the server's line says whether N was written. On the client, a
 * performed call logs {@code request N:} and a performed capture logs {@code request N received,
 * capturing} (or that fault injection never answers it). Otherwise its stall lines say N was read
 * and not performed, its decode line says N was read and not decodable, and none of these says N
 * was never read.
 */
public final class GrugControlTrace {
    /** Well under the server's 20 s wait, so the stack is taken while the request is owed. */
    static final long STALL_MILLIS = 5_000;

    private static final String PREFIX = "[GRUG CONTROL] wire: ";

    private static final int MAX_FRAMES = 30;

    /** The id of the request that was read and not yet performed, or 0. */
    private static final AtomicLong owed = new AtomicLong();

    private static volatile Thread gameThread;

    private static volatile long lastWritten;

    private static volatile String writer;

    private static volatile long lastRead;

    private GrugControlTrace() {}

    /** A loader's packet wrote {@code frame} to its connection. */
    public static void written(byte[] frame) {
        long id = requestId(frame);
        if (id != 0) {
            writer = Thread.currentThread().getName();
            lastWritten = id;
        }
    }

    /** The server gave up waiting for the answer to request {@code id}. */
    static void unanswered(long id) {
        print(
                "request "
                        + id
                        + " went unanswered; the last request written was "
                        + lastWritten
                        + " on "
                        + writer);
    }

    /** A loader's packet read {@code frame} from its connection. */
    public static void read(byte[] frame) {
        read(frame, GrugControlTrace::later);
    }

    static void read(byte[] frame, Consumer<Runnable> watchdog) {
        long id = requestId(frame);
        if (id == 0) {
            return;
        }
        owed.set(id);
        long before = lastRead;
        lastRead = id;
        if (before != 0 && id != before + 1) {
            print(
                    "request "
                            + id
                            + " read after request "
                            + before
                            + " on "
                            + Thread.currentThread().getName());
        }
        watchdog.accept(() -> reportStall(id));
    }

    /** The client's game thread is the calling thread. */
    static void onGameThread() {
        gameThread = Thread.currentThread();
    }

    /** The game thread has taken up {@code frame}. */
    static void performing(byte[] frame) {
        onGameThread();
        owed.compareAndSet(requestId(frame), 0);
    }

    /** The game thread could not decode {@code frame}, so it performs nothing. */
    static void undecodable(byte[] frame, String problem) {
        long id = requestId(frame);
        owed.compareAndSet(id, 0);
        print("request " + id + " could not be decoded: " + problem);
    }

    static void reset() {
        owed.set(0);
        gameThread = null;
        lastWritten = 0;
        writer = null;
        lastRead = 0;
    }

    private static void reportStall(long id) {
        if (owed.get() != id) {
            return;
        }
        Thread game = gameThread;
        if (game == null) {
            print("request " + id + " is not performed, and no game thread is known");
            return;
        }
        print(
                "request "
                        + id
                        + " is not performed "
                        + STALL_MILLIS
                        + " ms after it was read; game thread "
                        + game.getName()
                        + " is "
                        + game.getState());
        StackTraceElement[] stack = game.getStackTrace();
        for (int i = 0; i < Math.min(stack.length, MAX_FRAMES); i++) {
            print("  at " + stack[i]);
        }
    }

    /** The id of a capture or call request, or 0 for any other message. */
    private static long requestId(byte[] frame) {
        if (frame.length < 9
                || (frame[0] != GrugControlWire.CAPTURE_REQUEST
                        && frame[0] != GrugControlWire.CALL_REQUEST)) {
            return 0;
        }
        return ByteBuffer.wrap(frame, 1, 8).getLong();
    }

    private static void print(String line) {
        System.out.println(PREFIX + line);
    }

    private static void later(Runnable task) {
        Watchdog.TIMER.schedule(task, STALL_MILLIS, TimeUnit.MILLISECONDS);
    }

    /** Created on the first request a process reads, so a server never starts the thread. */
    private static final class Watchdog {
        static final ScheduledExecutorService TIMER =
                Executors.newSingleThreadScheduledExecutor(
                        task -> {
                            Thread thread = new Thread(task, "grug-control-watchdog");
                            thread.setDaemon(true);
                            return thread;
                        });
    }
}
