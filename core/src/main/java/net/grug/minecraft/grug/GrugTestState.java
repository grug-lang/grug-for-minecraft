package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugExactPorts;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestRunner;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The state of the one test that is running, shared by the runner that drives it and the {@code
 * Test} host functions that run inside it: its tick, its not-done flag, the error it expects, the
 * errors it raised, its owning mod, whether it is an exact port and its captured origin.
 *
 * <p>grug runs one test at a time, so this is one at a time too: GrugTestRunner sets the fields
 * around each Test.tick() call, and the Test host functions set and read them inside it.
 */
public final class GrugTestState {
    private GrugTestState() {}

    /**
     * The context the open {@code tick()} call was passed, which is what the context's methods
     * check before they act. A new one is made for every call and cleared when it returns, so a
     * test that saves the context in a member variable and uses it in a later tick is refused.
     */
    public static final class TickContext {
        @GrugGenerated("marker: only a tick call makes one")
        private TickContext() {}
    }

    /** The same for the context the test's {@code init()} call was passed. */
    public static final class InitContext {
        @GrugGenerated("marker: only an init call makes one")
        private InitContext() {}
    }

    private static TickContext tickContext = null;
    private static InitContext initContext = null;

    /**
     * Whether a test's export is running on this thread. A host function's write is a test edit
     * only then: a block entity's own tick runs between calls and may save data every tick, and
     * counting that as a world change would move the revision on every settle ask, so the client
     * would forget its frames each time and never answer settled (#1086).
     */
    private static final ThreadLocal<Boolean> inTestCall = ThreadLocal.withInitial(() -> false);

    /** Whether a test's export is running on this thread. */
    public static boolean inTestCall() {
        return inTestCall.get();
    }

    /** Opens the context of one {@code tick()} call. */
    static TickContext openTickContext() {
        tickContext = new TickContext();
        return tickContext;
    }

    /** Closes it again, so a saved context no longer matches. */
    static void closeTickContext() {
        tickContext = null;
    }

    /** The context of the {@code tick()} call that is open right now, or null between calls. */
    public static TickContext tickContext() {
        return tickContext;
    }

    /** Opens the context of the test's {@code init()} call. */
    static InitContext openInitContext() {
        initContext = new InitContext();
        return initContext;
    }

    /** Closes it again, so a saved context no longer matches. */
    static void closeInitContext() {
        initContext = null;
    }

    /** The context of the {@code init()} call that is open right now, or null otherwise. */
    public static InitContext initContext() {
        return initContext;
    }

    /**
     * Calls a test's {@code tick()} export with a fresh context, which is removed again when the
     * call returns.
     *
     * <p>The context and every host entity the call creates are rooted for this call only, as for a
     * render pass.
     */
    @GrugGenerated(
            "the call into the VM and its context entity: exercising it needs a live grug entity")
    public static boolean callTick(long entityHandle, long exportFnId) {
        return callWithContext(
                entityHandle,
                exportFnId,
                GrugEntityType.TestTickContext,
                GrugTestState::openTickContext,
                GrugTestState::closeTickContext);
    }

    /** Calls a test's {@code init()} export the same way, with the context that has its calls. */
    @GrugGenerated(
            "the call into the VM and its context entity: exercising it needs a live grug entity")
    public static boolean callInit(long entityHandle, long exportFnId) {
        return callWithContext(
                entityHandle,
                exportFnId,
                GrugEntityType.TestInitContext,
                GrugTestState::openInitContext,
                GrugTestState::closeInitContext);
    }

    @GrugGenerated("the call into the VM: exercising it needs a live grug entity")
    private static boolean callWithContext(
            long entityHandle,
            long exportFnId,
            GrugEntityType contextType,
            Supplier<Object> open,
            Runnable close) {
        return callWithContext(
                contextType,
                open,
                close,
                contextHandle -> Grug.callExportFn(entityHandle, exportFnId, contextHandle));
    }

    /**
     * Opens the context of one test export call, runs the call and closes the context again, with
     * everything the call creates rooted in the running test rather than in the call.
     *
     * <p>A test's member scope outlives its ticks, so an entity a member keeps has to outlive them
     * too; a per-call root list let the collector take such an entity between two of the test's
     * ticks. See {@code GrugEntities.beginTestEntities}. The call is a parameter only so a unit
     * test can run this rooting without the VM.
     */
    static boolean callWithContext(
            GrugEntityType contextType, Supplier<Object> open, Runnable close, LongPredicate call) {
        boolean[] completed = new boolean[1];
        // The root list is process-global, and a render pass on another thread swaps it under the
        // state lock, so this swap has to be made under the same lock. See createEntityWithOwner.
        GrugEntities.runLocked(
                () ->
                        GrugEntities.withTestOwner(
                                () -> {
                                    long contextHandle =
                                            GrugEntities.addEntity(contextType, open.get());
                                    boolean wasInTestCall = inTestCall.get();
                                    inTestCall.set(true);
                                    try {
                                        completed[0] = call.test(contextHandle);
                                    } finally {
                                        inTestCall.set(wasInTestCall);
                                        GrugEntities.removeEntity(contextHandle);
                                        close.run();
                                    }
                                }));
        return completed[0];
    }

    // Set by the loaders' GrugTestRunner, through its no-argument constructor, and cleared when
    // that run ends. While it is set, a host function error with no grug call to fail on this
    // thread is recorded for the runner, which fails the test that owns it; with no run to fail, it
    // is reported to the log and chat instead. A report made before a run starts is therefore never
    // left in the record for that run's first test to inherit. Unit-test runners leave it alone: a
    // test that needs a report recorded sets it itself.
    public static volatile boolean testRunActive = false;

    // Set beside testRunActive by a run under GRUG_CI_KEEP_GOING, which fails the owning test for a
    // defect and goes on, so the defect must not print the line that ends the CI scripts' watch.
    public static volatile boolean testRunKeepsGoing = false;

    /**
     * Says whether the test run that is starting owns host function error reports. The loaders call
     * it from the runner that will run them. A run refused before it starts owns nothing, because
     * no test of it will ever run to fail for a report, so a message recorded for it would wait for
     * a run that never comes. See {@link #testRunActive}.
     */
    public static void runStarting(boolean refused) {
        testRunActive = !refused;
    }

    /**
     * How many ticks the running test may take before the runner gives up on it. The runner resets
     * it to the default before every test, and the test's {@code init()} can raise it through
     * {@code TestInitContext.set_max_ticks}.
     */
    public static int maxTestTicks = GrugTestRunner.DEFAULT_MAX_TEST_TICKS;

    /**
     * The wall clock the running test is timed with, which is the same clock the runner times a
     * test with: the runner gives it that clock, and a unit test sets one it can step. Wall clock
     * rather than game ticks, because a starved 1.20.6 integrated server runs thousands of game
     * ticks behind, so a tick count is a fraction of a second there while this stays real time
     * (#2053).
     */
    public static LongSupplier testClock = System::nanoTime;

    /**
     * When the running test started on {@link #testClock}, or -1 when none has started. The runner
     * sets it from the read it records as the test's start, so {@code
     * TestTickContext.elapsed_millis} and the runner's per-test timing measure from one instant,
     * and clears it when the test ends.
     */
    public static long testStartNanos = -1;

    /**
     * Wall-clock milliseconds since the running test started, which is what {@code
     * TestTickContext.elapsed_millis} answers. A test that has not started answers 0.
     */
    public static double elapsedTestMilliseconds() {
        if (testStartNanos < 0) return 0.0;
        return (testClock.getAsLong() - testStartNanos) / 1_000_000.0;
    }

    /**
     * How many runtime errors have been raised so far. The runner compares it across a call to tell
     * a script that aborted from one that simply has no such export, which the engine answers the
     * same way.
     */
    public static int runtimeErrorCount = 0;

    // Set by GrugTestRunner immediately before each Test.tick() call; read by the context's tick().
    public static int currentTestTick = 0;
    // Set by the context's not_done(); reset to false by GrugTestRunner immediately before each
    // Test.tick() call.
    public static boolean testNotDone = false;

    // Set by the context's expect_error(); cleared by GrugTestRunner when a test starts and when it
    // ends, so
    // it cannot outlive the test that asked for it. While non-null, an export function that aborts
    // on a host error whose message contains this text counts as a pass, which is how the error
    // branches get exercised. It also gates whether onRuntimeError records into testRuntimeErrors,
    // since only a test that expects an error can match a record.
    public static String testExpectedError = null;

    // The runtime errors the running test produced, which is what testExpectedError is matched
    // against. Filled by recordTestRuntimeError, which the engine reaches from inside the host
    // function that failed, so the write happens on the thread running the test and is in place by
    // the time Test.tick() returns. GrugTestRunner clears it immediately before each Test.tick()
    // call, so it only ever holds what the running test itself raised.
    //
    // It is a separate queue from runtimeErrorQueue because that one is the chat channel, and a
    // loader drains it from the client thread while 1.20.6 runs the test runner on the server
    // thread. Sharing the queue let that drain take the message between the write and the read and
    // leave an expect_error test comparing against an empty string.
    public static final Queue<String> testRuntimeErrors = new ArrayDeque<>();

    // Set by GrugTestRunner to the mod directory holding the running *-Test.grug, so the running
    // test's own about.json decides what it is allowed to assert. The owning mod, rather than
    // whichever mod a screenshot happens to render, is who answers for the promise. Volatile
    // because the render thread reads it to tell whether the running test's own overlay drew.
    public static volatile String currentTestMod = null;

    // Set by GrugTestRunner to the path of the running *-Test.grug, so a report a forwarded call
    // writes into the log names the test that made it: the multiplayer job requires that line from
    // the overlay tests it promotes, and a test that returns on its first tick never writes one
    // (#1099). Volatile for the same reason as the mod above.
    public static volatile String currentTestPath = null;

    // The origin TestTickContext.get_origin() captured first for the running test, so every later
    // call in the
    // same test returns the same position while the player settles. The runner snaps the player to
    // their block centre before the first call and clears this when a test starts and when it ends,
    // which is what keeps a setup and its check on one row. See #158 and #609.
    public static Vec3 testOrigin = null;

    // The eye a dedicated server's test moved its player to with set_player_position, which a
    // capture then names instead of the room's eye: the joined client's camera followed the move,
    // and a capture that named the old eye would pin the camera back to it (#1040). Cleared with
    // testOrigin, so a test that never moves the player captures from the room's eye.
    public static Vec3 movedEye = null;

    // Whether the loader forced the normalizing GL capabilities for the running test, which the
    // runner sets before the test's first tick and clears for every test.
    // TestTickContext.normalization_forced
    // reads it, so a coverage test can prove a loader whose item draw inherits the state really
    // forces it instead of passing unforced. See GrugForcedNormalization.
    public static boolean forcedNormalization = false;

    /** The sneak key a test holds or lets up, or null for the player's own (#2439). */
    public static Boolean forcedSneaking = null;

    /**
     * Returns the origin captured for the running test, asking {@code capture} only on the first
     * call. A later call reuses the captured value, so a test that builds a fixture from the origin
     * and checks it from the origin cannot disagree with itself while the player moves.
     */
    public static Vec3 captureTestOrigin(Supplier<Vec3> capture) {
        if (testOrigin == null) {
            testOrigin = capture.get();
        }
        return testOrigin;
    }

    /**
     * The eye a dedicated server's capture is drawn from: where the test moved the player to when
     * it did, else the origin the running test's room was built above, less {@link
     * GrugTestOrigin#LIFT}, or null when the side has no player to measure one from.
     */
    public static Vec3 captureEye(Supplier<Vec3> origin) {
        if (movedEye != null) {
            return movedEye;
        }
        Vec3 captured = captureTestOrigin(origin);
        return captured == null ? null : GrugTestOrigin.eyeOf(captured);
    }

    /** Records where the test moved the player, so its captures are drawn from the new eye. */
    public static void playerMovedTo(double x, double feetY, double z) {
        movedEye = GrugTestOrigin.eyeOfFeet(x, feetY, z);
    }

    /** Whether the mod owning the running test is a port with no deviations. */
    public static boolean currentTestIsExactPort() {
        return currentTestMod != null && GrugExactPorts.isExactPort(currentTestMod);
    }

    /**
     * Why {@code percent} is not a tolerance {@code Screenshot.tolerance} can set for the running
     * test, or null when it is one.
     *
     * <p>Only a whole percentage from 0 to 100 means anything, because a fractional value has no
     * meaning for a pixel count and the comparison's arithmetic assumes an integer. The range check
     * comes first because a bad percentage is the author's mistake whichever mod they wrote it in.
     * An exact port has to be compared pixel for pixel, so it may not allow any tolerance above 0.
     */
    public static String checkTolerance(double percent) {
        if (percent < 0 || percent > 100 || percent != Math.floor(percent)) {
            return "percent must be a whole number between 0 and 100, but got " + percent + ".";
        }
        if (!GrugExactPorts.allowsTolerance(percent)) {
            return currentTestMod
                    + " is an exact port, so its tests have to compare pixel for pixel and cannot"
                    + " allow a tolerance. Compare without a tolerance, or list the difference as"
                    + " a deviation in its about.json.";
        }
        return null;
    }

    /**
     * Why {@code ticks} is not a number of ticks TestTickContext.tick_block_entity or
     * TestTickContext.tick_level can run, or null when it is one. Only a whole number from 0 to
     * {@link Integer#MAX_VALUE} means anything, and anything else is reported rather than rounded,
     * because a test asking for 2.5 ticks has a bug that rounding would hide. The upper bound is
     * the {@code int} loop in {@code TestTickContext_tick_block_entity}, which a larger count could
     * never finish.
     */
    public static String checkTickCount(double ticks) {
        if (ticks >= 0 && ticks <= Integer.MAX_VALUE && ticks == Math.floor(ticks)) {
            return null;
        }
        return "The number of ticks has to be a whole number from 0 to "
                + Integer.MAX_VALUE
                + ", and was "
                + ticks
                + ".";
    }
}
