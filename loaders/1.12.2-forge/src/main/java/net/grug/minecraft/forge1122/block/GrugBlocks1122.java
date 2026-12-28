package net.grug.minecraft.forge1122.block;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1122.Forge1122Adapter;
import net.grug.minecraft.forge1122.GrugRecipes1122;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1122.item.GrugItem1122;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Registers every declared grug block and its item with 1.12.2's registry events (#3168). */
public final class GrugBlocks1122 {
    @GrugGenerated("utility class: never instantiated")
    private GrugBlocks1122() {}

    /** The compiled block scripts by their clean name, in the order they are registered. */
    public static final Map<String, Long> blockFiles = new TreeMap<String, Long>();

    public static final Map<String, Long> itemFiles = new TreeMap<String, Long>();
    private static final List<Item> ITEMS = new ArrayList<Item>();

    private static final List<Block> BLOCKS = new ArrayList<Block>();

    /** Every grug item that is not a block's, registered so far. */
    public static List<Item> registeredItems() {
        return ITEMS;
    }

    /** Every block registered so far. */
    public static List<Block> registered() {
        return BLOCKS;
    }

    /** The mods tree whose recipes are registered once the items are. */
    public static File modsDirectory;

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        GrugRecipes1122.registerAll(modsDirectory);
        ((Forge1122Adapter) GrugCore.getAdapter()).recipesRegistered();
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Map.Entry<String, Long> entry : blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            long blockFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugBlockData blockData = new GrugBlockData(fullId);
            GrugDeclarations.initializeBlock(blockData, blockFileId);

            GrugDeclarations.declaredBlocks.put(fullId, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            GrugBlock block = new GrugBlock(blockFileId, material(blockData.material));
            // The language files' block.grug.name is this version's tile.grug.name.name.
            block.setTranslationKey("grug." + cleanName);
            block.setRegistryName(new ResourceLocation("grug", cleanName));
            event.getRegistry().register(block);
            BLOCKS.add(block);
        }

        // One tile entity class serves every grug block; the registry name is the id a saved world
        // holds.
        GameRegistry.registerTileEntity(
                GrugBlockEntity.class, new ResourceLocation("grug", "block_entity"));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block block : BLOCKS) {
            event.getRegistry()
                    .register(new ItemBlock(block).setRegistryName(block.getRegistryName()));
        }

        for (Map.Entry<String, Long> entry : itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugItemData itemData = new GrugItemData(fullId);
            GrugDeclarations.initializeItem(itemData, itemFileId);

            GrugDeclarations.declaredItems.put(fullId, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            Item item = new GrugItem1122(itemFileId);
            item.setMaxStackSize(itemData.maxStack);
            item.setTranslationKey("grug." + cleanName);
            item.setRegistryName(new ResourceLocation("grug", cleanName));
            event.getRegistry().register(item);
            ITEMS.add(item);
        }
    }

    private static Material material(String materialName) {
        if (materialName == null) return Material.ROCK;

        switch (materialName.toLowerCase()) {
            case "air":
                return Material.AIR;
            case "organic":
            case "dirt":
            case "grass":
                return Material.GRASS;
            case "wood":
                return Material.WOOD;
            case "metal":
            case "iron":
                return Material.IRON;
            case "water":
                return Material.WATER;
            case "lava":
                return Material.LAVA;
            case "leaves":
                return Material.LEAVES;
            case "plant":
                return Material.PLANTS;
            case "sponge":
                return Material.SPONGE;
            case "cloth":
            case "wool":
                return Material.CLOTH;
            case "fire":
                return Material.FIRE;
            case "sand":
                return Material.SAND;
            case "decoration":
                return Material.CIRCUITS;
            case "glass":
                return Material.GLASS;
            case "tnt":
                return Material.TNT;
            case "coral":
            case "unused":
                return Material.CORAL;
            case "ice":
                return Material.ICE;
            case "snow":
            case "snow_layer":
            case "snow_block":
                return Material.SNOW;
            case "cactus":
                return Material.CACTUS;
            case "clay":
                return Material.CLAY;
            default:
                return Material.ROCK;
        }
    }
}
