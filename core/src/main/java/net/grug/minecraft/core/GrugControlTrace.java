package net.grug.minecraft.core;

import java.nio.ByteBuffer;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Log lines that say where a control request got to (#3138): the server prints it as written, the
 * client as read, and {@link GrugControlClient} prints it again when the game thread performs it. A
 * request the client read and did not perform within {@link #STALL_MILLIS} also prints the game
 * thread's state and stack, while the server is still waiting.
 *
 * <p>Only the two request types are logged. The prefix differs from the one the multiplayer script
 * greps for, so a read request never passes for a performed one.
 */
public final class GrugControlTrace {
    /** Well under the server's 20 s wait, so the stack is taken while the request is owed. */
    static final long STALL_MILLIS = 5_000;

    private static final String PREFIX = "[GRUG CONTROL] wire: ";

    private static final int MAX_FRAMES = 30;

    /** The id of the request that was read and not yet performed, or 0. */
    private static final AtomicLong owed = new AtomicLong();

    private static volatile Thread gameThread;

    private GrugControlTrace() {}

    /** A loader's packet wrote {@code frame} to its connection. */
    public static void written(byte[] frame) {
        long id = requestId(frame);
        if (id != 0) {
            print("request " + id + " written on " + Thread.currentThread().getName());
        }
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
        print("request " + id + " read on " + Thread.currentThread().getName());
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

    static void reset() {
        owed.set(0);
        gameThread = null;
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
