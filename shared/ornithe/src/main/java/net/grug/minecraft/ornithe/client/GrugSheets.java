package net.grug.minecraft.ornithe.client;

import net.grug.minecraft.core.GrugControlClient;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugSheetAnimator;
import net.grug.minecraft.grug.GrugSpriteSlots;
import net.grug.minecraft.grug.GrugTestState;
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
import java.util.Set;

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
 * {@code /terrain.png} when the icon is a block's own sprite, and then binds the id it answered.
 * The item renderers redirect that answer, and the ground item's bind, to {@link #itemTexture} and
 * {@link #bindItem}, which name the grug sheet holding the icon and the game's own atlas otherwise.
 * No state marks the draw, so a nested icon and a draw that throws both leave the next bind alone.
 * A block item draws the block's side-2 sprite on the block it belongs to's sheet.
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

    /**
     * Advances the animated sprites one game tick and uploads the sheets that changed. A {@code
     * captureRun} or a test run holds them on their first frame.
     */
    public static void tick(TextureManager manager, boolean captureRun) {
        boolean held =
                GrugSheetAnimator.held(
                        captureRun, GrugTestState.testRunActive, GrugControlClient.runActiveHere());
        BLOCKS.upload(manager, BLOCKS.animator.tick(held));
        ITEMS.upload(manager, ITEMS.animator.tick(held));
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
        if (texture == bound) return;
        bindFace(texture);
    }

    /**
     * Binds {@code texture} for the face about to be drawn, unless the face's sprite has no sheet.
     * A sheet the reload never uploaded has no texture id, and 0 is not a texture to bind: it would
     * draw the face from whatever the last bind left.
     */
    @GrugGenerated(
            "a sprite whose sheet was never uploaded: a reload reserves and uploads every sprite"
                    + " before a world draws, so no face reaches this with 0")
    private static void bindFace(int texture) {
        if (texture != 0) flushAndBind(texture);
    }

    /**
     * Puts the game's {@code terrain.png} back after a block's faces, so the next block starts on
     * it.
     */
    public static void endBlock() {
        if (bound == -1) return;
        flushAndBind(atlasTexture());
        bound = -1;
    }

    /**
     * The texture a block's faces return to: the game's {@code terrain.png} as the last upload read
     * it, or, before the first reload, the id the texture manager loads it as.
     */
    @GrugGenerated(
            "only a face drawn before the game's first resource reload has no recorded terrain id,"
                    + " and the reload has run before any world draws")
    private static int atlasTexture() {
        if (terrainTexture != 0) return terrainTexture;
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
     * The texture the icon of the stack with {@code stackId} draws from, given the game's answer
     * {@code texture} for the atlas it asked for: a grug sheet when the icon lives on one, and the
     * game's own atlas otherwise.
     *
     * <p>An item stack's id is its item's own id for an item, and its block's id for a block item,
     * which is how the game itself tells the two atlases apart. Nothing is substituted for any
     * other item, so a vanilla icon keeps the game's own atlas.
     */
    public static int itemTexture(int stackId, int texture) {
        int sheet = itemSheet(stackId);
        return sheet == 0 ? texture : sheet;
    }

    /**
     * Binds the texture the icon of {@code stack} draws from, for a renderer that binds a path
     * itself rather than going through {@link #itemTexture} at a load the item renderer redirects.
     *
     * <p>The path is loaded either way, so the game's cache holds the id it would have bound, and
     * the bind is the grug sheet only when the icon lives on one.
     *
     * <p>The one caller is the dropped item's renderer, which passes the stack its entity holds and
     * that entity always has; a null stack has no icon to bind, and the GUI and hand renderers,
     * which can be handed one, keep their own check.
     */
    public static void bindItem(ItemStack stack, String path) {
        TextureManager textures = MinecraftInstance.get().textureManager;
        textures.bind(itemTexture(stack.id, textures.load(path)));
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
        // A block item's id is its block's id, which no other item takes. The block table may be
        // longer than the ids of the game's items (#3196), so an id without a block is an item's.
        Block block = stackId >= 0 && stackId < Block.BY_ID.length ? Block.BY_ID[stackId] : null;
        if (block != null) {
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

    /** The sheets of one kind: the images being built and the texture ids they were uploaded as. */
    public static final class Sheets {
        private final Map<Integer, BufferedImage> images = new HashMap<>();
        private final Map<Integer, Integer> ids = new HashMap<>();
        private final GrugSheetAnimator animator = new GrugSheetAnimator();

        private Sheets() {}

        void beginReload() {
            images.clear();
            animator.clear();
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
         *
         * @param mcmeta the texture's {@code .png.mcmeta}, which {@link GrugSheetAnimator} plays,
         *     or null when it ships none
         */
        public void put(GrugSpriteSlots.Slot slot, InputStream is, InputStream mcmeta) {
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
            put(slot, image, mcmeta);
        }

        /** Draws an image grug made itself, as {@link #put} does one read from a file. */
        public void put(GrugSpriteSlots.Slot slot, BufferedImage image, InputStream mcmeta) {
            reserve(slot.sheet());
            int x = (slot.index() % 16) * TILE;
            int y = (slot.index() / 16) * TILE;
            // A copy, not a draw; GrugSheetTile says why a draw is wrong (#3035).
            animator.put(
                    slot.sheet(), image, mcmeta, images.get(slot.sheet()), x, y, slot.toString());
        }

        void upload(TextureManager manager) {
            upload(manager, images.keySet());
        }

        private void upload(TextureManager manager, Set<Integer> sheets) {
            for (Integer sheet : sheets) {
                Integer id = ids.get(sheet);
                if (id == null) {
                    ids.put(sheet, manager.load(images.get(sheet)));
                } else {
                    manager.load(images.get(sheet), id);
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
