package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.FMLLog;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugModsWatcher;

import java.io.File;

/**
 * The 1.7.10 Forge layer (#2438). Not a {@code @Mod} itself: the universal jar's one {@code @Mod}
 * is core's {@code GrugForgeMod}, which constructs this class only on Minecraft 1.7.10 (#493). FML
 * 1.7.10 loads it and hands it to grug, the same way every other Forge layer starts.
 *
 * <p>Grug reads its mods directory, initializes the VM and compiles every grug file, which a
 * boot-only CI run proves. A CI run on a dedicated server then runs the suite from {@link
 * GrugServerRun1710}, and the blocks, items and tests the game shows land with the adapter methods,
 * each with the port or the test that needs it.
 */
public class GrugModLoader {
    public static final String MOD_ID = "grug";

    public GrugModLoader() {
        // 1.7.10 has no development-environment flag: an installed game keeps its grug mods in its
        // own directory, and a CI run points GRUG_MODS_DIR at the repository's mods/.
        File gameDir = new File(System.getProperty("user.dir"));
        File activeGrugDir = GrugModsDirectory.prepare(gameDir, false);
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);

        FMLLog.info("[grug] Starting the 1.7.10 Forge layer in %s", gameDir);

        GrugCore.initialize(new Forge1710Adapter(), modApiJson, activeGrugDir);

        FileInfo[] files = Grug.compileAllFiles();
        FMLLog.info("[grug] Compiled %d grug files on 1.7.10", files.length);

        // A boot-only run has already reported what classify reports, inside GrugBootOnly.finish,
        // so it is left exactly as it was. A run that starts the suite needs the file map: the
        // runner and every per-file lookup read it, and the compile alone does not fill it, which
        // is why every other loader hands its compiled files over here.
        if (!bootOnly()) {
            for (GrugFileIndex.Entry entry : GrugFileIndex.classify(files)) {
                GrugModsWatcher.fileIds.put(entry.file().path(), entry.file().fileId());
            }
        }

        // A CI run on a dedicated server runs the suite from here (#2438). A boot-only run asks
        // only that the platform starts grug, so it registers nothing and ends as it did before
        // the run existed.
        if ("true".equals(System.getenv("GRUG_CI")) && !bootOnly()) {
            GrugServerRun1710.install();
        }
    }

    /** Whether this run asked to stop as soon as grug loaded. */
    private static boolean bootOnly() {
        String requested = System.getenv("GRUG_CI_BOOT_ONLY");
        return requested != null && !requested.isEmpty();
    }
}
