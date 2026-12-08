package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.minecraft.block.Block;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

/**
 * The sheets grug owns beside the game's own atlases, and the binds that draw from them.
 *
 * <p>Alpha and Beta cannot add a texture to an atlas after it is stitched, and the slots grug used
 * to hand out from 160 belong to vanilla blocks and items (#3035). Grug therefore builds one 256 by
 * 256 image per sheet, uploads it beside {@code terrain.png} or {@code gui/items.png}, and binds
 * the sheet whose sprite a face or icon draws. The game's atlases are never written.
 *
 * <p>Each kind has its own set of sheets, because a block sprite and an item sprite are laid out
 * for different atlases even when their tile numbers are the same. The pixels are built on a
 * resource reload, outside every display list, and uploaded with the texture manager's own {@code
 * load}, so a reload updates the texture id a chunk's display list already refers to rather than
 * creating a new one the list cannot see.
 *
 * <p>A block face is bound one face at a time, because a block's own textures may sit on two sheets
 * once the first one is full: the {@code Tesselator} is flushed, the sheet bound, and a new batch
 * begun before the face is added. That also means the colour the game set for the face, which the
 * flush clears, is put back before the face is added (see {@link #rememberColor}).
 *
 * <p>An item icon is simpler. The game asks the texture manager for {@code /gui/items.png}, or for
 * {@code /terrain.png} when the icon is a block's own sprite, and then binds the id it answered, so
 * {@link TextureManagerMixin} swaps that id for the grug sheet holding the icon for the length of
 * the draw. A block item draws the block's side-2 sprite on the block it belongs to's sheet.
 */
public final class GrugSheets {

    /**
     * The side of a sheet in pixels: the same 16 by 16 tiles of 16 pixels the game's atlases use.
     */
    public static final int SIZE = 256;

    /** The tile side in pixels. */
    public static final int TILE = 16;

    /** The block sprites' sheets. */
    private static final Sheets BLOCKS = new Sheets();

    /** The item icons' sheets. */
    private static final Sheets ITEMS = new Sheets();

    /** The block sheet most recently bound for a face, or -1 when none is. */
    private static int bound = -1;

    /** The texture id to answer an atlas with while an item is drawn, or 0 when none is marked. */
    private static int overrideTexture = 0;

    /** The game's own {@code terrain.png}, kept so a restore never swaps in an item's sheet. */
    private static int terrainTexture = 0;

    /** Whether the Tesselator has a colour set for the batch it is filling. */
    private static boolean colorSet = false;

    private static float colorRed;
    private static float colorGreen;
    private static float colorBlue;

    /** Whether the Tesselator has a normal set for the batch it is filling. */
    private static boolean normalSet = false;

    private static float normalX;
    private static float normalY;
    private static float normalZ;

    /** Whether the Tesselator is between begin and end, so a flush may be made without throwing. */
    private static boolean begun = false;

    @GrugGenerated("utility class: never instantiated")
    private GrugSheets() {}

    /**
     * Starts a reload: every sheet is rebuilt from the mods' textures. The texture ids are kept, so
     * the upload updates the pixels a chunk's display list already draws.
     */
    public static void beginReload() {
        BLOCKS.beginReload();
        ITEMS.beginReload();
    }

    /** Uploads every sheet that was given a sprite, creating the ones seen for the first time. */
    public static void upload(TextureManager manager) {
        // Read before anything is marked, so a later item draw cannot swap it for a grug sheet.
        terrainTexture = manager.load("/terrain.png");
        BLOCKS.upload(manager);
        ITEMS.upload(manager);
    }

    /** The block sheets, which the loader fills from the mods' block textures. */
    public static Sheets blocks() {
        return BLOCKS;
    }

    /** The item sheets, which the loader fills from the mods' item icons. */
    public static Sheets items() {
        return ITEMS;
    }

    /** Starts drawing a block: the next face binds its own sheet even when the last one did too. */
    public static void beginBlock() {
        bound = -1;
    }

    /**
     * Remembers the colour the game set on the Tesselator, so the flush that a sheet bind needs can
     * put it back. The block renderer sets the colour of a face before it asks for the face to be
     * added, and beginning the batch again clears it.
     */
    public static void rememberColor(float red, float green, float blue) {
        colorSet = true;
        colorRed = red;
        colorGreen = green;
        colorBlue = blue;
    }

    /** A Tesselator batch began: it has no colour or normal yet, and a sheet bind may flush it. */
    public static void beginBatch() {
        begun = true;
        colorSet = false;
        normalSet = false;
    }

    /**
     * Remembers the normal the game set on the Tesselator, so the flush that a sheet bind needs can
     * put it back. {@code renderAsItem} sets a face's normal before asking for the face, and
     * beginning the batch again clears it; the hand draws with lighting on, where a lost normal
     * shades a block item wrongly.
     */
    public static void rememberNormal(float x, float y, float z) {
        normalSet = true;
        normalX = x;
        normalY = y;
        normalZ = z;
    }

    /** A Tesselator batch ended, so there is nothing left to flush. */
    public static void endBatch() {
        begun = false;
    }

    /**
     * Binds the sheet {@code block}'s face is drawn from, before the face method draws it.
     *
     * <p>The Tesselator is flushed and begun around the bind, so the face joins the geometry under
     * its own sheet while the faces of the block it follows stay under theirs. A chunk's display
     * list records the bind, so it draws that face from the sheet every frame.
     *
     * <p>The mining overlay passes {@code forcedSprite} of 240 and up and draws the crack from the
     * game's own {@code terrain.png}, so that pass keeps the game's atlas bound and is not given a
     * grug sheet: a grug block's crack stays a crack (#201). The lighting recorder draws a box only
     * to read its corner colours and never uploads it, so no bind is made while it runs.
     */
    public static void bindBlockFace(int forcedSprite, Block block, int side) {
        if (forcedSprite >= 0 || GrugModelRenderer.recordingFaces) return;
        if (!(block instanceof GrugBlock)) return;
        int texture = BLOCKS.texture(((GrugBlock) block).sheetForFace(side));
        if (texture == 0 || texture == bound) return;
        flushAndBind(texture);
    }

    /**
     * Puts the game's {@code terrain.png} back after a block's faces, so the next block starts on
     * it.
     */
    public static void endBlock() {
        if (bound == -1) return;
        flushAndBind(terrainTexture != 0 ? terrainTexture : terrainId());
        bound = -1;
    }

    private static int terrainId() {
        return MinecraftInstance.get().textureManager.load("/terrain.png");
    }

    private static void flushAndBind(int texture) {
        boolean hadColor = colorSet;
        boolean hadNormal = normalSet;
        boolean wasBegun = begun;
        Tesselator tesselator = Tesselator.INSTANCE;
        if (wasBegun) tesselator.end();
        MinecraftInstance.get().textureManager.bind(texture);
        bound = texture;
        if (wasBegun) {
            tesselator.begin();
            if (hadColor) tesselator.color(colorRed, colorGreen, colorBlue);
            if (hadNormal) tesselator.normal(normalX, normalY, normalZ);
        }
    }

    /**
     * Starts drawing the item stack whose id is {@code stackId}, whose icon may live on a grug
     * sheet: its own sprite on an item sheet for a grug item, or the block's side-2 sprite on a
     * block sheet for a grug block's item.
     *
     * <p>An item stack's id is its item's own id for an item, and its block's id for a block item,
     * which is how the game itself tells the two atlases apart. Nothing is marked for any other
     * item, so a vanilla icon keeps the game's own atlas.
     */
    public static void beginItem(int stackId) {
        overrideTexture = itemSheet(stackId);
    }

    /** Starts drawing {@code stack}, whose icon may live on a grug sheet. */
    public static void beginItem(ItemStack stack) {
        beginItem(stack == null ? -1 : stack.id);
    }

    /**
     * The grug sheet texture the icon of the stack with {@code stackId} is drawn from, or 0 when
     * the game's own atlas is the right one.
     *
     * <p>An item stack's id is its item's own id for an item, and its block's id for a block item,
     * which is how the game itself tells the two atlases apart. A block item's icon is the block's
     * side-2 sprite, because that is the sprite the game gives the item at registration.
     */
    public static int itemSheet(int stackId) {
        // A block item's id is its block's id, below every item's own id.
        if (stackId >= 0 && stackId < Block.BY_ID.length) {
            Block block = Block.BY_ID[stackId];
            if (block instanceof GrugBlock) {
                return BLOCKS.texture(((GrugBlock) block).sheetForFace(2));
            }
            return 0;
        }

        Item item = stackId >= 0 && stackId < Item.BY_ID.length ? Item.BY_ID[stackId] : null;
        if (item instanceof GrugItem) {
            return ITEMS.texture(((GrugItem) item).sheet);
        }
        return 0;
    }

    /** Stops drawing an item, and puts the game's atlas back for whatever draws next. */
    public static void endItem() {
        overrideTexture = 0;
    }

    /**
     * The texture manager's answer to {@code path}, with the marked grug sheet in place of either
     * item atlas while an item is drawn.
     *
     * <p>Both atlases are swapped because a block item asks for {@code terrain.png} rather than
     * {@code gui/items.png}, and which one it asks for is the game's decision, not grug's. No other
     * path is touched, and the manager's cached ids are not, so nothing outside the draw sees it.
     */
    public static int substituteTexture(String path, int texture) {
        if (overrideTexture == 0) return texture;
        if ("/terrain.png".equals(path) || "/gui/items.png".equals(path)) return overrideTexture;
        return texture;
    }

    /** The sheets of one kind: the images being built and the texture ids they were uploaded as. */
    public static final class Sheets {
        private final Map<Integer, BufferedImage> images = new HashMap<>();
        private final Map<Integer, Integer> ids = new HashMap<>();

        private Sheets() {}

        void beginReload() {
            images.clear();
        }

        /**
         * Makes sure {@code sheet} has an image, so a sprite with no readable texture still has
         * one.
         */
        public void reserve(int sheet) {
            if (sheet < 0 || sheet >= GrugSpriteSlots.MAX_SHEETS) {
                throw Grug.fatal("A grug sprite named sheet " + sheet + " past the cap.");
            }
            images.computeIfAbsent(
                    sheet, unused -> new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB));
        }

        /**
         * Draws the 16 by 16 tile at the top left of {@code is} into {@code slot} on this kind's
         * sheet.
         *
         * <p>Callable more than once for the same slot, which is how a hot reload of a texture
         * reaches a sheet that was already built: {@link #beginReload} clears the pixels and the
         * loader puts every sprite again.
         */
        public void put(GrugSpriteSlots.Slot slot, InputStream is) {
            reserve(slot.sheet());
            BufferedImage image;
            try {
                image = ImageIO.read(is);
            } catch (IOException e) {
                throw Grug.fatal("Failed to read the texture for " + slot, e);
            }
            if (image == null) {
                throw Grug.fatal("The texture for " + slot + " is not a readable image.");
            }
            int width = Math.min(TILE, image.getWidth());
            int height = Math.min(TILE, image.getHeight());
            int x = (slot.index() % 16) * TILE;
            int y = (slot.index() / 16) * TILE;
            // The pixels are copied as they are, not drawn: a draw composites, and compositing a
            // half-transparent pixel onto a transparent tile changes its colour by a part in 255
            // (150,136,114 at alpha 34 comes back as 150,135,113). The game draws a flat icon with
            // the colour it reads and ignores the alpha, so that part would show in a capture.
            int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
            images.get(slot.sheet()).setRGB(x, y, width, height, pixels, 0, width);
        }

        void upload(TextureManager manager) {
            for (Map.Entry<Integer, BufferedImage> sheet : images.entrySet()) {
                Integer id = ids.get(sheet.getKey());
                if (id == null) {
                    ids.put(sheet.getKey(), manager.load(sheet.getValue()));
                } else {
                    manager.load(sheet.getValue(), id);
                }
            }
        }

        /** The texture id of {@code sheet}, or 0 when the sheet was never given a sprite. */
        public int texture(int sheet) {
            Integer id = ids.get(sheet);
            return id == null ? 0 : id;
        }
    }
}
