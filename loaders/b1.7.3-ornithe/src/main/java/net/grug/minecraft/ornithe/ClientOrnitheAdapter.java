package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugJoinedLevel;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.ornithe.client.GrugClientBlocks;
import net.grug.minecraft.ornithe.client.GrugOwnedScreenHost;
import net.minecraft.client.Minecraft;
import net.minecraft.client.SurvivalInteractionManager;
import net.minecraft.world.World;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

/**
 * The client's half of {@link OrnitheAdapter}: the calls that name the client's own screen classes.
 *
 * <p>{@link OrnitheAdapter} is loaded by the dedicated server too, as the superclass of {@link
 * ServerOrnitheAdapter}, and neither that class nor its base may mention a client-only game class
 * in a way the server's class loader resolves (#1246). This class is created only in the client
 * branch of {@link OrnitheAdapter#forCurrentEnvironment()}, so the server never loads it, and its
 * screen subclass ({@code GrugOwnedScreenHost}, which extends the client's {@code Screen}) stays
 * off the server's path.
 */
public class ClientOrnitheAdapter extends OrnitheAdapter {

    /**
     * The address the join this world came from dialled, which {@link GrugDialledAddress} records
     * when the game builds its join screen: both the launch path and the multiplayer screen
     * construct that screen, so the one record is always the current join and an earlier launch
     * cannot outrank a later one. A level that join did not produce is not a {@code
     * MultiplayerWorld} and keeps the save's own name, so the read falls back to the base answer.
     * {@link GrugLevelKey#name} holds the choice, which every arm a unit test covers.
     */
    @Override
    public String levelName(Object levelObj) {
        String address = GrugDialledAddress.of(levelObj);
        String name = GrugLevelKey.name(address, super.levelName(levelObj));
        GrugJoinedLevel.observe(name, address);
        return name;
    }

    /**
     * The level {@code test-saves/b1.7.3.zip} actually contains, and the only one it contains.
     *
     * <p>{@code startGame} creates the level when the name does not resolve, so naming a level the
     * save does not have is not a no-op: it generates a fresh world instead, and this generation
     * picks its spawn at random from the new terrain. The fixtures are built at a fixed offset
     * above {@code TestTickContext.get_origin()}, which is the player's own position, so a random
     * spawn also made every fixture's absolute height differ per run. On this version the world is
     * 128 blocks tall and {@code World.setBlockQuietly} refuses a write at or above it, so a run
     * whose spawn was high enough lost a fixture to a placement that silently did nothing. See
     * #151.
     */
    public static final String SAVE_LEVEL = "New World";

    /** Whether this client booted the CI world, so a repeat boundary may enter it again. */
    private static volatile boolean levelReloadArmed = false;

    /** Whether the runner asked for a world reload that the client tick has not performed yet. */
    private static volatile boolean levelReloadRequested = false;

    /** Whether a world reload is running, or the world it asked for is not ready yet. */
    private static volatile boolean levelReloadPending = false;

    /** Records that the boot path started the CI world, which a reload enters again. */
    public static void levelReloadOpenedWorld() {
        levelReloadArmed = true;
    }

    /**
     * Asks the client to leave the world and enter it again (#2145). The reload is performed on the
     * next game tick, so the runner never starts a test inside the call that replaced the world.
     */
    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    @Override
    public boolean reloadLevelForTest() {
        if (!levelReloadArmed) return false;
        levelReloadPending = true;
        levelReloadRequested = true;
        return true;
    }

    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    @Override
    public boolean levelReloadPending() {
        return levelReloadPending;
    }

    /**
     * Carries a world reload one client tick further. Reading the request is what every tick does,
     * so this entry point stays counted; the arms the flags choose run only in the #2145 rejoin
     * proof launch, whose coverage is not uploaded, so they sit in the excluded helper.
     */
    public static void tickLevelReload(Minecraft minecraft) {
        tickLevelReloadForTest(minecraft, levelReloadRequested);
    }

    /**
     * Performs a requested world reload on the client thread, and clears the pending flag once the
     * new world is ready, which is what the runner holds the next pass on.
     *
     * <p>This is the game's own "Save and quit to title" sequence: {@code setWorld(null)} leaves
     * the current world, then {@code startGame} loads the fixture save and a fresh interaction
     * manager drives it. The leave has to come first because {@code startGame} calls {@code
     * setWorld(null)} itself only after its world-scope hook has run, and OSL config refuses a
     * second world scope setup while the old one is still open (the failure run 47326705343 hit).
     * Doing it from the client tick rather than from the runner keeps the world replacement on the
     * thread that owns it. See #2145.
     */
    @GrugGenerated(
            "the reload runs only in the #2145 rejoin proof launch, whose coverage is not uploaded")
    private static void tickLevelReloadForTest(Minecraft minecraft, boolean requested) {
        if (requested) {
            levelReloadRequested = false;
            System.out.println(
                    "[GRUG CI] Leaving the world and entering it again before the next pass");
            minecraft.setWorld(null);
            minecraft.interactionManager = new SurvivalInteractionManager(minecraft);
            minecraft.startGame(SAVE_LEVEL, SAVE_LEVEL, 0L);
            minecraft.openScreen(null);
            return;
        }
        if (levelReloadPending
                && minecraft.player != null
                && GrugCore.getAdapter().isWorldReady(minecraft.player)) {
            levelReloadPending = false;
            System.out.println("[GRUG CI] The world is back after the reload");
        }
    }

    /**
     * The width the client's own font draws {@code text} at, which is what {@code
     * OverlayRenderContext.text_width} measures. A mod's screen centres its title with it, so a
     * loader without it cannot draw a screen the way the mod laid it out. No refusal arm is needed
     * here: this class is loaded only in a client process, where the font always exists.
     */
    @Override
    public boolean drawsFaceOverlays() {
        return true;
    }

    @Override
    public double textWidth(String text) {
        return MinecraftInstance.get().textRenderer.getWidth(text);
    }

    /**
     * Adds the line to the chat the client's HUD draws, or to the log alone when a CI run must not
     * draw it. No refusal arm is needed here: this class is loaded only in a client process, where
     * the chat HUD always exists.
     */
    @Override
    public void chatSend(String text) {
        // A CI run logs the line instead of drawing it, so no capture can contain one at any age
        // (#1944). GrugClientHooks holds that branch, with the loader's other client wiring.
        GrugClientHooks.sendChatLine(text);
    }

    /**
     * Clears the lines the chat HUD still draws, so a line an earlier test printed cannot be
     * captured while its background fades (#1940). {@code clearChat} drops that drawn list, which
     * this version keeps nothing beside; the run's log keeps every line.
     */
    @Override
    public void clearChatForTest() {
        MinecraftInstance.get().gui.clearChat();
    }

    /**
     * The joined client's own copy of the level, for the settle ask a dedicated server sends after
     * a dimension travel (#2242). A chunk the client has not received is the shared empty chunk,
     * whose ids are all air, so it answers {@link GrugBlockRegion#ABSENT} rather than a checksum
     * that could agree with the server's.
     */
    @Override
    @GrugGenerated(
            "only a joined client answers a settle ask that carries a region (#2242), and the"
                    + " coverage gate counts no joined client's run: a client-only run never"
                    + " receives one, so no test the gate counts can reach it")
    public boolean holdsBlockRegion(GrugBlockRegion.Expected expected) {
        if (expected == null) {
            return true;
        }
        Object levelObj = getLevel();
        if (levelObj == null) {
            return false;
        }
        World world = (World) levelObj;
        return GrugBlockRegion.holds(expected, new GrugClientBlocks(world));
    }

    /**
     * Mod-owned screens are the screen subclass this loader adds, so a {@code Screen.new()} and
     * {@code Screen.open()} are legal here. The dedicated server answers false, in {@link
     * ServerOrnitheAdapter}, and has nothing to show.
     */
    @Override
    public boolean ownedScreensSupported() {
        return true;
    }

    @Override
    public void showOwnedScreen(GrugOwnedScreen screen) {
        // A test ticks on this client's own thread, so the screen is up, with its screen_init
        // asked, by the time this returns.
        MinecraftInstance.get().openScreen(new GrugOwnedScreenHost(screen));
    }

    @Override
    public void hideOwnedScreen(GrugOwnedScreen screen) {
        // The host decides whether it is still the screen the game shows: only the screen this
        // loader made for this mod screen is taken away, because another screen the player opened
        // over it is theirs to keep.
        GrugOwnedScreenHost.hideIfShowing(screen);
    }
}
