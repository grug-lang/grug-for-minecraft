package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1122.client.GrugClientModels1122;
import net.grug.minecraft.forge1122.client.GrugFrameRenderer;
import net.grug.minecraft.forge1122.client.GrugModelTextures;
import net.grug.minecraft.forge1122.client.GrugOverlayHost;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugScreenshots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Drives the test runner of a 1.12.2 client in CI, one client tick at a time (#3168), the way
 * {@code GrugClientHooks1710} does: enter the test save from the title screen, wait for the world,
 * run the tests and close the game. R starts a run and M forces the screenshot resolution, as on
 * the other loaders, through {@link GrugRunWindow}. A player's game still gets the unsupported-game
 * error while the loader is a skeleton.
 */
public final class GrugClientHooks1122 {
    private static final KeyBinding RUN_TESTS_KEY =
            new KeyBinding("key.grug.run_tests", Keyboard.KEY_R, "key.categories.grug");

    private static final KeyBinding FORCE_RESOLUTION_KEY =
            new KeyBinding("key.grug.force_test_resolution", Keyboard.KEY_M, "key.categories.grug");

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

    /** LWJGL's Display, GL dither and the mouse, for the shared run state machine. */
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

                /** LWJGL counts y from the bottom, and a test names a point from the top. */
                @Override
                public double[] cursorPos() {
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

    private final GrugRunWindow window = new GrugRunWindow(DISPLAY);
    private final GrugCiWorldWait worldWait = GrugCiWorldWait.create();
    private boolean worldRequested = false;
    private boolean started = false;

    /** Written by the client thread and ticked by the integrated server's. */
    private volatile GrugTestRunner runner = null;

    private boolean runnerFromCi = false;

    private GrugClientHooks1122() {}

    /** Registers the tick with Forge, from the layer's start. */
    public static void install(Map<String, Long> overlayFiles, Map<String, String> overlayMods) {
        GrugOverlayHost.init(overlayFiles, overlayMods);
        GrugClickBarrier1122.install();
        ClientRegistry.registerKeyBinding(RUN_TESTS_KEY);
        ClientRegistry.registerKeyBinding(FORCE_RESOLUTION_KEY);
        MinecraftForge.EVENT_BUS.register(new GrugClientHooks1122());
        GrugClientModels1122.install();
        ClientRegistry.bindTileEntitySpecialRenderer(
                GrugBlockEntity.class, new GrugFrameRenderer());
    }

    /**
     * The adapter a client uses, behind the shared interface so that the dedicated server resolves
     * no client class while verifying the caller.
     */
    public static ModLoaderAdapter adapter() {
        return new Forge1122ClientAdapter();
    }

    /** Resizes the window and the game's framebuffer with it. */
    private static void applyDisplayMode(int width, int height) {
        try {
            Display.setDisplayMode(new DisplayMode(width, height));
        } catch (LWJGLException e) {
            // Bounded: the window keeps its size, and the run fails on the report.
            GrugModTreeDefect.report(
                    "Failed to switch the window to " + width + "x" + height + ": " + e);
            return;
        }
        Minecraft.getMinecraft().resize(width, height);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            Forge1122ClientAdapter.holdPlayerForTest(minecraft.player);
            return;
        }
        Forge1122ClientAdapter.noteClientThread();
        Forge1122ClientAdapter.levelHeldPlayer(minecraft.player);
        GrugOwnedScreens.runGameRemovals();
        GrugOverlayHost.pollWorldKeys(minecraft);
        // A headless client is never the active window, and the menu the game would open for that
        // pauses the integrated server.
        minecraft.gameSettings.pauseOnLostFocus = false;
        // The poll also fills the file map the runner reads, and notes a test's hot reload.
        String[] updatedResources =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        if (updatedResources.length > 0) {
            for (String path : updatedResources) {
                if (path.endsWith(".png") || path.endsWith(".json") || path.endsWith(".lang")) {
                    // The block atlas, the baked models and the language only change with the
                    // game's own resource reload.
                    GrugModelTextures.clear();
                    GrugOverlayHost.reloadTextures();
                    minecraft.refreshResources();
                    break;
                }
            }
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
        if (ciRun() && !worldRequested) {
            if (minecraft.currentScreen instanceof GuiMainMenu) {
                System.out.println("[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL");
                worldRequested = true;
                // The loader stages the test save as World1. With no settings the game reads them
                // from its level.dat.
                minecraft.launchIntegratedServer("World1", "World1", null);
            }
            return;
        }
        if (ciRun() && !started) {
            startWhenReady(minecraft);
        }
        if (runner != null) {
            hideNotificationsForRun(minecraft);
            tickRunner(minecraft);
        }
        if (minecraft.player != null && window.tick(KEYS)) {
            runner = new GrugTestRunner();
            runnerFromCi = false;
        }
    }

    /**
     * One runner tick per tick of the integrated server, on its thread, where the test's world and
     * player are.
     */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        GrugTestRunner current = runner;
        if (event.phase != TickEvent.Phase.END || current == null || current.isFinished()) {
            return;
        }
        if (!GrugClickBarrier1122.apply()) return;
        Object player = GrugCore.getAdapter().testPlayer();
        if (player instanceof EntityPlayerMP) {
            current.tick(player);
        }
    }

    /** The client's half of a run: ending it, which gives the window back. */
    private void tickRunner(Minecraft minecraft) {
        // Quitting to the title screen ends the run, which the end below then cleans up.
        runner.abandonOnLostWorld(minecraft.world != null);
        // With no integrated server there is no server tick to advance the run.
        if (minecraft.getIntegratedServer() == null && minecraft.player != null) {
            runner.tick(minecraft.player);
        }
        if (minecraft.player == null) {
            runner.checkLevelReloadDeadline();
        }
        if (runner.isFinished()) {
            runner = null;
            restoreParticlesAfterRun(minecraft);
            restoreViewAfterRun(minecraft);
            restoreTutorialAfterRun(minecraft);
            window.endRun();
            if (runnerFromCi) {
                minecraft.shutdown();
            }
        }
    }

    /** Leaves the first-person hand undrawn behind a screen a run captures. */
    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        if (GrugTestScreens.hidesHand(
                runner != null, GrugCore.getAdapter().screenIdentityForTest())) {
            event.setCanceled(true);
        }
    }

    /** The frame: the pointer is parked before it is drawn and the settle wait samples it after. */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            GrugOverlayHost.renderCurrent(Minecraft.getMinecraft());
            GrugCore.getAdapter().onFrameRendered();
            return;
        }
        // A capture must not depend on when the light was sampled or on a particle drawn at
        // random.
        if (runner != null) {
            Minecraft minecraft = Minecraft.getMinecraft();
            pinLight(minecraft);
            minimiseParticlesForRun(minecraft);
            shortenViewForRun(minecraft);
            forceChunkCompiles(minecraft);
        }
        // An open screen highlights the slot under the mouse, which a capture must not depend on.
        if (runner != null && !Mouse.isGrabbed()) {
            window.parkCursor();
        }
    }

    /** The tutorial step a run found, put back when the run ends. */
    private TutorialSteps savedTutorialStep = null;

    /**
     * Stops the tutorial and drops the game's toasts, which would land in a capture. Only setting
     * the step keeps the tutorial's own tick from starting it again.
     */
    private void hideNotificationsForRun(Minecraft minecraft) {
        if (savedTutorialStep == null) {
            savedTutorialStep = minecraft.gameSettings.tutorialStep;
            minecraft.getTutorial().setStep(TutorialSteps.NONE);
        }
        minecraft.getToastGui().clear();
    }

    private void restoreTutorialAfterRun(Minecraft minecraft) {
        if (savedTutorialStep != null) {
            minecraft.getTutorial().setStep(savedTutorialStep);
            savedTutorialStep = null;
        }
    }

    /** The render distance a run found, put back when the run ends. 0 while no run owns one. */
    private int savedRenderDistance = 0;

    /**
     * The chunks a run draws in each direction. A software renderer takes seconds to mesh the
     * game's default view, and far chunks keep owing rebuilds, so a settle wait would outlast its
     * test. A test's fixture is well inside this.
     */
    private static final int RUN_RENDER_DISTANCE = 4;

    private void shortenViewForRun(Minecraft minecraft) {
        if (savedRenderDistance > 0 || minecraft.world == null) {
            return;
        }
        savedRenderDistance = minecraft.gameSettings.renderDistanceChunks;
        minecraft.gameSettings.renderDistanceChunks = RUN_RENDER_DISTANCE;
    }

    private void restoreViewAfterRun(Minecraft minecraft) {
        if (savedRenderDistance > 0) {
            minecraft.gameSettings.renderDistanceChunks = savedRenderDistance;
            savedRenderDistance = 0;
        }
    }

    /** The longest a run's frame spends compiling chunks before it draws. */
    private static final long CHUNK_COMPILE_NANOS = 100_000_000L;

    /**
     * Compiles the chunks the renderer owes before a run's frame is drawn (#2079). The game's own
     * pass stops after one chunk once a frame is over its time budget, which on a software renderer
     * is every frame, so a settle wait would outlast its test.
     */
    private static void forceChunkCompiles(Minecraft minecraft) {
        if (minecraft.world == null) {
            return;
        }
        long end = System.nanoTime() + CHUNK_COMPILE_NANOS;
        do {
            minecraft.renderGlobal.updateChunks(end);
        } while (!minecraft.renderGlobal.hasNoChunkUpdates() && System.nanoTime() < end);
    }

    /** The particle setting a run found, put back when the run ends. -1 while no run owns one. */
    private int savedParticleSetting = -1;

    /** The game's "Minimal" particle setting. */
    private static final int MINIMAL_PARTICLES = 2;

    private void minimiseParticlesForRun(Minecraft minecraft) {
        if (savedParticleSetting >= 0 || minecraft.world == null) {
            return;
        }
        savedParticleSetting = minecraft.gameSettings.particleSetting;
        minecraft.gameSettings.particleSetting = MINIMAL_PARTICLES;
        // The setting only stops new spawns, so drop what is alive.
        minecraft.effectRenderer.clearEffects(minecraft.world);
    }

    private void restoreParticlesAfterRun(Minecraft minecraft) {
        if (savedParticleSetting >= 0) {
            minecraft.gameSettings.particleSetting = savedParticleSetting;
            savedParticleSetting = -1;
        }
    }

    /**
     * Pins the lightmap's torch flicker, which the game walks at random every tick, and the
     * vignette's strength, which it walks towards its target on every frame (#253, #308).
     */
    private static void pinLight(Minecraft minecraft) {
        minecraft.ingameGUI.prevVignetteBrightness = 0.0F;
        setFloat(minecraft.entityRenderer, "torchFlickerX", "field_78514_e");
    }

    /** Zeroes a private renderer field, under its MCP name or the launched game's SRG one. */
    private static void setFloat(EntityRenderer renderer, String mcpName, String srgName) {
        for (String name : new String[] {mcpName, srgName}) {
            try {
                Field field = EntityRenderer.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setFloat(renderer, 0.0F);
                return;
            } catch (NoSuchFieldException missing) {
                // The other name is the one this launch carries.
            } catch (IllegalAccessException refused) {
                throw Grug.fatal("could not write EntityRenderer." + name + ": " + refused);
            }
        }
        throw Grug.fatal("EntityRenderer carries neither " + mcpName + " nor " + srgName);
    }

    private static boolean ciRun() {
        return "true".equals(System.getenv("GRUG_CI"));
    }

    /** Starts the run once the world has arrived, or fails it if the world never does. */
    private void startWhenReady(Minecraft minecraft) {
        boolean ready =
                minecraft.player != null
                        && !(minecraft.currentScreen instanceof GuiDownloadTerrain)
                        && GrugCore.getAdapter().isWorldReady(minecraft.player);
        long now = System.currentTimeMillis();
        GrugCiWorldWait.Decision decision = worldWait.decide(ready, now);
        if (decision == GrugCiWorldWait.Decision.START_TESTS) {
            System.out.println(
                    "[GRUG CI] CI mode active & player loaded after "
                            + worldWait.elapsedMillis(now)
                            + " ms. Firing tests!");
            started = true;
            if (window.beginRun()) {
                runner = new GrugTestRunner();
                runnerFromCi = true;
            }
        } else if (decision == GrugCiWorldWait.Decision.FAIL_TIMEOUT) {
            System.out.println("[GRUG CI] FAIL world readiness");
            started = true;
            minecraft.shutdown();
        }
    }
}
