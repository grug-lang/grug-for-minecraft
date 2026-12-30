package net.grug.minecraft.forge1710.block;

import cpw.mods.fml.common.registry.GameRegistry;

import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.material.Material;

import java.util.Map;
import java.util.TreeMap;

/**
 * Registers every dynamically declared grug block with 1.7.10's Forge registry.
 *
 * <p>1.7.10 freezes its block registry at the end of the mod-loading phase ({@code
 * GameData.freezeData}), so registration has to run while the grug container is still constructing,
 * which is where {@link net.grug.minecraft.forge1710.GrugModLoader} calls {@link #init()}. Its own
 * block ids come from the registry rather than from a pool: {@code GameRegistry.registerBlock}
 * hands out the next free id and adds a matching {@code ItemBlock}, so a block of this loader lands
 * at the same place every other 1.7.10 mod's block does.
 */
public final class GrugBlocks1710 {
    @GrugGenerated("utility class: never instantiated")
    private GrugBlocks1710() {}

    /**
     * The compiled block scripts, by their clean name, in the order the game's ids are handed out.
     *
     * <p>The map is filled from the compiled files before {@link #init()} runs, because the only
     * window in which 1.7.10 accepts a block registration is the one {@code GrugModLoader}
     * constructs in.
     */
    public static final Map<String, Long> blockFiles = new TreeMap<String, Long>();

    private static boolean registered = false;

    public static void init() {
        if (registered) return;

        // Nothing is classified on a boot-only run, and the registry may not be written any more
        // once it has been frozen: an empty map is the only state this can run in later.
        if (blockFiles.isEmpty()) return;

        registered = true;

        for (Map.Entry<String, Long> entry : blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            long blockFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugBlockData blockData = new GrugBlockData(fullId);
            GrugDeclarations.initializeBlock(blockData, blockFileId);

            GrugDeclarations.declaredBlocks.put(fullId, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            GrugBlock block = new GrugBlock(blockFileId, stringToMaterial(blockData.material));
            block.setUnlocalizedName("grug_" + cleanName);
            if (blockData.slab) {
                GameRegistry.registerBlock(block, GrugSlabItem.class, cleanName);
            } else {
                GameRegistry.registerBlock(block, cleanName);
            }
        }

        // One tile entity class serves every grug block; the registry name is the id
        // createAndLoadEntity reads out of a saved world.
        GameRegistry.registerTileEntity(GrugBlockEntity.class, "grug_block_entity");
    }

    private static Material stringToMaterial(String materialName) {
        if (materialName == null) return Material.rock;

        String name = materialName.toLowerCase();
        if (name.equals("air")) return Material.air;
        if (name.equals("organic") || name.equals("dirt") || name.equals("grass")) {
            return Material.grass;
        }
        if (name.equals("wood")) return Material.wood;
        if (name.equals("stone")) return Material.rock;
        if (name.equals("metal") || name.equals("iron")) return Material.iron;
        if (name.equals("water")) return Material.water;
        if (name.equals("lava")) return Material.lava;
        if (name.equals("leaves")) return Material.leaves;
        if (name.equals("plant")) return Material.plants;
        if (name.equals("sponge")) return Material.sponge;
        if (name.equals("cloth") || name.equals("wool")) return Material.cloth;
        if (name.equals("fire")) return Material.fire;
        if (name.equals("sand")) return Material.sand;
        if (name.equals("decoration")) return Material.circuits;
        if (name.equals("glass")) return Material.glass;
        if (name.equals("tnt")) return Material.tnt;
        if (name.equals("coral") || name.equals("unused")) return Material.coral;
        if (name.equals("ice")) return Material.ice;
        if (name.equals("snow") || name.equals("snow_layer") || name.equals("snow_block")) {
            return Material.snow;
        }
        if (name.equals("cactus")) return Material.cactus;
        if (name.equals("clay")) return Material.clay;
        return Material.rock;
    }
}
