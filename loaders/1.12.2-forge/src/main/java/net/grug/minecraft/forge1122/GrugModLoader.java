package net.grug.minecraft.forge1122;

import net.grug.minecraft.bootstrap.GrugUnsupportedGameException;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.minecraft.launchwrapper.Launch;
import net.minecraftforge.fml.common.Loader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;

/**
 * The 1.12.2 Forge layer (#3168). Not a {@code @Mod} itself: the universal jar's one {@code @Mod}
 * is core's {@code GrugForgeMod}, which constructs this class only on Minecraft 1.12.2 (#493).
 *
 * <p>Grug reads its mods directory, initializes the VM and compiles every grug file, which a
 * boot-only CI run proves. The blocks, items and tests the game shows land with the adapter
 * methods, each with the port or the test that needs it. Until then every other run reports grug's
 * unsupported-game error.
 */
public class GrugModLoader {
    static final Logger LOGGER = LogManager.getLogger("grug");

    public GrugModLoader() {
        GrugUnsupportedGameException.unlessBootOnly(
                "Minecraft 1.12.2 with this mod loader", System::getenv);

        Forge1122Adapter adapter = new Forge1122Adapter();
        File gameDir = adapter.getGameDirectory();
        File activeGrugDir = GrugModsDirectory.prepare(gameDir, development());
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);

        LOGGER.info("Starting the 1.12.2 Forge layer in {}", gameDir);
        GrugCore.initialize(adapter, modApiJson, activeGrugDir);

        FileInfo[] files = Grug.compileAllFiles();
        LOGGER.info("Compiled {} grug files on {}", files.length, Loader.MC_VERSION);
    }

    /** Whether this is a development run, which reads the repository's mods. */
    static boolean development() {
        return Boolean.TRUE.equals(Launch.blackboard.get("fml.deobfuscatedEnvironment"));
    }
}
