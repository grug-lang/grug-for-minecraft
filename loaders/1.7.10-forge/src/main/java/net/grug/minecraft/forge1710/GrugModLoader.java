package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.FMLLog;
import cpw.mods.fml.common.eventhandler.Event;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugEnderTeleports;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.GrugBlocks1710;
import net.grug.minecraft.forge1710.block.entity.GrugSavedDataServer1710;
import net.grug.minecraft.forge1710.client.GrugClientSetup;
import net.grug.minecraft.forge1710.item.GrugItems1710;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.entity.monster.EntityEnderman;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.EnderTeleportEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.io.File;
import java.util.Map;
import java.util.TreeMap;

/**
 * The 1.7.10 Forge layer (#2438). Not a {@code @Mod} itself: the universal jar's one {@code @Mod}
 * is core's {@code GrugForgeMod}, which constructs this class only on Minecraft 1.7.10 (#493). FML
 * 1.7.10 loads it and hands it to grug, the same way every other Forge layer starts.
 *
 * <p>Grug reads its mods directory, initializes the VM and compiles every grug file, which a
 * boot-only CI run proves. A CI run on a dedicated server then runs the suite from {@link
 * GrugServerRun1710}, and a client runs it from {@link GrugClientHooks1710} against its own world.
 * The blocks, items and tests the game shows land with the adapter methods, each with the port or
 * the test that needs it.
 */
public class GrugModLoader {
    public static final String MOD_ID = "grug";

    public GrugModLoader() {
        // 1.7.10 has no development-environment flag: an installed game keeps its grug mods in its
        // own directory, and a CI run points GRUG_MODS_DIR at the repository's mods/.
        File gameDir = new File(System.getProperty("user.dir"));
        File activeGrugDir = GrugModsDirectory.prepare(gameDir, false);
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);
        boolean client = FMLCommonHandler.instance().getSide().isClient();

        FMLLog.info("[grug] Starting the 1.7.10 Forge layer in %s", gameDir);

        // Both sides: an integrated server's join and a dedicated server's can lose a connection.
        MinecraftForge.EVENT_BUS.register(new GrugLocalJoin1710());
        // A dedicated server exists already, and has not opened its port yet.
        MinecraftServer server = MinecraftServer.getServer();
        if (server != null) {
            GrugLocalJoin1710.install(server.getNetworkSystem());
        }

        // The client's adapter names the game's own client classes, so it is reached through a
        // method whose signature is the shared interface: the game's dedicated server has none of
        // those classes, and only the client branch ever runs this call.
        GrugCore.initialize(
                client ? GrugClientHooks1710.adapter() : new ServerForge1710Adapter(),
                modApiJson,
                activeGrugDir);

        FileInfo[] files = Grug.compileAllFiles();
        FMLLog.info("[grug] Compiled %d grug files on 1.7.10", files.length);

        // A boot-only run has already reported what classify reports, inside GrugBootOnly.finish,
        // so it is left exactly as it was. A run that starts the suite needs the file map: the
        // runner and every per-file lookup read it, and the compile alone does not fill it, which
        // is why every other loader hands its compiled files over here.
        Map<String, Long> overlayFiles = new TreeMap<String, Long>();
        Map<String, String> overlayMods = new TreeMap<String, String>();
        if (!bootOnly()) {
            for (GrugFileIndex.Entry entry : GrugFileIndex.classify(files)) {
                FileInfo file = entry.file();
                GrugModsWatcher.fileIds.put(file.path(), file.fileId());

                // The block and block entity maps the registries and resolveBlock read, filled the
                // way every other loader fills them.
                if ("Block".equals(entry.entityType())) {
                    GrugBlocks1710.blockFiles.put(entry.cleanName(), file.fileId());
                } else if ("Item".equals(entry.entityType())) {
                    GrugItems1710.itemFiles.put(entry.cleanName(), file.fileId());
                } else if ("Overlay".equals(entry.entityType())) {
                    overlayFiles.put(entry.cleanName(), file.fileId());
                    overlayMods.put(entry.cleanName(), entry.mod());
                } else if ("BlockEntity".equals(entry.entityType())) {
                    GrugEntities.entityFileIdsByName.put(entry.cleanName(), file.fileId());
                }
            }

            // 1.7.10 freezes its block registry at the end of this phase, so it is written here,
            // while the grug container is still the active one and its names get the grug prefix.
            // A boot-only run never reaches this and registers nothing.
            GrugBlocks1710.init();
            GrugItems1710.init();
            GrugRecipeParser1710.registerAll(activeGrugDir);

            GrugSavedDataSync.install(new GrugSavedDataServer1710());
        }

        // Both sides run tests, and the listener refuses nothing outside a run.
        MinecraftForge.EVENT_BUS.register(this);
        GrugWorldHooks1710.install();

        // A CI run on a dedicated server runs the suite from there (#2438). A boot-only run asks
        // only that the platform starts grug, so it registers nothing and ends as it did before
        // the run existed. A client never drives the server run: its own hook starts the world and
        // runs the suite against the client's copy of it (#3039).
        if (!client && "true".equals(System.getenv("GRUG_CI")) && !bootOnly()) {
            GrugServerRun1710.install();
        }

        // A client registers the hook whether or not CI started it: R starts a run in an ordinary
        // game, which is how a mod author writes a test and looks at it. A boot-only run registers
        // nothing, like the server driver above: it has already reported what it exists to report
        // and may be carrying on only because the platform trapped its exit.
        if (client && !bootOnly()) {
            GrugClientSetup.init(overlayFiles, overlayMods);
            GrugClientHooks1710.install();
        }
    }

    /**
     * A test run refuses enderman teleports. Forge posts this event for a thrown ender pearl too,
     * which is left alone. See {@link GrugEnderTeleports} and #3091.
     */
    @GrugGenerated("1.7.10 has no spawn_mob yet, so no test can put an enderman in its world")
    /**
     * A sneaking player's click still reaches a grug block's use (#2439), where the game would skip
     * it for a player who holds an item.
     */
    @SubscribeEvent
    public void onInteract(PlayerInteractEvent event) {
        if (event.action == PlayerInteractEvent.Action.RIGHT_CLICK_BLOCK
                && event.world.getBlock(event.x, event.y, event.z) instanceof GrugBlock) {
            event.useBlock = Event.Result.ALLOW;
        }
    }

    @SubscribeEvent
    public void onEnderTeleport(EnderTeleportEvent event) {
        event.setCanceled(
                GrugEnderTeleports.cancel(
                        event.entityLiving instanceof EntityEnderman, event.isCanceled()));
    }

    /** Whether this run asked to stop as soon as grug loaded. */
    private static boolean bootOnly() {
        String requested = System.getenv("GRUG_CI_BOOT_ONLY");
        return requested != null && !requested.isEmpty();
    }
}
