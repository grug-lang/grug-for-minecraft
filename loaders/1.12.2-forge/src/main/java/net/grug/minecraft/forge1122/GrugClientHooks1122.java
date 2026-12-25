package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugCiWorldWait;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiDownloadTerrain;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Drives the test runner of a 1.12.2 client in CI, one client tick at a time (#3168), the way
 * {@code GrugClientHooks1710} does: enter the test save from the title screen, wait for the world,
 * run the tests and close the game. The R and M keys, the forced window size and the frame hooks
 * land with the first capture test, and until then a player's game gets the unsupported-game error.
 */
public final class GrugClientHooks1122 {
    private final GrugCiWorldWait worldWait = GrugCiWorldWait.create();
    private boolean worldRequested = false;
    private boolean started = false;
    private GrugTestRunner runner = null;

    private GrugClientHooks1122() {}

    /** Registers the tick with Forge, from the layer's start. */
    public static void install() {
        MinecraftForge.EVENT_BUS.register(new GrugClientHooks1122());
    }

    /**
     * The adapter a client uses, behind the shared interface so that the dedicated server resolves
     * no client class while verifying the caller.
     */
    public static ModLoaderAdapter adapter() {
        return new Forge1122ClientAdapter();
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        // A headless client is never the active window, and the menu the game would open for that
        // pauses the integrated server.
        minecraft.gameSettings.pauseOnLostFocus = false;
        // The poll also fills the file map the runner reads, and notes a test's hot reload.
        String[] updatedResources =
                GrugModsWatcher.update(message -> System.out.println("[GRUG CI] " + message));
        if (updatedResources.length > 0) {
            GrugModsWatcher.noteLoaderReloadFinished(GrugModsWatcher.takePendingReloadPaths());
        }
        if (!worldRequested) {
            if (minecraft.currentScreen instanceof GuiMainMenu) {
                System.out.println("[GRUG CI] BOOT TO TITLE SCREEN SUCCESSFUL");
                worldRequested = true;
                // The loader stages the test save as World1. With no settings the game reads them
                // from its level.dat.
                minecraft.launchIntegratedServer("World1", "World1", null);
            }
            return;
        }
        if (!started) {
            startWhenReady(minecraft);
        }
        if (runner == null) {
            return;
        }
        if (minecraft.player != null) {
            runner.tick(minecraft.player);
        } else {
            runner.checkLevelReloadDeadline();
        }
        if (runner.isFinished()) {
            runner = null;
            minecraft.shutdown();
        }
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
            runner = new GrugTestRunner();
        } else if (decision == GrugCiWorldWait.Decision.FAIL_TIMEOUT) {
            System.out.println("[GRUG CI] FAIL world readiness");
            started = true;
            minecraft.shutdown();
        }
    }
}
