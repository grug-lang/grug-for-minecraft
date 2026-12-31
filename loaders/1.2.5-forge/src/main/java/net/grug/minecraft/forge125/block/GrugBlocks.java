package net.grug.minecraft.forge125.block;

import cpw.mods.fml.common.FMLCommonHandler;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge125.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge125.client.GrugClientSetup;
import net.grug.minecraft.forge125.item.GrugItem;
import net.grug.minecraft.forge125.mod_Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockFaces;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdPool;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugModTreeDefect;
import net.grug.minecraft.grug.GrugModels;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.grug.minecraft.grug.GrugSpriteSharing;
import net.minecraft.src.Block;
import net.minecraft.src.Item;
import net.minecraft.src.Material;
import net.minecraft.src.ModLoader;
import net.minecraft.src.forge.MinecraftForge;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Registers every dynamically declared grug block and item with Forge's ModLoader.
 *
 * <p>Registration is deliberately lazy and idempotent. 1.2.5's entry point ({@code mod_Grug.load})
 * fills {@code mod_Grug.blockFiles} while the adapter already exists, so the adapter calls {@link
 * #init()} the first time a host function needs a registered block or item.
 */
public final class GrugBlocks {
    @GrugGenerated("utility class: never instantiated")
    private GrugBlocks() {}

    /**
     * First id searched when handing out ids. Vanilla 1.2.5 stops at 124 (redstone lamp), so this
     * is just above it. Ids are not taken blindly from here because a pack can have dozens of other
     * mods already holding them; the search below skips any that are taken, and when the range up
     * to {@link #LAST_BLOCK_ID} is used up it continues at {@link #FIRST_HIGH_BLOCK_ID}.
     */
    public static final int START_BLOCK_ID = 125;

    /**
     * Where the low range of the search stops. The top id is left free because some mods (Modular
     * Force Field System in Tekkit Classic, for one) hardcode it instead of searching for a free
     * one.
     */
    public static final int LAST_BLOCK_ID = 254;

    /**
     * The first id the search takes when the range up to {@link #LAST_BLOCK_ID} is full. 255 itself
     * is left free for the same reason the top of the low range is, so the high range starts one
     * above it.
     */
    public static final int FIRST_HIGH_BLOCK_ID = 256;

    /** First item id searched, for the same reason. */
    public static final int START_ITEM_ID = 400;

    /** The atlas grug block sprites live in. */
    private static final String TERRAIN_ATLAS = "/terrain.png";

    /** The tiles of one of grug's own item sheets, 16 by 16 like the game's atlases. */
    public static final int ITEM_SHEET_TILES = 256;

    /**
     * Texture path in the mods tree -> terrain sprite index.
     *
     * <p>Keyed by the file rather than by the block, because two blocks naming one texture can
     * share a slot (vanilla shares slots the same way) and FML only has 32 terrain slots for every
     * mod in the pack.
     */
    public static final Map<String, Integer> BLOCK_TEXTURES = new HashMap<String, Integer>();

    /**
     * Texture path in the mods tree -> slot on grug's own item sheets, one per item. A slot counts
     * across the sheets: slot / {@link #ITEM_SHEET_TILES} is the sheet and the remainder is the
     * tile on it. Items do not use FML's items atlas, which has too few free slots for a large mod
     * (#2439).
     */
    public static final Map<String, Integer> ITEM_TEXTURES = new HashMap<String, Integer>();

    /** The key of {@link #BLOCK_TEXTURES} for the missing texture, which no mod's file has. */
    public static final String MISSING_TEXTURE = "";

    private static boolean registered = false;

    public static void init() {
        if (registered) return;

        // The maps are only filled once mod_Grug.load has classified the compiled files. Until
        // then there is nothing to register and this must stay re-runnable.
        if (mod_Grug.blockFiles.isEmpty() && mod_Grug.itemFiles.isEmpty()) return;

        registered = true;

        mod_Grug.LOGGER.info("Registering dynamic grug blocks and items in Forge 1.2.5...");
        // The renderer overload takes a client type, which a dedicated server does not have.
        if (FMLCommonHandler.instance().getSide().isClient()) {
            GrugClientSetup.registerBlockEntity();
        } else {
            ModLoader.registerTileEntity(GrugBlockEntity.class, "GrugBlockEntity");
        }

        registerBlocks();
        registerItems();
    }

    /**
     * The pool every block id is handed from: the low range searched first, and when the pack's
     * other mods have used it up, the search continues at {@link #FIRST_HIGH_BLOCK_ID}, where
     * 1.2.5's tables have room to 4095. A block's item sits at {@code Item.itemsList[id]}, so an id
     * is taken when either table holds one.
     *
     * <p>The test that proves the high range is reachable takes its id from the same pool the
     * registration takes its own from, with the low range used up (#518).
     */
    public static GrugIdPool blockIdPool() {
        return GrugIdPool.of(
                "block",
                id -> Block.blocksList[id] != null || Item.itemsList[id] != null,
                new int[][] {
                    {START_BLOCK_ID, LAST_BLOCK_ID},
                    {FIRST_HIGH_BLOCK_ID, Block.blocksList.length - 1}
                });
    }

    private static void registerBlocks() {
        GrugIdPool ids = blockIdPool();
        if (!ids.hasRoomFor(mod_Grug.blockMods)) return;
        for (Map.Entry<String, Long> entry : mod_Grug.blockFiles.entrySet()) {
            String cleanName = entry.getKey();
            long blockFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugBlockData blockData = new GrugBlockData(fullId);
            GrugDeclarations.initializeBlock(blockData, blockFileId);

            GrugDeclarations.declaredBlocks.put(fullId, blockData);
            GrugDeclarations.blockDataByFileId.put(blockFileId, blockData);

            int blockId = ids.take();
            Material mat = stringToMaterial(blockData.material);
            GrugBlock block = new GrugBlock(blockId, blockFileId, mat, blockData.hardness);
            block.setBlockName("grug_" + cleanName);
            mod_Grug.LOGGER.info("grug:" + cleanName + " got block id " + blockId);

            assignBlockSprite(block, cleanName);

            ModLoader.registerBlock(block);
            applyHarvestTool(block, blockData, mat);
        }
    }

    private static final boolean HAS_FORGE =
            GrugBlocks.class.getClassLoader().getResource("forge/MinecraftForge.class") != null;

    /**
     * Forge 1.2.5 asks for the tool class only of a block whose material needs a tool, such as
     * stone, so a declaration on any other material could not be honoured.
     */
    private static void applyHarvestTool(GrugBlock block, GrugBlockData data, Material material) {
        if (data.harvestTool == null) return;
        if (material.isHarvestable()) {
            GrugModTreeDefect.report(
                    data.id
                            + ": set_harvest_tool() needs a \"stone\" or \"iron\" material on"
                            + " 1.2.5.");
            return;
        }
        // The dedicated server this loader builds is vanilla with FML alone, so it has no tool
        // classes to set and the material's own rule applies there (#2439).
        if (HAS_FORGE) {
            MinecraftForge.setBlockHarvestLevel(block, data.harvestTool, data.harvestLevel);
        }
    }

    /** Forge 1.2.5 gates harvesting by tool class for the three classes its blocks name. */
    private static boolean hasHarvestClass(GrugItemData data) {
        String toolClass = data.toolClass;
        return toolClass != null && !toolClass.equals("sword") && !toolClass.equals("hoe");
    }

    private static void registerItems() {
        GrugIdPool ids =
                GrugIdPool.of(
                        "item",
                        id -> Item.itemsList[id] != null,
                        START_ITEM_ID,
                        Item.itemsList.length - 1);
        if (!ids.hasRoomFor(mod_Grug.itemMods)) return;
        for (Map.Entry<String, Long> entry : mod_Grug.itemFiles.entrySet()) {
            String cleanName = entry.getKey();
            long itemFileId = entry.getValue();

            String fullId = "grug:" + cleanName;
            GrugItemData itemData = new GrugItemData(fullId);

            GrugDeclarations.initializeItem(itemData, itemFileId);

            GrugDeclarations.declaredItems.put(fullId, itemData);
            GrugDeclarations.itemDataByFileId.put(itemFileId, itemData);

            int itemId = ids.take();
            // Item shifts its id by 256 internally, so this lands at Item.itemsList[itemId].
            GrugItem item = new GrugItem(itemId - 256, itemFileId, itemData);
            if (HAS_FORGE && hasHarvestClass(itemData)) {
                MinecraftForge.setToolClass(item, itemData.toolClass, itemData.harvestLevel);
            }
            item.setItemName(cleanName);
            mod_Grug.LOGGER.info("grug:" + cleanName + " got item id " + itemId);

            assignItemIcon(item, cleanName);
        }
    }

    /**
     * Gives {@code block} the terrain slots of the textures it draws with.
     *
     * <p>The model comes first, as it does on every other loader: when the block's model names its
     * faces' textures, each face gets the slot of the texture its model names, and the custom
     * geometry is drawn from those per face. Only when the block has no such model does it fall
     * back to the by-name convention, the first of {@code assets/grug/textures/block/<name>.png}
     * and its {@code _top}, {@code _side} and {@code _front} variants that some mod ships, which is
     * the same search the Ornithe loaders make for their flat fallback name. 1.2.5 draws a block
     * with no face textures from one sprite, so the first one found is the block's texture.
     *
     * <p>Every block with no model, no render of its own and no by-name texture shares one slot
     * holding the missing texture: FML has 32 terrain slots for the whole pack. Left alone it would
     * draw terrain tile 0, the grass top (#3270).
     */
    private static void assignBlockSprite(GrugBlock block, String cleanName) {
        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        String[] faces = GrugBlockFaces.resolve(modsDir, cleanName);
        if (faces != null) {
            int[] faceSprites = new int[faces.length];
            for (int face = 0; face < faces.length; face++) {
                faceSprites[face] = modelFaceSprite(block, modsDir, cleanName, faces[face]);
            }
            block.faceSprites = faceSprites;
            // Index 2 is the north face, the one the block's own sprite stands for elsewhere.
            block.sprite = faceSprites[2];
            return;
        }

        String path = findTexture("block", cleanName);
        if (path == null) {
            if (!GrugSpriteSharing.isTextureless(
                    modsDir, cleanName, null, block.drawsCustomGeometry())) {
                return;
            }
            path = MISSING_TEXTURE;
        }

        block.sprite = claimSprite(BLOCK_TEXTURES, TERRAIN_ATLAS, path);
    }

    /**
     * The slot of the texture a block's model names for one face, or the block's own sprite when no
     * mod ships that texture.
     *
     * <p>A model naming a texture no mod ships is a mod-tree defect: the upload would find no file
     * for the slot, so the slot is not claimed at all. It is reported here, once per face that
     * names it, and the face keeps the block's own sprite.
     */
    private static int modelFaceSprite(
            GrugBlock block, File modsDir, String cleanName, String textureRef) {
        String path = GrugModels.texturePath(textureRef);
        if (GrugResourceIndex.findDirectResource(modsDir, path) == null) {
            GrugModTreeDefect.report(
                    "Block '"
                            + cleanName
                            + "' names the texture "
                            + textureRef
                            + ", which no mod ships at "
                            + path
                            + ".");
            return block.sprite;
        }
        return claimSprite(BLOCK_TEXTURES, TERRAIN_ATLAS, path);
    }

    /**
     * Gives {@code item} a slot on grug's item sheets for the texture its mod ships, if it ships
     * one. Forge draws an item from the file it names, so the sheets need none of the game's atlas.
     * The dedicated server draws nothing and has no Forge to name a file with.
     */
    private static void assignItemIcon(GrugItem item, String cleanName) {
        String path = findTexture("item", cleanName);
        if (path == null) return;

        // The path is named after the item, so no two items share one and each takes the next slot.
        int slot = ITEM_TEXTURES.size();
        ITEM_TEXTURES.put(path, slot);
        item.setIconIndex(slot % ITEM_SHEET_TILES);
        if (HAS_FORGE) {
            item.setTextureFile(itemSheetName(slot / ITEM_SHEET_TILES));
        }
    }

    /** The name the game knows one of grug's item sheets by. */
    public static String itemSheetName(int sheet) {
        return "/grug/items" + sheet + ".png";
    }

    /**
     * The terrain slot {@code path} renders in, claiming a free one the first time it is asked for.
     *
     * <p>Goes through {@code ModLoader.getUniqueSpriteIndex}, which is {@code
     * cpw.mods.fml.client.SpriteHelper} handing out the lowest slot no other mod has taken, from a
     * bitset of the slots FML reserves for mods in that atlas. Counting up from a number instead,
     * which is what this loader used to do, puts grug's sprites on top of vanilla's and of any
     * other mod's. FML answers -1 where there is no render engine, which is the dedicated server's
     * copy of ModLoader. The -1 is cached and assigned like any other value.
     */
    private static int claimSprite(Map<String, Integer> claimed, String atlas, String path) {
        Integer existing = claimed.get(path);
        if (existing != null) return existing.intValue();

        int sprite = ModLoader.getUniqueSpriteIndex(atlas);
        claimed.put(path, sprite);
        return sprite;
    }

    /**
     * The path in the mods tree of the texture a block or item of this name draws with, or null
     * when no mod ships one.
     *
     * <p>Null is an answer rather than a failure, and nothing is reported: with no host function
     * for naming a texture, a block that ships none is a block that asked for exactly that, which
     * is how the other loaders answer the same flat-name search when the block's model carries the
     * textures instead. The {@code _top}, {@code _side} and {@code _front} names are looked for
     * beside it because those are the ones a mod splits a block's faces into.
     */
    private static String findTexture(String type, String cleanName) {
        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        for (String suffix : new String[] {"", "_top", "_side", "_front"}) {
            String path = "assets/grug/textures/" + type + "/" + cleanName + suffix + ".png";
            if (GrugResourceIndex.findDirectResource(modsDir, path) != null) return path;
        }
        return null;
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
        if (name.equals("coral") || name.equals("unused")) return Material.unused;
        if (name.equals("ice")) return Material.ice;
        if (name.equals("snow") || name.equals("snow_layer") || name.equals("snow_block")) {
            return Material.snow;
        }
        if (name.equals("cactus")) return Material.cactus;
        if (name.equals("clay")) return Material.clay;
        return Material.rock;
    }
}
