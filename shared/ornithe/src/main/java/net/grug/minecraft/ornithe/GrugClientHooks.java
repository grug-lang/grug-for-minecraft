package net.grug.minecraft.ornithe;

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
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.options.KeyBinding;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.keybinds.api.KeybindRegistry;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Insets;
import java.awt.Window;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The Minecraft client's per-tick behavior, driven from the {@code MinecraftMixin} injection.
 *
 * <p>This lives in {@code net.grug.*} because Mixin never defines a mixin class: it copies the
 * mixin's methods into the target, so JaCoCo can neither instrument the mixin class nor attribute
 * its probes. Keeping the logic here makes it measurable. The mixin forwards to this class and
 * implements {@link GrugClientAccess} for the few members that are private or version-specific.
 *
 * <p>Only the Ornithe-specific glue is measured-out here: which LWJGL, AWT and GL calls do a
 * resize, and how a key poll reads. The save/force/restore transitions behind the R and M keys live
 * in core's {@link GrugRunWindow}, which core's JUnit tests measure.
 */
public class GrugClientHooks {
    private static KeyBinding runTestsKey;
    private static KeyBinding forceResolutionKey;

    /** One binding a mod declared, with the key the game registered for it. */
    public static final class DeclaredBinding {
        public final String mod;
        public final String id;
        public final String label;
        public final KeyBinding binding;

        DeclaredBinding(String mod, String id, String label, KeyBinding binding) {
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
     * null when no declared binding uses that name. The version's Controls screen shows the label
     * instead of the saved name, which this version would otherwise print as it is.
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
     * The CI world-ready deadline, armed by the first tick of the wait and enforced on every tick
     * after it, player or no player. See {@link GrugCiWorldWait} and #3151.
     */
    private final GrugCiWorldWait ciWorldWait = GrugCiWorldWait.create();

    private GrugTestRunner testRunner = null;
    private boolean testRunnerFromCI = false;

    /**
     * The Ornithe half of the shared run state machine: LWJGL's Display, the AWT canvas it is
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
                    boolean down = runTestsKey != null && Keyboard.isKeyDown(runTestsKey.keyCode);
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
                            forceResolutionKey != null
                                    && Keyboard.isKeyDown(forceResolutionKey.keyCode);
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

    /** True once per run, so the particle manager drops what was alive when it began (#1272). */
    @GrugGenerated(
            "dev-only: the particle clear a run asks for, read from the game's particle manager")
    public static boolean takeParticleClear() {
        return instance != null && instance.window.takeParticleClear();
    }

    /**
     * Whether a run has turned particles off, which {@code ParticleManagerMixin} reads. Alpha and
     * Beta have no particle setting to lower, so a run's "minimal" is the switch the window's run
     * state carries, which is on exactly while the run that took the window is going, whatever
     * started it (#1213). Off between runs, so ordinary play is unaffected.
     */
    public static boolean isParticleMinimised() {
        return instance != null && instance.window.particlesMinimised();
    }

    public GrugClientHooks(Minecraft minecraft, GrugClientAccess access, String title) {
        this.minecraft = minecraft;
        this.access = access;
        this.title = title;
        instance = this;
    }

    /**
     * The one client's hooks, which the render mixins reach without a handle on the Minecraft. Set
     * by the constructor, which the Minecraft mixin runs before any frame is drawn.
     */
    private static GrugClientHooks instance;

    /**
     * Whether a test run currently owns the client, for the render mixins that pin state a capture
     * must not depend on. See {@code GameGuiMixin}. A joined client has no test runner of its own,
     * because the server it joined drives the run, so its control run counts too (#1161).
     */
    public static boolean isTestRunActive() {
        return instance.testRunner != null || instance.controlRunStarted;
    }

    /**
     * Whether this client started a run on the server it joined, which owns the client as a run it
     * drove itself does (#1040). The adapter reads it for the view a capture needs (#1161).
     */
    public static boolean isControlRunActive() {
        return instance != null && instance.controlRunStarted;
    }

    /**
     * Runs the game's clock at {@code speed} times real time and answers whether it did, which is
     * every time this version's client exists to speed up.
     *
     * <p>The version's single-process game ticks the world from the client's own tick, which {@code
     * Minecraft.run} takes from a timer, so scaling that timer speeds the world, the block entities
     * and the test runner up together. The timer hands out at most 10 ticks for a frame, so what a
     * speed delivers is bounded by about ten times the frame rate.
     */
    public static boolean setGameSpeed(float speed) {
        if (instance == null) return false;
        instance.access.grug$setGameSpeed(speed);
        return true;
    }

    /**
     * Registers the R and M keybinds and one per binding the mounted mods declare; safe to call
     * once from the mixin's static initializer.
     */
    @GrugGenerated("dev-only: R runs tests and M forces the test resolution by hand")
    public static void registerKeybinds() {
        KeybindEvents.REGISTER_KEYBINDS.register(
                () -> {
                    // OSL fires this from the game options constructor, just before the options
                    // file is read, so a rebind saved under a label an older build registered gets
                    // a stable line before the game looks for it.
                    List<GrugMetadata.DeclaredKey> declaredKeys = GrugMetadata.declaredKeys();
                    GrugMetadata.migrateSavedKeys(
                            new File(GrugCore.getAdapter().getGameDirectory(), "options.txt"),
                            declaredKeys);
                    runTestsKey =
                            KeybindRegistry.register("key.grug.run_tests", Keyboard.KEY_R, "Grug");
                    forceResolutionKey =
                            KeybindRegistry.register(
                                    "key.grug.force_test_resolution", Keyboard.KEY_M, "Grug");
                    for (GrugMetadata.DeclaredKey declared : declaredKeys) {
                        declaredBindings.add(
                                new DeclaredBinding(
                                        declared.mod(),
                                        declared.key().id(),
                                        declared.label(),
                                        KeybindRegistry.register(
                                                declared.savedName(),
                                                // A binding with no default_key is registered with
                                                // the version's unbound key, which the Controls
                                                // screen lists so the player can bind it.
                                                declared.key().code() < 0
                                                        ? Keyboard.KEY_NONE
                                                        : declared.key().code(),
                                                "Grug")));
                    }
                });
    }

    /**
     * What a run's start does to the window, for a joined client that starts its own run on a
     * server (#1040): the screenshot size, the particle switch and the view distance setting. The
     * setting alone is set, without {@code worldRenderer.reload()}: the joined client overflowed
     * its stack in Alpha's recursive light update after it shrank the view and reloaded, which a
     * client that keeps the loaded renderers did not. The setting sets the projection's far plane,
     * 32 blocks at the smallest distance and 256 at the default on Alpha, and a different far plane
     * changes the depth buffer's steps: redstone_engine_stroke_facings lost one edge pixel on the
     * a1 joined client for that alone (#1213).
     *
     * <p>Answers whether the run started. One run owns the window and the switch at a time, so a
     * client-only run this client started by hand refuses this one (#1213): nothing is taken, and
     * the joined client tries again on its next tick. A server request that arrives while that
     * local run still owns the window is answered {@code refused: no run was started by this player
     * on this client}, which fails the server's test rather than making it wait.
     */
    public boolean beginControlRun() {
        controlRunStarted = window.beginRun();
        if (controlRunStarted && savedViewDistance < 0) {
            savedViewDistance = minecraft.options.viewDistance;
            minecraft.options.viewDistance = TINY_VIEW_DISTANCE;
        }
        return controlRunStarted;
    }

    /**
     * Puts the window and the particle switch back when the run this client started on a server is
     * over, whether it ended, failed or the client left. Nothing happens for a run the window
     * refused, which owns neither.
     */
    public void endControlRun() {
        if (!controlRunStarted) {
            return;
        }
        controlRunStarted = false;
        window.endRun();
        if (savedViewDistance >= 0) {
            minecraft.options.viewDistance = savedViewDistance;
            savedViewDistance = -1;
        }
    }

    /**
     * Set while a run this client started on a server owns it (#1040). A joined client has no test
     * runner of its own, so the mixins would otherwise leave the flicker and vignette unpinned and
     * the adapter would not level the view (#1161).
     */
    private boolean controlRunStarted;

    public void tick() {
        if (isTestRunActive() && minecraft.worldRenderer != null) {
            sortBlockEntityDraws();
        }
        if (!titleSet) {
            Display.setTitle(title);
            for (Frame frame : Frame.getFrames()) {
                frame.setTitle(title);
            }
            titleSet = true;
        }

        // CI auto-execution
        if ("true".equals(System.getenv("GRUG_CI")) && !ciTestsRan) {
            // The runner starts as soon as the player exists, which can be before the client has
            // received the chunks the tests build in. Wait for them; a world that never arrives
            // fails the run instead of starting tests against placeholder chunks.
            //
            // The deadline arms on this wait's first tick and is enforced on every tick after it,
            // player or no player, so a client that never joins fails here instead of waiting for
            // the job's run cap (#3151). The ready check needs a player, so it reads false on the
            // playerless ticks, which is exactly what the timeout now runs on.
            boolean worldReady =
                    minecraft.player != null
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

        // The runner does one Test.run() call per real tick, so that real ticks (and real rendered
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

        String[] updatedResources = GrugModsWatcher.update(this::sendRedMessage);
        boolean reloadClientResources = false;

        for (String resource : updatedResources) {
            GrugModLoader.LOGGER.info("Reloading changed resource: {}", resource);
            reloadClientResources = true;
        }

        if (reloadClientResources) {
            String[] reloaded = GrugModsWatcher.takePendingReloadPaths();
            // The overlay PNGs are uploaded by the overlay host itself rather than by the texture
            // manager the call below reloads, so its ids are dropped and deleted first: the change
            // may have replaced a PNG a frame already uploaded, and the id it kept would bind the
            // old image for the rest of the session (#2094). Deleting them first also keeps the
            // reload below from uploading those old images again.
            GrugOverlayHost.reloadTextures();
            minecraft.textureManager.reload();
            // textureManager.reload() reads and uploads every texture before it returns, so the
            // reload is finished here and the tests' reload_count can rise.
            GrugModsWatcher.noteLoaderReloadFinished(reloaded);
        }

        if (minecraft.player != null) {
            synchronized (GrugErrors.runtimeErrorQueue) {
                while (!GrugErrors.runtimeErrorQueue.isEmpty()) {
                    sendRedMessage(GrugErrors.runtimeErrorQueue.poll());
                }
            }

            synchronized (GrugErrors.printQueue) {
                while (!GrugErrors.printQueue.isEmpty()) {
                    sendMessage(GrugErrors.printQueue.poll(), "");
                }
            }
        }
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
     * <p>The flip is GrugScreenshots.flipY's, shared with this loader's cursorPos(), so the row
     * chat prints is the row a crop names: LWJGL's Mouse counts Y from the bottom of the window,
     * like GL does, whereas the crop rectangle counts from the top.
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
        if (minecraft.width != GrugScreenshots.WIDTH
                || minecraft.height != GrugScreenshots.HEIGHT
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
            GrugModLoader.LOGGER.info(text);
            return;
        }
        instance.minecraft.gui.addChatMessage(text);
    }

    private void sendRedMessage(String text) {
        sendMessage(text, "\u00A7c");
    }

    private void sendMessage(String text, String prefix) {
        if (minecraft.player == null || text == null) return;

        String[] lines = text.split("\n");
        for (String line : lines) {
            GrugModLoader.LOGGER.info(prefix + line);

            // A CI run is not watched, and the readout is drawn into every capture that reaches
            // down to it, so the log is all it gets. See #412.
            if (GrugReference.isCiChatSilenced()) {
                continue;
            }

            int maxLength = 50;
            while (line.length() > maxLength) {
                int splitIndex = line.lastIndexOf(' ', maxLength);
                if (splitIndex == -1) {
                    splitIndex = maxLength;
                }
                access.grug$sendChat(prefix + line.substring(0, splitIndex));
                line = line.substring(splitIndex).trim();
            }
            if (!line.isEmpty()) {
                access.grug$sendChat(prefix + line);
            }
        }
    }

    /** Draws block entities in position order while a run owns the client (#3321). */
    @SuppressWarnings("unchecked")
    private void sortBlockEntityDraws() {
        GrugDrawOrder.sortByPosition(
                (List<BlockEntity>) minecraft.worldRenderer.blockEntitiesToBeRendered,
                entry -> entry.x,
                entry -> entry.y,
                entry -> entry.z);
    }
}
