package net.grug.minecraft.core;

import java.util.function.LongSupplier;

/**
 * Lets a client thread act on its integrated server's world by parking the server between two of
 * its ticks.
 *
 * <p>1.7.10's server has no task queue a client could hand work to, and its test runner reads and
 * writes both sides: blocks, players and dimensions of the server, screens and frames of the
 * client. So the server thread stops at the end of a tick ({@link #park}) and the client thread,
 * which {@link #take takes} the parked server, runs the runner's tick on both while nothing else
 * moves the server's world, then {@link #release releases} it for its next tick. The runner
 * therefore gets exactly one tick per server tick.
 *
 * <p>Both waits are bounded: a client that stops taking the server (it quit, or is loading) cannot
 * freeze it, and a server that is not ticking cannot freeze the client.
 */
public final class GrugServerPark {
    /** How long a parked server waits for the client before it goes on without it. */
    public static final long PARK_TIMEOUT_NANOS = 10_000_000_000L;

    /** How long a client waits for the server to reach the end of a tick. */
    public static final long TAKE_TIMEOUT_NANOS = 200_000_000L;

    private final Object lock = new Object();
    private final LongSupplier clock;
    private final GrugTickLockstep.Waiter waiter;

    private boolean active = false;
    private boolean parked = false;
    private boolean taken = false;

    public GrugServerPark() {
        this(System::nanoTime, GrugTickLockstep.MONITOR_WAIT);
    }

    GrugServerPark(LongSupplier clock, GrugTickLockstep.Waiter waiter) {
        this.clock = clock;
        this.waiter = waiter;
    }

    /** Makes the server park at the end of its ticks from now on. */
    public void start() {
        synchronized (lock) {
            active = true;
        }
    }

    /** Stops parking and lets a parked server go. */
    public void stop() {
        synchronized (lock) {
            active = false;
            taken = false;
            lock.notifyAll();
        }
    }

    /**
     * Called by the server thread at the end of each tick. Returns at once when not started;
     * otherwise once the client released the server, or after {@link #PARK_TIMEOUT_NANOS} without a
     * client taking it.
     */
    public void park() {
        synchronized (lock) {
            if (!active) return;
            parked = true;
            lock.notifyAll();
            long deadline = clock.getAsLong() + PARK_TIMEOUT_NANOS;
            // A taken server waits for its release however long the client's tick takes.
            while (active && parked) {
                // One reading for both the check and the wait: a second one could be past the
                // deadline, and a wait of zero milliseconds never ends.
                long left = taken ? PARK_TIMEOUT_NANOS : deadline - clock.getAsLong();
                if (left <= 0 || !await(left)) break;
            }
            parked = false;
        }
    }

    /**
     * Called by the client thread: waits for the server to park and takes it. Answers false when it
     * did not park within {@link #TAKE_TIMEOUT_NANOS}; a true answer must be followed by {@link
     * #release}.
     */
    public boolean take() {
        synchronized (lock) {
            long deadline = clock.getAsLong() + TAKE_TIMEOUT_NANOS;
            while (active && !parked) {
                long left = deadline - clock.getAsLong();
                if (left <= 0 || !await(left)) return false;
            }
            if (!active) return false;
            taken = true;
            return true;
        }
    }

    /** Lets the server this thread took run its next tick. */
    public void release() {
        synchronized (lock) {
            taken = false;
            parked = false;
            lock.notifyAll();
        }
    }

    /** Waits on the lock, and answers false when the thread was interrupted. */
    private boolean await(long nanos) {
        try {
            waiter.await(lock, nanos);
            return true;
        } catch (InterruptedException e) {
            // The game is being stopped. Keep the flag for whoever stops it.
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
