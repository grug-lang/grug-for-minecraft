package net.grug.minecraft.forge1710;

import cpw.mods.fml.common.FMLLog;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugModsDirectory;

import java.io.File;

/**
 * The 1.7.10 Forge layer (#2438). Not a {@code @Mod} itself: the universal jar's one {@code @Mod}
 * is core's {@code GrugForgeMod}, which constructs this class only on Minecraft 1.7.10 (#493). FML
 * 1.7.10 loads it and hands it to grug, the same way every other Forge layer starts.
 *
 * <p>Only the start is wired so far: grug reads its mods directory, initializes the VM and compiles
 * every grug file, which a boot-only CI run proves. The blocks, items and tests the game shows land
 * with the adapter methods, each with the port or the test that needs it.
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
    }
}
