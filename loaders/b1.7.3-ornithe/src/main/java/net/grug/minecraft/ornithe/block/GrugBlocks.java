package net.grug.minecraft.ornithe.block;

import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdPool;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugSpriteSharing;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.grug.minecraft.ornithe.GrugModLoader;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.item.GrugDeclaredItem;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.grug.minecraft.ornithe.mixin.BlockEntityAccess;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.ornithemc.osl.blocks.api.BlockRegistry;
import net.ornithemc.osl.core.api.util.NamespacedIdentifiers;

import java.io.File;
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

    /**
     * First id searched once the low ids run out. The game's tables hold 12-bit ids (#3196), and
     * this leaves the ids between for items, which share their number with a block's item.
     */
    public static final int FIRST_HIGH_BLOCK_ID = 2304;

    /** First id searched for an item. */
    public static final int START_ITEM_ID = 400;

    // Allocate sprite slots on grug's own sheets, which are uploaded beside terrain.png and
    // gui/items.png so the game's atlases are never written (#3035).
    public static final Map<String, GrugSpriteSlots.Slot> BLOCK_SPRITES = new HashMap<>();
    public static final Map<String, GrugSpriteSlots.Slot> ITEM_SPRITES = new HashMap<>();
    // Blocks with a resolved model: slot -> texture resource path
    public static final Map<GrugSpriteSlots.Slot, String> BLOCK_SPRITE_PATHS = new HashMap<>();
    // Items with a resolved model texture: slot -> texture resource path
    public static final Map<GrugSpriteSlots.Slot, String> ITEM_SPRITE_PATHS = new HashMap<>();
    // One slot per distinct texture and one fallback per kind, so a large pack fits the grid
    // (#3033). Two blocks that name the same texture, or two items that draw the same icon, cost
    // one slot, and every block or item with no texture of its own costs the one fallback.
    private static final GrugSpriteSharing.Slots BLOCK_SPRITE_SLOTS =
            new GrugSpriteSharing.Slots(new GrugSpriteSlots.Allocator(160));
    private static final GrugSpriteSharing.Slots ITEM_SPRITE_SLOTS =
            new GrugSpriteSharing.Slots(GrugSpriteSlots.Allocator.items(160));

    // The shared fallback each kind handed out, or null when no block or item of that kind needed
    // one. A reload reads these so a name's own texture, which a pack may add at any time, is never
    // uploaded into the slot every other thing with no texture of its own draws from (#3035).
    private static GrugSpriteSlots.Slot blockFallbackSlot;
    private static GrugSpriteSlots.Slot blockBlankSlot;
    private static GrugSpriteSlots.Slot itemFallbackSlot;

    /** The shared fallback the model-less blocks draw from, or null when none uses it. */
    public static GrugSpriteSlots.Slot blockFallback() {
        return blockFallbackSlot;
    }

    /** The empty slot of the blocks their model or render draws, or null when none takes it. */
    public static GrugSpriteSlots.Slot blockBlank() {
        return blockBlankSlot;
    }

    /** The shared fallback the model-less items draw from, or null when none uses it. */
    public static GrugSpriteSlots.Slot itemFallback() {
        return itemFallbackSlot;
    }

    /**
     * The free block ids in the order registration takes them. A block's item shares its id, so an
     * id is taken when either table holds one.
     */
    public static GrugIdPool blockIdPool() {
        return GrugIdPool.of(
                "block",
                id -> Block.BY_ID[id] != null || Item.BY_ID[id] != null,
                new int[][] {
                    {START_BLOCK_ID, LAST_BLOCK_ID}, {FIRST_HIGH_BLOCK_ID, Block.BY_ID.length - 1}
                });
    }

    public static void init() {
        GrugModLoader.LOGGER.info("Registering dynamic grug blocks and items in Ornithe...");

        BlockEntityAccess.grug$register(GrugBlockEntity.class, "grug:generic_block_entity");

        // Register Dynamic Blocks
        GrugIdPool blockIds = blockIdPool();
        // Every block's faces are resolved before a slot is handed out, so the sprite shortage is
        // known before the first block is registered rather than halfway through (#1858).
        File modsDir = GrugModLoader.getActiveGrugModsDir();
        Map<String, String[]> blockFaces = new HashMap<>();
        // Each block's init runs here too, because whether it draws itself decides which slot a
        // block with no texture takes (#3270).
        Map<String, String> modellessKeys = new HashMap<>();
        Map<String, GrugBlockData> initialized = new HashMap<>();
        for (Map.Entry<String, Long> entry : GrugModLoader.blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            GrugBlockData blockData = new GrugBlockData("grug:" + cleanName);
            GrugDeclarations.initializeBlock(blockData, entry.getValue());
            initialized.put(cleanName, blockData);
            String[] faces = GrugBlockModels.resolveFaceTextures(cleanName);
            blockFaces.put(cleanName, faces);
            if (faces != null) continue;
            modellessKeys.put(
                    cleanName,
                    GrugSpriteSharing.modellessBlockKey(
                            modsDir,
                            cleanName,
                            GrugSpriteSharing.ownTexturePath(modsDir, "block", cleanName) != null,
                            blockData.customRender));
        }
        Map<String, List<String>> blockSpriteNeeds =
                GrugSpriteSharing.blockSpriteNeeds(
                        GrugModLoader.blockMods, blockFaces, modellessKeys);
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
            GrugBlockData blockData = initialized.get(cleanName);

            GrugDeclarations.declaredBlocks.put(fullId, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            int blockId = blockIds.take();
            Material mat = stringToMaterial(blockData.material);
            GrugBlock block = new GrugBlock(blockId, blockFileId, mat, blockData.hardness);
            if (blockData.seeThrough()) {
                // A block that draws its own geometry, or holds a liquid, is not a full opaque
                // cube:
                // it lets light through and does not hide its neighbours' faces. One that declared
                // set_opaque_cube keeps the cube's own opacity instead.
                block.setOpacity(0);
                Block.IS_SOLID_RENDER[blockId] = false;
            }

            // Texture Registration
            String[] faceTextures = blockFaces.get(cleanName);
            if (faceTextures != null) {
                int[] faceSprites = new int[faceTextures.length];
                int[] faceSheets = new int[faceTextures.length];
                for (int face = 0; face < faceTextures.length; face++) {
                    GrugSpriteSlots.Slot sprite = BLOCK_SPRITE_SLOTS.slotFor(faceTextures[face]);
                    BLOCK_SPRITE_PATHS.put(
                            sprite, GrugBlockModels.toTexturePath(faceTextures[face]));
                    faceSprites[face] = sprite.index();
                    faceSheets[face] = sprite.sheet();
                }
                block.faceSprites = faceSprites;
                block.faceSheets = faceSheets;
                block.sprite = faceSprites[2];
            } else {
                String key = modellessKeys.get(cleanName);
                GrugSpriteSlots.Slot blockSprite = BLOCK_SPRITE_SLOTS.slotFor(key);
                if (GrugSpriteSharing.BLOCK_FALLBACK.equals(key)) {
                    blockFallbackSlot = blockSprite;
                } else if (GrugSpriteSharing.BLOCK_BLANK.equals(key)) {
                    blockBlankSlot = blockSprite;
                }
                // The blank slot's blocks are here too, so a reload reserves its sheet.
                BLOCK_SPRITES.put(cleanName, blockSprite);
                block.sprite = blockSprite.index();
                block.spriteSheet = blockSprite.sheet();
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
        // Items share one slot per distinct icon and one fallback, so the need is counted on the
        // same keys the allocator hands out and the items grid is bounded like the block grid
        // (#1858, #3033).
        Map<String, GrugSpriteSharing.ItemSprite> itemSprites =
                GrugSpriteSharing.itemSprites(modsDir, GrugModLoader.itemFiles.keySet());
        Map<String, List<String>> itemSpriteNeeds =
                GrugSpriteSharing.itemSpriteNeeds(GrugModLoader.itemMods, itemSprites);
        boolean itemIdsFit = itemIds.hasRoomFor(GrugModLoader.itemMods);
        boolean itemSpritesFit =
                ITEM_SPRITE_SLOTS.hasRoomForSprites(
                        itemSpriteNeeds.size(), "item sprite", itemSpriteNeeds);
        Map<String, Long> itemFiles =
                itemIdsFit && itemSpritesFit ? GrugModLoader.itemFiles : Collections.emptyMap();
        for (Map.Entry<String, Long> entry : itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugItemData itemData = new GrugItemData(fullId);

            GrugDeclarations.initializeItem(itemData, itemFileId);

            GrugDeclarations.declaredItems.put(fullId, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            int itemId = itemIds.take();
            GrugItem item = new GrugDeclaredItem(itemId - 256, itemFileId, itemData);

            // Texture Registration
            GrugSpriteSharing.ItemSprite itemSprite = itemSprites.get(cleanName);
            GrugSpriteSlots.Slot itemSpriteSlot = ITEM_SPRITE_SLOTS.slotFor(itemSprite.key());
            if (itemSprite.path() != null) {
                ITEM_SPRITE_PATHS.put(itemSpriteSlot, itemSprite.path());
            } else {
                if (GrugSpriteSharing.ITEM_FALLBACK.equals(itemSprite.key())) {
                    itemFallbackSlot = itemSpriteSlot;
                }
                ITEM_SPRITES.put(cleanName, itemSpriteSlot);
            }
            item.setSprite(itemSpriteSlot.index());
            item.sheet = itemSpriteSlot.sheet();

            String itemKey = "grug." + cleanName;
            item.setKey(itemKey);
        }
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
