package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugTestState;

import java.util.function.Function;

/**
 * How many random block samples a chunk tick runs while a test drives a {@code GRUG_CI} game
 * (#2252).
 *
 * <p>A capture must not depend on the world ticking itself. A random grass spread or a decaying
 * leaf changes natural terrain just outside a test room, and the chunks behind the room's wall are
 * still inside the camera's cull frustum, so each change marks a visible chunk dirty and two runs
 * of one test can draw different frames. A golden is compared at tolerance 0, so that is a latent
 * flake, and a test that waits on a world condition would be waiting on a random draw.
 *
 * <p>While a test run drives a {@code GRUG_CI} game, every loader therefore runs no random block
 * samples in its chunk tick. Scheduled ticks and block entity ticks are untouched, because a test
 * that waits on a furnace or a pipe needs those to keep running; only the block's random tick is
 * dropped.
 *
 * <p>The decision is a pure function of whether this is a CI run and whether a test run is driving,
 * so a unit test reaches every case without a game. The loaders call {@link #samples(int)}, which
 * reads {@code GRUG_CI} here rather than each loader reading it its own way, and {@link
 * GrugTestState#testRunActive}, which the test runner sets from the start of a run to its end. A
 * run a player starts with the R key is not a CI run, so the game's own random ticks keep ticking
 * for it.
 */
public final class GrugRandomTicks {
    private GrugRandomTicks() {}

    /** Whether this JVM is a CI run, read once: the process environment does not change. */
    private static final boolean CI_RUN = isCiRun(System::getenv);

    /** Whether the first freeze has been named in the log yet. */
    private static volatile boolean named;

    /**
     * The number of random block samples a tick pass should run: {@code normal}, or zero while a
     * test drives a CI game.
     *
     * <p>Every loader passes its version's own count through this call and runs the result, so the
     * decision has one home, where a unit test covers both answers, and the loader has no branch of
     * its own to leave uncovered in the coverage gate.
     */
    public static int samples(int normal) {
        return samplesFrom(normal, CI_RUN, GrugTestState.testRunActive);
    }

    /**
     * The same decision with its two inputs handed in, so a unit test drives every case. A sample
     * count stays as it is unless this is a CI run in which a test run is driving.
     */
    static int samplesFrom(int normal, boolean ciRun, boolean testRunActive) {
        if (!frozen(ciRun, testRunActive)) {
            return normal;
        }
        reportFrozen();
        return 0;
    }

    /** Whether a CI run's test run freezes the world's random block ticks. */
    static boolean frozen(boolean ciRun, boolean testRunActive) {
        return ciRun && testRunActive;
    }

    /**
     * Whether {@code GRUG_CI} names a CI run: exactly {@code true}, so unset, empty, {@code false}
     * and {@code 0} all leave the normal sample count alone.
     */
    static boolean isCiRun(Function<String, String> env) {
        return "true".equals(env.apply("GRUG_CI"));
    }

    /**
     * Names the freeze in the log once, so a CI run says why its world stopped ticking itself. The
     * first frozen pass prints it and every later one stays silent, because repeating it once a
     * chunk tick would flood the log without adding a fact.
     */
    private static void reportFrozen() {
        if (named) {
            return;
        }
        named = true;
        System.out.println(frozenMessage());
    }

    /** The line {@link #reportFrozen} prints, split out so a unit test pins it. */
    static String frozenMessage() {
        return "[GRUG CI] random block ticks frozen for this test run";
    }

    /** Forgets the logged line, so a unit test can see it printed again. */
    static void forgetTheNamedFreeze() {
        named = false;
    }
}
