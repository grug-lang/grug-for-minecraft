package net.grug.minecraft.forge125;

import cpw.mods.fml.common.FMLCommonHandler;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugEnderTeleports;
import net.grug.minecraft.core.GrugRandomTicks;
import net.grug.minecraft.forge125.block.GrugBlocks;
import net.grug.minecraft.forge125.block.entity.GrugSavedDataPacket;
import net.grug.minecraft.forge125.client.GrugClientSetup;
import net.grug.minecraft.forge125.client.GrugScreen;
import net.grug.minecraft.forge125.control.GrugControl125Client;
import net.grug.minecraft.forge125.control.GrugControlPacket;
import net.grug.minecraft.grug.FileInfo;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugFileIndex;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdShortage;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugModsWatcher;
import net.minecraft.src.BaseMod;
import net.minecraft.src.EntityEnderman;
import net.minecraft.src.World;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.IntUnaryOperator;
import java.util.logging.Logger;

/**
 * The Forge 1.2.5 (Tekkit Classic era) entry point.
 *
 * <p>1.2.5 Forge sits on Risugami's ModLoader, so grug attaches as a {@code mod_} class rather than
 * through Mixin. ModLoader scans the classpath for those, so the loader jar only has to be on the
 * classpath, not in {@code mods/}.
 */
public class mod_Grug extends BaseMod {

    public static final String MOD_ID = "grug";
    public static final String VERSION = GrugVersion.VERSION;
    public static final Logger LOGGER = Logger.getLogger("grug");

    /**
     * Sorted by name, because ids are handed out in this order: the same mods then get the same ids
     * on every run, where a HashMap's order shifted whenever a mod was added (#599).
     */
    public static final Map<String, Long> blockFiles = new TreeMap<>();

    public static final Map<String, Long> itemFiles = new TreeMap<>();

    /** The overlay files, by clean name, and the mod each belongs to. */
    public static final Map<String, Long> overlayFiles = new TreeMap<>();

    public static final Map<String, String> overlayMods = new TreeMap<>();

    /**
     * The mod each registered block and item comes from, by the name the maps above key it by, so a
     * name two mods both ship counts once, for the mod whose file is the one registered.
     */
    public static final Map<String, String> blockMods = new HashMap<>();

    public static final Map<String, String> itemMods = new HashMap<>();

    /**
     * The FML render ID for blocks that declare custom geometry, or -1 before {@link #load()}
     * registers it. FML hands out ids starting at 30, outside RenderBlocks' own switch, so a block
     * returning this reaches FML's renderWorldBlock hook rather than drawing its cube.
     */
    private static int customRenderId = -1;

    /** The mods directory {@link #load()} resolved, which recipe registration reads in return. */
    private static File activeGrugDir;

    @Override
    public String getVersion() {
        return VERSION;
    }

    @Override
    public void load() {
        LOGGER.info("Successfully loaded grug (Forge 1.2.5)!");

        // ModLoader has no development environment: a dev run points GRUG_MODS_DIR at the
        // repository's mods instead, which runClient does.
        File gameDir = FMLCommonHandler.instance().getMinecraftRootDirectory();
        boolean client = FMLCommonHandler.instance().getSide().isClient();
        activeGrugDir = GrugModsDirectory.prepare(gameDir, false);
        File modApiJson = GrugModsDirectory.modApiJson(gameDir);

        GrugCore.initialize(
                client ? new Grug125ClientAdapter() : serverAdapter(), modApiJson, activeGrugDir);
        installRandomTicksHook();
        installEnderTeleportHook();

        // A dedicated server has no renderer, so only the client registers the render type.
        if (client) {
            customRenderId = GrugClientSetup.registerRenderId();
            GrugControlPacket.register();
            GrugControl125Client.install();
            GrugSavedDataPacket.register();
            GrugScreenPacket.register();
            GrugScreen.installServerScreens();
        }

        FileInfo[] files = Grug.compileAllFiles();

        blockFiles.clear();
        itemFiles.clear();
        overlayFiles.clear();
        blockMods.clear();
        itemMods.clear();
        overlayMods.clear();
        for (GrugFileIndex.Entry entry : GrugFileIndex.classify(files)) {
            FileInfo file = entry.file();
            GrugModsWatcher.fileIds.put(file.path(), file.fileId());
            String entityType = entry.entityType();
            if ("Block".equals(entityType)) {
                blockFiles.put(entry.cleanName(), file.fileId());
                blockMods.put(entry.cleanName(), entry.mod());
            } else if ("BlockEntity".equals(entityType)) {
                GrugEntities.entityFileIdsByName.put(entry.cleanName(), file.fileId());
            } else if ("Item".equals(entityType)) {
                itemFiles.put(entry.cleanName(), file.fileId());
                itemMods.put(entry.cleanName(), entry.mod());
            } else if ("Overlay".equals(entityType)) {
                overlayFiles.put(entry.cleanName(), file.fileId());
                overlayMods.put(entry.cleanName(), entry.mod());
            }
        }

        LOGGER.info("Compiled " + files.length + " grug files successfully.");

        if (client) {
            GrugClientSetup.init(overlayFiles, overlayMods);
        }
    }

    /**
     * The server's adapter and its test driver, made by name because their classes are compiled
     * against the server's types and are in the server's jar only.
     */
    private static Grug125Adapter serverAdapter() {
        try {
            Class.forName("net.grug.minecraft.forge125.GrugServerRun")
                    .getMethod("install")
                    .invoke(null);
            return (Grug125Adapter)
                    Class.forName("net.grug.minecraft.forge125.Grug125ServerAdapter")
                            .getConstructor()
                            .newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("The dedicated server's classes are missing.", e);
        }
    }

    /**
     * Hands the runtime's patched {@code World.tickBlocksAndAmbiance} the count of random block
     * samples a chunk tick should run. The loader sets the hook once and core decides per tick
     * whether a test run freezes it; see {@code tools/PatchRandomTicks.java} and #2252.
     */
    @GrugGenerated("the field exists only in the patched game class, which a unit test cannot load")
    private static void installRandomTicksHook() {
        try {
            World.class
                    .getField("grugRandomTickSamples")
                    .set(null, (IntUnaryOperator) GrugRandomTicks::samples);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new IllegalStateException(
                    "The 1.2.5 runtime is missing the grug random-tick hook.", e);
        }
    }

    /**
     * Hands the runtime's patched {@code EntityEnderman.teleportTo} the question of whether to stay
     * put, which a test run answers yes to; see {@code tools/PatchRandomTicks.java} and #3091.
     */
    @GrugGenerated("the field exists only in the patched game class, which a unit test cannot load")
    private static void installEnderTeleportHook() {
        try {
            EntityEnderman.class
                    .getField("grugTeleportHeld")
                    .set(null, (BooleanSupplier) GrugEnderTeleports::hold);
        } catch (NoSuchFieldException | IllegalAccessException e) {
            throw new IllegalStateException(
                    "The 1.2.5 runtime is missing the grug enderman teleport hook.", e);
        }
    }

    /**
     * Registers the dynamic blocks and items once every other mod has registered its own.
     *
     * <p>1.2.5 mods claim block ids during {@code load()}, and many hardcode the id they expect
     * rather than searching for a free one (BuildCraft's factory module uses 169, Modular Force
     * Field System uses 255). Registering during {@code load()} therefore steals an id and makes
     * the other mod crash. Waiting until {@code modsLoaded()} means every other mod has claimed its
     * ids already, so grug can take one that is genuinely free.
     */
    @Override
    public void modsLoaded() {
        GrugBlocks.init();
        // A game short of ids or sprites has registered none of what did not fit, so the recipes
        // that give it would each report an unknown result, and the player cannot craft before
        // turning mods off (#510).
        if (GrugIdShortage.all().isEmpty()) {
            GrugRecipeParser.registerAll(activeGrugDir);
        }
    }

    /**
     * The FML render ID for blocks that declare custom geometry.
     *
     * <p>Read by {@code GrugBlock.getRenderType()} so a custom-rendered block reaches this mod's
     * {@code GrugClientMod.renderWorldBlock} hook instead of drawing its cube.
     */
    public static int getCustomRenderId() {
        return customRenderId;
    }

    /**
     * The directory grug loads mods from. A reference run points this elsewhere so the port is not
     * loaded alongside the mod it recreates; a dev run points at the repository's {@code mods/}.
     */
    public static File getActiveGrugModsDir() {
        return GrugModsDirectory.resolve(
                FMLCommonHandler.instance().getMinecraftRootDirectory(), false);
    }
}
