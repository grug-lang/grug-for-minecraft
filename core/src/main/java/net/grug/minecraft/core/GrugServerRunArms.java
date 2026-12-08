package net.grug.minecraft.core;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;

/**
 * The decisions a dedicated server's run loop makes around its start, a player, a held height and a
 * failure, as functions of values the loader reads, so a unit test reaches every arm without a game
 * (#1608).
 *
 * <p>A healthy run settles each of these the same way every time (the server is there, the player
 * is on the height the run holds, nothing throws), so a branch written in the loader has one side
 * no run enters. Each decision lives here once, with both sides tested.
 */
public final class GrugServerRunArms {
    private GrugServerRunArms() {}

    /**
     * The line a finished run prints, so the arm that names a failure is core's tested one and not
     * a branch of the loader whose own green leg never takes the other side.
     */
    public static String finishedLine(boolean passed) {
        return "[GRUG CI] The server run finished: " + (passed ? "passed" : "failed") + ".";
    }

    /**
     * {@code existing} when the run has started, else a new runner once the world is ready, else
     * null so the next tick waits. The world is asked only while there is no runner, because a
     * started run never reads it again.
     *
     * <p>A dedicated server has its spawn area ready before the tick loop, so a run's own leg
     * always starts on its first tick and the wait side is never entered; the decision lives here
     * where its unit test takes all four combinations, and a server whose world does arrive late
     * still waits for it (#2438).
     */
    public static <R> R startWhenReady(R existing, BooleanSupplier worldReady, Supplier<R> start) {
        if (existing != null) {
            return existing;
        }
        return worldReady.getAsBoolean() ? start.get() : null;
    }

    /** Whether either holds. */
    public static boolean either(boolean first, boolean second) {
        return first || second;
    }

    /** {@code action} on {@code value} when it is there. */
    public static <T> void whenPresent(T value, Consumer<T> action) {
        withPresent(value, v -> v, action);
    }

    /**
     * {@code action} on what {@code inner} reads off {@code outer}, when both are there: a server
     * that has not seen anyone log in has none, and a server without a player manager has no one to
     * send to.
     */
    public static <S, P> void withPresent(S outer, Function<S, P> inner, Consumer<P> action) {
        if (outer == null) {
            return;
        }
        P value = inner.apply(outer);
        if (value != null) {
            action.accept(value);
        }
    }

    /** {@code feetY} rounded to a millionth, which sheds a float eye height's last bits. */
    public static double roundedHeight(double feetY) {
        return Math.rint(feetY * 1e6) / 1e6;
    }

    /**
     * Holds {@code player} at the height the run keeps them at when they are a tolerance under it,
     * else on the floor when they are below it, else leaves them be. The floor is handed to the
     * on-floor arm, which put the player there, so that arm reads the world once rather than twice.
     *
     * <p>{@code holdsHeight} is separate from {@code held} because 0 is a height a run can hold: a
     * test that moved the player to feet 0 would otherwise read as a run holding none, and the
     * height arm would never run again (#1847).
     */
    public static <P> void hold(
            P player,
            boolean holdsHeight,
            double held,
            double feet,
            double tolerance,
            double floor,
            Consumer<P> atHeight,
            ObjDoubleConsumer<P> onFloor) {
        if (holdsHeight && feet < held - tolerance) {
            atHeight.accept(player);
        } else if (GrugPlayerFloor.below(feet, floor)) {
            onFloor.accept(player, floor);
        }
    }

    /** Runs {@code task}, and hands what it threw to {@code failed} instead of letting it out. */
    public static void guard(Runnable task, Consumer<Throwable> failed) {
        try {
            task.run();
        } catch (Throwable thrown) {
            failed.accept(thrown);
        }
    }

    /**
     * One tick of a run loop: starts the run once its world is ready, ticks it, and hands whatever
     * either step threw to {@code failed} instead of letting it escape into the game's tick. FML's
     * event bus swallows such a throw and keeps the server going, so the run would then read as a
     * hang to whoever watches the log. Returns the run that now exists.
     *
     * <p>The start is inside the guard on purpose: a runner built for a test name the run does not
     * hold throws as it is constructed, and that has to end the run with a line the watcher reads
     * rather than crash the tick that made it (#2486).
     */
    public static <R> R step(
            R existing,
            BooleanSupplier worldReady,
            Supplier<R> start,
            Consumer<R> tick,
            Consumer<Throwable> failed) {
        AtomicReference<R> run = new AtomicReference<>(existing);
        guard(
                () -> {
                    run.set(startWhenReady(run.get(), worldReady, start));
                    whenPresent(run.get(), tick);
                },
                failed);
        return run.get();
    }
}
