package net.grug.minecraft.forge1122;

import net.grug.minecraft.bootstrap.GrugUnsupportedGameException;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1122.block.GrugBlocks1122;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntitySync1122;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * The 1.12.2 Forge layer (#3168). Not a {@code @Mod} itself: the universal jar's one {@code @Mod}
 * is core's {@code GrugForgeMod}, which constructs this class only on Minecraft 1.12.2 (#493).
 *
 * <p>Grug reads its mods directory, initializes the VM and compiles every grug file, which a
 * boot-only CI run proves. A CI run then runs tests, from {@link GrugServerRun1122} on a dedicated
 * server and from {@link GrugClientHooks1122} on a client. Grug blocks and their block entities are
 * registered. Items, rendering and the rest of a block's behaviour land with the adapter methods,
 * each with the port or the test that needs it. Until then a run outside CI reports grug's
 * unsupported-game error.
 */
public class GrugModLoader {
    static final Logger LOGGER = LogManager.getLogger("grug");

    public GrugModLoader() {
        boolean dedicated = FMLCommonHandler.instance().getSide().isServer();
        GrugUnsupportedGameException.unlessCiRun(
                "Minecraft 1.12.2 with this mod loader", System::getenv);

        ModLoaderAdapter adapter =
                dedicated ? new ServerForge1122Adapter() : GrugClientHooks1122.adapter();
        File gameDir = adapter.getGameDirectory();
        File activeGrugDir = GrugModsDirectory.prepare(gameDir, development());
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);

        LOGGER.info("Starting the 1.12.2 Forge layer in {}", gameDir);
        GrugCore.initialize(adapter, modApiJson, activeGrugDir);
        GrugSavedDataSync.install(new GrugBlockEntitySync1122());

        FileInfo[] files = Grug.compileAllFiles();
        LOGGER.info("Compiled {} grug files on {}", files.length, Loader.MC_VERSION);

        // A boot-only run ends here: it has reported what it exists to report.
        String bootOnly = System.getenv("GRUG_CI_BOOT_ONLY");
        if (bootOnly == null || bootOnly.isEmpty()) {
            Map<String, Long> overlayFiles = new HashMap<String, Long>();
            Map<String, String> overlayMods = new HashMap<String, String>();
            // The runner reads this file map, and compiling alone does not fill it.
            for (GrugFileIndex.Entry entry : GrugFileIndex.classify(files)) {
                FileInfo file = entry.file();
                GrugModsWatcher.fileIds.put(file.path(), file.fileId());
                if ("Block".equals(entry.entityType())) {
                    GrugBlocks1122.blockFiles.put(entry.cleanName(), file.fileId());
                } else if ("Item".equals(entry.entityType())) {
                    GrugBlocks1122.itemFiles.put(entry.cleanName(), file.fileId());
                } else if ("Overlay".equals(entry.entityType())) {
                    overlayFiles.put(entry.cleanName(), file.fileId());
                    overlayMods.put(entry.cleanName(), entry.mod());
                } else if ("BlockEntity".equals(entry.entityType())) {
                    GrugEntities.entityFileIdsByName.put(entry.cleanName(), file.fileId());
                }
            }
            // Construction comes before the registry events, so the blocks are in time for them.
            GrugBlocks1122.modsDirectory = activeGrugDir;
            MinecraftForge.EVENT_BUS.register(GrugBlocks1122.class);
            if (dedicated) {
                if ("true".equals(System.getenv("GRUG_CI"))) {
                    GrugServerRun1122.install();
                }
            } else {
                GrugClientHooks1122.install(overlayFiles, overlayMods);
            }
        }
    }

    /** Whether this is a development run, which reads the repository's mods. */
    static boolean development() {
        return Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment"));
    }
}
