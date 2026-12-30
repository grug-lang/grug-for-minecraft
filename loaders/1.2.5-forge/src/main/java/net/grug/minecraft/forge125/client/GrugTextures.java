package net.grug.minecraft.forge125.client;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge125.block.GrugBlocks;
import net.grug.minecraft.forge125.mod_Grug;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugResourceIndex;
import net.minecraft.src.RenderEngine;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Client-only: hands the grug textures to 1.2.5's texture manager. Block textures go into tiles of
 * the terrain atlas, and item textures onto grug's own sheets.
 *
 * <p>Split from {@link GrugBlocks} because that one also runs on a dedicated server, which has no
 * {@link RenderEngine} and therefore no atlas to put a sprite in. What the two share is the slot:
 * {@link GrugBlocks} picks one per texture file while it registers, because {@code block.sprite}
 * and {@code Item.setIconIndex} have to hold their sprite before the block and item are drawn. All
 * that is left here is uploading pixels into the slots.
 */
public final class GrugTextures {
    /** The atlas a block sprite lives in, as the inherited {@code bindImage} numbers them. */
    private static final int TERRAIN = 0;

    /** The side of one tile of an item sheet, and of a sheet of sixteen of them. */
    private static final int TILE = 16;

    private static final int SHEET_COLUMNS = 16;

    /** The render engine the item sheets were uploaded into, so a reload can upload them again. */
    private static RenderEngine sheetEngine;

    /**
     * Every sprite handed to the texture manager, in the order they were registered, so a reload
     * can re-read their files without going back through the slot tables.
     */
    private static final List<GrugStaticTexture> REGISTERED = new ArrayList<>();

    private static boolean registered = false;

    @GrugGenerated("utility class: never instantiated")
    private GrugTextures() {}

    /**
     * Registers one effect per grug sprite with the render engine, once per session.
     *
     * <p>Called from the client tick rather than from {@code mod_Grug.modsLoaded} because the atlas
     * has to exist first: {@code FMLClientHandler.getTextureDimensions} decides how large a tile is
     * from the dimensions {@code RenderEngine.setupTexture} recorded, and {@code registerTextureFX}
     * asks for them before it accepts an effect. 1.2.5 only stitches {@code /terrain.png} the first
     * time something binds it, which is a world being drawn.
     */
    public static void register(RenderEngine engine) {
        if (registered) return;
        registered = true;

        for (Map.Entry<String, Integer> sprite : GrugBlocks.BLOCK_TEXTURES.entrySet()) {
            upload(engine, TERRAIN, sprite.getKey(), sprite.getValue());
        }
        sheetEngine = engine;
        uploadItemSheets();

        // Logged even when it registered none, so a run whose pack has no grug textures says so
        // rather than leaving nothing in the log to tell it apart from a registration that broke.
        mod_Grug.LOGGER.info(
                "Registered "
                        + REGISTERED.size()
                        + " grug block textures and "
                        + GrugBlocks.ITEM_TEXTURES.size()
                        + " item textures");
    }

    /**
     * Re-reads every grug texture from the mods tree into the slot it already occupies.
     *
     * <p>Each read issues its own {@code glTexSubImage2D} rather than leaving the pixels for {@code
     * RenderEngine.updateDynamicTextures}, because that only runs while the game is unpaused and a
     * reload has to land whether or not it is. See {@link GrugStaticTexture}.
     */
    public static void reload() {
        for (GrugStaticTexture texture : REGISTERED) {
            texture.read();
        }
        uploadItemSheets();
    }

    /**
     * Advances the animated sprites one game tick.
     *
     * @param held whether they stay on their first frame
     */
    public static void tick(boolean held) {
        for (GrugStaticTexture texture : REGISTERED) {
            texture.tick(held);
        }
    }

    /**
     * Draws every item texture onto its tile of grug's own sheets and uploads each sheet under its
     * name. The game finds no file of that name, so {@code getTexture} only makes the id, and
     * {@code setupTexture} fills it. A later {@code refreshTextures} finds no file either and
     * leaves the pixels as they are (it logs that), which is why only a reload has to draw them
     * again.
     */
    private static void uploadItemSheets() {
        List<BufferedImage> sheets = new ArrayList<>();
        for (Map.Entry<String, Integer> sprite : GrugBlocks.ITEM_TEXTURES.entrySet()) {
            int slot = sprite.getValue();
            int sheet = slot / GrugBlocks.ITEM_SHEET_TILES;
            while (sheets.size() <= sheet) {
                int side = SHEET_COLUMNS * TILE;
                sheets.add(new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB));
            }
            int tile = slot % GrugBlocks.ITEM_SHEET_TILES;
            int x = tile % SHEET_COLUMNS * TILE;
            int y = tile / SHEET_COLUMNS * TILE;
            BufferedImage image = GrugStaticTexture.readImage(textureFile(sprite.getKey()));
            sheets.get(sheet)
                    .setRGB(x, y, TILE, TILE, GrugStaticTexture.tilePixels(image, TILE), 0, TILE);
        }
        for (int sheet = 0; sheet < sheets.size(); sheet++) {
            int id = sheetEngine.getTexture(GrugBlocks.itemSheetName(sheet));
            sheetEngine.setupTexture(sheets.get(sheet), id);
        }
    }

    private static void upload(RenderEngine engine, int atlas, String path, int sprite) {
        GrugStaticTexture texture = new GrugStaticTexture(sprite, atlas, textureFile(path), engine);
        engine.registerTextureFX(texture);
        REGISTERED.add(texture);
    }

    /** The texture's file, or null for the missing texture, which has none. */
    private static File textureFile(String path) {
        return path.equals(GrugBlocks.MISSING_TEXTURE) ? null : requireTextureFile(path);
    }

    /**
     * The texture's file, which GrugBlocks resolved a moment ago when it claimed the sprite's slot.
     *
     * <p>A file that is no longer in the mods tree is the defect that removes it in between, so it
     * is reported rather than left to render whatever fills the slot, and no test can remove a file
     * between the slot and this read.
     */
    @GrugGenerated("a texture GrugBlocks just resolved cannot leave the mods tree in between")
    private static File requireTextureFile(String path) {
        File file =
                GrugResourceIndex.findDirectResource(
                        GrugCore.getAdapter().getGrugModsDirectory(), path);
        if (file == null) {
            throw Grug.fatal("The grug texture " + path + " is no longer in the mods tree.");
        }
        return file;
    }
}
