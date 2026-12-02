package net.grug.minecraft.ornithe.block;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdPool;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.grug.minecraft.ornithe.GrugModLoader;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.grug.minecraft.ornithe.mixin.BlockEntityAccess;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.ornithemc.osl.blocks.api.BlockRegistry;
import net.ornithemc.osl.core.api.util.NamespacedIdentifiers;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class GrugBlocks {
    @GrugGenerated("utility class: never instantiated")
    private GrugBlocks() {}

    /** First id searched for a block. */
    public static final int START_BLOCK_ID = 160;

    /**
     * Block ids stop here. The top id is left free as on 1.2.5, because some mods hardcode it
     * instead of searching for a free one.
     */
    public static final int LAST_BLOCK_ID = 254;

    /** First id searched for an item. */
    public static final int START_ITEM_ID = 400;

    // Allocate unused empty sprite slots in terrain.png and items.png starting from
    // 160
    public static final Map<String, Integer> BLOCK_SPRITES = new HashMap<>();
    public static final Map<String, Integer> ITEM_SPRITES = new HashMap<>();
    // Blocks with a resolved model: sprite id -> texture resource path
    public static final Map<Integer, String> BLOCK_SPRITE_PATHS = new HashMap<>();
    // Texture reference ("grug:block/foo") -> sprite id, so identical textures share a slot
    private static final Map<String, Integer> TEXTURE_SPRITES = new HashMap<>();
    private static final GrugSpriteSlots.Allocator BLOCK_SPRITE_SLOTS =
            new GrugSpriteSlots.Allocator(160);
    private static final GrugSpriteSlots.Allocator ITEM_SPRITE_SLOTS =
            GrugSpriteSlots.Allocator.items(160);

    public static void init() {
        GrugModLoader.LOGGER.info("Registering dynamic grug blocks and items in Ornithe...");

        BlockEntityAccess.grug$register(GrugBlockEntity.class, "grug:generic_block_entity");

        // Register Dynamic Blocks
        GrugIdPool blockIds =
                GrugIdPool.of(
                        "block", id -> Block.BY_ID[id] != null, START_BLOCK_ID, LAST_BLOCK_ID);
        // Every block's faces are resolved before a slot is handed out, so the sprite shortage is
        // known before the first block is registered rather than halfway through (#1858).
        Map<String, String[]> blockFaces = new HashMap<>();
        for (String cleanName : GrugModLoader.blockFiles.keySet()) {
            blockFaces.put(cleanName, GrugBlockModels.resolveFaceTextures(cleanName));
        }
        Map<String, List<String>> blockSpriteNeeds =
                GrugSpriteSlots.blockSpriteNeeds(GrugModLoader.blockMods, blockFaces);
        boolean blockIdsFit = blockIds.hasRoomFor(GrugModLoader.blockMods);
        boolean blockSpritesFit =
                BLOCK_SPRITE_SLOTS.hasRoomForSprites(
                        blockSpriteNeeds.size(), "block sprite", blockSpriteNeeds);
        // Blocks that do not fit are not registered at all: the mod manager's screen takes over at
        // the title screen so the player can turn mods off (#510).
        Map<String, Long> blockFiles =
                blockIdsFit && blockSpritesFit ? GrugModLoader.blockFiles : Collections.emptyMap();
        for (Map.Entry<String, Long> entry : blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            long blockFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugBlockData blockData = new GrugBlockData(fullId);
            GrugDeclarations.initializeBlock(blockData, blockFileId);

            GrugDeclarations.declaredBlocks.put(fullId, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            int blockId = blockIds.take();
            Material mat = stringToMaterial(blockData.material);
            GrugBlock block = new GrugBlock(blockId, blockFileId, mat, blockData.hardness);
            if (block.drawsCustomGeometry() && !blockData.opaqueCube) {
                // A block that draws its own geometry is not a full cube: it lets light through and
                // does not hide its neighbours' faces. One that declared set_opaque_cube keeps the
                // cube's own opacity instead.
                block.setOpacity(0);
                Block.IS_SOLID_RENDER[blockId] = false;
            }

            // Texture Registration
            String[] faceTextures = blockFaces.get(cleanName);
            if (faceTextures != null) {
                int[] faceSprites = new int[faceTextures.length];
                for (int face = 0; face < faceTextures.length; face++) {
                    faceSprites[face] = allocateBlockSprite(faceTextures[face]);
                }
                block.faceSprites = faceSprites;
                block.sprite = faceSprites[2];
            } else {
                int blockSprite = BLOCK_SPRITE_SLOTS.next();
                BLOCK_SPRITES.put(cleanName, blockSprite);
                block.sprite = blockSprite;
            }

            String blockKey = "grug." + cleanName;
            block.setKey(blockKey);

            BlockRegistry.register(blockId, NamespacedIdentifiers.from("grug", cleanName), block);

            Item.BY_ID[blockId] = new BlockItem(blockId - 256).setKey(blockKey);
        }

        // Register Dynamic Items
        GrugIdPool itemIds =
                GrugIdPool.of(
                        "item", id -> Item.BY_ID[id] != null, START_ITEM_ID, Item.BY_ID.length - 1);
        // An item takes a sprite of its own, so the need is one per item and the items grid is
        // bounded like the block grid (#1858).
        boolean itemIdsFit = itemIds.hasRoomFor(GrugModLoader.itemMods);
        boolean itemSpritesFit =
                ITEM_SPRITE_SLOTS.hasRoomFor(
                        GrugModLoader.itemFiles.size(), "item sprite", GrugModLoader.itemMods);
        Map<String, Long> itemFiles =
                itemIdsFit && itemSpritesFit ? GrugModLoader.itemFiles : Collections.emptyMap();
        for (Map.Entry<String, Long> entry : itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugItemData itemData = new GrugItemData(fullId);

            long tempEntityHandle = Grug.createEntity(itemFileId);
            long initFnId = Grug.getExportFnId("Item", "init");

            if (tempEntityHandle != 0 && initFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                Grug.callExportFn(tempEntityHandle, initFnId);
            }

            if (tempEntityHandle != 0) {
                Grug.destroyEntity(tempEntityHandle);
            }

            GrugDeclarations.declaredItems.put(fullId, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            int itemId = itemIds.take();
            GrugItem item = new GrugItem(itemId - 256, itemFileId);

            // Texture Registration
            int itemSprite = ITEM_SPRITE_SLOTS.next();
            ITEM_SPRITES.put(cleanName, itemSprite);
            item.setSprite(itemSprite);

            String itemKey = "grug." + cleanName;
            item.setKey(itemKey);
        }
    }

    private static int allocateBlockSprite(String textureRef) {
        Integer existing = TEXTURE_SPRITES.get(textureRef);
        if (existing != null) {
            return existing;
        }
        int sprite = BLOCK_SPRITE_SLOTS.next();
        TEXTURE_SPRITES.put(textureRef, sprite);
        BLOCK_SPRITE_PATHS.put(sprite, GrugBlockModels.toTexturePath(textureRef));
        return sprite;
    }

    private static Material stringToMaterial(String materialName) {
        if (materialName == null) return Material.STONE;
        switch (materialName.toLowerCase()) {
            case "air":
                return Material.AIR;
            case "organic":
            case "dirt":
                return Material.DIRT;
            case "wood":
                return Material.WOOD;
            case "stone":
                return Material.STONE;
            case "metal":
                return Material.IRON;
            case "water":
                return Material.WATER;
            case "lava":
                return Material.LAVA;
            case "leaves":
                return Material.LEAVES;
            case "plant":
                return Material.PLANT;
            case "sponge":
                return Material.SPONGE;
            case "cloth":
            case "wool":
                return Material.WOOL;
            case "fire":
                return Material.FIRE;
            case "sand":
                return Material.SAND;
            case "decoration":
                return Material.DECORATION;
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
            case "snow_block":
                return Material.SNOW;
            case "cactus":
                return Material.CACTUS;
            case "clay":
                return Material.CLAY;
            case "pumpkin":
                return Material.PUMPKIN;
            case "portal":
                return Material.PORTAL;
            case "cake":
                return Material.CAKE;
            case "web":
            case "cobweb":
                return Material.COBWEB;
            case "piston":
                return Material.PISTON;
            default:
                return Material.STONE;
        }
    }
}
