package net.grug.minecraft.grug;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Serializes every entry into the native grug state.
 *
 * <p>grug's state is not thread safe by design. The Rust API is {@code !Sync}, so Rust refuses to
 * share one state between threads, and the C API's callers are responsible for serializing their
 * calls. This bridge stores the state pointer in a Java {@code long} that any thread can hand to a
 * native method, which erases that guarantee, so it restores it here: every native entry takes this
 * lock.
 *
 * <p>The lock is reentrant because a host function called by a script can call back into the state
 * on the same thread before the outer call returns.
 *
 * <p>The one place the lock cannot simply be held is a call that blocks on another thread which
 * itself enters the state, which is what {@code ForgeAdapter.onClientThread} does. The blocked
 * thread is not running grug code then, so the other thread can be the active entry, and {@link
 * #runReleased(Runnable, Thread)} releases the lock for the duration of the wait.
 *
 * <p>A released wait lets in only the thread it waits for. grug's error flag belongs to the state
 * and not to a call, and the engine folds the error a nested call ends with into the call it
 * interrupted, so a chunk worker that drew a block entity and reported a refused draw while a
 * test's call was suspended stopped that test's call for an error that was not its own (#583,
 * #836). A thread that is not let in waits, holding nothing, until the wait is over and the owner
 * has taken the lock back, and then enters between calls, where an err it reports is its own.
 *
 * <p>Every wait for the lock that is not interrupted is bounded by {@link #gateTimeoutMillis} and
 * names the thread that holds it when it runs out. An owner that never gives the lock back used to
 * park the render and server threads until the job's own run timeout, with a dump that could not
 * say who held it (#2405); the holder is now named, so the run fails with that message.
 *
 * <p>A failed acquisition counts the hold its caller is about to give back, so the caller's unlock
 * consumes it and the naming fatal is never replaced by an {@link IllegalMonitorStateException}.
 */
final class GrugStateLock {
    private static final ReentrantLock LOCK = new ReentrantLock();

    /** How long a thread waits for the state before that is reported as a defect. */
    static volatile long gateTimeoutMillis = 60_000;

    /**
     * The thread that holds {@link #LOCK} at its outermost hold, or null.
     *
     * <p>Written only by the holder while it holds the lock, and read by a waiter that is about to
     * report a wait that ran out, so a volatile field is enough and it needs no second lock.
     */
    private static volatile Thread owner;

    /** The released wait in progress that keeps other threads out, or null. */
    private static volatile Window window;

    /** How many calls are suspended in a released wait, their holds given back until it ends. */
    private static final AtomicInteger suspendedCalls = new AtomicInteger();

    /**
     * Holds an unlock still owes because an acquisition did not take the lock, per thread.
     *
     * <p>Both a wait that runs out in {@link #acquire} and a released wait that cannot take its
     * hold back in {@link #runReleased} leave the caller holding fewer than its {@code finally}
     * gives back. Each missing hold is counted here and consumed by {@link #unlock}; otherwise that
     * unlock would throw {@link IllegalMonitorStateException} over the fatal that names the holder.
     * Each thread's count starts at zero, so the common case is a compare and no lock.
     */
    private static final ThreadLocal<int[]> unrestoredHolds =
            ThreadLocal.withInitial(() -> new int[1]);

    /** A released wait that lets in one thread besides the one that released the lock. */
    private static final class Window {
        final Thread owner;
        final Thread admitted;
        final CountDownLatch over = new CountDownLatch(1);

        Window(Thread owner, Thread admitted) {
            this.owner = owner;
            this.admitted = admitted;
        }

        boolean admits(Thread thread) {
            return thread == owner || thread == admitted;
        }
    }

    private GrugStateLock() {}

    static void lock() {
        acquire();
        // A reentrant hold belongs to a thread that was let in when it took the lock the first
        // time.
        if (LOCK.getHoldCount() == 1) {
            waitOutsideWindow();
        }
    }

    /**
     * Takes the lock, waiting at most {@link #gateTimeoutMillis}, and makes this thread its owner
     * when it is the outermost hold.
     *
     * <p>The wait is bounded so that an owner which never gives the lock back is reported against
     * the thread that holds it, instead of parking the caller until the job's run timeout (#2405).
     * A thread interrupted while it waits enters once the lock is free and keeps the interrupt, as
     * {@link #waitOutsideWindow} does.
     */
    private static void acquire() {
        if (!LOCK.isHeldByCurrentThread()) {
            try {
                if (!LOCK.tryLock(gateTimeoutMillis, TimeUnit.MILLISECONDS)) {
                    // The caller's unlock still runs, so the hold it is about to give back is
                    // counted here: without it that unlock would throw an
                    // IllegalMonitorStateException over the report that names the holder.
                    unrestoredHolds.get()[0] += 1;
                    throw Grug.fatal(waitedOutMessage());
                }
            } catch (InterruptedException e) {
                // Enter rather than lose the interrupt, as the released wait's own gate does.
                Thread.currentThread().interrupt();
                LOCK.lock();
            }
        } else {
            LOCK.lock();
        }
        owner = Thread.currentThread();
    }

    static void unlock() {
        if (skipUnrestoredHold()) return;
        releaseOne();
    }

    /**
     * Consumes one hold a failed acquisition never took back, answering whether it did.
     *
     * <p>The count returns to zero once it is used up, so a later imbalance is still the caller's
     * own {@link IllegalMonitorStateException} rather than a silent unlock.
     */
    private static boolean skipUnrestoredHold() {
        int[] missing = unrestoredHolds.get();
        if (missing[0] > 0) {
            missing[0]--;
            return true;
        }
        return false;
    }

    /** Gives back one hold, and forgets the owner when it was the outermost one. */
    private static void releaseOne() {
        if (LOCK.getHoldCount() == 1) {
            owner = null;
        }
        LOCK.unlock();
    }

    /**
     * The report for a wait on the lock that ran out: the holder it read, or that the lock was
     * free, plus the waiting thread and the gate.
     *
     * <p>The owner is read after the wait ran out, so the lock may have changed hands or been
     * released by then. The sentence says what the report saw instead of claiming one thread held
     * it for the whole gate.
     *
     * <p>A holder that terminated while holding the lock, which an error unwinding past the
     * outermost unlock does, has no stack to read: {@link Thread#getStackTrace()} answers an empty
     * array for it. That holder is named without a frame rather than failing with an index. Package
     * private so a unit test reaches every arm.
     */
    static String waitedOutMessage() {
        Thread held = owner;
        String waiter = Thread.currentThread().getName();
        if (held == null) {
            return "The grug state lock's holder released it just as "
                    + waiter
                    + "'s wait ran out after "
                    + gateTimeoutMillis
                    + " ms: the lock was free at the report.";
        }
        StackTraceElement[] stack = held.getStackTrace();
        String holder =
                stack.length == 0
                        ? held.getName() + " (" + held.getState() + "), whose stack is gone"
                        : held.getName() + " (" + held.getState() + ") at " + stack[0];
        return "The grug state lock was held by "
                + holder
                + " when "
                + waiter
                + "'s wait ran out after "
                + gateTimeoutMillis
                + " ms, so the holder is probably blocked on the thread that waits.";
    }

    /** The name of the thread that holds the lock, or null, for a report that has one line. */
    static String ownerName() {
        Thread held = owner;
        return held == null ? null : held.getName();
    }

    /**
     * Gives the lock back and waits, holding nothing, while a released wait that does not admit
     * this thread is in progress, then takes the lock again. Only the thread that released the lock
     * opens a window, and does so while it holds the lock, so a thread that has just acquired the
     * lock sees every window that was opened before it did.
     */
    private static void waitOutsideWindow() {
        Thread me = Thread.currentThread();
        Window current = window;
        while (current != null && !current.admits(me)) {
            releaseOne();
            boolean timedOut = false;
            boolean interrupted = false;
            try {
                timedOut = !current.over.await(gateTimeoutMillis, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                interrupted = true;
            }
            if (timedOut) {
                throw Grug.fatal(
                        "A released wait on the grug state outlasted "
                                + gateTimeoutMillis
                                + " ms with "
                                + me.getName()
                                + " waiting to enter it, so the thread the wait is for is probably"
                                + " waiting for this one");
            }
            acquire();
            if (interrupted) {
                // Interrupted at a shutdown: enter rather than lose the interrupt, and the call
                // that follows is the caller's to fail.
                me.interrupt();
                return;
            }
            current = window;
        }
    }

    /**
     * Runs {@code blockingWait} with this thread's hold on the state lock released, then restores
     * the hold. A wait on a thread that holds no lock is unaffected, so callers do not have to know
     * whether they are inside a grug call.
     *
     * <p>Every thread may enter the state while the wait runs. This is the form for a wait that
     * needs the other threads' work to finish, such as a settle wait that polls until the chunk
     * workers have drawn.
     *
     * <p>The released task may run export functions only. Compiling or updating files would reach
     * the backend's file table borrow, which the suspended call still holds, so it would panic
     * rather than wait. See {@link Grug#runWithStateLockReleased(Runnable)}.
     */
    static void runReleased(Runnable blockingWait) {
        int holds = isHeldByCurrentThread() ? holdCount() : 0;
        suspend(holds);
        try {
            blockingWait.run();
        } finally {
            resume(holds);
        }
    }

    /**
     * Like {@link #runReleased(Runnable)}, but the only thread besides this one that may enter the
     * state while the wait runs is {@code admitted}, which is the thread the wait is for. Every
     * other thread that asks waits until the wait is over and this thread holds the lock again. See
     * the class comment for why.
     *
     * <p>Without a lock held there is no suspended call to protect, so the wait runs as it is. A
     * window opened by a thread that was itself let in by an outer one is not opened, since the
     * outer one already decides who enters.
     */
    static void runReleased(Runnable blockingWait, Thread admitted) {
        int holds = isHeldByCurrentThread() ? holdCount() : 0;
        Window opened = null;
        if (holds > 0 && window == null) {
            opened = new Window(Thread.currentThread(), admitted);
            window = opened;
        }
        suspend(holds);
        try {
            blockingWait.run();
        } finally {
            try {
                resume(holds);
            } finally {
                if (opened != null) {
                    window = null;
                    opened.over.countDown();
                }
            }
        }
    }

    /**
     * Whether a call into the state is suspended in a released wait. It still borrows the backend's
     * file table, so compiling or updating files now would panic.
     */
    static boolean hasSuspendedCall() {
        return suspendedCalls.get() > 0;
    }

    private static void suspend(int holds) {
        if (holds > 0) suspendedCalls.incrementAndGet();
        release(holds);
    }

    private static void resume(int holds) {
        try {
            reacquire(holds);
        } finally {
            if (holds > 0) suspendedCalls.decrementAndGet();
        }
    }

    private static void release(int holds) {
        for (int i = 0; i < holds; i++) {
            unlock();
        }
    }

    /**
     * Takes back holds this thread had, which no window can refuse it.
     *
     * <p>A reacquire that runs out of gate keeps the holds it did take back and rethrows the fatal.
     * The failed acquisition counted its own hold in {@link #unrestoredHolds}, and this counts only
     * the holds it will no longer attempt, so the caller's own unlock never throws over the report
     * that names the holder.
     */
    private static void reacquire(int holds) {
        for (int i = 0; i < holds; i++) {
            try {
                acquire();
            } catch (RuntimeException e) {
                unrestoredHolds.get()[0] += holds - i - 1;
                throw e;
            }
        }
    }

    static boolean isHeldByCurrentThread() {
        return LOCK.isHeldByCurrentThread();
    }

    static int holdCount() {
        return LOCK.getHoldCount();
    }
}
