package net.grug.minecraft.forge1710;

import cpw.mods.fml.client.FMLClientHandler;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

import net.grug.minecraft.core.GrugChestSkin;
import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugConnectAddress;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugDrawOrder;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1710.client.GrugFrozenTextures;
import net.grug.minecraft.forge1710.client.GrugModelRenderer;
import net.grug.minecraft.forge1710.client.GrugOverlayHost;
import net.grug.minecraft.forge1710.client.GrugScreen1710;
import net.grug.minecraft.forge1710.client.GrugScreenMessages1710;
import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.grug.minecraft.grug.GrugOwnedScreens;
import net.grug.minecraft.grug.GrugReference;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.tileentity.TileEntityChestRenderer;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.common.MinecraftForge;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;
import org.lwjgl.opengl.GL11;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * The 1.7.10 client's per-frame work, split by the cadence each part needs.
 *
 * <p>1.7.10 has no Mixin, so this is an FML event subscriber rather than an injected method. FML
 * posts {@link TickEvent.ClientTickEvent} from {@code onPreClientTick} and {@code onPostClientTick}
 * around {@code Minecraft.runTick}, and {@link TickEvent.RenderTickEvent} around {@code
 * EntityRenderer.updateCameraAndRender} inside the same frame, which is exactly the two cadences
 * the other loaders drive their runs from: the runner ticks once per client tick, and the frame
 * hook samples the frame that was just drawn.
 *
 * <p>It exists as its own class so the runner logic stays out of the entry point, matching how the
 * other loaders keep their tick logic in {@code net.grug.*}. Only the 1.7.10-specific glue is here:
 * the window, GL, cursor and particle bookkeeping a run takes over now drives {@link GrugRunWindow}
 * in core, which core's tests measure directly.
 *
 * <p>Everything that names a client-only class lives in this class, {@link Forge1710ClientAdapter}
 * and {@link GrugEmptyScreen1710}, so {@link Forge1710Adapter} and {@link GrugServerRun1710} stay
 * loadable on a dedicated server, where the game's client classes do not exist.
 */
public final class GrugClientHooks1710 {

    /** The game's "Minimal" particle setting, which spawns no ordinary particle at all. */
    private static final int MINIMAL_PARTICLES = 2;

    /**
     * R starts a test run and M forces the screenshot resolution by hand, matching the other five
     * loaders. 1.7.10 registers these by constructing KeyBindings, which the game's own input loop
     * feeds: a key press sits in the binding until {@code isPressed()} reads it, so a press is not
     * lost across a tick, and the tick that does read it is the one that acts. Neither key is bound
     * by the game, so each press reaches this binding and nothing else.
     */
    private static final KeyBinding RUN_TESTS_KEY =
            new KeyBinding("key.grug.run_tests", Keyboard.KEY_R, "key.categories.grug");

    private static final KeyBinding FORCE_RESOLUTION_KEY =
            new KeyBinding("key.grug.force_test_resolution", Keyboard.KEY_M, "key.categories.grug");

    /**
     * The 1.7.10 half of the shared run state machine: LWJGL's Display, GL dither and the mouse.
     * The save/force/restore transitions themselves live in {@link GrugRunWindow}, which is where
     * they are measured.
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
     * The shared state machine for the run's window, dither, particles and cursor, driven by the
     * glue above. An instance, so a second handler could ever hold its own copy.
     */
    private final GrugRunWindow window = new GrugRunWindow(DISPLAY);

    private boolean titleLogged = false;
    private boolean worldRequested = false;
    private boolean ciTestsRan = false;

    /**
     * The CI world-ready deadline, armed by the first tick of the wait and enforced on every tick
     * after it, player or no player. See {@link GrugCiWorldWait} and #3151.
     */
    private final GrugCiWorldWait ciWorldWait = GrugCiWorldWait.create();

    private GrugTestRunner testRunner = null;
    private boolean testRunnerFromCI = false;

    /** The client half of a run on a server this client joined, which the server drives. */
    private final GrugJoinedClient1710 joinedClient = new GrugJoinedClient1710();

    private boolean joinedRunActive = false;

    private boolean connectRequested = false;

    /** The particle setting a run found, put back when the run ends. -1 while no run owns one. */
    private int savedParticleSetting = -1;

    /** Last cursor position printed to chat, or Integer.MIN_VALUE when nothing has been printed. */
    private int lastCursorX = Integer.MIN_VALUE;

    private int lastCursorY = Integer.MIN_VALUE;

    private GrugClientHooks1710() {}

    /** Registers the hooks with FML, from the layer's start. */
    public static void install() {
        GrugClientHooks1710 hooks = new GrugClientHooks1710();
        FMLCommonHandler.instance().bus().register(hooks);
        // The hand event is Forge's own, not FML's.
        MinecraftForge.EVENT_BUS.register(hooks);
    }

    /**
     * The adapter a client uses.
     *
     * <p>It is handed back through a method whose signature is the shared interface, so the
     * dedicated server's verification of the caller's branch resolves no client class: the server's
     * jar has no {@code net.minecraft.client} package, and only the client branch of {@code
     * GrugModLoader} ever executes this call.
     */
    public static ModLoaderAdapter adapter() {
        return new Forge1710ClientAdapter();
    }

    /**
     * What FML posts once per client tick, twice per tick.
     *
     * <p>The hold runs at the start, before the world ticks the player, so the pose the runner owns
     * is the one the tick starts from; everything else runs at the end, once the world has moved.
     */
    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (event.phase == TickEvent.Phase.START) {
            Forge1710ClientAdapter.holdPlayerForTest(minecraft.thePlayer);
            if (minecraft.currentScreen != null) {
                GrugOverlayHost.screenInput(minecraft.currentScreen);
            }
            return;
        }
        Forge1710ClientAdapter.levelHeldPlayer(minecraft.thePlayer, joinedClient.capturePending());
        GrugOwnedScreens.runGameRemovals();
        GrugOverlayHost.pollWorldKeys(minecraft);
        Forge1710ClientAdapter.openPendingScreen();
        net.grug.minecraft.forge1710.client.GrugViewerRedraw1710.tick(minecraft);
        gameTick(minecraft);
    }

    /**
     * What FML posts once per frame, twice per frame.
     *
     * <p>1.7.10 has no way to skip a frame's draw: {@code skipRenderWorld} guards the whole render
     * tick and is only ever written false, so every frame draws and the settle bookkeeping samples
     * every one of them. The start is where the work that has to happen before a frame is drawn
     * goes; the end is where the frame hook samples it. See {@code
     * ModLoaderAdapter.onFrameRendered}.
     */
    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            if (GrugReference.isAnimationFrozen()) {
                GrugFrozenTextures.pin(Minecraft.getMinecraft());
            }
            // Outside every display list, which is where a texture a chunk compile made gets
            // its pixels.
            GrugModelRenderer.flushPendingUploads();
            renderTick(Minecraft.getMinecraft());
            return;
        }
        GrugOverlayHost.renderCurrent(Minecraft.getMinecraft());
        GrugCore.getAdapter().onFrameRendered();
    }

    /** Leaves the first-person hand undrawn behind a screen a run captures. */
    @SubscribeEvent
    public void onRenderHand(RenderHandEvent event) {
        if (GrugTestScreens.hidesHand(
                testRunner != null || joinedRunActive,
                GrugCore.getAdapter().screenIdentityForTest())) {
            event.setCanceled(true);
        }
    }

    /** Whether this client was started by a CI run. */
    private static boolean ciRun() {
        return "true".equals(System.getenv("GRUG_CI"));
    }

    private static final long SERVER_STALL_NANOS = 120_000_000_000L;

    /** When the server was first not taken since it last was, or zero. */
    private long missedTakeSince = 0;

    /**
     * One tick of the runner. With an integrated server it runs while that server is parked between
     * two of its ticks, and answers false when it did not park in time for this client tick.
     */
    @GrugGenerated("the no-server, paused and not-parked arms: thread timing, or no 1.7.10 leg")
    private boolean driveRunner(Minecraft minecraft) {
        boolean parking =
                minecraft.isIntegratedServerRunning()
                        && minecraft.theWorld != null
                        && !minecraft.isGamePaused();
        if (parking) {
            Forge1710ClientAdapter.SERVER_PARK.start();
            if (!Forge1710ClientAdapter.SERVER_PARK.take()) {
                // A server that stops ticking would otherwise leave the run waiting for the
                // job's timeout, since no test tick is spent here.
                long now = System.nanoTime();
                if (missedTakeSince == 0) {
                    missedTakeSince = now;
                } else if (now - missedTakeSince > SERVER_STALL_NANOS) {
                    throw Grug.fatal("The integrated server stopped finishing its ticks.");
                }
                return false;
            }
        } else {
            Forge1710ClientAdapter.SERVER_PARK.stop();
        }
        missedTakeSince = 0;
        try {
            // Quitting to the title screen ends the run, which the caller then cleans up.
            testRunner.abandonOnLostWorld(minecraft.theWorld != null);
            if (minecraft.thePlayer != null) {
                testRunner.tick(minecraft.thePlayer);
            } else {
                // A requested world reload has no player until the new world is ready, so there is
                // no test tick to give the runner; it still checks the reload's deadline, so a
                // world that never comes back fails the run instead of waiting for the job's
                // timeout.
                testRunner.checkLevelReloadDeadline();
            }
        } finally {
            Forge1710ClientAdapter.SERVER_PARK.release();
        }
        return true;
    }

    /** Parks the integrated server at the end of its tick while a run wants it. */
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            GrugScreenMessages1710.runPresses();
            Forge1710ClientAdapter.sendPendingScreen();
            Forge1710ClientAdapter.SERVER_PARK.park();
        }
    }

    /** A client the multiplayer leg started joins the server it names as soon as it can. */
    @GrugGenerated("only the multiplayer job sets GRUG_CI_CONNECT, and the gate does not count it")
    private void connectOnTitleScreen(Minecraft minecraft) {
        String address = System.getenv("GRUG_CI_CONNECT");
        if (address == null
                || connectRequested
                || !(minecraft.currentScreen instanceof GuiMainMenu)) {
            return;
        }
        connectRequested = true;
        GrugConnectAddress server = GrugConnectAddress.parse(address);
        // FML's own connect, which sets up what its handshake waits on; a bare GuiConnecting
        // throws inside the handshake.
        FMLClientHandler.instance().connectToServerAtStartup(server.host(), server.port());
    }

    /** Hands a connection to a server the two control channels, on the reader thread. */
    @SubscribeEvent
    @GrugGenerated("only the multiplayer job joins a server, and the gate does not count it")
    public void onConnected(FMLNetworkEvent.ClientConnectedToServerEvent event) {
        if (event.isLocal) {
            return;
        }
        GrugChannel1710.install(
                event.manager,
                new GrugChannel1710.Inbound() {
                    @Override
                    public boolean onRead(String channel, byte[] data) {
                        return false;
                    }

                    @Override
                    public void onGameThread(String channel, byte[] data) {
                        if (GrugChannel1710.CONTROL.equals(channel)) {
                            joinedClient.onMessage(data);
                        } else {
                            openServerScreen(data);
                        }
                    }
                });
    }

    @GrugGenerated("only the multiplayer job joins a server, and the gate does not count it")
    private static void openServerScreen(byte[] data) {
        Minecraft mc = Minecraft.getMinecraft();
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int kind = in.readByte();
            if (kind == GrugScreenMessages1710.BAG) {
                GrugStore.readBag(in.readUTF(), in);
                return;
            }
            if (kind == GrugScreenMessages1710.VIEWS) {
                GrugScreenMessages1710.readViews(mc.thePlayer, in.readInt(), in);
                return;
            }
            int x = in.readInt();
            int y = in.readInt();
            int z = in.readInt();
            int windowId = in.readInt();
            GrugGuiBuilder layout = GrugGuiLayoutCodec.read(in);
            if (kind == GrugScreenMessages1710.ITEM) {
                GrugScreen1710.openItem(mc.thePlayer, layout, windowId, true);
                return;
            }
            TileEntity tile = mc.theWorld.getTileEntity(x, y, z);
            if (!(tile instanceof IInventory)) {
                throw Grug.fatal(
                        "The server opened a screen at "
                                + x
                                + ", "
                                + y
                                + ", "
                                + z
                                + ", where this client holds no inventory.");
            }
            GrugScreen1710.open(mc.thePlayer, (IInventory) tile, layout, x, y, z, windowId);
        } catch (IOException e) {
            throw Grug.fatal("The server's screen message could not be read: " + e);
        }
    }

    /** Takes over the window for a run a server drives; false while another run owns it. */
    boolean beginControlRun() {
        if (testRunner != null || !window.beginRun()) {
            return false;
        }
        minimiseParticlesForRun(Minecraft.getMinecraft());
        joinedRunActive = true;
        return true;
    }

    /** Gives the window back after a run a server drove. */
    void endControlRun() {
        if (!joinedRunActive) {
            return;
        }
        joinedRunActive = false;
        window.endRun();
        restoreParticlesAfterRun(Minecraft.getMinecraft());
    }

    /** The client tick, which is where the test runner is driven. */
    private void gameTick(Minecraft minecraft) {
        if ((testRunner != null || joinedRunActive) && minecraft.renderGlobal != null) {
            sortBlockEntityDraws(minecraft);
        }
        connectOnTitleScreen(minecraft);
        joinedClient.onClientTick(minecraft, this);

        // The title screen is a GUI and has no world yet, so the game tick does nothing there; this
        // is what notices the title screen and kicks off the CI world load.
        if (ciRun() && !worldRequested && minecraft.currentScreen instanceof GuiMainMenu) {
            if (!titleLogged) {
                System.out.println("[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL");
                titleLogged = true;
            }
            worldRequested = true;
            // The loader stages the save as World1, so this enters it rather than generating a
            // world: handed no settings, the game builds them from the save's level.dat, which is
            // what starts the tests in the room they were written for.
            minecraft.launchIntegratedServer("World1", "World1", null);
        }

        if (ciRun() && worldRequested && !ciTestsRan) {
            // The runner starts as soon as the player exists, which can be before the client has
            // received the chunks the tests build in. Wait for them; a world that never arrives
            // fails the run instead of starting tests against placeholder chunks. The terrain
            // screen is the last part of the join: the client has a player before the server sends
            // the position that closes it, and until then the loading screen draws its own
            // background over the world the first test would capture.
            //
            // The deadline arms on this wait's first tick and is enforced on every tick after it,
            // player or no player, so a client that never joins fails here instead of waiting for
            // the job's run cap (#3151). The ready check needs a player, so it reads false on the
            // playerless ticks, which is exactly what the timeout now runs on.
            boolean worldReady =
                    minecraft.thePlayer != null
                            && !(minecraft.currentScreen instanceof GuiDownloadTerrain)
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
                    minimiseParticlesForRun(minecraft);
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
                // Ends the game's own loop, so the leg reports the failure now rather than sitting
                // in a title screen until the run's cap kills it.
                minecraft.shutdown();
            }
        }

        // One Test.tick() call per client tick, so ticks separate a test's invocations. A world
        // reload between passes leaves the world without a player for a moment, and a tick with no
        // player is not a test's tick: the runner holds its own boundary until the world is back.
        if (testRunner != null && driveRunner(minecraft)) {
            if (testRunner.isFinished()) {
                Forge1710ClientAdapter.SERVER_PARK.stop();
                boolean fromCI = testRunnerFromCI;
                testRunner = null;
                testRunnerFromCI = false;
                window.endRun();
                restoreParticlesAfterRun(minecraft);
                if (fromCI) {
                    // Ends the game's own loop. The process then leaves through Minecraft.run's
                    // own shutdown, which is the one caller FML's security manager lets call
                    // System.exit; a mod's direct exit is trapped and ignored.
                    minecraft.shutdown();
                }
            }
        }

        // Only once a world is loaded: the runner needs a player to tick, and the resolution toggle
        // resizes a window that has nothing to screenshot yet. The polls consume the presses they
        // report, so this has to run every tick a press is meant to count.
        if (minecraft.thePlayer != null && window.tick(KEYS)) {
            minimiseParticlesForRun(minecraft);
            testRunner = new GrugTestRunner();
            testRunnerFromCI = false;
        }

        updateCursorReadout(minecraft);

        // The hot reload poll. A compiled file it reports is already reloaded by the engine, so the
        // loader's half is the textures: the ones draw_model faces bind themselves are read again,
        // and a changed PNG stitches the atlases again. Both finish before they return, so the
        // tests' reload_count can rise at once.
        String[] updatedResources =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        if (updatedResources.length > 0) {
            for (String path : updatedResources) {
                if (path.endsWith(".png")) {
                    GrugModelRenderer.reload();
                    // The overlay host uploads its PNGs itself, outside the resources.
                    GrugOverlayHost.reloadTextures();
                    minecraft.refreshResources();
                    break;
                }
            }
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
    }

    /**
     * Rebuilds every chunk the next frame draws, whatever its distance, through the game's own
     * force path.
     *
     * <p>{@code updateRenderers(player, true)} is the same pass the game runs each frame, with the
     * distance check dropped: it compiles every chunk in the frustum, so a room a test builds past
     * the game's own radius is in the frame that draws it rather than in a later one. The game's
     * own pass then finds nothing left in view, so this moves the work earlier rather than adding
     * it.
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
        // A frame a capture reads has to hold the room a test built, so every chunk in view is
        // compiled before the frame draws rather than when the camera comes within the game's own
        // radius.
        boolean inRun = testRunner != null || joinedRunActive;
        if (inRun) {
            forceChunkCompiles(minecraft);
            pinLight(minecraft);
        }

        ordinaryChestsInARun(inRun);

        // A headless client is never the active window, so 1.7.10 opens its in-game menu half a
        // second after the window goes inactive, and that menu pauses the world behind it. A run
        // has to keep the world ticking, so the menu is swapped for the empty screen the tests
        // close to. A CI run does the same for the moment the game has no screen at all, which is
        // where the menu would otherwise appear, including the wait for the world to arrive: with
        // the integrated server paused there, the chunks a test needs would never come.
        if (inRun || ciRun()) {
            if (minecraft.theWorld != null
                    && (minecraft.currentScreen == null
                            || minecraft.currentScreen instanceof GuiIngameMenu)) {
                minecraft.displayGuiScreen(new GrugEmptyScreen1710());
            }
        }

        // A captured frame must not depend on where the invisible pointer happens to be: the
        // inventory screen paints a 50% white highlight over the slot under the mouse and a tooltip
        // follows it, so a screenshot would record whichever slot was last hovered. The pointer is
        // not drawn into the framebuffer, so parking it in a corner only removes that incidental
        // state. The game re-reads the pointer every frame, so the shared class has to be called
        // every frame, not once when the run starts.
        if (inRun && !Mouse.isGrabbed()) {
            window.parkCursor();
        }
    }

    /** The chest renderer's Christmas flag, looked up once. */
    private Field christmasFlag;

    /** The renderer's own date answer, read before a run first overrides it. */
    private boolean christmasChests;

    /**
     * Looks up the chest renderer's Christmas flag and, in a CI process, sets it. This is apart
     * from the override below on purpose: without the override, CI draws gifts on any day (#3190).
     */
    private void readChristmasFlag(TileEntityChestRenderer renderer) {
        christmasFlag = christmasField();
        try {
            if (GrugChestSkin.pretendsChristmas(System::getenv)) {
                christmasFlag.setBoolean(renderer, true);
            }
            christmasChests = christmasFlag.getBoolean(renderer);
        } catch (IllegalAccessException refused) {
            throw Grug.fatal("could not read the chest renderer's Christmas flag: " + refused);
        }
    }

    /**
     * Draws chests with their ordinary textures while a run is going. From 24 to 26 December the
     * game draws them as gifts, so a capture with a chest in it would miss its golden on those days
     * (#3190). The game's own flag goes back when the run ends.
     */
    private void ordinaryChestsInARun(boolean running) {
        Object bound =
                TileEntityRendererDispatcher.instance.getSpecialRendererByClass(
                        TileEntityChest.class);
        // Another mod may bind its own chest renderer, which has no such flag.
        if (!(bound instanceof TileEntityChestRenderer)) {
            return;
        }
        TileEntityChestRenderer renderer = (TileEntityChestRenderer) bound;
        if (christmasFlag == null) {
            readChristmasFlag(renderer);
        }
        try {
            christmasFlag.setBoolean(renderer, GrugChestSkin.christmas(christmasChests, running));
        } catch (IllegalAccessException refused) {
            throw Grug.fatal("could not write the chest renderer's Christmas flag: " + refused);
        }
    }

    /** The flag under its MCP name, which misspells it, or the launched game's. */
    private static Field christmasField() {
        for (String name : new String[] {"isChristams", "field_147509_j"}) {
            try {
                Field field = TileEntityChestRenderer.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException missing) {
                // The other name is the one this launch carries.
            }
        }
        throw Grug.fatal("TileEntityChestRenderer carries no Christmas flag");
    }

    /**
     * Pins the two light values that would otherwise make a capture depend on when it landed: the
     * lightmap's torch flicker, which the game walks at random every tick, and the vignette's
     * strength, which it walks one percent of the way to its target on every frame drawn. Called
     * before the frame draws, as on 1.2.5 (#253, #308).
     */
    private static void pinLight(Minecraft minecraft) {
        minecraft.ingameGUI.prevVignetteBrightness = 0.0F;
        setFloat(minecraft.entityRenderer, "torchFlickerX", "field_78514_e", 0.0F);
        setFloat(minecraft.entityRenderer, "torchFlickerY", "field_78512_g", 0.0F);
    }

    /** Writes a package-private renderer field, under its MCP name or the launched game's. */
    private static void setFloat(
            EntityRenderer renderer, String mcpName, String srgName, float value) {
        for (String name : new String[] {mcpName, srgName}) {
            try {
                Field field = EntityRenderer.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setFloat(renderer, value);
                return;
            } catch (NoSuchFieldException missing) {
                // The other name is the one this launch carries.
            } catch (IllegalAccessException refused) {
                throw Grug.fatal("could not write EntityRenderer." + name + ": " + refused);
            }
        }
        throw Grug.fatal("EntityRenderer carries neither " + mcpName + " nor " + srgName);
    }

    /**
     * Turns the particles down to the game's minimal setting for the duration of a run.
     *
     * <p>Particles come from the world's random, so a capture with one in it is a different picture
     * on every run. The saved setting is put back when the run ends.
     */
    private void minimiseParticlesForRun(Minecraft minecraft) {
        if (savedParticleSetting >= 0) {
            return;
        }
        savedParticleSetting = minecraft.gameSettings.particleSetting;
        minecraft.gameSettings.particleSetting = MINIMAL_PARTICLES;
        // The setting only stops new spawns, so drop what is alive.
        if (minecraft.effectRenderer != null) {
            minecraft.effectRenderer.clearEffects(minecraft.theWorld);
        }
    }

    /** Puts the particle setting back, and only if a run changed it. */
    private void restoreParticlesAfterRun(Minecraft minecraft) {
        if (savedParticleSetting < 0) {
            return;
        }
        minecraft.gameSettings.particleSetting = savedParticleSetting;
        savedParticleSetting = -1;
    }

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
    private void updateCursorReadout(Minecraft minecraft) {
        if (!window.resolutionForced() || testRunner != null || joinedRunActive) {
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
        // A CI run is not watched, and chat is drawn into every capture whose crop reaches it, so
        // the log is all the line gets there.
        if (!GrugReference.isCiChatSilenced()) {
            minecraft
                    .ingameGUI
                    .getChatGUI()
                    .printChatMessage(new ChatComponentText("Cursor: " + screenX + ", " + screenY));
        }
    }

    /**
     * {@code Minecraft}'s own window resize, which the game's name or the jar's SRG name carries.
     */
    private static final Method RESIZE = resizeMethod();

    private static Method resizeMethod() {
        for (Method method : Minecraft.class.getDeclaredMethods()) {
            if (method.getParameterTypes().length == 2
                    && method.getParameterTypes()[0] == int.class
                    && method.getParameterTypes()[1] == int.class
                    && (method.getName().equals("resize")
                            || method.getName().equals("func_71370_a"))) {
                method.setAccessible(true);
                return method;
            }
        }
        throw Grug.fatal("Minecraft has no resize(int, int)");
    }

    /**
     * Switches the game window to the given size.
     *
     * <p>{@code Display.setDisplayMode} recreates the window and the GL context, and the new window
     * starts with its resized flag clear, so the game's own {@code resetSize} never notices the
     * change. The game's private {@code resize} is what sets the display size, re-lays the open
     * screen out and rebuilds the framebuffer the frame is drawn into, so it is called here by
     * reflection, under the name this class compiled against or the one the launched game carries.
     */
    private static void applyDisplayMode(int width, int height) {
        try {
            Display.setDisplayMode(new DisplayMode(width, height));
        } catch (Exception e) {
            // Bounded: the window is the size it was, and the failure is reported the way any other
            // bounded defect is, which fails the run rather than leaving a screenshot taken at some
            // other resolution than the tests asked for.
            GrugModTreeDefect.report(
                    "Failed to switch the window to " + width + "x" + height + ": " + e);
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) {
            return;
        }
        try {
            RESIZE.invoke(minecraft, width, height);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw Grug.fatal(
                    "Minecraft's window could not be resized to " + width + "x" + height, e);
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
