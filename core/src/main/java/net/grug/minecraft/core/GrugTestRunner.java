package net.grug.minecraft.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugAchievements;
import net.grug.minecraft.grug.GrugConfig;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugHeard;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugReportedNumbers;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugScriptDispatch;
import net.grug.minecraft.grug.GrugServerRoots;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.grug.GrugTestState;
import net.grug.minecraft.grug.GrugUnloadedBlockEntities;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.LongSupplier;

/**
 * Drives every {@code *-Test.grug} file, one real game tick at a time.
 *
 * <p>This used to be a single blocking call that ran each test to completion, which meant zero real
 * ticks (and so zero rendered frames) ever elapsed during a test. That's fine for pure logic tests,
 * but useless for anything that needs to screenshot actual rendered output. A test now spreads
 * itself over as many ticks as it needs by calling {@code ctx.not_done()}, and real frames render
 * between those invocations via the normal game loop.
 */
public class GrugTestRunner {
    /**
     * How many ticks a single test may run for before we give up on it, counted in the ticks of a
     * real-time clock: the runner multiplies it by the speed the game's clock runs at, so it stays
     * the same length of time. A test raises its own budget from its init export, with
     * TestInitContext.set_max_ticks.
     */
    public static final int DEFAULT_MAX_TEST_TICKS = 200; // 10 seconds at 20 ticks/sec

    /**
     * The least real time a test gets before {@link #wallLimitNanos} can end it, so a slow runner
     * or a level reload never fails a short test.
     */
    static final long MIN_WALL_LIMIT_NANOS = 120_000_000_000L;

    /**
     * The upper bound {@code GRUG_CI_MAX_GAME_SPEED} accepts. Every loader runs at most 10 ticks
     * for one rendered frame, so a speed beyond about 10 times the frame rate gains nothing; what a
     * loader runs at is {@link ModLoaderAdapter#maxGameSpeed()}, and this only bounds the cap.
     */
    public static final int MAX_GAME_SPEED = 100;

    /**
     * The grug operations the runner needs, so a Java test can drive the runner's state machine
     * without the native library attached.
     */
    public interface TestEntityOps {
        long createEntity(long fileId);

        long getExportFnId(String entityType, String fnName);

        boolean callExportFn(long entityHandle, long exportFnId);

        /**
         * Calls the test's init export, which is passed the context its own calls live on. A script
         * without the export answers false, like one that aborted, so the caller tells the two
         * apart by the errors raised.
         */
        boolean callInitFn(long entityHandle, long exportFnId);

        void destroyEntity(long entityHandle);
    }

    private static final TestEntityOps NATIVE_OPS =
            new TestEntityOps() {
                @Override
                public long createEntity(long fileId) {
                    return GrugEntities.createTestEntity(fileId);
                }

                @Override
                public long getExportFnId(String entityType, String fnName) {
                    return Grug.getExportFnId(entityType, fnName);
                }

                @Override
                public boolean callExportFn(long entityHandle, long exportFnId) {
                    return GrugTestState.callTick(entityHandle, exportFnId);
                }

                @Override
                public boolean callInitFn(long entityHandle, long exportFnId) {
                    return GrugTestState.callInit(entityHandle, exportFnId);
                }

                @Override
                public void destroyEntity(long entityHandle) {
                    Grug.destroyEntity(entityHandle);
                }
            };

    /**
     * Builds the room a test runs in. A seam like {@link TestEntityOps}: the unit tests drive the
     * runner without a game to build anything in.
     */
    public interface TestBoxBuilder {
        /**
         * Puts the player where a test starts: the centre of their own block, with a level view.
         * Called before {@link #build}, so the room is built around the place the test runs in, and
         * before the test's first {@code TestTickContext.get_origin} answer is captured. A no-op on
         * a side with no local player. See #609.
         */
        default void snapPlayer() {}

        /**
         * Gives a dedicated server's joined client the block the test player stands on, ahead of
         * the player's position, once the room is built. See {@link
         * ModLoaderAdapter#sendTestFloorToClient} and #3260.
         */
        default void sendFloorToClient() {
            GrugCore.getAdapter().sendTestFloorToClient();
        }

        /**
         * Returns once the joined client of a forwarding dedicated server has handled everything
         * sent to it so far, the test's teleports included. See {@link GrugTestRunner#passTest}.
         */
        default void awaitClient() {}

        /**
         * Puts the player back where {@link #snapPlayer} found them, and in the dimension they were
         * in, when the test ends. Called whether the test passed, failed or aborted, so a test that
         * left the player moved or in another dimension leaves neither behind for the next one. A
         * dedicated side restores its copy of the joined player; a client restores its own. See
         * #393, #408 and #2302.
         */
        default void restorePlayer() {
            GrugCore.getAdapter().restorePlayerAfterTest();
        }

        /**
         * Empties the player's inventory and selects the first hotbar slot, before every test
         * starts, so no item an earlier test or an earlier pass of a repeated run left in a hotbar
         * slot reaches a capture. See #930.
         */
        default void resetPlayerInventory() {}

        /**
         * Puts the test player's health back to full before every test starts, so a heart an
         * earlier test took never reaches this test's capture. See #1831.
         */
        default void resetPlayerHealth() {}

        /**
         * Marks every achievement earned and drops the toast on screen, before every test starts,
         * so the first pass of a suite and every later one capture the same corner. See #1576.
         */
        default void markAchievementsEarned() {}

        /**
         * Drops the gives a joined client sent for the test that just ended, before the next test
         * starts, so a give which outlived its test cannot change what the next one starts with.
         * See #1144.
         */
        default void forgetQueuedGivesForTest() {}

        /**
         * Drops the game key presses a test queued but never delivered, before the next test
         * starts, so a press which outlived its test is never seen by this one. See #1926.
         */
        default void forgetQueuedGameKeysForTest() {}

        /**
         * Clears the lines the client's chat HUD still draws, before the next test starts, so a
         * line an earlier test printed cannot be captured while its background fades. See #1940.
         */
        default void clearChatForTest() {}

        void build(int radius);

        /** Sweeps the dropped items out of the test area, in the tick a test ends. See #323. */
        void sweepItems();

        /**
         * Whether the loader is still reloading resources, so the runner holds the next test back
         * until it is done. See #328.
         */
        default boolean loaderReloading() {
            return false;
        }

        /**
         * Asks the loader to leave the world and enter it again at a repeat boundary, and answers
         * whether it will. See {@link ModLoaderAdapter#reloadLevelForTest}.
         */
        default boolean reloadLevelForTest() {
            return false;
        }

        /**
         * Whether the world reload asked for by {@link #reloadLevelForTest} is still running. See
         * {@link ModLoaderAdapter#levelReloadPending}.
         */
        default boolean levelReloadPending() {
            return false;
        }

        /**
         * Whether the client still holds a block entity of an earlier test inside the area the room
         * build cleared, because it has not yet processed the packets that removed it. The runner
         * holds the test back until it is gone. See #583.
         */
        default boolean staleBlockEntitiesRemain() {
            return false;
        }

        /**
         * Closes whatever screen the client has open, once, before the run's first test starts. A
         * client that was left alone while the world and the resources loaded can have put its
         * in-game menu up over the world, and that menu pauses the world until something closes it,
         * which only a test that opens and closes a GUI otherwise does. See #655.
         */
        default void closeScreenBeforeFirstTest() {}

        /**
         * The fastest the loader's clock usefully runs, as a multiple of real time, which every
         * test runs at. 1 means the loader cannot run its clock faster. See {@link
         * ModLoaderAdapter#maxGameSpeed}.
         */
        default double maxGameSpeed() {
            return 1;
        }

        /**
         * Sets how fast the game's clock runs and answers whether the loader did, which the runner
         * asks for at the start of every test and, with 1, to put real time back when it ends. A
         * loader that cannot keeps the default. See {@link ModLoaderAdapter#setGameSpeed}.
         */
        default boolean setGameSpeed(double speed) {
            return false;
        }

        /**
         * Saves the world once, the way the game's own autosave does, for the test the runner
         * forces a save for. See {@link GrugForcedAutosave}.
         */
        default void requestAutosaveForTest() {}

        /**
         * Whether the loader draws GUI items with the game's fixed-function lighting, so the forced
         * normalizing state applies here and a false answer from the force is the right one. The
         * runner asks this for every marked test, before the force. See {@link
         * ModLoaderAdapter#canForceNormalizationForTest}.
         */
        default boolean canForceNormalizationForTest() {
            return false;
        }

        /**
         * Turns on the GL capabilities that normalize normals for the test the runner forces them
         * for, and answers whether the loader applied it. See {@link GrugForcedNormalization}.
         */
        default boolean forceNormalizationForTest() {
            return false;
        }

        /**
         * Puts back the state the force found in the tick a marked test ends, and answers whether
         * the state now matches what the force found. The runner fails the test when it does not,
         * so a restore that did not take cannot leave the state on for a later capture. The default
         * answers {@code !canForceNormalizationForTest()}, so a room builder that declares the
         * force without putting the state back fails its marked test rather than passing silently.
         * See {@link GrugForcedNormalization}.
         */
        default boolean restoreNormalizationAfterTest() {
            return !canForceNormalizationForTest();
        }

        /**
         * Whether the two capabilities that normalize normals are on right now, which the runner
         * reads right after a force that reported applying it. See {@link GrugForcedNormalization}.
         */
        default boolean normalizationEnabledForTest() {
            return false;
        }
    }

    /**
     * Where the run's coverage is cut into the segments the coverage gate counts. A seam like
     * {@link TestEntityOps}: the unit tests drive the runner without a JaCoCo agent to cut. See
     * {@link GrugCoverage} and #626.
     */
    public interface CoverageRecorder {
        /**
         * The next test, whose path is {@code testPath}, is about to start. Called before the test
         * creates its entity, so everything the test does lands after the call. The recorder cuts
         * the segment the previous test (or the boot) just ended here, so each test is its own
         * segment. See #786.
         */
        void testStarting(String testPath);

        /** Every test passed. Called before the run announces it, so a failure here is seen. */
        void runPassed();
    }

    /** The recorder of a runner with no agent to cut. */
    private static final CoverageRecorder NO_COVERAGE =
            new CoverageRecorder() {
                @Override
                public void testStarting(String testPath) {}

                @Override
                public void runPassed() {}
            };

    /** The builder of a runner with no game: there is no room and no item to sweep. */
    private static final TestBoxBuilder NO_BOX =
            new TestBoxBuilder() {
                @Override
                public void build(int radius) {}

                @Override
                public void sweepItems() {}
            };

    private final TestEntityOps ops;
    private final LongSupplier clock;
    private final TestBoxBuilder boxBuilder;
    private final CoverageRecorder coverage;
    private final List<Map.Entry<String, Long>> tests;
    private int totalCount;

    /** The fastest game speed a test may run at; 1 keeps every test in real time. */
    private final int maxGameSpeed;

    /**
     * The multiple of real time the loader's clock runs at for the running test, which is 1 when
     * the test runs in real time. The end of the test puts real time back only when it is above 1,
     * and the test's tick budget is scaled by it. See {@link #tickBudget}.
     */
    private double appliedGameSpeed = 1;

    /**
     * Whether the loader was asked to force the normalizing capabilities for the running test, so
     * the end of the test lets it put back the state the force found. See {@link
     * GrugForcedNormalization}.
     */
    private boolean normalizationRestoreDue = false;

    /**
     * What the loader answered when the last test asked for a faster clock, so the log says it when
     * it changes and not for every test. Starts as the answer the first test is not told.
     */
    private Boolean lastGameSpeedAnswer = null;

    private int nextTestIndex = 0;

    /** Whether this run is on a dedicated server, which runs every test (#1040). */
    private final boolean dedicatedServer;

    /**
     * Whether this loader's dedicated server forwards a test's client-only calls to the joined
     * client of the player who started the run (#1040): the condition under which it runs the
     * {@code forwarded_} tests. See {@link #runsForwardedTests}.
     */
    private final boolean forwardsClientCalls;

    /**
     * The tests skipped because they are {@code forwarded_} and this run is not one that forwards.
     */
    private final Set<String> skippedForwarded = new LinkedHashSet<>();

    /** The file name prefix of a test that only a run that forwards client calls can run. */
    static final String FORWARDED_PREFIX = "forwarded_";

    private int passedCount = 0;

    /** How many times the suite runs, and how many of those are left to start. */
    private final int repeats;

    private int repeatsRemaining;

    /**
     * Whether the loader leaves the world and enters it again at every repeat boundary, which
     * {@code GRUG_CI_RELOAD_BETWEEN_REPEATS} asks for. See {@link #parseReloadBetweenRepeats} and
     * #2145.
     */
    private boolean reloadBetweenRepeats;

    /** Whether this pass boundary already asked the loader for its one reload. */
    private boolean reloadRequestedAtBoundary;

    /** When the boundary wait for the world to come back began, or -1 when it is not waiting. */
    private long levelReloadWaitStartNanos = -1;

    /**
     * Whether a failed test is cleaned up after and the run goes on to the next one, which {@code
     * GRUG_CI_KEEP_GOING} asks for. Off by default. See {@link #parseKeepGoing} and #3281.
     */
    private boolean keepGoing;

    // Set when a restore of the forced normalization failed. The client's capabilities are then
    // not what the next test expects, so the run ends even when it keeps going.
    private boolean normalizationStuck;

    /** The paths of the tests that failed, which only a run that keeps going has several of. */
    private final Set<String> failedTests = new LinkedHashSet<>();

    /** 0 when no test is active, meaning "start the next one". */
    private long currentEntityHandle = 0;

    private long currentTickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;

    /** The id of the running test's tick export. */
    private long tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;

    private int currentTick = 0;

    /**
     * How many tests this runner has started, raised once a test's room is built and before its
     * first tick.
     *
     * <p>On 1.20.6 the runner is ticked by a task the client queues on the integrated server's
     * thread, and the room build keeps that thread busy for far longer than one frame while the
     * client goes on queueing a tick for every tick of its own. Those ticks would run back to back
     * as the new test's first ticks, with no world tick and no frame between them, so a loader that
     * queues them stamps each with this count at queue time and drops the ones a later start has
     * overtaken: then a test's first tick is its first tick. See #717.
     */
    private volatile long startedTests = 0;

    /**
     * How many tests this runner has started, which a loader that queues runner ticks on another
     * thread stamps them with. See {@link #startedTests}.
     */
    public long startedTests() {
        return startedTests;
    }

    /**
     * Whether a runner tick a loader queued is for a test that has since ended, and so must be
     * dropped rather than run as the next test's tick.
     *
     * <p>A loader that queues runner ticks on another thread reads {@link #startedTests()} when it
     * queues one and asks this when the task runs. Equal counts mean no test has started in
     * between, so the tick still belongs to the test it was queued for. A count that moved means a
     * later test started, which builds its room on that thread and leaves a queue of ticks meant
     * for the test that ended; those must not become the new test's first ticks. The decision is a
     * pure function of the two counts so it is unit-tested for both, rather than left to a loader's
     * game code (see #717 and {@code GrugTestRunnerTest}).
     */
    public static boolean queuedTickIsStale(long startsWhenQueued, long startsNow) {
        return startsNow != startsWhenQueued;
    }

    /**
     * How long each test that finished took, in the order they ran. A path is unique because the
     * runner took it from a map's keys, so it doubles as the key here.
     */
    private final Map<String, Long> testNanos = new LinkedHashMap<>();

    /**
     * The record the run read to order its tests, or null when it read none: a run with no record
     * file, or one whose record could not be read and fell back to name order.
     */
    private GrugTestOrder.Record record = null;

    /**
     * Where the run writes the record it hands to the next one, or null when there is nowhere: a
     * run without a file of its own, and always a reference run, which loads the harness rather
     * than the port and would hand back a record of the harness's tests.
     */
    private Path testTimesFile = null;

    /**
     * Every test the loader has, the selected and the not, which is what the record the run writes
     * back is a record of: each keeps a time, whether this run measured it or the record it read
     * held one.
     */
    private final List<String> loadedTests = new ArrayList<>();

    /** Writes the test order record with the shape the runner reads it back in. */
    private static final Gson GSON = new Gson();

    private boolean finished = false;

    /**
     * Whether the run stopped on a failure rather than on its last test, so {@link #isPassed}
     * cannot report a count that happened to reach the total as a pass. Set by {@link #fail}.
     */
    private boolean runFailed = false;

    /** Whether the screen the client may have open has been closed for the first test yet. */
    private boolean screenClosedForRun = false;

    /**
     * A guard against a reload that will never finish, not a wait for one that will: the reloads
     * measured here take about 3 seconds, so a loader still reporting one after this long has lost
     * its finish (an apply stage that threw, or two reloads Minecraft folded into one), and holding
     * the test back any longer would only turn that into a silent run timeout. See #328.
     */
    static final long RELOAD_DEADLINE_NANOS = 60_000_000_000L;

    /**
     * When the current wait for the loader's reload began, or -1 when the runner is not waiting.
     */
    private long reloadWaitStartNanos = -1;

    /**
     * A guard against a client that never processes the removal of the last test's block entities,
     * which takes a few ticks at most, so a client still holding one after this long has lost the
     * packet and the run fails with that said rather than timing out. See #583.
     */
    static final long STALE_BLOCK_ENTITY_DEADLINE_NANOS = 30_000_000_000L;

    /**
     * When the current wait for the client to drop the last test's block entities began, or -1 when
     * the runner is not waiting. A test that is waiting has its entity, its init and its room, and
     * has only not made its first Test.tick() call yet.
     */
    private long staleWaitStartNanos = -1;

    /** Whether the current wait has been said, so a long one says so once. */
    private boolean staleWaitReported = false;

    /**
     * Whether this tick built the next test's room and returned, so nothing of the test has run
     * yet. A dedicated-server loop that runs the runner more than once per server tick reads it
     * after each call: the clear and the fixture have to reach the client on a tick boundary, or
     * the first call runs in the same server tick as the build (#1093).
     */
    private boolean roomBuiltThisTick = false;

    // The rest of a passed test's end, while the server consumes the joined client's answers. See
    // passTest.
    private Runnable pendingPass;

    /** How long a wait has to last before it is worth a line, since a short one is routine. */
    static final long STALE_BLOCK_ENTITY_REPORT_AFTER_NANOS = 1_000_000_000L;

    public GrugTestRunner() {
        this(
                GrugModsWatcher.fileIds,
                GrugScreenshots.validateReferenceTrees(
                        GrugCore.getAdapter().getGrugModsDirectory()),
                NATIVE_OPS,
                System::nanoTime,
                adapterBoxBuilder(GrugCore.getAdapter()),
                repeatsFromEnv(),
                GrugCoverage.fromEnvironment(),
                modsFromEnv(),
                maxGameSpeedFromEnv(),
                carryOverCoverageTestsFromEnv(),
                testsFromEnv(),
                GrugCore.getAdapter().getSide().isDedicatedServer(),
                GrugCore.getAdapter().forwardsClientCalls());
        // Read here alone, so a runner a unit test builds is not changed by the environment the
        // tests happen to run in.
        this.keepGoing = parseKeepGoing(System.getenv("GRUG_CI_KEEP_GOING"));
        GrugTestState.testRunKeepsGoing = keepGoing;
        // A host function error with no grug call to fail belongs to this run from now on, so a
        // report is recorded for the runner instead of only reported. A run refused before it
        // started has nothing to own. See GrugTestState.testRunActive.
        GrugTestState.runStarting(finished);
    }

    /**
     * The box builder the game's runner uses, with every call handed to the loader adapter it was
     * built with. A method rather than a class written inline in the constructor, so a test can
     * bind it to a fake adapter and watch a call arrive: a Java test cannot run the game's start,
     * which is what sets the adapter GrugCore hands out (#1940).
     */
    static TestBoxBuilder adapterBoxBuilder(ModLoaderAdapter adapter) {
        return new TestBoxBuilder() {
            /**
             * The client's dimension at each snap, and the travel back the restore owes it (#2302).
             */
            private final GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();

            @Override
            public void snapPlayer() {
                dimension.snap(adapter);
                adapter.snapPlayerForTest();
            }

            @Override
            public void sendFloorToClient() {
                adapter.sendTestFloorToClient();
            }

            @Override
            public void awaitClient() {
                adapter.isScreenOpenForTest();
            }

            @Override
            public void restorePlayer() {
                dimension.restore(adapter);
                adapter.restorePlayerAfterTest();
            }

            @Override
            public void resetPlayerInventory() {
                adapter.resetPlayerInventoryForTest();
            }

            @Override
            public void resetPlayerHealth() {
                adapter.resetPlayerHealthForTest();
            }

            @Override
            public void markAchievementsEarned() {
                adapter.markAchievementsEarnedForTest();
            }

            @Override
            public void forgetQueuedGivesForTest() {
                adapter.forgetQueuedGivesForTest();
            }

            @Override
            public void forgetQueuedGameKeysForTest() {
                adapter.forgetQueuedGameKeysForTest();
            }

            @Override
            public void clearChatForTest() {
                adapter.clearChatForTest();
            }

            @Override
            public void build(int radius) {
                adapter.buildTestBox(radius);
            }

            @Override
            public void sweepItems() {
                adapter.sweepTestItems();
            }

            @Override
            public boolean loaderReloading() {
                return adapter.isLoaderReloading();
            }

            @Override
            public boolean reloadLevelForTest() {
                return adapter.reloadLevelForTest();
            }

            @Override
            public boolean levelReloadPending() {
                return adapter.levelReloadPending();
            }

            @Override
            public boolean staleBlockEntitiesRemain() {
                return adapter.hasStaleTestBlockEntities();
            }

            @Override
            public void closeScreenBeforeFirstTest() {
                adapter.closeOpenScreenForTest();
            }

            @Override
            public double maxGameSpeed() {
                return adapter.maxGameSpeed();
            }

            @Override
            public boolean setGameSpeed(double speed) {
                return adapter.setGameSpeed(speed);
            }

            @Override
            public void requestAutosaveForTest() {
                adapter.requestAutosaveForTest();
            }

            @Override
            public boolean canForceNormalizationForTest() {
                return GrugForcedNormalization.canForce(adapter);
            }

            @Override
            public boolean forceNormalizationForTest() {
                return GrugForcedNormalization.force(adapter);
            }

            @Override
            public boolean restoreNormalizationAfterTest() {
                return GrugForcedNormalization.restore(adapter);
            }

            @Override
            public boolean normalizationEnabledForTest() {
                return GrugForcedNormalization.enabled(adapter);
            }
        };
    }

    /** Visible for tests: builds a runner over the given files without touching GrugCore. */
    public GrugTestRunner(
            Map<String, Long> fileIds, List<String> referenceErrors, TestEntityOps ops) {
        this(fileIds, referenceErrors, ops, System::nanoTime, NO_BOX, 1);
    }

    /**
     * Visible for tests: the same, with the clock that measures how long each test took. A seam
     * because the only thing worth asserting about those durations is their order, and ordering two
     * real durations means either sleeping long enough to be sure or racing.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock) {
        this(fileIds, referenceErrors, ops, clock, NO_BOX, 1);
    }

    /**
     * Visible for tests: the same, with the room builder the loaders wire to the game. The other
     * constructors build no room, because a unit test has no world to build one in.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats) {
        this(fileIds, referenceErrors, ops, clock, boxBuilder, repeats, NO_COVERAGE);
    }

    /**
     * Visible for tests: the same, with the recorder the loaders wire to the JaCoCo agent. The
     * other constructors cut no coverage, because a unit test's agent is the build's own and a
     * reset would throw away what the unit tests reached so far.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage) {
        this(
                fileIds,
                referenceErrors,
                ops,
                clock,
                boxBuilder,
                repeats,
                coverage,
                Collections.emptySet());
    }

    /**
     * Visible for tests: the same, running only the tests of {@code selectedMods}, where an empty
     * set selects every mod. See {@link #parseMods}. No coverage test is carried over.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage,
            Set<String> selectedMods) {
        this(
                fileIds,
                referenceErrors,
                ops,
                clock,
                boxBuilder,
                repeats,
                coverage,
                selectedMods,
                MAX_GAME_SPEED,
                Collections.emptySet());
    }

    /**
     * Visible for tests: the same, with the fastest game speed a test may run at, which is what
     * {@code GRUG_CI_MAX_GAME_SPEED} sets, and with the coverage tests to carry over, which is what
     * {@code GRUG_CI_COVERAGE_CARRY_OVER} sets. See {@link #parseMaxGameSpeed} and {@link
     * #parseCarryOverCoverageTests}.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage,
            Set<String> selectedMods,
            int maxGameSpeed,
            Set<String> carryOverCoverageTests) {
        this(
                fileIds,
                referenceErrors,
                ops,
                clock,
                boxBuilder,
                repeats,
                coverage,
                selectedMods,
                maxGameSpeed,
                carryOverCoverageTests,
                Collections.emptySet());
    }

    /**
     * Visible for tests: the same, running only the tests of {@code selectedTests}, where an empty
     * set selects every test. See {@link #parseTests}.
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage,
            Set<String> selectedMods,
            int maxGameSpeed,
            Set<String> carryOverCoverageTests,
            Set<String> selectedTests) {
        this(
                fileIds,
                referenceErrors,
                ops,
                clock,
                boxBuilder,
                repeats,
                coverage,
                selectedMods,
                maxGameSpeed,
                carryOverCoverageTests,
                selectedTests,
                false);
    }

    /**
     * Visible for tests: the same, on a dedicated server when {@code dedicatedServer} is set. A
     * dedicated server runs every test, as a client does (#1040).
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage,
            Set<String> selectedMods,
            int maxGameSpeed,
            Set<String> carryOverCoverageTests,
            Set<String> selectedTests,
            boolean dedicatedServer) {
        this(
                fileIds,
                referenceErrors,
                ops,
                clock,
                boxBuilder,
                repeats,
                coverage,
                selectedMods,
                maxGameSpeed,
                carryOverCoverageTests,
                selectedTests,
                dedicatedServer,
                false);
    }

    /**
     * Visible for tests: the same, saying whether a dedicated server forwards client-only calls to
     * the joined client of the player who started the run, which is what the {@code forwarded_}
     * tests need (#1040).
     */
    public GrugTestRunner(
            Map<String, Long> fileIds,
            List<String> referenceErrors,
            TestEntityOps ops,
            LongSupplier clock,
            TestBoxBuilder boxBuilder,
            int repeats,
            CoverageRecorder coverage,
            Set<String> selectedMods,
            int maxGameSpeed,
            Set<String> carryOverCoverageTests,
            Set<String> selectedTests,
            boolean dedicatedServer,
            boolean forwardsClientCalls) {
        this.dedicatedServer = dedicatedServer;
        this.forwardsClientCalls = forwardsClientCalls;
        this.maxGameSpeed = maxGameSpeed;
        this.ops = ops;
        this.coverage = coverage;
        this.clock = clock;
        // The host functions time a test with the same clock, so elapsed_millis and the test's own
        // duration in the log measure from one instant. A unit-test runner's step clock reaches
        // them too, which is what pins them in a unit test.
        GrugTestState.testClock = clock;
        this.boxBuilder = boxBuilder;
        this.repeats = repeats;
        this.repeatsRemaining = repeats;
        this.reloadBetweenRepeats = reloadBetweenRepeatsFromEnv();
        requireRepeatsForReload(this.reloadBetweenRepeats, repeats);

        // A run refuses to start on a malformed screenshots/ tree. This is the same check CI hits,
        // so an author sees every violation locally before it ever reaches a pull request.
        if (!referenceErrors.isEmpty()) {
            this.tests = new ArrayList<>();
            this.totalCount = 0;
            this.finished = true;
            synchronized (GrugErrors.runtimeErrorQueue) {
                GrugErrors.runtimeErrorQueue.add("FAIL screenshot reference directories");
                System.out.println("[GRUG CI] FAIL screenshot reference directories");
                for (String error : referenceErrors) {
                    GrugErrors.runtimeErrorQueue.add(error);
                    System.out.println("[GRUG CI] " + error);
                }
            }
            return;
        }

        this.tests = new ArrayList<>();
        // Anything already queued was reported during startup, before any test ran, so clearing it
        // here keeps the chat from showing the same message a second time. An expect_error test
        // matches testRuntimeErrors instead, which only a test that set an expectation can write
        // to and which the runner clears before each Test.tick() call, so a startup message cannot
        // answer a test.
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        checkSelectedModsExist(selectedMods, fileIds);
        checkCarryOverTestsExist(carryOverCoverageTests, fileIds);
        checkSelectedTestsExist(selectedTests, fileIds);
        for (Map.Entry<String, Long> entry : fileIds.entrySet()) {
            if (entry.getKey().endsWith(GrugFileIndex.TEST_SUFFIX)
                    && (selectedMods.isEmpty() || selectedMods.contains(owningMod(entry.getKey())))
                    && (selectedTests.isEmpty() || selectedTests.contains(entry.getKey()))
                    && (carryOverCoverageTests.isEmpty()
                            || !carryOverCoverageTests.contains(entry.getKey()))) {
                tests.add(entry);
            }
        }
        // The default order is the name order, which is stable for the reason a selection never
        // reorders it: a test that runs must meet the world state it meets in the full run. The
        // record read below may reorder the list, failed first and then slowest first, because the
        // room build clears the area before every test, so a test meets its own fixture and not
        // what the suite left it (#262).
        tests.sort(Map.Entry.comparingByKey());
        this.totalCount = tests.size();

        String startMsg =
                "Running " + totalCount + " " + (totalCount == 1 ? "test" : "tests") + "...";
        if (!selectedMods.isEmpty()) {
            System.out.println(
                    "[GRUG CI] Only the tests of these mods run: "
                            + String.join(", ", selectedMods));
        }
        if (!selectedTests.isEmpty()) {
            System.out.println(
                    "[GRUG CI] Only these tests run: " + String.join(", ", selectedTests));
        }
        if (!carryOverCoverageTests.isEmpty()) {
            // The guarantee the carry-over loses (#786), said in the log the run is read in: a
            // skipped test's assertions do not rerun, so the run's proof rests on the recorded
            // coverage of the tests it skipped.
            System.out.println(
                    "[GRUG CI] Carrying over "
                            + carryOverCoverageTests.size()
                            + " coverage test(s) from the base commit's recorded coverage, whose"
                            + " assertions do not rerun (#786): "
                            + String.join(", ", carryOverCoverageTests));
        }
        System.out.println("[GRUG CI] " + startMsg);

        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.add(startMsg);
        }

        this.testTimesFile = testTimesFile();
        if (testTimesFile != null) {
            for (String path : fileIds.keySet()) {
                if (path.endsWith(GrugFileIndex.TEST_SUFFIX)) {
                    loadedTests.add(path);
                }
            }
            try {
                record =
                        GrugTestOrder.parseRecord(
                                new String(
                                        Files.readAllBytes(testTimesFile), StandardCharsets.UTF_8));
                orderTestsByRecord();
            } catch (Exception e) {
                // The record is data, not an invariant: a broken one costs this run its order and
                // nothing more, and the line says so where the run is read.
                System.out.println(
                        "[GRUG CI] The test order record at "
                                + testTimesFile
                                + " could not be read ("
                                + e
                                + "), so the tests run in name order.");
            }
        }
    }

    /**
     * The repeat count {@code GRUG_CI_REPEATS} asks for, or 1 when it is unset.
     *
     * <p>A value that is not a positive whole number is fatal rather than rounded or ignored: the
     * run's shape is undefined otherwise, and one refused start beats a run nobody can describe.
     */
    static int parseRepeats(String value) {
        if (value == null || value.isEmpty()) return 1;
        int repeats;
        try {
            repeats = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw Grug.fatal("GRUG_CI_REPEATS is not a whole number: " + value);
        }
        if (repeats < 1) {
            throw Grug.fatal("GRUG_CI_REPEATS has to be at least 1, but is " + value);
        }
        return repeats;
    }

    private static int repeatsFromEnv() {
        return parseRepeats(System.getenv("GRUG_CI_REPEATS"));
    }

    /**
     * Whether {@code GRUG_CI_RELOAD_BETWEEN_REPEATS} asks the runner to leave the world and enter
     * it again at every repeat boundary, defaulting to false.
     *
     * <p>The reload is opt-in rather than implied by a repeat count: a repeat is another sample of
     * the same suite in the same world, and a world that is replaced between passes changes what a
     * later pass starts from. A value that is neither a switch-off nor a switch-on word is fatal
     * rather than ignored, for the same reason as {@link #parseRepeats}. See #2145.
     */
    static boolean parseReloadBetweenRepeats(String value) {
        if (value == null || value.isEmpty() || value.equals("0") || value.equals("false")) {
            return false;
        }
        if (value.equals("1") || value.equals("true")) return true;
        throw Grug.fatal("GRUG_CI_RELOAD_BETWEEN_REPEATS is neither 0 nor 1: " + value);
    }

    private static boolean reloadBetweenRepeatsFromEnv() {
        return parseReloadBetweenRepeats(System.getenv("GRUG_CI_RELOAD_BETWEEN_REPEATS"));
    }

    /**
     * Refuses a run that asks for a world reload at a boundary it does not have, before any world
     * is touched. A method rather than a branch in the constructor, so a unit test can pin both
     * answers: the environment variable is what turns it on, and a test cannot set it. See #2145.
     */
    static void requireRepeatsForReload(boolean reloadBetweenRepeats, int repeats) {
        if (reloadBetweenRepeats && repeats < 2) {
            throw Grug.fatal(
                    "GRUG_CI_RELOAD_BETWEEN_REPEATS asks for a world reload at every repeat"
                            + " boundary, but GRUG_CI_REPEATS is "
                            + repeats
                            + ", so there is no boundary to reload at.");
        }
    }

    /** Visible for tests: asks for the world reload a repeat boundary can perform. See #2145. */
    void setReloadBetweenRepeatsForTest(boolean reload) {
        this.reloadBetweenRepeats = reload;
    }

    /**
     * Whether {@code GRUG_CI_KEEP_GOING} asks the run to go on past a failed test, so one run names
     * every failure. Off unless set to 1. See #3281.
     */
    static boolean parseKeepGoing(String value) {
        if (value == null || value.isEmpty() || value.equals("0")) {
            return false;
        }
        if (value.equals("1")) return true;
        throw Grug.fatal("GRUG_CI_KEEP_GOING is neither 0 nor 1: " + value);
    }

    void setKeepGoingForTest(boolean keep) {
        keepGoing = keep;
        GrugTestState.testRunKeepsGoing = keep;
    }

    /**
     * The mods whose tests {@code GRUG_CI_MODS} asks for: a comma separated list of mod directory
     * names, in the order given with duplicates dropped. Unset, empty or only whitespace selects
     * every mod, which is returned as the empty set.
     *
     * <p>Every mod is still loaded whatever is selected, so a clash in the shared {@code grug:}
     * namespace still shows at boot; only the tests of the others are skipped.
     *
     * <p>A list that is not empty but has an empty entry, such as {@code coverage,} or {@code
     * a,,b}, is fatal: it is what a shell variable that expanded to nothing leaves behind, and
     * running fewer tests than the author meant while reporting green is the one outcome to avoid.
     */
    static Set<String> parseMods(String value) {
        Set<String> mods = new LinkedHashSet<>();
        if (value == null || value.trim().isEmpty()) return mods;
        for (String name : value.split(",", -1)) {
            String mod = name.trim();
            if (mod.isEmpty()) {
                throw Grug.fatal(
                        "GRUG_CI_MODS has an empty entry, but each has to name a mod: '"
                                + value
                                + "'");
            }
            mods.add(mod);
        }
        return mods;
    }

    private static Set<String> modsFromEnv() {
        return parseMods(System.getenv("GRUG_CI_MODS"));
    }

    /**
     * The coverage tests {@code GRUG_CI_COVERAGE_CARRY_OVER} carries over instead of runs (#786): a
     * comma separated list of runner paths of coverage tests, in the order given with duplicates
     * dropped. Unset, empty or only whitespace carries nothing over, which is returned as the empty
     * set and runs every coverage test.
     *
     * <p>Each carried-over test is not rerun at all: the coverage gate counts its recorded coverage
     * from the base commit's run in its place, which is the guarantee the carry-over loses. That is
     * why the proof that a test may be carried over is conservative, and a doubt runs the test
     * rather than carrying it over.
     *
     * <p>A non-empty list with an empty entry, such as {@code coverage/tests/a-Test.grug,}, is
     * fatal: it is what a shell variable that expanded to nothing leaves behind, and running fewer
     * tests than the author meant while reporting green is the one outcome to avoid.
     */
    static Set<String> parseCarryOverCoverageTests(String value) {
        Set<String> tests = new LinkedHashSet<>();
        if (value == null || value.trim().isEmpty()) return tests;
        for (String path : value.split(",", -1)) {
            String test = path.trim();
            if (test.isEmpty()) {
                throw Grug.fatal(
                        "GRUG_CI_COVERAGE_CARRY_OVER has an empty entry, but each has to name a"
                                + " coverage test: '"
                                + value
                                + "'");
            }
            tests.add(test);
        }
        return tests;
    }

    /**
     * The tests {@code GRUG_CI_TESTS} asks for: a comma separated list of runner paths of tests
     * (such as {@code coverage/tests/block_pos-Test.grug}), in the order given with duplicates
     * dropped. Unset, empty or only whitespace selects every test, which is returned as the empty
     * set.
     *
     * <p>It is how a run that cannot execute every test picks the ones it can: a dedicated server
     * has no screen to capture, so it names the tests that need none. It stands in until a test
     * declares for itself whether it can run on a dedicated server, and it combines with {@code
     * GRUG_CI_MODS} by intersection.
     *
     * <p>A non-empty list with an empty entry is fatal, for the same reason as {@link #parseMods}:
     * running fewer tests than the author meant while reporting green is the one outcome to avoid.
     */
    static Set<String> parseTests(String value) {
        Set<String> tests = new LinkedHashSet<>();
        if (value == null || value.trim().isEmpty()) return tests;
        for (String path : value.split(",", -1)) {
            String test = path.trim();
            if (test.isEmpty()) {
                throw Grug.fatal(
                        "GRUG_CI_TESTS has an empty entry, but each has to name a test: '"
                                + value
                                + "'");
            }
            tests.add(test);
        }
        return tests;
    }

    private static Set<String> testsFromEnv() {
        return parseTests(System.getenv("GRUG_CI_TESTS"));
    }

    /**
     * Fails when a selected test is not among the tests that were loaded, because the run would
     * otherwise pass having run less than it was asked to.
     */
    private static void checkSelectedTestsExist(
            Set<String> selectedTests, Map<String, Long> fileIds) {
        if (selectedTests.isEmpty()) return;
        Set<String> loaded = new TreeSet<>();
        for (String path : fileIds.keySet()) {
            if (path.endsWith(GrugFileIndex.TEST_SUFFIX)) {
                loaded.add(path);
            }
        }
        for (String test : selectedTests) {
            if (!loaded.contains(test)) {
                throw Grug.fatal(
                        "GRUG_CI_TESTS names the test '"
                                + test
                                + "', but the loaded tests are: "
                                + String.join(", ", loaded));
            }
        }
    }

    private static Set<String> carryOverCoverageTestsFromEnv() {
        return parseCarryOverCoverageTests(System.getenv("GRUG_CI_COVERAGE_CARRY_OVER"));
    }

    /**
     * The fastest game speed {@code GRUG_CI_MAX_GAME_SPEED} allows a test, or {@link
     * #MAX_GAME_SPEED} when it is unset or empty. {@code 1} keeps every test in real time, which is
     * how a run is compared with and without the speed-up, or tells a flake from the clock.
     *
     * <p>A value that is not a whole number from 1 to {@link #MAX_GAME_SPEED} is fatal rather than
     * clamped, for the same reason as {@link #parseRepeats}: a run that quietly used another speed
     * than the one asked for cannot be described.
     */
    static int parseMaxGameSpeed(String value) {
        if (value == null || value.isEmpty()) return MAX_GAME_SPEED;
        int speed;
        try {
            speed = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw Grug.fatal("GRUG_CI_MAX_GAME_SPEED is not a whole number: " + value);
        }
        if (speed < 1 || speed > MAX_GAME_SPEED) {
            throw Grug.fatal(
                    "GRUG_CI_MAX_GAME_SPEED has to be a whole number from 1 to "
                            + MAX_GAME_SPEED
                            + ", but is "
                            + value);
        }
        return speed;
    }

    private static int maxGameSpeedFromEnv() {
        return parseMaxGameSpeed(System.getenv("GRUG_CI_MAX_GAME_SPEED"));
    }

    /**
     * Fails when a selected mod is not among the mods that were loaded, because the run would
     * otherwise pass having run nothing for it. A mod is known by the first path segment of any
     * file it holds, a test or not, so a mod without tests can be selected and runs none.
     */
    private static void checkSelectedModsExist(
            Set<String> selectedMods, Map<String, Long> fileIds) {
        if (selectedMods.isEmpty()) return;
        Set<String> loaded = new TreeSet<>();
        for (String path : fileIds.keySet()) {
            loaded.add(owningMod(path));
        }
        for (String mod : selectedMods) {
            if (!loaded.contains(mod)) {
                throw Grug.fatal(
                        "GRUG_CI_MODS names the mod '"
                                + mod
                                + "', but the mods loaded are: "
                                + String.join(", ", loaded));
            }
        }
    }

    /**
     * Fails when a carried-over coverage test is not among the coverage tests that were loaded,
     * because the run would then carry over a test that does not exist, or run a test it was meant
     * to skip. See {@link #parseCarryOverCoverageTests}.
     */
    private static void checkCarryOverTestsExist(
            Set<String> carryOverCoverageTests, Map<String, Long> fileIds) {
        if (carryOverCoverageTests.isEmpty()) return;
        Set<String> loaded = new TreeSet<>();
        for (String path : fileIds.keySet()) {
            if (path.startsWith(GrugCoverage.COUNTED_MOD + "/")
                    && path.endsWith(GrugFileIndex.TEST_SUFFIX)) {
                loaded.add(path);
            }
        }
        for (String test : carryOverCoverageTests) {
            if (!loaded.contains(test)) {
                throw Grug.fatal(
                        "GRUG_CI_COVERAGE_CARRY_OVER names the coverage test '"
                                + test
                                + "', but the loaded coverage tests are: "
                                + String.join(", ", loaded));
            }
        }
    }

    /**
     * Does exactly one unit of work: starts the next test if none is active, then makes exactly one
     * {@code Test.tick()} call for it. Meant to be called once per real Minecraft tick.
     */
    public void tick(Object player) {
        roomBuiltThisTick = false;
        if (finished) return;

        // A Java exception a host function threw can arrive with no call of the test's own to
        // abort, from a render pass, the room build or a fixture the test placed. Left to the log
        // it let the run end green with no test named, so it fails the run here, under the test
        // that owns it (#890).
        if (failOnHostFunctionException()) return;

        if (pendingPass != null) {
            // Its test is over, so it is not ticked again.
            pendingPass.run();
            // Ending it restores the player, which can report an error, and this tick may be the
            // one that announces the run.
            if (finished || failOnHostFunctionException()) return;
        }

        // Before anything else, so no test starts under a screen that is still open from before the
        // run, and the world it builds in is not paused behind one. See #655.
        if (!screenClosedForRun) {
            screenClosedForRun = true;
            boxBuilder.closeScreenBeforeFirstTest();
        }

        // A reload that a test late in a pass started is still running when the next pass starts,
        // and it keeps the client from processing what the server sent for seconds. A test that
        // begins inside it sets up a room the client has not seen and looks at a client that is
        // behind, so no test starts until the loader says the reload is over. See #328.
        if (currentEntityHandle == 0
                && nextTestIndex < tests.size()
                && boxBuilder.loaderReloading()) {
            holdForReload();
            return;
        }
        reloadWaitStartNanos = -1;

        // True when a test is starting in this very call, so its room has just been built. It stays
        // true past the check below only when that start succeeded: a failed one returns.
        boolean justStarted = currentEntityHandle == 0;
        if (justStarted && !startNextTest()) {
            // A test that failed to start either ended the run, or, in a run that keeps going,
            // left the tests after it for the next tick.
            if (finished || nextTestIndex < tests.size()) return;
            // Nothing left to run.
            if (repeatsRemaining > 1) {
                // A reload between passes replaces the world the next pass starts in, so it runs
                // here, after the last test of a pass ended and before the next pass starts, and
                // the runner holds until the loader has the new world ready. Asking once per
                // boundary keeps a loader that answers false, such as the dedicated one, from
                // being asked again on every tick. See #2145.
                if (reloadBetweenRepeats) {
                    if (!reloadRequestedAtBoundary) {
                        reloadRequestedAtBoundary = true;
                        if (boxBuilder.reloadLevelForTest()) return;
                        // A dedicated server has no client to leave and re-enter a world with, and
                        // the issue records that leg as out of scope (#2145). A client that cannot
                        // reload is a defect: the flag asks for a proof the run cannot give, so the
                        // run fails here instead of repeating in the same world and reporting
                        // green for a reload that never happened.
                        if (!dedicatedServer) {
                            failRun(
                                    lastTestPathOrNull(),
                                    "The run was asked to leave and re-enter the world at the"
                                            + " pass boundary, but the loader accepted no"
                                            + " reload, so the next pass was not started.");
                            return;
                        }
                        System.out.println(
                                "[GRUG CI] No world reload between passes on a dedicated server");
                    } else if (boxBuilder.levelReloadPending()) {
                        holdForLevelReload();
                        return;
                    }
                }
                reloadRequestedAtBoundary = false;
                levelReloadWaitStartNanos = -1;
                // A repeat is another sample of the same suite, for a flake that passes most runs
                // and fails some. A failure either aborted the whole run above or is remembered and
                // fails it at the end, so a repeat is a detector rather than a second chance. The
                // room is rebuilt before every test, so
                // each repeat starts every test with a fresh one; the fixtures the tests leave
                // above the room are re-placed where they were.
                repeatsRemaining--;
                nextTestIndex = 0;
                passedCount = 0;
                // Another pass is another suite, so it owns reports again. See
                // GrugTestState.testRunActive.
                GrugTestState.testRunActive = true;
                printTestTimes();
                System.out.println(
                        "[GRUG CI] repeat "
                                + (repeats - repeatsRemaining)
                                + " of "
                                + repeats
                                + " complete, starting the next");
                testNanos.clear();
                return;
            }
            // Marked before the write rather than after it, so that a write which throws stops the
            // loaders from queueing this runner again and repeating one failure once per tick.
            finished = true;
            // The run is over, so a later report is no longer its to fail. A record the last test
            // left was taken by the drain at the top of this tick, so the run cannot end green for
            // one. See GrugTestState.testRunActive.
            GrugTestState.testRunActive = false;
            if (!failedTests.isEmpty()) {
                printTestTimes();
                writeTestTimesRecord(failedTests);
                printFailureSummary();
                return;
            }
            // No test failed and every test was either run or skipped, so every one passed.
            // Before announcing the run, because run-loader.sh reads that line as the whole run
            // succeeding and stops watching: anything that goes wrong after it is never looked
            // at, so a failed write would have left the run green with no coverage data behind
            // it. Writing here also makes the line mean what it says, which is that the tests
            // passed and their coverage was recorded. The times go first for the same reason,
            // and before the write because a write that throws is exactly when they are wanted.
            printTestTimes();
            writeTestTimesRecord(Collections.emptySet());
            coverage.runPassed();
            if (!skippedForwarded.isEmpty()) {
                System.out.println(
                        "[GRUG CI] Skipped "
                                + skippedForwarded.size()
                                + " forwarded_ test(s): they run only on a dedicated server"
                                + " that forwards client calls to the player who started the"
                                + " run.");
            }
            System.out.println("[GRUG CI] ALL " + totalCount + " TESTS PASSED");
            return;
        }

        // The room build runs game code that can reach a host function, so it can throw before the
        // test's first tick. It belongs to the test that is starting.
        if (justStarted && failOnHostFunctionException()) return;

        String path = tests.get(nextTestIndex).getKey();

        // On a dedicated server the room build clears the area, and the client learns of the clear
        // from the tick's packets, a tick or more later. The test's first calls go straight to the
        // client thread, and a fixture placed at a position the clear emptied has to reach a client
        // that already dropped the block entity there: when the clear and the fixture land in the
        // same tick, the client's chunk section carries the same block it already held, its block
        // entity is never re-created, and the previous test's saved data is drawn by the frame pass
        // of the next one (#1093). So the room build's tick ends here, and the first call runs no
        // earlier than the next server tick, which gives the client that whole tick to process the
        // clear before the fixture reaches it. The stale-block-entity hold cannot do this on a
        // dedicated server: it asks the client, and the runner on a dedicated server has none, so
        // every adapter keeps the default and 1.20.6's own implementation refuses when it is not
        // the client. A singleplayer world is one copy, so its clear and fixture land in it at once
        // and no tick is needed.
        if (justStarted && dedicatedServer) {
            // The snap moved the player before the room was built, so the client can be told to
            // stand on a block it does not have yet (#3260).
            boxBuilder.sendFloorToClient();
            staleWaitStartNanos = clock.getAsLong();
            roomBuiltThisTick = true;
            return;
        }

        // The room is built, but the client may not have caught up with the clearing that came with
        // it. See holdForStaleBlockEntities.
        if ((justStarted || staleWaitStartNanos >= 0) && holdForStaleBlockEntities(path)) {
            return;
        }

        // Before the test's tick runs, so a marked test's save lands on the tick it names rather
        // than after that tick. See GrugForcedAutosave.
        if (GrugForcedAutosave.isDue(path, currentTick)) {
            System.out.println(
                    "[GRUG CI] Forcing an autosave for " + path + " at tick " + currentTick);
            boxBuilder.requestAutosaveForTest();
        }

        // Before the test's first tick, so every frame and every capture it takes runs with the
        // state the game's own slime renderer leaves on. See GrugForcedNormalization.
        if (currentTick == 0) {
            // Cleared for every test, so the test after a marked one reads the state it has rather
            // than the one the marked test asked for. See TestTickContext.normalization_forced.
            GrugTestState.forcedNormalization = false;
            // Every test starts from a store with no rows, as a fresh save has.
            GrugStore.clearAll();
            GrugAchievements.clearHeld();
            GrugHeard.clear();
            GrugTestState.forcedSneaking = null;
            GrugServerRoots.restart();
            // A skip that is only known once the first tick has been tried (a forwarded_ test on a
            // run that does not forward) settles the force's restore in skipForwarded, so a false
            // answer fails the run rather than outliving it.
            if (GrugForcedNormalization.appliesTo(
                    path,
                    dedicatedServer && !forwardsClientCalls,
                    GrugReference.isReferenceRun())) {
                // Due before the force runs, so a hook that changes a capability before it finds
                // out it could not force is put back too, and a loader that keeps the no-op
                // default restore is asked like every other.
                normalizationRestoreDue = true;
                // The declaration is asked first, and the force is asked whatever it says: the
                // force's answer is what the runner reports and what the marked test reads, and
                // the declaration is what decides whether a false answer is a loader with nothing
                // to force or a hook that stopped working. Asking only on failure would leave the
                // four loaders' true answer on a path a green run never takes (#1144).
                boolean declared = boxBuilder.canForceNormalizationForTest();
                if (boxBuilder.forceNormalizationForTest()) {
                    // The adapter answers what it found, and this check is what the answer alone
                    // cannot give: an adapter that reports applying the state while its enables did
                    // nothing would otherwise leave the marked test green and unproven (#1144).
                    if (!boxBuilder.normalizationEnabledForTest()) {
                        fail(
                                path,
                                "The loader reported forcing normalized normals for a test whose"
                                        + " file name ends with "
                                        + GrugForcedNormalization.MARKER
                                        + ", but the capabilities are off.");
                        return;
                    }
                    GrugTestState.forcedNormalization = true;
                    System.out.println("[GRUG CI] Forcing normalized normals for " + path);
                } else if (declared) {
                    fail(
                            path,
                            "The loader should force normalized normals for a test whose file"
                                    + " name ends with "
                                    + GrugForcedNormalization.MARKER
                                    + ", but it did not apply it.");
                    return;
                }
            }
        }

        GrugTestState.currentTestTick = currentTick;
        GrugTestState.testNotDone = false;
        GrugTestState.currentTestMod = owningMod(path);
        GrugTestState.currentTestPath = path;
        // The engine clears its error flag at the start of every export function call and stops the
        // script at the first error, so the errors this call raises are the only ones that can
        // answer this call's expect_error. Anything an earlier tick left behind goes here rather
        // than standing in for an error this test never produced.
        synchronized (GrugTestState.testRuntimeErrors) {
            GrugTestState.testRuntimeErrors.clear();
        }

        boolean[] completedBox = new boolean[1];
        boolean[] skipped = new boolean[1];
        try {
            callOwned(
                    path,
                    () -> {
                        if (currentTickFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) {
                            completedBox[0] = callFirstTick(path);
                            if (skippedThisTick) {
                                skippedThisTick = false;
                                skipped[0] = true;
                            }
                        } else {
                            completedBox[0] =
                                    ops.callExportFn(currentEntityHandle, currentTickFnId);
                        }
                    });
        } catch (Exception e) {
            // The first failing test aborts the whole run, unless the run keeps going.
            String msg = e.getMessage();
            if (msg != null && msg.startsWith("Broken grug invariant: ")) {
                msg = msg.substring(23);
            } else if (msg == null) {
                msg = e.toString();
            }
            fail(path, msg);
            return;
        }

        // A forwarded test skipped on its first tick: the skip has already ended this test, so the
        // rest of the tick belongs to the test after it.
        if (skipped[0]) {
            return;
        }
        boolean completed = completedBox[0];

        if (!completed) {
            if (GrugTestState.testExpectedError != null) {
                // The script aborted because a host function errored. Accept it only if the message
                // matches what the test asked to see, so a test cannot pass on the wrong error. The
                // message comes from the record the error was written to on this thread, not from
                // the chat queue, so nothing that runs on another thread can take it first.
                String actual;
                synchronized (GrugTestState.testRuntimeErrors) {
                    actual = String.join("\n", GrugTestState.testRuntimeErrors);
                    GrugTestState.testRuntimeErrors.clear();
                }
                // The same message is also waiting for the chat, and a red message about an error
                // this test asked for is noise, so it is not shown. That is all this drain is for,
                // and clearing the chat queue cannot affect the match above. The clear holds the
                // queue's monitor, like every other access, because the client hook drains it
                // under that monitor.
                synchronized (GrugErrors.runtimeErrorQueue) {
                    GrugErrors.runtimeErrorQueue.clear();
                }
                synchronized (GrugErrors.printQueue) {
                    GrugErrors.printQueue.clear();
                }
                if (!actual.contains(GrugTestState.testExpectedError)) {
                    fail(
                            path,
                            "Expected an error containing '"
                                    + GrugTestState.testExpectedError
                                    + "', but got: "
                                    + actual);
                    return;
                }
                // A host function exception the test asked to see is accounted for here, or it
                // would fail the next tick as a leftover. It is reported like any other host
                // function error, which is what expect_error matches.
                GrugErrors.takeHostFunctionException();
                passTest(
                        path,
                        () -> System.out.println("[GRUG CI] PASS " + path + " (expected error)"));
                return;
            }
            // The script aborted partway through: either a host function reported a runtime error
            // (Grug.hostFunctionErrorHappened, which is how the graphics functions refuse an
            // unsupported loader or an out-of-bounds crop) or the script itself errored. Either way
            // it did not run to completion, so it certainly did not pass. The reason has already
            // been logged and queued for chat by GrugErrors.onRuntimeError.
            fail(
                    path,
                    "The test script reported a runtime error and stopped early. "
                            + "See the error above for the reason.");
            return;
        }

        if (GrugTestState.testNotDone) {
            // currentTick is this invocation's tick, so asking for one more means asking for
            // currentTick + 1. Refusing that once it reaches the cap is what bounds a test to
            // the test's budget of tick() calls, which is DEFAULT_MAX_TEST_TICKS unless its init
            // raised it, on ticks 0 through the budget - 1.
            long budget = tickBudget();
            if (currentTick + 1 >= budget) {
                // Deliberately loud: a test that keeps asking for more ticks should hang for the
                // whole budget and then say so, rather than quietly passing or running forever.
                fail(
                        path,
                        "Test exceeded "
                                + budget
                                + " ticks"
                                + budgetExplanation()
                                + " without finishing (did it forget to stop calling"
                                + " ctx.not_done()?)");
                return;
            }
            long elapsed = clock.getAsLong() - GrugTestState.testStartNanos;
            if (elapsed > wallLimitNanos()) {
                // A tick that freezes the world for a client's answer costs far more than a
                // twentieth of a second, so the tick budget alone let one hung test on a
                // dedicated server run for an hour (#2439).
                fail(
                        path,
                        "Test exceeded "
                                + wallLimitNanos() / 1_000_000_000L
                                + " seconds of real time after "
                                + (currentTick + 1)
                                + " ticks, without finishing");
                return;
            }
            currentTick++;
            return;
        }

        // The test stopped asking for ticks, so it's done.
        if (GrugTestState.testExpectedError != null) {
            fail(
                    path,
                    "Test expected an error containing '"
                            + GrugTestState.testExpectedError
                            + "', but it completed without one.");
            return;
        }
        passTest(
                path,
                () -> {
                    System.out.println("[GRUG CI] PASS " + path);
                    synchronized (GrugErrors.printQueue) {
                        GrugErrors.printQueue.add("\u00A7aPASS " + path);
                    }
                });
    }

    /**
     * Ends a test that passed, {@code report} saying so. A forwarding dedicated server first asks
     * the joined client a question and ends the test a server tick later, so it restores its player
     * only once it has handled the client's answers to the test's teleports.
     *
     * <p>Alpha, Beta, 1.2.5 and 1.7.10 confirm a teleport with no id, by its position alone, so a
     * client that was still behind could confirm the restore with a move it made before the test
     * moved it, and the answers to the test's teleports then moved the server's player off the
     * restored place (#3304). The client answers a teleport as it handles it, on the thread that
     * answers the question and on the same connection, so all of them are queued at the server once
     * the question is answered. A client that is gone fails the question instead of leaving the run
     * waiting.
     */
    private void passTest(String path, Runnable report) {
        Runnable end =
                () -> {
                    pendingPass = null;
                    if (restoreForcedNormalizationBeforePass(path)) return;
                    report.run();
                    passedCount++;
                    recordTestTime(path);
                    destroyCurrentEntity();
                    nextTestIndex++;
                    currentTick = 0;
                    endRunOwnershipIfNothingIsLeft();
                };
        if (!dedicatedServer || !forwardsClientCalls) {
            end.run();
            return;
        }
        boxBuilder.awaitClient();
        pendingPass = end;
        roomBuiltThisTick = true;
    }

    /**
     * How many of the runner's ticks the running test may take: its budget of ticks (200, or what
     * its init raised it to) times the speed the game's clock runs at.
     *
     * <p>The budget guards a wait for work that takes real time, such as a packet from the server,
     * a file watcher or a resource reload, so it is a budget of time that happens to be counted in
     * the ticks of a real-time clock. A clock that runs N times faster ticks N times as often in
     * the same seconds, so the same wait needs N times as many ticks, and a budget left unscaled
     * would shrink to a Nth of the time the test was sized for.
     */
    private long tickBudget() {
        return Math.round(GrugTestState.maxTestTicks * appliedGameSpeed);
    }

    /**
     * The real time a test may take: twice what its tick budget takes on a clock running at normal
     * speed, and never less than {@link #MIN_WALL_LIMIT_NANOS}.
     */
    private long wallLimitNanos() {
        return Math.max(MIN_WALL_LIMIT_NANOS, GrugTestState.maxTestTicks * 100_000_000L);
    }

    /** Says how the budget came about when the clock was sped up, and nothing otherwise. */
    private String budgetExplanation() {
        if (appliedGameSpeed <= 1) return "";
        return " ("
                + GrugTestState.maxTestTicks
                + " ticks of real time, at game speed "
                + format(appliedGameSpeed)
                + "x)";
    }

    /**
     * Notes how long the test that just finished took.
     *
     * <p>Wall clock rather than ticks, because the question this answers is how long a run waits. A
     * test's tick count says nothing about that: one that spreads itself over two hundred ticks
     * waiting for a frame is quick, and one that does a single expensive call in a single tick is
     * slow.
     */
    private void recordTestTime(String path) {
        if (GrugTestState.testStartNanos < 0) {
            // The test never started, so it took no time, and must not be timed from the start of
            // whatever test it did not replace.
            return;
        }
        testNanos.put(path, clock.getAsLong() - GrugTestState.testStartNanos);
    }

    /**
     * Prints what every test took, slowest first, because that is the order which says something: a
     * reader looking for the one to fix starts at the top. Whole milliseconds, since nothing below
     * that is worth acting on and the extra digits would only make the column harder to scan.
     *
     * <p>Silent when no test ran, because a heading over no rows is noise.
     */
    private void printTestTimes() {
        List<Map.Entry<String, Long>> slowestFirst = new ArrayList<>(testNanos.entrySet());
        if (slowestFirst.isEmpty()) {
            // A heading over no rows, on a run that found no tests to run, says nothing.
            return;
        }
        slowestFirst.sort((first, second) -> Long.compare(second.getValue(), first.getValue()));

        long totalNanos = 0;
        int width = 1;
        for (Map.Entry<String, Long> entry : slowestFirst) {
            totalNanos += entry.getValue();
            width = Math.max(width, Long.toString(millis(entry.getValue())).length());
        }

        System.out.println(
                "[GRUG CI] Test times, slowest first ("
                        + slowestFirst.size()
                        + " tests, "
                        + millis(totalNanos)
                        + "ms total):");
        for (Map.Entry<String, Long> entry : slowestFirst) {
            System.out.println(
                    "[GRUG CI] "
                            + String.format(
                                    Locale.ROOT,
                                    "%" + width + "dms  %s",
                                    millis(entry.getValue()),
                                    entry.getKey()));
        }
    }

    /** Whole milliseconds, which is the resolution the printed times are stated at. */
    private static long millis(long nanos) {
        return nanos / 1_000_000L;
    }

    /** The environment variable that points a run at its test order record. */
    static final String TEST_TIMES_FILE_ENV_VAR = "GRUG_CI_TEST_TIMES_FILE";

    /** The property equivalent, so a test can point the runner at a record of its own. */
    static final String TEST_TIMES_FILE_PROPERTY = "grug.test.times.file";

    /**
     * Where the run reads and writes its test order record, or null when there is nowhere: no
     * variable or property for the run, and always a reference run, which loads the harness rather
     * than the port, so its record would be of the harness's tests and drop every one of the
     * port's.
     */
    static Path testTimesFile() {
        if (GrugReference.isReferenceRun()) {
            return null;
        }
        String value =
                System.getProperty(
                        TEST_TIMES_FILE_PROPERTY, System.getenv(TEST_TIMES_FILE_ENV_VAR));
        if (value == null || value.isEmpty()) {
            return null;
        }
        return Paths.get(value);
    }

    /**
     * Runs the tests in the order the record says: the ones it names as failed first, then the
     * rest, both slowest first, and says so in the log and in the chat, so a run's order is
     * explained where the run is read. An empty record holds nothing to order by, so the run keeps
     * the name order it found and does not claim the record for it.
     */
    private void orderTestsByRecord() {
        if (record.failed.isEmpty() && record.times.isEmpty()) {
            return;
        }
        List<String> current = new ArrayList<>(tests.size());
        for (Map.Entry<String, Long> entry : tests) {
            current.add(entry.getKey());
        }
        List<String> order = GrugTestOrder.orderTests(record.times, record.failed, current);
        Map<String, Integer> position = new HashMap<>();
        for (int i = 0; i < order.size(); i++) {
            position.put(order.get(i), i);
        }
        tests.sort(Comparator.comparingInt(entry -> position.get(entry.getKey())));

        int failedNow = 0;
        for (String test : record.failed) {
            if (position.containsKey(test)) {
                failedNow++;
            }
        }
        String orderMsg;
        if (failedNow == 0) {
            orderMsg = "Test order: slowest first, from " + testTimesFile;
        } else {
            orderMsg =
                    "Test order: "
                            + failedNow
                            + " previously failed "
                            + (failedNow == 1 ? "test" : "tests")
                            + " first, then slowest first, from "
                            + testTimesFile;
        }
        System.out.println("[GRUG CI] " + orderMsg);
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.add(orderMsg);
        }
    }

    /**
     * The times the record the run writes back holds: this run's measurement for a test it ran, and
     * the record it read for a test it did not reach, so a run of a subset of the mods never throws
     * the other mods' times away. A test the loader no longer has is in neither, so it is dropped.
     */
    private Map<String, Long> mergedTimes() {
        Map<String, Long> times = new LinkedHashMap<>();
        for (String test : loadedTests) {
            Long fresh = testNanos.get(test);
            if (fresh != null) {
                times.put(test, fresh);
            } else if (record != null) {
                Long old = record.times.get(test);
                if (old != null) {
                    times.put(test, old);
                }
            }
        }
        return times;
    }

    /**
     * Writes the record the run hands to the next one: the times it measured, and the test it
     * failed, if one did. Written when the run ends, on a pass and on a failure alike, and never on
     * a run the game never let finish, so a timeout or a crash leaves the record it found.
     */
    private void writeTestTimesRecord(Set<String> failed) {
        if (testTimesFile == null) {
            return;
        }
        JsonObject json = new JsonObject();
        JsonArray failedArray = new JsonArray();
        for (String test : failed) {
            failedArray.add(test);
        }
        json.add("failed", failedArray);
        JsonObject times = new JsonObject();
        for (Map.Entry<String, Long> entry : mergedTimes().entrySet()) {
            times.addProperty(entry.getKey(), entry.getValue());
        }
        json.add("times", times);
        try {
            Files.write(testTimesFile, GSON.toJson(json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.out.println(
                    "[GRUG CI] The updated test order record could not be written to "
                            + testTimesFile
                            + ": "
                            + e);
        }
    }

    /**
     * The mod directory holding {@code path}, which is the first segment of a test path like {@code
     * buildcraft/code/x-Test.grug}.
     *
     * <p>It is the owning mod rather than whichever mod a screenshot renders, so a test in one mod
     * that screenshots another's block is still judged by its own author's claim of being exact.
     */
    @GrugGenerated("malformed test path: the engine only reports <mod>/code/<file>-Test.grug")
    private static String owningMod(String path) {
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }

    /**
     * Holds the next test back for the loader's reload, saying so once per wait, and fails the run
     * if the reload outlasts {@link #RELOAD_DEADLINE_NANOS}.
     */
    private void holdForReload() {
        String path = tests.get(nextTestIndex).getKey();
        long now = clock.getAsLong();
        if (reloadWaitStartNanos < 0) {
            reloadWaitStartNanos = now;
            System.out.println(
                    "[GRUG CI] Waiting for the loader's resource reload to finish before starting "
                            + path);
        } else if (now - reloadWaitStartNanos > RELOAD_DEADLINE_NANOS) {
            // Not a test's failure: every test after this one would wait the same way.
            failRun(
                    path,
                    "The loader's resource reload never finished: it was still reported after "
                            + (RELOAD_DEADLINE_NANOS / 1_000_000_000L)
                            + " seconds, so this test was not started.");
        }
    }

    /**
     * The test that owns a failure at a pass boundary, or null when the selection left no test to
     * name, as a mod with no tests does. See #2145.
     */
    private String lastTestPathOrNull() {
        return tests.isEmpty() ? null : tests.get(tests.size() - 1).getKey();
    }

    /**
     * Holds the next pass while the loader leaves the world and enters it again, saying so once per
     * wait, and fails the run if the new world never arrives inside {@link #RELOAD_DEADLINE_NANOS}
     * while the runner is still being ticked.
     *
     * <p>The failure is attributed to the pass's last test, because the boundary between two passes
     * has no test of its own and a run that stopped here must name the work it stopped after. A
     * loader that has no player to tick the runner with while the reload runs reports those ticks
     * through {@link #checkLevelReloadDeadline} instead, so a world that never comes back fails the
     * run here rather than at the job's own run timeout. See #2145.
     */
    private void holdForLevelReload() {
        long now = clock.getAsLong();
        if (levelReloadWaitStartNanos < 0) {
            levelReloadWaitStartNanos = now;
            System.out.println("[GRUG CI] Waiting for the world to come back before the next pass");
        } else if (now - levelReloadWaitStartNanos > RELOAD_DEADLINE_NANOS) {
            levelReloadWaitStartNanos = -1;
            failRun(
                    lastTestPathOrNull(),
                    "The world reload before the next pass never finished: the loader still had no"
                            + " ready world after "
                            + (RELOAD_DEADLINE_NANOS / 1_000_000_000L)
                            + " seconds, so the next pass was not started.");
        }
    }

    /**
     * Checks the reload's deadline on a tick that has no player, which is the state a requested
     * world reload leaves the client in until the new world is ready. A loader cannot advance the
     * runner then, because a tick with no player is not a test's tick, so without this call the
     * deadline never fires and only the job's run timeout ends a reload that never comes back. A
     * no-op when no reload is pending or the run has already ended, so a loader may call it on
     * every playerless tick: the deadline failure ends the run, and a later tick of the same paused
     * world must not print the failure again. See #2145.
     */
    public void checkLevelReloadDeadline() {
        if (finished) {
            return;
        }
        if (boxBuilder.levelReloadPending()) {
            holdForLevelReload();
        }
    }

    /**
     * Holds the test back, after its room is built and before its first tick, while the client
     * still holds a block entity the room build cleared, and answers whether it did.
     *
     * <p>The room build clears the area on the server, and the client learns of it from packets
     * that reach it a tick or more later, while the test's first calls go straight to the client
     * thread. A rebuild of a section the client still has the old block entities in draws them on a
     * chunk worker thread, and that draw enters the VM in the middle of whichever call the test has
     * suspended on the client thread. The engine's error flag is not per call, so a draw that
     * reports an err stops the test's own call, and the run fails a test for an err that is an
     * earlier test's. Waiting until the client has dropped them means a rebuild can no longer draw
     * them. See #583.
     */
    private boolean holdForStaleBlockEntities(String path) {
        if (!boxBuilder.staleBlockEntitiesRemain()) {
            staleWaitStartNanos = -1;
            staleWaitReported = false;
            return false;
        }
        long now = clock.getAsLong();
        if (staleWaitStartNanos < 0) {
            staleWaitStartNanos = now;
        } else if (now - staleWaitStartNanos > STALE_BLOCK_ENTITY_DEADLINE_NANOS) {
            staleWaitStartNanos = -1;
            staleWaitReported = false;
            fail(
                    path,
                    "The client still held a block entity of an earlier test after "
                            + (STALE_BLOCK_ENTITY_DEADLINE_NANOS / 1_000_000_000L)
                            + " seconds, so this test was not started.");
        } else if (!staleWaitReported
                && now - staleWaitStartNanos > STALE_BLOCK_ENTITY_REPORT_AFTER_NANOS) {
            // Not on the first tick, which every test takes: a loader may need one tick to find
            // out.
            staleWaitReported = true;
            System.out.println(
                    "[GRUG CI] Waiting for the client to drop the last test's block entities"
                            + " before the first tick of "
                            + path);
        }
        return true;
    }

    /** Starts the next pending test, or returns false if there are none left. */
    private boolean startNextTest() {
        if (nextTestIndex >= tests.size()) {
            return false;
        }

        Map.Entry<String, Long> entry = tests.get(nextTestIndex);
        String path = entry.getKey();

        // Skipped on an earlier pass of a repeat: whether a run forwards does not change between
        // passes.
        if (skippedForwarded.contains(path)) {
            nextTestIndex++;
            return startNextTest();
        }

        // Before anything the test does, so the test's entity and init land in its own segment of
        // the coverage: the previous test's (or the boot's) segment is cut here, one segment per
        // test, so a later run can carry over the coverage of the tests it does not rerun (#786).
        coverage.testStarting(path);

        // Started before the entity exists, so the time includes the setup a test needs rather than
        // reporting only the part after it, which would make the cheapest test look free.
        GrugTestState.testStartNanos = clock.getAsLong();

        System.out.println("[GRUG CI] Executing test: " + path);

        // Before the entity exists, so a problem the test's member scope reports is that test's own
        // and is not reported again by its init. A repeated suite runs the same test again in one
        // process, and the second sample has to report its own unknown option rather than be
        // silenced by the first sample's report (#2337, #2366).
        GrugConfig.forgetReportedProblems();

        // Before the entity exists, so the test's member scope starts with a root list of its own
        // and nothing an earlier test created is still rooted while this one runs. A test's
        // entities then last until it ends. See #883.
        GrugEntities.beginTestEntities();

        try {
            // The test entity's member scope is the mod's own script, so a host entry that needs
            // the running mod, such as String.translate, reads the test's mod there too.
            callOwned(path, () -> currentEntityHandle = ops.createEntity(entry.getValue()));
            if (currentEntityHandle == 0) {
                throw new RuntimeException("Failed to create an entity for the test.");
            }

            currentTickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
            tickFnId = ops.getExportFnId("Test", "tick");
            if (tickFnId == Grug.INVALID_GRUG_EXPORT_FN_ID) {
                throw new RuntimeException("Test entity missing a tick export function.");
            }
        } catch (Exception e) {
            String msg = e.getMessage();
            fail(path, msg != null ? msg : e.toString());
            return false;
        }

        currentTick = 0;
        // Also cleared in destroyCurrentEntity. Doing both ends means a run that was restarted or
        // aborted cannot inherit an expectation, an override or a captured origin from a previous
        // one.
        GrugTestState.testExpectedError = null;
        GrugTestState.testOrigin = null;
        GrugTestState.movedEye = null;
        GrugTestState.maxTestTicks = DEFAULT_MAX_TEST_TICKS;
        GrugTemporaryBlocks.forget();
        // A number a mod reported for a test is that test's, so this one starts with none and a
        // read of one cannot answer with what an earlier test's world pass published (#1957).
        GrugReportedNumbers.clear();
        GrugSettleReport.reset();
        // The point the last test parked the cursor at belongs to that test, so this one's frames
        // park in the window's corner until it asks for a point of its own.
        GrugRunWindow.forgetParkPoint();

        boxBuilder.resetPlayerInventory();
        // With the hotbar, the health a test can take from the player goes back too: the hearts are
        // part of the HUD a capture draws, and a client that owns its own player keeps the health a
        // test left it with (#1831).
        boxBuilder.resetPlayerHealth();
        // Every pass and every test, so a toast the game queued since the last one is dropped too.
        // See #1576.
        boxBuilder.markAchievementsEarned();
        // After the inventory reset, so a give the client sent as the previous test ended cannot
        // land in the fresh inventory and the test that starts here reads its own starting state.
        // See #1144.
        boxBuilder.forgetQueuedGivesForTest();
        // After that reset, which also ends the teleport tolerance the previous test's restore
        // left, so the snap arms after it and its own arm is open when the joined client echoes the
        // snap (#2395). Before the init, the room and the first get_origin answer, so the player is
        // already at the centre of their block with a level view when any of them looks. See #609.
        boxBuilder.snapPlayer();
        // A press the previous test queued but the game never delivered would land in this test's
        // first tick, which then sees a key it never pressed. See #1926.
        boxBuilder.forgetQueuedGameKeysForTest();
        // Shift a test held for its screen presses is let up with the test.
        net.grug.minecraft.gui.GrugShiftKey.heldByTest = false;
        // A line the previous test printed, or an error it raised, is still drawn while its
        // background fades over 200 ticks, and the alpha on the capture's frame decides those
        // pixels, so the frame rate moves them between runs. See #1940.
        boxBuilder.clearChatForTest();

        // Before the first tick, so the budget it sets is the one the whole test runs under.
        long initFnId = ops.getExportFnId("Test", "init");
        if (initFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            int errorsBefore = GrugTestState.runtimeErrorCount;
            callOwned(path, () -> ops.callInitFn(currentEntityHandle, initFnId));
            if (GrugTestState.runtimeErrorCount != errorsBefore) {
                fail(
                        path,
                        "The test's init reported a runtime error and stopped early. "
                                + "See the error above for the reason.");
                return false;
            }
        }

        // Before the test's first tick, so a fixture it places at tick 0 lands inside the room. A
        // test whose fixture reaches further than the default room calls
        // TestTickContext.set_box_radius at the
        // top of its setup, which rebuilds the room at the radius it asks for.
        boxBuilder.build(GrugTestBox.DEFAULT_RADIUS);

        // After the room, whose frames are drawn, so the client draws nothing more until this test
        // asks for a frame with a capture or a settle wait. A test that never asks runs on its
        // ticks alone. See GrugFrameRequest and #760.
        GrugFrameRequest.beginTest();

        // After the room, so the setup that every test shares runs in real time, and before the
        // first tick, so the whole wait the test asked to speed up is sped up.
        applyGameSpeed(path);

        // The room is built and the clock is the test's, and its first tick is the one that comes
        // next: raised here, so a loader that stamped the runner ticks it queued while the room was
        // built drops them rather than running them as this test's first ticks. See #717.
        startedTests++;
        return true;
    }

    /** Whether a test is a {@code forwarded_} one, by its file name. */
    static boolean isForwarded(String path) {
        return path.substring(path.lastIndexOf('/') + 1).startsWith(FORWARDED_PREFIX);
    }

    /**
     * Whether a {@code forwarded_} test runs: only on a dedicated server whose loader forwards a
     * client-only call to the joined client of the player who started the run. Anywhere else it is
     * skipped, because its calls have no client to go to, or (in a client's own run) because its
     * fault-injection tests would fail without the fault.
     */
    static boolean runsForwardedTests(boolean dedicatedServer, boolean forwardsClientCalls) {
        return dedicatedServer && forwardsClientCalls;
    }

    /** Set by {@link #callFirstTick} when it skipped the test, so tick() returns. */
    private boolean skippedThisTick = false;

    /**
     * Runs one call into {@code path}'s test script with that script's mod marked as running, all
     * inside the state lock.
     *
     * <p>{@link GrugScriptDispatch} is process-global, so the mark and the call have to be in the
     * same locked section: a render thread entering the state between a mark set before the lock
     * and the call itself would run with this test's mod, and this test's next call could then
     * start after that thread cleared it again. The lock is reentrant, so the native entry the call
     * makes nests inside this one, and {@link GrugEntities#runLocked} is the same helper a loader
     * uses for the same order.
     */
    private void callOwned(String path, Runnable call) {
        GrugEntities.runLocked(
                () -> {
                    String previousMod = GrugScriptDispatch.begin(owningMod(path));
                    try {
                        call.run();
                    } finally {
                        GrugScriptDispatch.end(previousMod);
                    }
                });
    }

    /**
     * Makes a test's first tick call. A {@code forwarded_} test is skipped unless this run is a
     * dedicated server that forwards client calls: its fault-injection tests expect an error that
     * only a joined client with the fault set can raise, so a client's own run would fail them.
     */
    private boolean callFirstTick(String path) {
        if (isForwarded(path) && !runsForwardedTests(dedicatedServer, forwardsClientCalls)) {
            skippedForwarded.add(path);
            skipForwarded(path);
            skippedThisTick = true;
            return false;
        }
        currentTickFnId = tickFnId;
        return ops.callExportFn(currentEntityHandle, tickFnId);
    }

    /**
     * Drops the running test without finishing it, takes it out of the total the run reports, and
     * leaves the next one to start. Its entity is destroyed as after any test.
     *
     * <p>A skip is often decided after this test's first tick was tried, which is after a marked
     * test's force ran, so the restore that force owes is asked here first and a false answer fails
     * the run for this test: a skip that stayed green would leave the client's capabilities on for
     * the tests after it, where the pass path fails the test for the same answer. The failure's own
     * {@link #destroyCurrentEntity} then finds the restore already settled and does not ask again
     * (#1040).
     */
    private void skipForwarded(String path) {
        String failure = restoreForcedNormalization();
        if (failure != null) {
            fail(path, failure);
            return;
        }
        totalCount--;
        destroyCurrentEntity();
        nextTestIndex++;
        currentTick = 0;
        endRunOwnershipIfNothingIsLeft();
    }

    /**
     * Ends the run's ownership of host function error reports when the test that just ended was the
     * last one it had left, because the run finishes on its next tick: a report that arrives in
     * between is then reported to the log and chat rather than left in the record for a later run's
     * first test to inherit.
     *
     * <p>A record the test left while it was running is still taken by the drain at the top of the
     * tick that ends the run, whatever the flag says, so the run cannot end green for one. See
     * GrugTestState.testRunActive.
     */
    private void endRunOwnershipIfNothingIsLeft() {
        if (nextTestIndex >= tests.size()) {
            GrugTestState.testRunActive = false;
        }
    }

    /**
     * Runs the game's clock at the fastest speed the loader runs at, unless {@code
     * GRUG_CI_MAX_GAME_SPEED} lowers it, and says so in the log. Every test runs this way: there is
     * no opt-in and no opt-out, because a test waits for a condition and so is right at any speed,
     * and one that was not has to be fixed.
     *
     * <p>A loader that cannot speed up its clock reports 1 and the test runs at 1x without a line,
     * since that is how the game runs anyway. A clock capped to real time by {@code
     * GRUG_CI_MAX_GAME_SPEED} is likewise left alone.
     */
    private void applyGameSpeed(String path) {
        double speed = Math.min(boxBuilder.maxGameSpeed(), maxGameSpeed);
        if (speed <= 1) return;
        boolean applied = boxBuilder.setGameSpeed(speed);
        if (applied) appliedGameSpeed = speed;
        // Said once for the run, since every test gets the same answer, and again for a test that
        // gets a different one.
        if (!Boolean.valueOf(applied).equals(lastGameSpeedAnswer)) {
            lastGameSpeedAnswer = applied;
            System.out.println(
                    applied
                            ? "[GRUG CI] Game speed " + format(speed) + "x from " + path
                            : "[GRUG CI] "
                                    + path
                                    + " could not be run at game speed "
                                    + format(speed)
                                    + "x, so it runs at 1x");
        }
    }

    /** Puts the game's clock back to real time if this test sped it up. */
    private void restoreGameSpeed() {
        if (appliedGameSpeed <= 1) return;
        // Cleared first, so a loader that throws while restoring is not asked again by the cleanup
        // of the failure that follows.
        appliedGameSpeed = 1;
        boxBuilder.setGameSpeed(1);
    }

    /**
     * Lets the loader put the normalizing capabilities back to the state the force found, if this
     * test asked it to force them, so the next test's world and captures are shaded with the state
     * the game itself leaves. Answers the failure message when the loader says the state it left
     * does not match what the force found, and null otherwise. See {@link GrugForcedNormalization}.
     */
    private String restoreForcedNormalization() {
        if (!normalizationRestoreDue) return null;
        normalizationRestoreDue = false;
        if (boxBuilder.restoreNormalizationAfterTest()) return null;
        normalizationStuck = true;
        return "The loader's restore of the normalizing state for a test whose file name ends with "
                + GrugForcedNormalization.MARKER
                + " did not put the client's capabilities back to what the force found.";
    }

    /**
     * Says that a restore made while cleaning up failed, in the log and in chat, where no test
     * failure carries the message. Does nothing for a null {@code failure}.
     */
    private static void reportFailedRestore(String failure) {
        if (failure == null) return;
        System.out.println("[GRUG CI] " + failure);
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.add(failure);
        }
    }

    /**
     * Puts back a marked test's forced state before the test is announced as passed, and reports
     * the test as failed when the loader answered that it could not. Doing it before the PASS line
     * keeps the log honest: a test whose cleanup did not take is a failure, not a pass followed by
     * a failure for the same test.
     */
    private boolean restoreForcedNormalizationBeforePass(String path) {
        String failure = restoreForcedNormalization();
        if (failure == null) return false;
        fail(path, failure);
        return true;
    }

    /** A whole number without its decimal point, which is what every speed that gets here is. */
    private static String format(double speed) {
        return Long.toString((long) speed);
    }

    /**
     * Reports a test's failure. It aborts the whole run, unless the run keeps going, where the test
     * is cleaned up after and the next one starts. A failure no test owns always aborts, and so
     * does one that leaves the forced normalization on.
     */
    private void fail(String path, String msg) {
        if (keepGoing && path != null && !normalizationStuck) {
            failAndKeepGoing(path, msg);
        } else {
            failRun(path, msg);
        }
    }

    /** Whether {@code path} is the test that is running or starting, not one that already ended. */
    private boolean isCurrentTest(String path) {
        return nextTestIndex < tests.size() && tests.get(nextTestIndex).getKey().equals(path);
    }

    /**
     * Reports a test's failure and leaves the run to go on. A report against a test that has
     * already ended, such as a fixture it left that throws later, fails that test without touching
     * the one that is running.
     */
    private void failAndKeepGoing(String path, String msg) {
        boolean current = isCurrentTest(path);
        boolean first = failedTests.add(path);
        runFailed = true;
        String pending = takeRunReport();
        // A fixture that throws every frame would otherwise repeat its report every tick.
        if (!current && !first) return;
        // "FAILED" rather than "FAIL ", which is what the CI scripts stop watching a run at.
        System.out.println("[GRUG CI] TEST FAILED " + path);
        System.out.println("[GRUG CI] " + msg);
        if (pending != null) System.out.println("[GRUG CI] " + pending);
        // Nothing of the failure is left for the chat: a line drawn after the next test cleared the
        // chat would be in its captures. The summary at the end says it all.
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.clear();
        }
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        if (!current) return;

        recordTestTime(path);
        destroyCurrentEntity();
        if (normalizationStuck) {
            finishFailedRun();
            return;
        }
        nextTestIndex++;
        currentTick = 0;
        staleWaitStartNanos = -1;
        staleWaitReported = false;
        // The failed test may have left a screen open, so the next tick closes it, as before the
        // run's first test.
        screenClosedForRun = false;
        endRunOwnershipIfNothingIsLeft();
    }

    /** The line that fails a run that kept going, naming every test that failed. */
    private void printFailureSummary() {
        String summary =
                "FAIL "
                        + failedTests.size()
                        + " of "
                        + totalCount
                        + " tests failed: "
                        + String.join(", ", failedTests);
        System.out.println("[GRUG CI] " + summary);
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.add(summary);
        }
    }

    /** Reports a failure, aborts the whole run, and cleans up. */
    private void failRun(String path, String msg) {
        // The client hook drains this queue under its monitor, so the pending messages are read
        // and cleared under the same monitor: a concurrent poll could otherwise invalidate the
        // iteration, and a message queued in the tick the test failed in would be lost.
        synchronized (GrugErrors.printQueue) {
            for (String line : GrugErrors.printQueue) {
                System.out.println("[GRUG CI] pending: " + line);
            }
            GrugErrors.printQueue.clear();
        }

        // A null path is a failure no test owns, which says so rather than naming one that did
        // not do it. A host function exception before the first test starts arrives that way.
        String failed = path == null ? "a host function outside every test" : path;
        System.out.println("[GRUG CI] FAIL " + failed);
        System.out.println("[GRUG CI] " + msg);

        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.add("FAIL " + failed);
            GrugErrors.runtimeErrorQueue.add(msg);
        }

        // The failure has its own message, and a record still waiting belongs to it: the run ends
        // here, so the tick that would have taken the record never runs, and dropping it would
        // leave the host function that reported before this failure unnamed (#1134).
        String pending = takeRunReport();
        if (pending != null) {
            System.out.println("[GRUG CI] " + pending);
            synchronized (GrugErrors.runtimeErrorQueue) {
                GrugErrors.runtimeErrorQueue.add(pending);
            }
        }

        // Before destroyCurrentEntity, which puts the test's start back where it belongs, so the
        // test that failed is timed on the run it failed, and the next one starts there.
        if (path != null) recordTestTime(path);
        destroyCurrentEntity();
        if (path != null) failedTests.add(path);
        finishFailedRun();
    }

    /** Ends a run that failed, once the test that ended it is cleaned up after. */
    private void finishFailedRun() {
        finished = true;
        runFailed = true;
        // The run is over, so a later report is no longer its to fail. See
        // GrugTestState.testRunActive.
        GrugTestState.testRunActive = false;
        writeTestTimesRecord(failedTests);
        // More than this failure only in a run that kept going, whose earlier ones are named again.
        if (keepGoing && !failedTests.isEmpty()) printFailureSummary();
    }

    /**
     * Fails the run for a host function exception no test call has dealt with, naming the test that
     * owns it, and answers whether that ended the running test or the run, so this tick has nothing
     * left to do. In a run that keeps going, a report against a test that already ended does not.
     *
     * <p>A test whose own call threw is failed by the abort of that call, which discards the record
     * on the way, so this sees only what arrived with no call to abort.
     */
    private boolean failOnHostFunctionException() {
        String message = takeRunReport();
        if (message == null) return false;
        String owner = hostFunctionExceptionOwner();
        boolean endsSomething = !keepGoing || owner == null || isCurrentTest(owner);
        fail(owner, message);
        return endsSomething;
    }

    /** Takes what a host function or, in a run that keeps going, a mod tree defect left. */
    private static String takeRunReport() {
        String exception = GrugErrors.takeHostFunctionException();
        String defect = GrugModTreeDefect.takePendingForRun();
        return exception != null ? exception : defect;
    }

    /**
     * The test a host function exception belongs to, or null before the first test has run: the one
     * that is running, else the one that just ended, because the fixtures it left are what the game
     * ticks between two of its calls.
     *
     * <p>The room build of a test that is starting happens after that test's entity has been
     * created, so a report from it belongs to the starting test, not the one that just ended.
     *
     * <p>A record made on another thread, such as a client thread reporting while the server's call
     * waits on it, belongs to the test that is running, because that is the test whose call is
     * suspended. That is the owner the native fold gave such a report before #1134, and the record
     * carries no thread of its own to name a different one.
     */
    private String hostFunctionExceptionOwner() {
        // A running test is always the one nextTestIndex names, and the index never passes the
        // last test, so neither needs a range check.
        if (currentEntityHandle != 0) {
            return tests.get(nextTestIndex).getKey();
        }
        if (nextTestIndex > 0) {
            return tests.get(nextTestIndex - 1).getKey();
        }
        return null;
    }

    private void destroyCurrentEntity() {
        // The test is over, so the host entities its member scope created are released with it,
        // whether it passed, failed or aborted. See #883.
        GrugEntities.endTestEntities();
        // Cleared here rather than when the next test starts, so a ctx.expect_error expectation
        // cannot outlive the test that asked for it even when that test failed partway through. A
        // leftover expectation would keep
        // GrugErrors.onRuntimeError recording errors for a test that is no longer running. The
        // captured origin is cleared for the same reason: the next test has to capture its own.
        GrugTestState.testExpectedError = null;
        GrugTestState.testOrigin = null;
        GrugTestState.movedEye = null;
        GrugTestState.maxTestTicks = DEFAULT_MAX_TEST_TICKS;
        // The test that parked the cursor at a point is over, so the frames between tests park in
        // the corner again and a later capture cannot inherit this test's hover.
        GrugRunWindow.forgetParkPoint();
        // The test's start goes back to "no test has started" with the rest, so a test that is not
        // started, such as the one a reload deadline fails, is not timed from this test's start.
        GrugTestState.testStartNanos = -1;
        // The test is over, so frames draw again until the next test's room is built, whether it
        // passed, failed or aborted. That also puts drawing back after the last test, so a client
        // that outlives a run is the client the run found. See GrugFrameRequest.
        GrugFrameRequest.endTest();
        pendingPass = null;
        // Whether the test passed, expected its error or failed, because a clock left fast would
        // run the next test's room and any capture it takes at a speed it never asked for.
        restoreGameSpeed();
        // A position a test made unloaded is that test's switch, so it goes with the test whether
        // it passed, failed or aborted: one left on would hide a block entity from every later
        // test and pin its level (GrugUnloadedBlockEntities).
        GrugUnloadedBlockEntities.clear();
        // The same for the normalizing state one marked test asked for, so a capture another test
        // takes is not shaded with a state that test never asked for.
        reportFailedRestore(restoreForcedNormalization());
        if (currentEntityHandle != 0) {
            // In the tick the test ends, whether it passed, expected its error or failed, so the
            // last items it dropped are gone before any gap can let the player pick them up. The
            // room build sweeps again when the next test starts, because clearing the area drops
            // items of its own. See #323.
            boxBuilder.sweepItems();
            ops.destroyEntity(currentEntityHandle);
            currentEntityHandle = 0;
            currentTickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
        }
        // Every test ending passes through here, whether it passed, failed, or aborted on a host
        // function error, so the player a test moved is put back without the test having to ask.
        // The runner snapped the player to their block centre at the start of the test, so this
        // undoes that for the next one, and a test that fails partway through no longer leaves the
        // player moved. The snapshot also holds the dimension, so a test that ended in another
        // dimension is travelled back through the loader's own path before the position is put
        // back (#2302). See #393, #408 and #609.
        boxBuilder.restorePlayer();
        // After the player, whose restore travels back to the dimension these were placed in.
        GrugTemporaryBlocks.restore();
    }

    /**
     * Whether the last {@link #tick} ended its server tick's work: it built the next test's room
     * and returned without making the test's first call, or waited for the joined client before
     * ending a test. A server loop that runs the runner several times per server tick stops once
     * this answers true, so what follows lands on a later server tick.
     */
    public boolean roomBuiltThisTick() {
        return roomBuiltThisTick;
    }

    /** True once the run has stopped for any reason: every test passed, or one failed. */
    public boolean isFinished() {
        return finished;
    }

    /**
     * Ends a run whose world goes away before its tests finish, such as a local run on a client
     * that quits to the title screen (#1276).
     *
     * <p>Nothing of a finished run happens here: no test is failed or passed, no times are written
     * and nothing in the world is touched, because the world it was built in is gone. What it does
     * is stop the run from owning anything a live run owns, such as the fast game clock and the
     * blocks it would put back, so a host function error that arrives afterwards is reported to the
     * log and chat instead of being recorded for a run that will never tick again and left for the
     * next run's first test to inherit. See {@link GrugTestState#testRunActive}.
     */
    public void abandon() {
        finished = true;
        pendingPass = null;
        GrugTestState.testRunActive = false;
        GrugEntities.endTestEntities();
        if (currentEntityHandle != 0) {
            ops.destroyEntity(currentEntityHandle);
            currentEntityHandle = 0;
            currentTickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
        }
        // The next world's player is not held at the pose of a room that is gone.
        GrugTestPlayerPin.release();
        GrugTestState.testExpectedError = null;
        GrugTestState.testOrigin = null;
        GrugTestState.movedEye = null;
        GrugTestState.maxTestTicks = DEFAULT_MAX_TEST_TICKS;
        GrugTestState.testStartNanos = -1;
        GrugRunWindow.forgetParkPoint();
        GrugFrameRequest.endTest();
        restoreGameSpeed();
        reportFailedRestore(restoreForcedNormalization());
        // A report nothing has taken yet is this run's, and left there the next run in the same
        // game would fail on it.
        String pending = takeRunReport();
        if (pending != null) System.out.println("[GRUG CI] " + pending);
        GrugUnloadedBlockEntities.clear();
        GrugTemporaryBlocks.forget();
    }

    /**
     * Abandons a run that drives the client's own game once that game has no world, which is what
     * quitting to the title screen leaves (#3235), and answers whether it did. A reload the runner
     * asked for takes the world away on purpose, so it keeps the run. A loader calls this on every
     * tick of its run and then ends the run the way it ends a finished one.
     */
    public boolean abandonOnLostWorld(boolean worldPresent) {
        if (finished || worldPresent || boxBuilder.levelReloadPending()) return false;
        System.out.println("[GRUG CI] The world is gone, so the run is abandoned");
        abandon();
        return true;
    }

    /**
     * Whether the run finished with every test passed, which a dedicated server's process turns
     * into its exit status (#1021).
     */
    public boolean isPassed() {
        return finished && !runFailed && passedCount == totalCount;
    }
}
