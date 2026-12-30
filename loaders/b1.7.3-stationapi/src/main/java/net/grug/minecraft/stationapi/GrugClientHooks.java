package net.grug.minecraft.stationapi;

import net.grug.minecraft.core.GrugChat;
import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugDrawOrder;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugMetadata;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.stationapi.client.GrugModelRenderer;
import net.grug.minecraft.stationapi.client.GrugOverlayHost;
import net.grug.minecraft.stationapi.events.init.ClientInitListener;
import net.grug.minecraft.stationapi.events.init.InitListener;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.option.KeyBinding;
import net.modificationstation.stationapi.api.client.resource.ReloadableAssetsManager;
import net.modificationstation.stationapi.api.resource.ResourceReload;
import net.modificationstation.stationapi.api.tick.TickScheduler;
import net.modificationstation.stationapi.api.util.Util;
import net.modificationstation.stationapi.impl.client.resource.AssetsReloaderImpl;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Minecraft client's per-tick behavior, driven from the {@code MinecraftMixin} injection.
 *
 * <p>This lives in {@code net.grug.*} because Mixin never defines a mixin class: it copies the
 * mixin's methods into the target, so JaCoCo can neither instrument the mixin class nor attribute
 * its probes. Keeping the logic here makes it measurable. The mixin forwards to this class and
 * implements {@link GrugClientAccess} for the few members that are private or version-specific.
 *
 * <p>Only the StationAPI-specific glue is measured-out here: which LWJGL, AWT, GL and StationAPI
 * calls do a resize or a chat line, and how a key poll reads. The save/force/restore transitions
 * behind the R and M keys live in core's {@link GrugRunWindow}, which core's JUnit tests measure.
 */
public class GrugClientHooks {

    /** One binding a mod declared, with the key the game registered for it. */
    public static final class DeclaredBinding {
        public final String mod;
        public final String id;
        public final String label;
        public final KeyBinding binding;

        public DeclaredBinding(String mod, String id, String label, KeyBinding binding) {
            this.mod = mod;
            this.id = id;
            this.label = label;
            this.binding = binding;
        }

        /** The name the game saves this binding's key under. */
        public String savedName() {
            return GrugMetadata.savedName(mod, id);
        }
    }

    private static final List<DeclaredBinding> declaredBindings = new ArrayList<>();

    /** The declared bindings this loader registered, one per binding a mounted mod declares. */
    public static List<DeclaredBinding> declaredBindings() {
        return declaredBindings;
    }

    /**
     * The label a mounted mod declared for the binding the game saves under {@code savedName}, or
     * null when no declared binding uses that name. The Controls screen shows the label instead of
     * the saved name, which this version would otherwise print as it is.
     */
    public static String declaredLabel(String savedName) {
        for (DeclaredBinding declared : declaredBindings) {
            if (declared.savedName().equals(savedName)) return declared.label;
        }
        return null;
    }

    private final Minecraft minecraft;
    private final GrugClientAccess access;
    private final String title;

    private boolean titleSet = false;
    private boolean ciTestsRan = false;

    /**
     * The one startup reload whose completion a CI run waits for before firing its tests.
     *
     * <p>This loader's first resource load can bake a grug block's model before the grug pack's
     * sprite is available, which leaves the world block on the missing sprite. Nothing reloads
     * afterwards on its own: the hot-reload path only reloads when a file changes, and a fresh
     * checkout changes nothing. One reload once the client has a player puts the real sprite into
     * the atlas and rebuilds the models before a frame or a test depends on them.
     */
    private ResourceReload startupReload = null;

    private boolean startupReloadStarted = false;

    /**
     * The reload a mod file change started, or null when none is in flight.
     *
     * <p>This one runs off-thread, so the tests' {@code reload_count} cannot rise when it is
     * started: the tick polls {@link ResourceReload#isComplete()} and reports the finish then.
     */
    private ResourceReload hotReload = null;

    /**
     * The paths the in-flight reload was started for. A reload that starts while one is already in
     * flight replaces it and adds its batch here, because it reads the files after every change in
     * both batches, and only the newest reload's completion is polled.
     */
    private final List<String> hotReloadBatch = new ArrayList<>();

    /**
     * The CI world-ready deadline, armed by the first tick of the wait and enforced on every tick
     * after it, player or no player. See {@link GrugCiWorldWait} and #3151.
     */
    private final GrugCiWorldWait ciWorldWait = GrugCiWorldWait.create();

    private GrugTestRunner testRunner = null;
    private boolean testRunnerFromCI = false;

    /**
     * The StationAPI half of the shared run state machine: LWJGL's Display, the AWT canvas it is
     * parented to, GL dither and the mouse. The save/force/restore transitions themselves live in
     * {@link GrugRunWindow}, which is where they are measured.
     */
    private final GrugRunWindow.Display display =
            new GrugRunWindow.Display() {
                @Override
                public int width() {
                    return Display.getWidth();
                }

                @Override
                public int height() {
                    return Display.getHeight();
                }

                @Override
                public void setSize(int width, int height) {
                    applyDisplayMode(width, height);
                }

                @Override
                public boolean ditherOn() {
                    return GL11.glIsEnabled(GL11.GL_DITHER);
                }

                @Override
                public void setDither(boolean on) {
                    if (on) {
                        GL11.glEnable(GL11.GL_DITHER);
                    } else {
                        GL11.glDisable(GL11.GL_DITHER);
                    }
                }

                @Override
                public double[] cursorPos() {
                    // The game reads y from the bottom of the window; a point here is measured
                    // from its top-left, like the other loaders', so a test names the same pixel
                    // everywhere.
                    return new double[] {
                        Mouse.getX(), GrugScreenshots.flipY(Display.getHeight(), Mouse.getY())
                    };
                }

                @Override
                public void setCursor(double x, double y) {
                    Mouse.setCursorPosition(
                            (int) x, GrugScreenshots.flipY(Display.getHeight(), (int) y));
                }
            };

    /**
     * The R and M keys in the consumption contract the shared state machine polls: a press is
     * reported once, on the first tick that sees the key down, and a poll consumes it.
     */
    private final GrugRunWindow.Keys keys =
            new GrugRunWindow.Keys() {
                private boolean runKeyDown = false;
                private boolean forceKeyDown = false;
                private boolean runQueued = false;
                private boolean forceQueued = false;

                @Override
                public boolean runPressed() {
                    boolean down =
                            ClientInitListener.runTestsKey != null
                                    && Keyboard.isKeyDown(ClientInitListener.runTestsKey.code);
                    if (down) {
                        if (!runKeyDown) {
                            runQueued = true;
                        }
                        runKeyDown = true;
                    } else {
                        runKeyDown = false;
                    }
                    boolean queued = runQueued;
                    runQueued = false;
                    return queued;
                }

                @Override
                public boolean forceResolutionPressed() {
                    boolean down =
                            ClientInitListener.forceResolutionKey != null
                                    && Keyboard.isKeyDown(
                                            ClientInitListener.forceResolutionKey.code);
                    if (down) {
                        if (!forceKeyDown) {
                            forceQueued = true;
                        }
                        forceKeyDown = true;
                    } else {
                        forceKeyDown = false;
                    }
                    boolean queued = forceQueued;
                    forceQueued = false;
                    return queued;
                }
            };

    /**
     * The shared state machine for the run's window, dither and cursor, driven by the glue above.
     */
    private final GrugRunWindow window = new GrugRunWindow(display);

    /** The smallest view distance this version allows, out of far, normal, short and tiny. */
    private static final int TINY_VIEW_DISTANCE = 3;

    /** The view distance a run found, put back when the run ends. -1 while no run owns one. */
    private int savedViewDistance = -1;

    /**
     * Shrinks the view to the smallest the game allows before a run starts, remembering the old
     * distance. A run's room is at most 17 blocks across, so a default view only streams in far
     * chunks whose light and mesh rebuilds the runner then has to work through, which both slows
     * the run down and, on Beta, makes the frame cost grow across repeats as the world streams in
     * (#422). The run puts the old distance back when it ends. See #444.
     */
    @GrugGenerated("dev-only: the view is shrunk for a run")
    private void shrinkViewForRun() {
        if (savedViewDistance >= 0) {
            return;
        }
        savedViewDistance = minecraft.options.viewDistance;
        minecraft.options.viewDistance = TINY_VIEW_DISTANCE;
        if (minecraft.worldRenderer != null) {
            minecraft.worldRenderer.reload();
        }
    }

    /** Puts the view distance back, and only if a run changed it. */
    @GrugGenerated("dev-only: the view is shrunk for a run")
    private void restoreViewAfterRun() {
        if (savedViewDistance < 0) {
            return;
        }
        minecraft.options.viewDistance = savedViewDistance;
        savedViewDistance = -1;
        // A run abandoned on the title screen has no world to rebuild the renderers for.
        if (minecraft.worldRenderer != null && minecraft.world != null) {
            minecraft.worldRenderer.reload();
        }
    }

    public GrugClientHooks(Minecraft minecraft, GrugClientAccess access, String title) {
        this.minecraft = minecraft;
        this.access = access;
        this.title = title;
        instance = this;
    }

    /** The one client's hooks, which the render mixin reaches without a handle on the Minecraft. */
    private static GrugClientHooks instance;

    /**
     * Runs the game's clock at {@code speed} times real time and answers whether it did.
     *
     * <p>This version's single-process game ticks the world from the client's own tick, which
     * {@code Minecraft.run} takes from a timer, so scaling that timer speeds the world, the block
     * entities and the test runner up together. The timer hands out at most 10 ticks for a frame,
     * so what a speed delivers is bounded by about ten times the frame rate.
     */
    public static boolean setGameSpeed(float speed) {
        if (instance == null) return false;
        instance.access.grug$setGameSpeed(speed);
        return true;
    }

    /** True once per run, so the particle manager drops what was alive when it began (#1272). */
    public static boolean takeParticleClear() {
        return instance != null && instance.window.takeParticleClear();
    }

    /**
     * Whether a run has turned particles off, which {@code ParticleManagerMixin} reads. Beta has no
     * particle setting to lower, so a run's "minimal" is the switch the window's run state carries,
     * which is on exactly while the run that took the window is going, whatever started it, a
     * client-only run or a joined one (#1213, #1372).
     */
    public static boolean isParticleMinimised() {
        return instance != null && instance.window.particlesMinimised();
    }

    /** The static form of {@link #isTestRunActive()}, for {@code InGameHudMixin}. */
    public static boolean isRunActive() {
        return instance != null && instance.isTestRunActive();
    }

    /**
     * Whether this client started a run on the server it joined (#1040), which the adapter reads
     * for the view a capture needs (#1161).
     */
    public static boolean isControlRunActive() {
        return instance != null && instance.controlRunStarted;
    }

    /**
     * Whether a screenshot test run is currently driving the client.
     *
     * <p>Read by {@code MinecraftMixin.pauseGame} to decline the focus-loss pause while a run owns
     * the client: a headless display is never active, so this version would otherwise open its menu
     * half a second into every run and pause the world behind it. See #195.
     */
    public boolean isTestRunActive() {
        return testRunner != null || controlRunStarted;
    }

    /**
     * Set once this client started a run on a server (#1040), which owns the client as a run does.
     */
    private boolean controlRunStarted;

    /**
     * What a run's start does to the window, for a joined client that starts its own run on a
     * server (#1040): the screenshot size. The view is left alone, as on the Ornithe loaders.
     *
     * <p>Answers whether the run started. One run owns the window at a time, so a client-only run
     * this client started by hand refuses this one (#1213): nothing is taken, and the joined client
     * tries again on its next tick.
     */
    public boolean beginControlRun() {
        controlRunStarted = window.beginRun();
        System.out.println(
                "[GRUG CONTROL] window.beginRun() returned "
                        + controlRunStarted
                        + ", particles minimised "
                        + isParticleMinimised());
        if (controlRunStarted) {
            // A client-only run shrinks the view and reloads the world renderer when it starts,
            // which
            // anchors the renderer's chunk lattice where the player stood then; the joined client
            // does the same so both draw a chunk seam at the same place (#1629).
            shrinkViewForRun();
            System.out.println(
                    "[GRUG CONTROL] the joined client shrank its view to "
                            + minecraft.options.viewDistance
                            + " and reloaded the world renderer");
        }
        return controlRunStarted;
    }

    /**
     * Puts the window back when the run this client started on a server is over, whether it ended,
     * failed or the client left. Nothing happens for a run the window refused, which owns nothing.
     */
    public void endControlRun() {
        if (!controlRunStarted) {
            return;
        }
        controlRunStarted = false;
        window.endRun();
        restoreViewAfterRun();
    }

    public void tick() {
        if (isTestRunActive() && minecraft.worldRenderer != null) {
            sortBlockEntityDraws();
        }
        if (!titleSet) {
            Display.setTitle(title);
            titleSet = true;
        }

        if (!startupReloadStarted && minecraft.player != null) {
            startupReloadStarted = true;
            startupReload = reloadAssets();
        }

        // CI auto-execution
        if ("true".equals(System.getenv("GRUG_CI")) && !ciTestsRan) {
            // The runner starts as soon as the player exists, which can be before the client has
            // received the chunks the tests build in. Wait for them; a world that never arrives
            // fails the run instead of starting tests against placeholder chunks. The startup asset
            // reload has to have finished too, or the world is drawn without its textures.
            //
            // The deadline arms on this wait's first tick and is enforced on every tick after it,
            // player or no player, so a client that never joins fails here instead of waiting for
            // the job's run cap (#3151). The ready check needs a player and the finished reload, so
            // it reads false on the playerless ticks, which is exactly what the timeout now runs
            // on.
            boolean worldReady =
                    minecraft.player != null
                            && startupReload != null
                            && startupReload.isComplete()
                            && GrugCore.getAdapter().isWorldReady(minecraft.player);
            long now = System.currentTimeMillis();
            GrugCiWorldWait.Decision decision = ciWorldWait.decide(worldReady, now);
            if (decision == GrugCiWorldWait.Decision.START_TESTS) {
                System.out.println(
                        "[GRUG CI] CI mode active & player loaded after "
                                + ciWorldWait.elapsedMillis(now)
                                + " ms. Firing tests!");
                ciTestsRan = true;
                if (window.beginRun()) {
                    shrinkViewForRun();
                    testRunner = new GrugTestRunner();
                    testRunnerFromCI = true;
                }
            } else if (decision == GrugCiWorldWait.Decision.FAIL_TIMEOUT) {
                System.out.println("[GRUG CI] FAIL world readiness");
                System.out.println(
                        "[GRUG CI] The client did not receive the world within "
                                + (GrugCiWorldWait.TIMEOUT_MILLIS / 1000)
                                + " seconds, so the tests were not started.");
                ciTestsRan = true;
            }
        }

        // The runner does one Test.tick() call per real tick, so that real ticks (and real rendered
        // frames) elapse between a test's own invocations. A reload between passes leaves the world
        // without a player for a moment, and a tick with no player is not a test's tick: the runner
        // holds its own boundary until the world is back (#2145).
        if (testRunner != null) {
            // Quitting to the title screen ends the run, which the end below then cleans up.
            testRunner.abandonOnLostWorld(minecraft.world != null);
            if (minecraft.player != null) {
                testRunner.tick(minecraft.player);
            } else {
                // A requested world reload has no player until the new world is ready, so there is
                // no test tick to give the runner; it still checks the reload's deadline, so a
                // world that never comes back fails the run instead of waiting for the job's
                // timeout (#2145).
                testRunner.checkLevelReloadDeadline();
            }
            if (testRunner.isFinished()) {
                boolean fromCI = testRunnerFromCI;
                testRunner = null;
                testRunnerFromCI = false;
                window.endRun();
                restoreViewAfterRun();
                // The hotkey path leaves the game running so another R press can start a fresh run.
                if (fromCI) {
                    access.grug$shutdown();
                }
            }
        }

        // The polls consume the presses they report, so this has to run every tick a press is meant
        // to count. The tick it reports a run press in is the one that starts the run.
        if (window.tick(keys)) {
            shrinkViewForRun();
            testRunner = new GrugTestRunner();
            testRunnerFromCI = false;
        }

        updateCursorReadout();

        // A captured frame must not depend on where the invisible cursor happens to be: the game
        // highlights the slot under the mouse and tooltips follow it, so park the cursor in a
        // corner outside the centered GUI for the duration of a run. The cursor isn't drawn into
        // the framebuffer, so this only removes that incidental state. A joined client has no
        // runner, but the server's tests capture its screen, so it parks too (#1098).
        if ((testRunner != null || controlRunStarted) && !Mouse.isGrabbed()) {
            window.parkCursor();
        }

        // The previous reload finished, so the paths it was started for are reloaded now.
        if (hotReload != null && hotReload.isComplete()) {
            hotReload = null;
            String[] reloaded = hotReloadBatch.toArray(new String[0]);
            hotReloadBatch.clear();
            // The overlay PNGs are uploaded by the overlay host itself rather than by the asset
            // reload, so its ids are dropped and deleted once that reload is done: the change may
            // have replaced a PNG a frame already uploaded, and the id it kept would bind the old
            // image for the rest of the session (#2094).
            GrugOverlayHost.reloadTextures();
            GrugModsWatcher.noteLoaderReloadFinished(reloaded);
        }

        // Trigger resource reloading for ANY non-grug file change in the mods directory
        // (textures, blockstates, models, lang files, etc.)
        String[] updatedResources = GrugModsWatcher.update(this::sendRedMessage);
        for (String resource : updatedResources) {
            InitListener.LOGGER.info("Reloading changed resource: {}", resource);
            InitListener.handlePossibleRecipeUpdate(resource);
        }

        if (updatedResources.length > 0) {
            // The textures draw_model faces bind themselves live outside the atlas the asset reload
            // rebuilds, so they are read again here.
            GrugModelRenderer.reload();
            hotReloadBatch.addAll(Arrays.asList(GrugModsWatcher.takePendingReloadPaths()));
            // Bypass StationAPI's ReloadScreenManager entirely to avoid the blue overlay
            // and Escape bug.
            hotReload = reloadAssets();
        }

        if (minecraft.player != null) {
            // Handle runtime errors triggered by grug-rs
            synchronized (GrugErrors.runtimeErrorQueue) {
                while (!GrugErrors.runtimeErrorQueue.isEmpty()) {
                    sendRedMessage(GrugErrors.runtimeErrorQueue.poll());
                }
            }

            // Handle print statements
            synchronized (GrugErrors.printQueue) {
                while (!GrugErrors.printQueue.isEmpty()) {
                    sendMessage(GrugErrors.printQueue.poll(), "");
                }
            }
        }
    }

    /**
     * Reloads the client's resources through StationAPI's own reloader.
     *
     * <p>It bypasses {@code ReloadScreenManager} entirely to avoid its blue overlay and Escape bug,
     * and it is the whole of both reload paths: the one after a mod file changed, and the one
     * startup performs so the grug pack's sprites are in the atlas before anything draws them.
     */
    private static ResourceReload reloadAssets() {
        AssetsReloaderImpl.RESOURCE_PACK_MANAGER.scanPacks();
        return ReloadableAssetsManager.INSTANCE.reload(
                Util.getMainWorkerExecutor(),
                TickScheduler.CLIENT_RENDER_END::distributed,
                AssetsReloaderImpl.COMPLETED_UNIT_FUTURE,
                (reloader, formatString, location) -> {}, // No-op profiler
                AssetsReloaderImpl.RESOURCE_PACK_MANAGER.createResourcePacks());
    }

    /**
     * Resizes the game window to the given size.
     *
     * <p>{@code Display.setDisplayMode()} alone isn't enough: it's a no-op while the Display is
     * parented to the Canvas, and the Canvas's size is owned by the layout of whatever contains it.
     * The top-level Window has to be resized, and the layout then sizes everything below it. The
     * Canvas is deliberately not assumed to be a direct child of a Frame; the launcher may wrap it.
     */
    private void applyDisplayMode(int width, int height) {
        try {
            Display.setDisplayMode(new DisplayMode(width, height));

            if (minecraft.canvas != null) {
                minecraft.canvas.setPreferredSize(new Dimension(width, height));
                minecraft.canvas.setSize(width, height);

                Window window = enclosingWindow(minecraft.canvas);
                if (window != null) {
                    Insets insets = window.getInsets();
                    window.setSize(
                            width + insets.left + insets.right,
                            height + insets.top + insets.bottom);
                    window.validate();
                }
            }

            access.grug$resize(width, height);
        } catch (Exception e) {
            // Bounded: the window is the size it was, the run carries on, and the failure is
            // reported the way any other bounded defect is, which fails the run rather than leaving
            // a screenshot taken at some other resolution than the tests asked for.
            GrugModTreeDefect.report(
                    "Failed to switch the window to " + width + "x" + height + ": " + e);
        }
    }

    /** The Window a component lives in, however many containers deep it is. */
    private static Window enclosingWindow(Component component) {
        for (Container ancestor = component.getParent();
                ancestor != null;
                ancestor = ancestor.getParent()) {
            if (ancestor instanceof Window) {
                return (Window) ancestor;
            }
        }
        return null;
    }

    /** Last cursor position printed to chat, or Integer.MIN_VALUE when nothing has been printed. */
    private int lastCursorX = Integer.MIN_VALUE;

    private int lastCursorY = Integer.MIN_VALUE;

    /**
     * Reads the mouse position in the same top-left-origin convention Screenshot.equals() takes, so
     * a coordinate read off chat can be pasted straight into a crop rectangle. Called every tick
     * while M holds the window at the test resolution, but only prints when the position changed,
     * so a stationary mouse doesn't fill chat.
     *
     * <p>This shares its flip with captureRectangle() in StationApiAdapter: LWJGL's Mouse counts Y
     * from the bottom of the window, like GL does, whereas the crop rectangle counts from the top.
     */
    @GrugGenerated("dev-only: cursor-coordinate readout")
    private void updateCursorReadout() {
        if (!window.resolutionForced() || testRunner != null) {
            // Forget the last position while inactive, so the readout reappears the moment M is
            // switched back on even if the cursor hasn't moved since it was last on.
            lastCursorX = Integer.MIN_VALUE;
            lastCursorY = Integer.MIN_VALUE;
            return;
        }

        // Only meaningful at the test resolution, with a free cursor. While the mouse is grabbed
        // for camera control Mouse.getX/Y accumulate movement deltas rather than pointing at a
        // pixel, so printing them would just fill chat with drift. A screen being open is what
        // ungrabs it.
        if (minecraft.displayWidth != GrugScreenshots.WIDTH
                || minecraft.displayHeight != GrugScreenshots.HEIGHT
                || Mouse.isGrabbed()) {
            lastCursorX = Integer.MIN_VALUE;
            lastCursorY = Integer.MIN_VALUE;
            return;
        }

        int screenX = Mouse.getX();
        int screenY = GrugScreenshots.flipY(Display.getHeight(), Mouse.getY());

        if (screenX == lastCursorX && screenY == lastCursorY) {
            return;
        }

        lastCursorX = screenX;
        lastCursorY = screenY;
        sendMessage("Cursor: " + screenX + ", " + screenY, "");
    }

    /**
     * Adds a mod's chat line to the client's HUD, or to the log alone in a CI run.
     *
     * <p>A CI run is not watched, and the chat HUD is drawn into every capture whose crop reaches
     * down to it, so the log is all the line gets there, as it is for this run's own readout
     * (#412). A line a test sent therefore cannot darken a later capture at whatever age it had on
     * the frame (#1944). The branch lives here, with the loader's other client wiring, because the
     * adapter is a measured class and no CI run reaches the arm that draws the line.
     */
    public static void sendChatLine(String text) {
        if (GrugReference.isCiChatSilenced()) {
            InitListener.LOGGER.info(text);
            return;
        }
        instance.minecraft.inGameHud.addChatMessage(text);
    }

    private void sendRedMessage(String text) {
        sendMessage(text, "\u00A7c");
    }

    private void sendMessage(String text, String prefix) {
        if (minecraft.player == null || text == null) return;

        for (String line : text.split("\n")) {
            // Print the full, unsplit line to the console
            InitListener.LOGGER.info(prefix + line);
        }

        // A CI run is not watched, and the readout is drawn into every capture that reaches
        // down to it, so the log is all it gets. See #412.
        if (GrugReference.isCiChatSilenced()) {
            return;
        }

        // The same wrapping the server uses for the reports it sends a player, so a line wraps the
        // same whichever process said it (#165). A server's line still goes through the game's own
        // translation on the way out, which wrapping cannot change.
        for (String piece : GrugChat.wrap(text)) {
            access.grug$sendChat(prefix + piece);
        }
    }

    /** Draws block entities in position order while a run owns the client (#3321). */
    @SuppressWarnings("unchecked")
    private void sortBlockEntityDraws() {
        GrugDrawOrder.sortByPosition(
                (List<BlockEntity>) minecraft.worldRenderer.globalBlockEntities,
                entry -> entry.x,
                entry -> entry.y,
                entry -> entry.z);
    }
}
