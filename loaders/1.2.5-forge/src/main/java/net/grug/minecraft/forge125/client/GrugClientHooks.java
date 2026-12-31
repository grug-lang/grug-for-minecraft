package net.grug.minecraft.forge125.client;

import cpw.mods.fml.common.ITickHandler;
import cpw.mods.fml.common.TickType;

import net.grug.minecraft.core.GrugChat;
import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugConnectAddress;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugDrawOrder;
import net.grug.minecraft.core.GrugFrameRequest;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.forge125.Grug125ClientAdapter;
import net.grug.minecraft.forge125.control.GrugControl125Client;
import net.grug.minecraft.forge125.mod_Grug;
import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdShortage;
import net.grug.minecraft.grug.GrugModManager;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModsScreenModel;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugSheetAnimator;
import net.minecraft.client.Minecraft;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.GrugTitleButton;
import net.minecraft.src.GrugTorchFlicker;
import net.minecraft.src.GuiConnecting;
import net.minecraft.src.GuiIngameMenu;
import net.minecraft.src.GuiMainMenu;
import net.minecraft.src.GuiScreen;
import net.minecraft.src.KeyBinding;
import net.minecraft.src.ModLoader;
import net.minecraft.src.PlayerControllerSP;
import net.minecraft.src.RenderGlobal;
import net.minecraft.src.TileEntity;
import net.minecraft.src.WorldSettings;
import net.minecraft.src.WorldType;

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
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;

/**
 * The 1.2.5 client's per-tick work, split by the cadence each part needs.
 *
 * <p>1.2.5 has no Mixin, so this is an FML tick handler rather than an injected method. FML's
 * ModLoader compatibility hooks can subscribe to render ticks or to game ticks but never both, and
 * the game tick is the one the other four loaders drive the test runner from, while the tile entity
 * workaround in {@link #renderTick} has to run before a frame renders. Subscribing to both keeps
 * the runner on a game tick here too; see #135.
 *
 * <p>It exists as its own class so the runner logic stays out of the entry point, matching how the
 * other loaders keep their tick logic in {@code net.grug.*}. Only the 1.2.5-specific glue is
 * measured-out here: the window, GL and cursor bookkeeping a run takes over now drives {@link
 * GrugRunWindow} in core, which core's tests measure directly.
 */
public class GrugClientHooks implements ITickHandler {

    /**
     * GAME is the client tick, the cadence the other loaders drive the runner from, and RENDER
     * fires once per frame for the work that has to happen before a frame is drawn.
     */
    private static final EnumSet<TickType> TICKS = EnumSet.of(TickType.GAME, TickType.RENDER);

    private boolean titleLogged = false;
    private boolean idScreenShown = false;
    private boolean worldRequested = false;
    private boolean ciTestsRan = false;

    /**
     * The CI world-ready deadline, armed by the first tick of the wait and enforced on every tick
     * after it, player or no player. See {@link GrugCiWorldWait} and #3151.
     */
    private final GrugCiWorldWait ciWorldWait = GrugCiWorldWait.create();

    private GrugTestRunner testRunner = null;
    private boolean testRunnerFromCI = false;

    /**
     * Whether this client is the joined client of a server's run (#1040). It has no runner of its
     * own, but its screen is what the server's screenshot tests capture, so the frame rules a run
     * applies to the window apply to it too (#1098).
     */
    private static boolean controlRun = false;

    /**
     * R starts a test run and M forces the screenshot resolution by hand, matching the other four
     * loaders. 1.2.5 registers these by constructing KeyBindings, which the game's own input loop
     * feeds: a key press sits in the binding until {@code isPressed()} reads it, so a press is not
     * lost across a tick that is skipped, and the tick that does read it is the one that acts.
     */
    private static final KeyBinding RUN_TESTS_KEY =
            new KeyBinding("key.grug.run_tests", Keyboard.KEY_R);

    private static final KeyBinding FORCE_RESOLUTION_KEY =
            new KeyBinding("key.grug.force_test_resolution", Keyboard.KEY_M);

    /**
     * The 1.2.5 half of the shared run state machine: LWJGL's Display, the AWT canvas it is
     * parented to, GL dither and the mouse. The save/force/restore transitions themselves live in
     * {@link GrugRunWindow}, which is where they are measured.
     */
    private static final GrugRunWindow.Display DISPLAY =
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
                    applyDisplayMode(new DisplayMode(width, height));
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

    /** The two keybindings, consumed as the shared state machine polls them. */
    private static final GrugRunWindow.Keys KEYS =
            new GrugRunWindow.Keys() {
                @Override
                public boolean runPressed() {
                    return RUN_TESTS_KEY.isPressed();
                }

                @Override
                public boolean forceResolutionPressed() {
                    return FORCE_RESOLUTION_KEY.isPressed();
                }
            };

    /**
     * The shared state machine for the run's window, dither and cursor, driven by the glue above.
     * An instance (not a static) so a test or a second handler could ever hold its own copy.
     */
    private final GrugRunWindow window = new GrugRunWindow(DISPLAY);

    /** The smallest render distance this version allows, out of far, normal, short and tiny. */
    private static final int TINY_RENDER_DISTANCE = 3;

    /**
     * The property the runtime's {@code setupFog} reads to push the distance fog out of the world.
     * It is a property rather than a direct call because the game classes are loaded by
     * launchwrapper's parent loader and cannot see this mod's classes; the runtime jar is patched
     * with the read at build time. See {@code tools/DisableFog.java} and #444.
     */
    private static final String FOG_PROPERTY = "grug.disable.fog";

    /** The render distance a run found, put back when the run ends. -1 while no run owns one. */
    private static int savedRenderDistance = -1;

    /** The particle setting a run found, put back with the render distance. */
    private static int savedParticleSetting = -1;

    /** The game's "Minimal" particle setting, which spawns no ordinary particle at all. */
    private static final int MINIMAL_PARTICLES = 2;

    /**
     * Shrinks the view to the smallest the game allows before a run starts, remembering the old
     * distance. A run's room is at most 17 blocks across, so a default view only streams in far
     * chunks whose light and mesh rebuilds the runner then has to work through, which both slows
     * the run down and, on Beta, makes the frame cost grow across repeats as the world streams in
     * (#422). The run puts the old distance back when it ends. See #444.
     *
     * <p>The particle setting is pinned for the run too, by {@link #minimiseParticlesForRun}: a
     * run's capture must not hold a particle that came from the world's random.
     */
    @GrugGenerated("dev-only: the view is shrunk for a run")
    private static void shrinkViewForRun(Minecraft minecraft) {
        if (savedRenderDistance >= 0) {
            return;
        }
        savedRenderDistance = minecraft.gameSettings.renderDistance;
        minecraft.gameSettings.renderDistance = TINY_RENDER_DISTANCE;
        minimiseParticlesForRun(minecraft);
        System.setProperty(FOG_PROPERTY, "1");
        if (minecraft.renderGlobal != null) {
            minecraft.renderGlobal.loadRenderers();
        }
    }

    /** Puts the render distance back, and only if a run changed it. */
    @GrugGenerated("dev-only: the view is shrunk for a run")
    private static void restoreViewAfterRun(Minecraft minecraft) {
        if (savedRenderDistance < 0) {
            return;
        }
        minecraft.gameSettings.renderDistance = savedRenderDistance;
        savedRenderDistance = -1;
        restoreParticlesAfterRun(minecraft);
        System.clearProperty(FOG_PROPERTY);
        // A run abandoned on the title screen has no world to rebuild the renderers for.
        if (minecraft.renderGlobal != null && minecraft.theWorld != null) {
            minecraft.renderGlobal.loadRenderers();
        }
    }

    /**
     * Turns the particles down to the game's minimal setting for the duration of a run, whether
     * this client drives the run or a server it joined does.
     *
     * <p>Particles come from the world's random, so a capture with one in it is a different picture
     * on every run, and a reference mod's particles, such as the redstone engine's (#581), would
     * fail its screenshots at random. A joined client saw the option's own value until #1161, so
     * the torch's red dust starbursts reached the engine's capture there while the client-only
     * golden had none. The saved setting is put back when the run ends.
     */
    @GrugGenerated("dev-only: the particles are minimised for a run")
    private static void minimiseParticlesForRun(Minecraft minecraft) {
        if (savedParticleSetting >= 0) {
            return;
        }
        savedParticleSetting = minecraft.gameSettings.particleSetting;
        minecraft.gameSettings.particleSetting = MINIMAL_PARTICLES;
        // The setting only stops new spawns, so drop what is alive (#1272).
        if (minecraft.effectRenderer != null) {
            minecraft.effectRenderer.clearEffects(minecraft.theWorld);
        }
    }

    /** Puts the particle setting back, and only if a run changed it. */
    @GrugGenerated("dev-only: the particles are minimised for a run")
    private static void restoreParticlesAfterRun(Minecraft minecraft) {
        if (savedParticleSetting < 0) {
            return;
        }
        minecraft.gameSettings.particleSetting = savedParticleSetting;
        savedParticleSetting = -1;
    }

    /**
     * The property the runtime's {@code updateCameraAndRender} reads to leave a frame undrawn. It
     * is a property rather than a direct call because the game classes are loaded by
     * launchwrapper's parent loader and cannot see this mod's classes; the runtime jar is patched
     * with the read at build time. See {@code tools/SkipFrame.java} and #770.
     */
    private static final String SKIP_FRAME_PROPERTY = "grug.skip.frame";

    /**
     * Whether the frame the last render tick started was drawn: 1 for drawn, 0 for skipped, and -1
     * before the first frame. The property above carries the same answer to the runtime, and is
     * only written when it changes because this runs once per frame.
     */
    private int frameDrawn = -1;

    @Override
    public void tickStart(EnumSet<TickType> types, Object... data) {
        Minecraft minecraft = ModLoader.getMinecraftInstance();
        if (types.contains(TickType.GAME)) {
            gameTick(minecraft);
        }
        if (types.contains(TickType.RENDER)) {
            // Quitting to the title screen ends the run. This is asked on the render tick, because
            // FML emits the game tick only while a world is loaded.
            if (testRunner != null && testRunner.abandonOnLostWorld(minecraft.theWorld != null)) {
                endRunIfFinished(minecraft);
            }
            publishFrameRequest();
            // Before the frame draws its level, so outside every display list, which is where a
            // texture a chunk compile created is really uploaded (GrugPendingUploads, #1096).
            GrugModelRenderer.flushPendingUploads(minecraft.renderEngine);
            renderTick(minecraft);
            hideHandBehindScreen(minecraft);
        }
    }

    @Override
    public void tickEnd(EnumSet<TickType> types, Object... data) {
        // Everything else runs at tick start, like the injected client tick hooks on the other
        // loaders. The frame hook is the exception: the frame has just been drawn, so this is where
        // the settle answer samples it. See ModLoaderAdapter#onFrameRendered.
        //
        // Only a frame that was drawn is sampled: 1.2.5 has no Mixin to cancel the draw with, so
        // its frame hook is this tick and it fires whether or not the frame was drawn. A skipped
        // frame left the previous one where a capture would read it, so counting it would let a
        // capture through on frames nobody drew. See GrugFrameRequest and #770.
        if (types.contains(TickType.GAME)) {
            // The game tick's tail, after the world's physics, where a held player's camera tilt
            // and walk bob are levelled before the frame the tick is drawn for (#1213, #2415).
            // Held again after the world's physics, which is when a mob's push has moved the
            // player.
            net.grug.minecraft.forge125.Grug125Adapter.holdPlayerForTest(
                    ModLoader.getMinecraftInstance().thePlayer);
            GrugControl125Client.afterClientTick(ModLoader.getMinecraftInstance());
        }
        if (types.contains(TickType.RENDER) && frameDrawn == 1) {
            // The screen has drawn and the frame has not been presented yet, which is where an
            // overlay's icons and highlight go. See GrugOverlayHost.
            GrugOverlayHost.renderCurrent(ModLoader.getMinecraftInstance());
            GrugCore.getAdapter().onFrameRendered();
        }
        if (types.contains(TickType.RENDER)) {
            restoreHand(ModLoader.getMinecraftInstance());
        }
    }

    /** The player's own hide-GUI setting while a frame is drawn without the hand. */
    private boolean handHidden;

    private boolean hideGuiBefore;

    /**
     * Leaves the first-person hand undrawn behind a screen a run captures. This version has no
     * event or mixin for the hand, and its renderer skips it while the GUI is hidden. An open
     * screen keeps the HUD drawn whatever that setting says, so only the hand goes, and the
     * player's own value is put back once the frame is drawn.
     */
    private void hideHandBehindScreen(Minecraft minecraft) {
        if (GrugTestScreens.hidesHand(
                isTestRunActive(), GrugCore.getAdapter().screenIdentityForTest())) {
            handHidden = true;
            hideGuiBefore = minecraft.gameSettings.hideGUI;
            minecraft.gameSettings.hideGUI = true;
        }
    }

    private void restoreHand(Minecraft minecraft) {
        if (handHidden) {
            handHidden = false;
            minecraft.gameSettings.hideGUI = hideGuiBefore;
        }
    }

    /**
     * Tells the patched runtime whether this frame is to be drawn, from the running test's frame
     * request.
     *
     * <p>A test that never captures asks for no frame, so the frame is left undrawn: the runtime's
     * guard sits after the lightmap update and the mouse work and before the level, its chunk
     * rebuilds and the GUI. Drawing is on outside a test, so the title screen, the world load and
     * the frames between two tests draw as they always did. Written only when it changes, since
     * this runs once per frame. See {@code SkipFrame} and #770.
     */
    private void publishFrameRequest() {
        int draw = GrugFrameRequest.wanted() ? 1 : 0;
        if (draw == frameDrawn) {
            return;
        }
        frameDrawn = draw;
        if (draw == 1) {
            System.clearProperty(SKIP_FRAME_PROPERTY);
        } else {
            System.setProperty(SKIP_FRAME_PROPERTY, "1");
        }
    }

    @Override
    public EnumSet<TickType> ticks() {
        return TICKS;
    }

    @Override
    public String getLabel() {
        return "grug";
    }

    /**
     * What a run's start does to the window, for a joined client that starts its own run on a
     * server (#1040): the screenshot size, the same smallest view distance and fog switch a
     * client-only run sets, and the particles pinned to minimal. A capture taken on the server has
     * to be the same picture (#1161). The view distance sets the projection's far plane, which is
     * 64 blocks at the smallest distance and 512 at the default, and a far plane that differs
     * changes the depth buffer's steps: redstone_engine_stroke_facings lost one edge pixel on a
     * joined client for that alone (#1213).
     *
     * <p>Answers whether the run started. One run owns the window at a time, so a client-only run
     * this client started by hand refuses this one (#1213): nothing is taken, and the joined client
     * tries again on its next tick.
     */
    public boolean beginControlRun() {
        controlRun = window.beginRun();
        if (controlRun) {
            shrinkViewForRun(ModLoader.getMinecraftInstance());
        }
        return controlRun;
    }

    /**
     * Puts the window, the view distance and the particle setting back when this client has left
     * the server's run.
     */
    public void endControlRun() {
        if (!controlRun) {
            return;
        }
        controlRun = false;
        window.endRun();
        restoreViewAfterRun(ModLoader.getMinecraftInstance());
    }

    /**
     * Whether this client started a run on the server it joined, which the adapter reads for the
     * view a capture needs (#1161).
     */
    public static boolean isControlRunActive() {
        return controlRun;
    }

    /**
     * Whether a run owns this client, whether this client drives it or the server it joined does,
     * for the frame pins a capture must not depend on (#1161).
     */
    private boolean isTestRunActive() {
        return testRunner != null || controlRun;
    }

    /**
     * The game tick, which is where the test runner is driven: one {@code Test.tick()} call per
     * game tick, the cadence the other four loaders use.
     */
    /** Puts the client back as it was once the run has stopped. */
    private void endRunIfFinished(Minecraft minecraft) {
        if (!testRunner.isFinished()) {
            return;
        }
        boolean fromCI = testRunnerFromCI;
        testRunner = null;
        testRunnerFromCI = false;
        window.endRun();
        restoreViewAfterRun(minecraft);
        if (fromCI) {
            minecraft.shutdownMinecraftApplet();
        }
    }

    private void gameTick(Minecraft minecraft) {
        if (isTestRunActive() && minecraft.renderGlobal != null) {
            sortBlockEntityDraws(minecraft);
        }
        // A world reload the runner asked for at a repeat boundary is performed here, before this
        // tick's runner tick, so no test starts inside the call that replaced the world.
        Grug125ClientAdapter.tickLevelReload(minecraft);
        // A mod screen the game took away is ended before this tick's work, so a screen_closed
        // that opens another screen runs on a client that finished replacing it.
        GrugOwnedScreens.runGameRemovals();
        net.grug.minecraft.grug.GrugServerRoots.clientTick(
                minecraft.theWorld,
                minecraft.theWorld != null && minecraft.theWorld.isRemote,
                minecraft.isGamePaused);
        net.grug.minecraft.forge125.Grug125Adapter.holdPlayerForTest(minecraft.thePlayer);
        GrugControl125Client.onClientTick(minecraft, this);
        GrugOverlayHost.pollWorldKeys(minecraft);
        // The grug sprites cannot be handed to the texture manager before the atlas exists: FML
        // asks
        // the client handler how large a tile is, and that answer is the size setupTexture recorded
        // when the pack's /terrain.png was first loaded and stitched, which is a world being drawn.
        // The first tick that has a render engine is the earliest point there is anything to
        // register into.
        if (minecraft.renderEngine != null) {
            GrugTextures.register(minecraft.renderEngine);
            GrugItemRenderer.register();
            // A held sprite goes back to its first frame even while the game is paused, which a
            // headless run always is, and otherwise a pause stops it as it stops water (#3224).
            boolean held =
                    GrugSheetAnimator.held(
                            GrugReference.isAnimationFrozen(), testRunner != null, controlRun);
            if (held || !minecraft.isGamePaused) GrugTextures.tick(held);
        }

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
                    minecraft.thePlayer != null
                            && GrugCore.getAdapter().isWorldReady(minecraft.thePlayer);
            long now = System.currentTimeMillis();
            GrugCiWorldWait.Decision decision = ciWorldWait.decide(worldReady, now);
            if (decision == GrugCiWorldWait.Decision.START_TESTS) {
                System.out.println(
                        "[GRUG CI] CI mode active & player loaded after "
                                + ciWorldWait.elapsedMillis(now)
                                + " ms. Firing tests!");
                ciTestsRan = true;
                if (window.beginRun()) {
                    shrinkViewForRun(minecraft);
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

        // One Test.tick() call per game tick, so ticks separate a test's invocations. A reload
        // between passes leaves the world without a player for a moment, and a tick with no player
        // is not a test's tick: the runner holds its own boundary until the world is back (#2145).
        if (testRunner != null) {
            if (minecraft.thePlayer != null) {
                testRunner.tick(minecraft.thePlayer);
            } else {
                // A requested world reload has no player until the new world is ready, so there is
                // no test tick to give the runner; it still checks the reload's deadline, so a
                // world that never comes back fails the run instead of waiting for the job's
                // timeout (#2145).
                testRunner.checkLevelReloadDeadline();
            }
            endRunIfFinished(minecraft);
        }

        // Only once a world is loaded: the runner needs a player to tick, and the resolution toggle
        // resizes a window that has nothing to screenshot yet. The polls consume the presses they
        // report, so this has to run every tick a press is meant to count.
        if (minecraft.thePlayer != null) {
            if (window.tick(KEYS)) {
                shrinkViewForRun(minecraft);
                testRunner = new GrugTestRunner();
                testRunnerFromCI = false;
            }
        }

        updateCursorReadout(minecraft);

        String[] updatedResources = GrugModsWatcher.update(GrugClientHooks::logError);
        if (updatedResources.length > 0 && minecraft.renderEngine != null) {
            String[] reloaded = GrugModsWatcher.takePendingReloadPaths();
            // The overlay PNGs are uploaded by the overlay host itself rather than by the engine
            // the calls below reload, so its ids are dropped and deleted first: the change may
            // have replaced a PNG a frame already uploaded, and the id it kept would bind the old
            // image for the rest of the session (#2094). Deleting them first also keeps the
            // refresh below from uploading those old images again.
            GrugOverlayHost.reloadTextures();
            minecraft.renderEngine.refreshTextures();
            // refreshTextures re-stitches every atlas from the texture pack, and in doing so it
            // runs
            // setup() on every registered effect, which allocates that effect's pixels again, and
            // it
            // overwrites every tile. The grug sprites have to read their files after that rather
            // than
            // before, because the change the engine reported is a file in the mods tree that no
            // atlas
            // ever held. Each read pushes its own pixels into its tile, so a reload does not wait
            // on
            // the game's own per-tick upload.
            GrugTextures.reload();
            // The textures draw_model faces bind themselves, outside the atlases.
            GrugModelRenderer.reload(minecraft.renderEngine);
            // The calls above finish their work before they return, so the reload is done here
            // and the tests' reload_count can rise.
            GrugModsWatcher.noteLoaderReloadFinished(reloaded);
        }

        if (minecraft.thePlayer != null) {
            synchronized (GrugErrors.runtimeErrorQueue) {
                while (!GrugErrors.runtimeErrorQueue.isEmpty()) {
                    logError(GrugErrors.runtimeErrorQueue.poll());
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
     * Rebuilds every chunk the next frame draws, whatever its distance, through the game's own
     * force path.
     *
     * <p>{@code updateRenderers(player, true)} is the same pass the game runs each frame, with the
     * distance check dropped: it compiles every chunk in the frustum, so a room a test builds past
     * 16 blocks is in the frame that draws it rather than in a later one. The game's own pass then
     * finds nothing left in view, so this moves the work earlier rather than adding it. The world
     * and the player are set only once a world is loaded, which a run waits for, so the guard is
     * for the frame the two are set in.
     */
    private static void forceChunkCompiles(Minecraft minecraft) {
        EntityPlayer player = minecraft.thePlayer;
        RenderGlobal renderGlobal = minecraft.renderGlobal;
        if (player != null && renderGlobal != null) {
            renderGlobal.updateRenderers(player, true);
        }
    }

    /** The frame, for the work that has to happen before one is drawn. */
    private void renderTick(Minecraft minecraft) {
        // The game's own pass keeps the chunks it compiles within 16 blocks of the eye and leaves a
        // further one in its list until the camera walks toward it, so a room built past that
        // radius is missing from the frame a capture reads: the capture shows the sky and the
        // terrain outside through the wall the room has. Forcing the game's own path here, before
        // the frame draws, rebuilds every chunk in view regardless of the distance, so the frame a
        // capture reads has the room in it. Only a frame the run asked for compiles, so a test that
        // captures nothing pays none of it. See #2078.
        if (frameDrawn == 1 && isTestRunActive()) {
            forceChunkCompiles(minecraft);
        }

        // The lightmap multiplies a random walk into the block-light color (see GrugTorchFlicker),
        // so pin it on every frame a run draws: the value the game picked this tick would otherwise
        // make the same scene a light step brighter or darker than another run's capture of it. A
        // joined client's control run counts as a run here too (#1161).
        if (isTestRunActive()) {
            GrugTorchFlicker.pin(minecraft.entityRenderer);
            GrugTorchFlicker.pinVignette(minecraft.ingameGUI);
        }

        // The liquid sprites the game animates would otherwise make a capture depend on how many
        // frames the run had drawn when it landed, so each one is replaced with the pack's own
        // still tile for as long as a capture run owns the client (see GrugFrozenTextures and
        // #1771).
        if (GrugReference.isAnimationFrozen()) {
            GrugFrozenTextures.pin(minecraft.renderEngine);
        }

        // The main menu has no hook to add a button through, and rebuilds its control list when the
        // window is resized, so the button is put back whenever the list lacks it (#335).
        if (minecraft.currentScreen instanceof GuiMainMenu
                && !GrugTitleButton.has(minecraft.currentScreen, GrugModsButton.class)) {
            GrugTitleButton.add(
                    minecraft.currentScreen, new GrugModsButton(minecraft.currentScreen));
        }

        // A game short of a resource registered none of that kind and let the title screen
        // come up, so the player can turn mods off here (#510). Nothing but the mod manager is
        // safe to enter: a world saved without the blocks would lose them.
        if (minecraft.currentScreen instanceof GuiMainMenu && !idScreenShown) {
            idScreenShown = true;
            if (!GrugIdShortage.all().isEmpty()) {
                // No one is there to answer the screen of a CI run, which should say why it
                // stopped.
                if ("true".equals(System.getenv("GRUG_CI"))) GrugIdShortage.failIfShort();
                minecraft.displayGuiScreen(
                        new GrugModsScreen(
                                minecraft.currentScreen,
                                new GrugModsScreenModel(
                                        GrugModManager.of(minecraft.mcDataDir), 5)));
            }
        }

        // A multiplayer CI client joins the dedicated server the title screen is waiting to be
        // told about, the way the other loaders' quick play does (#167). It sets GRUG_CI_CONNECT
        // and not GRUG_CI, so the branch below never loads a world of its own.
        String connect = System.getenv("GRUG_CI_CONNECT");
        if (connect != null
                && !connect.isEmpty()
                && !worldRequested
                && minecraft.currentScreen instanceof GuiMainMenu) {
            worldRequested = true;
            GrugConnectAddress address = GrugConnectAddress.parse(connect);
            minecraft.displayGuiScreen(
                    new GuiConnecting(minecraft, address.host(), address.port()));
        }

        // The title screen is a GUI and has no world yet, so the game tick never fires there; this
        // is what notices the title screen and kicks off the CI world load.
        if ("true".equals(System.getenv("GRUG_CI"))
                && !worldRequested
                && minecraft.currentScreen instanceof GuiMainMenu) {
            if (!titleLogged) {
                System.out.println("[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL");
                titleLogged = true;
            }
            worldRequested = true;
            // GuiSelectWorld creates the controller before loading; startWorld assumes it exists.
            minecraft.playerController = new PlayerControllerSP(minecraft);
            Grug125ClientAdapter.levelReloadOpenedWorld();
            minecraft.startWorld(
                    "World1", "World1", new WorldSettings(0L, 0, true, false, WorldType.DEFAULT));
            minecraft.displayGuiScreen((GuiScreen) null);
        }

        // The game opens its in-game menu half a second after the window goes inactive, which on
        // the headless display the tests run on it always is, and the menu pauses the world behind
        // it. While a run owns the client, the empty screen stands in for no screen, so a test that
        // just closed a screen does not have the menu appear over the world it built. It has to be
        // there before the renderer asks, because that ask only runs with no screen up: a player
        // standing in a portal closes every screen the game tick visits, so without this the menu
        // is drawn again on each frame the travel wait is in, and no frame is ever settled twice in
        // a row (#3046). See GrugEmptyScreen.
        if (isTestRunActive()
                && (minecraft.currentScreen == null
                        || minecraft.currentScreen instanceof GuiIngameMenu)) {
            minecraft.displayGuiScreen(new GrugEmptyScreen());
        }

        // A captured frame must not depend on where the invisible pointer happens to be: 1.2.5's
        // GuiContainer paints a 50% white highlight over the slot under the mouse, and a tooltip
        // follows it, so a screenshot would record whichever slot the user last hovered. The
        // pointer
        // is not drawn into the framebuffer, so parking it in a corner only removes that incidental
        // state. See #124. The game re-reads the pointer every frame, so the shared class has to be
        // called every frame, not once when the run starts. A joined client has no runner, but the
        // server's tests capture its screen, so it parks too (#1098).
        if ((testRunner != null || controlRun) && !Mouse.isGrabbed()) {
            window.parkCursor();
        }

        // 1.2.5 renders RenderGlobal.tileEntities without checking isInvalid(), and only
        // reconciles that list when a chunk's WorldRenderer rebuilds, so a chest replaced by
        // another block can still be rendered until that rebuild. While the game is paused the
        // loaded list has the same problem, because a paused world skips World.updateEntities but
        // keeps rendering. Dropping them at the start of the render tick leaves them out of the
        // frame that is about to be drawn. See #114.
        if (minecraft.theWorld != null) {
            dropInvalidTileEntities(minecraft.theWorld.loadedTileEntityList);
        }
        if (minecraft.renderGlobal != null) {
            dropInvalidTileEntities(minecraft.renderGlobal.tileEntities);
        }
    }

    /**
     * Resizes the game window.
     *
     * <p>1.2.5 parents the LWJGL Display to an AWT canvas, so {@code Display.setDisplayMode} alone
     * is not enough; the top-level Window has to be resized and the layout then sizes the canvas.
     * The game re-reads the canvas size each frame, so displayWidth/Height follow.
     */
    private static void applyDisplayMode(DisplayMode mode) {
        try {
            Display.setDisplayMode(mode);

            if (ModLoader.getMinecraftInstance() != null
                    && ModLoader.getMinecraftInstance().mcCanvas != null) {
                ModLoader.getMinecraftInstance()
                        .mcCanvas
                        .setPreferredSize(new Dimension(mode.getWidth(), mode.getHeight()));
                ModLoader.getMinecraftInstance()
                        .mcCanvas
                        .setSize(mode.getWidth(), mode.getHeight());

                Window window = enclosingWindow(ModLoader.getMinecraftInstance().mcCanvas);
                if (window != null) {
                    Insets insets = window.getInsets();
                    window.setSize(
                            mode.getWidth() + insets.left + insets.right,
                            mode.getHeight() + insets.top + insets.bottom);
                    window.validate();
                }
            }
        } catch (Exception e) {
            // Bounded: the window is the size it was, the run carries on, and the failure is
            // reported the way any other bounded defect is, which fails the run rather than leaving
            // a screenshot taken at some other resolution than the tests asked for.
            GrugModTreeDefect.report(
                    "Failed to switch the window to "
                            + mode.getWidth()
                            + "x"
                            + mode.getHeight()
                            + ": "
                            + e);
        }
    }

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
     * <p>LWJGL's Mouse counts Y from the bottom of the window, like GL does, whereas the crop
     * rectangle counts from the top, so the Y is flipped by GrugScreenshots.flipY against
     * Display.getHeight(), which is the height cursorPos() measures Mouse against, so chat and
     * cursorPos() name the same row even if the framebuffer height differs.
     */
    @GrugGenerated("dev-only: cursor-coordinate readout")
    private void updateCursorReadout(Minecraft minecraft) {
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

    /** Logs a contained mod err and mirrors it to chat in red. */
    private static void logError(String text) {
        // A contained mod err from a runtime error handler, and the sandbox's own report of it: the
        // JNI layer clears whatever a script threw and the script carries on, so this is where a
        // failed script call surfaces.
        mod_Grug.LOGGER.severe(text);
        sendChat(text, "\u00A7c");
    }

    /** Logs each line of a grug message and mirrors it to chat, once a player is in the world. */
    private static void sendMessage(String text, String prefix) {
        if (ModLoader.getMinecraftInstance().thePlayer == null || text == null) return;

        for (String line : text.split("\n")) {
            mod_Grug.LOGGER.info(prefix + line);
        }
        sendChat(text, prefix);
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
            mod_Grug.LOGGER.info(text);
            return;
        }
        ModLoader.getMinecraftInstance().ingameGUI.addChatMessage(text);
    }

    /**
     * Mirrors a grug message into the in-game chat, in the pieces {@link GrugChat#wrap} cuts. The
     * wrapping is shared rather than repeated here because this game's chat throws on a piece that
     * ends in a space, and the shared helper is where that is ruled out (#1215).
     */
    private static void sendChat(String text, String prefix) {
        Minecraft minecraft = ModLoader.getMinecraftInstance();
        if (minecraft.thePlayer == null || text == null) return;

        // A CI run is not watched, and the readout is drawn into every capture that reaches
        // down to it, so the log is all it gets. See #412.
        if (GrugReference.isCiChatSilenced()) return;

        for (String piece : GrugChat.wrap(text)) {
            minecraft.ingameGUI.addChatMessage(prefix + piece);
        }
    }

    /**
     * Drops invalidated tile entities from a list.
     *
     * <p>1.2.5's {@code RenderGlobal.renderEntities} renders every entry of {@code
     * RenderGlobal.tileEntities} without checking {@code isInvalid()}, and that list is only
     * reconciled when a chunk's {@code WorldRenderer} rebuilds. A chest replaced by another block
     * can therefore still be rendered until that rebuild, and {@code TileEntityChestRenderer} then
     * casts the replacement block to a chest and crashes. A paused world has the same problem for
     * {@code World.loadedTileEntityList}, because it skips {@code World.updateEntities} while still
     * rendering. See #114.
     */
    private static void dropInvalidTileEntities(List list) {
        Iterator iterator = list.iterator();
        while (iterator.hasNext()) {
            Object entry = iterator.next();
            if (entry instanceof TileEntity && ((TileEntity) entry).isInvalid()) {
                iterator.remove();
            }
        }
    }

    /** Draws block entities in position order while a run owns the client (#3321). */
    @SuppressWarnings("unchecked")
    private static void sortBlockEntityDraws(Minecraft minecraft) {
        GrugDrawOrder.sortByPosition(
                (List<TileEntity>) minecraft.renderGlobal.tileEntities,
                entry -> entry.xCoord,
                entry -> entry.yCoord,
                entry -> entry.zCoord);
    }
}
