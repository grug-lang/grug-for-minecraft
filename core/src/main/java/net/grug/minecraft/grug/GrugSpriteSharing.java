package net.grug.minecraft.grug;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which blocks and items share a sprite slot on the loaders whose atlases are fixed 16 by 16 grids
 * (#3033).
 *
 * <p>Two things that draw the same texture take one slot, and every thing that draws no texture of
 * its own takes one slot shared with everything else of its kind. A pack therefore costs one slot
 * per distinct texture plus at most one fallback per kind, rather than one slot per block and per
 * item file, which is what lets a large port fit the grids Alpha and Beta have.
 *
 * <p>The rules live here rather than in each loader so that both Ornithe loaders share them and so
 * that the arithmetic has unit tests. The counted needs and the slots handed out are the same keys:
 * a loader counts with {@link #blockSpriteNeeds} or {@link #itemSpriteNeeds} before it registers
 * anything, and then asks {@link Slots#slotFor} for those same keys.
 */
public final class GrugSpriteSharing {

    /** The key of the one slot every block with no texture of its own draws from. */
    public static final String BLOCK_FALLBACK = "block: no texture";

    /**
     * The key of the one slot, left empty, of every block with no sprite of its own that its model
     * or its own render draws.
     */
    public static final String BLOCK_BLANK = "block: drawn by its model or render";

    /** The key of the one slot every item with no texture of its own draws from. */
    public static final String ITEM_FALLBACK = "item: no texture";

    @GrugGenerated("utility class: never instantiated")
    private GrugSpriteSharing() {}

    /**
     * Whether {@code slot} is the shared fallback of its kind, which a resource reload must not
     * upload a name's own texture into (#3035).
     *
     * <p>A block or item with no model and no texture of its own takes the fallback slot at
     * registration, and its sprite index and sheet are baked into the game by then. A texture that
     * appears only at reload time, because a pack ships it under that name, therefore has no slot
     * of its own. Writing it into the fallback would paint every other thing with no texture of its
     * own with it, so the upload is skipped and the fallback stays blank instead.
     *
     * @param slot the sprite slot a name was registered with
     * @param fallback the kind's shared fallback slot, or null when nothing of that kind needed it
     */
    public static boolean isSharedFallback(
            GrugSpriteSlots.Slot slot, GrugSpriteSlots.Slot fallback) {
        return fallback != null && fallback.equals(slot);
    }

    /**
     * Whether a block has nothing to draw with: no model, no render of its own and no texture a mod
     * ships under its name. It draws the missing texture (#3270). A model that does not resolve to
     * six faces, such as one built of elements, is still a model.
     *
     * @param faces the six face texture references, or null when the model did not resolve
     * @param customRender whether the block declared set_custom_render
     */
    public static boolean isTextureless(
            File modsDir, String blockName, String[] faces, boolean customRender) {
        return faces == null
                && !customRender
                && ownTexturePath(modsDir, "block", blockName) == null
                && !shipsAsset(modsDir, "blockstates/" + blockName)
                && !shipsAsset(modsDir, "models/block/" + blockName);
    }

    private static boolean shipsAsset(File modsDir, String name) {
        return GrugResourceIndex.findDirectResource(modsDir, "assets/grug/" + name + ".json")
                != null;
    }

    /** The key of the slot of a block whose model did not resolve to face textures. */
    public static String modellessBlockKey(
            File modsDir, String blockName, boolean shipsOwnTexture, boolean customRender) {
        if (shipsOwnTexture) return blockSpriteKeys(blockName, null, true).get(0);
        return isTextureless(modsDir, blockName, null, customRender) ? BLOCK_FALLBACK : BLOCK_BLANK;
    }

    /**
     * The keys a block's sprites take: one per face texture when its model resolves, and otherwise
     * one key for the single sprite the block draws with.
     *
     * @param faces the six face texture references, or null when the model did not resolve
     * @param shipsOwnTexture whether a mod ships a texture under the block's own name, which a
     *     model-less block draws with when it has one
     */
    public static List<String> blockSpriteKeys(
            String blockName, String[] faces, boolean shipsOwnTexture) {
        if (faces != null) return Arrays.asList(faces);
        // A texture reference always carries a namespace, so "block <name>" never meets one.
        return Collections.singletonList(shipsOwnTexture ? "block " + blockName : BLOCK_FALLBACK);
    }

    /**
     * The slots the blocks need, keyed the way {@link GrugSpriteSlots.Allocator#hasRoomForSprites}
     * counts them and valued by every mod that needs each: one entry per distinct texture, and one
     * entry for the model-less blocks that ship no texture of their own, which share the fallback
     * rather than each taking a slot.
     *
     * <p>A texture two mods share lists both, so the screen knows it is freed only when both are
     * turned off (#1921).
     *
     * @param modByBlock the mod of each block, by the name registration keys it by
     * @param facesByBlock the six face texture references of each block, or null for one whose
     *     model did not resolve
     * @param ownTextureBlocks the model-less blocks a mod ships a texture for under their own name
     */
    public static Map<String, List<String>> blockSpriteNeeds(
            Map<String, String> modByBlock,
            Map<String, String[]> facesByBlock,
            Set<String> ownTextureBlocks) {
        Map<String, List<String>> needs = new HashMap<>();
        for (Map.Entry<String, String> block : modByBlock.entrySet()) {
            String name = block.getKey();
            for (String key :
                    blockSpriteKeys(
                            name, facesByBlock.get(name), ownTextureBlocks.contains(name))) {
                addMod(needs, key, block.getValue());
                // Which of the two a block takes is only known once its init has run, so both
                // are counted.
                if (BLOCK_FALLBACK.equals(key)) addMod(needs, BLOCK_BLANK, block.getValue());
            }
        }
        return needs;
    }

    /**
     * What one item draws with: the key its slot is shared by, and the texture file to upload, when
     * its model names one.
     */
    public static final class ItemSprite {
        private final String key;
        private final String path;

        ItemSprite(String key, String path) {
            this.key = key;
            this.path = path;
        }

        /** The key two items share a slot by, or the fallback key. */
        public String key() {
            return key;
        }

        /**
         * The texture file the slot is uploaded from, or null when the client looks the item's own
         * name up instead.
         */
        public String path() {
            return path;
        }
    }

    /**
     * The sprite each item takes: the texture its model names, the texture a mod ships under its
     * own name when it has no model, or the shared fallback when it has neither.
     *
     * @param modsDir the grug mods directory the item models are read from
     * @param itemNames the registered items, by the name registration keys them by
     */
    public static Map<String, ItemSprite> itemSprites(File modsDir, Collection<String> itemNames) {
        Map<String, ItemSprite> sprites = new HashMap<>();
        for (String name : itemNames) {
            String textureRef = GrugItemTextures.resolve(modsDir, name);
            if (textureRef != null) {
                sprites.put(name, new ItemSprite(textureRef, GrugModels.texturePath(textureRef)));
            } else if (ownTexturePath(modsDir, "item", name) != null) {
                sprites.put(name, new ItemSprite("item " + name, null));
            } else {
                sprites.put(name, new ItemSprite(ITEM_FALLBACK, null));
            }
        }
        return sprites;
    }

    /**
     * The slots the items need, keyed the way {@link GrugSpriteSlots.Allocator#hasRoomForSprites}
     * counts them and valued by every mod that needs each: one entry per distinct texture, and one
     * entry for every item that draws no texture of its own, so those items share the fallback.
     *
     * @param modByItem the mod of each item, by the name registration keys it by
     * @param spritesByItem what each item draws with, from {@link #itemSprites}
     */
    public static Map<String, List<String>> itemSpriteNeeds(
            Map<String, String> modByItem, Map<String, ItemSprite> spritesByItem) {
        Map<String, List<String>> needs = new HashMap<>();
        for (Map.Entry<String, String> item : modByItem.entrySet()) {
            ItemSprite sprite = spritesByItem.get(item.getKey());
            addMod(needs, sprite == null ? ITEM_FALLBACK : sprite.key(), item.getValue());
        }
        return needs;
    }

    /**
     * The files a block or item with no model draws its own texture from, in the order they are
     * tried: its name, then the {@code _top}, {@code _side} and {@code _front} names beside it.
     *
     * <p>One list serves the registration pre-pass, which asks the mods tree, and the client, which
     * asks the resource manager, so the slot counted and the slot uploaded are the same answer.
     */
    public static List<String> ownTexturePaths(String type, String name) {
        return Arrays.asList(
                "assets/grug/textures/" + type + "/" + name + ".png",
                "assets/grug/textures/" + type + "/" + name + "_top.png",
                "assets/grug/textures/" + type + "/" + name + "_side.png",
                "assets/grug/textures/" + type + "/" + name + "_front.png");
    }

    /** The first of {@link #ownTexturePaths} a mod ships, or null when it ships none of them. */
    public static String ownTexturePath(File modsDir, String type, String name) {
        for (String path : ownTexturePaths(type, name)) {
            if (GrugResourceIndex.findDirectResource(modsDir, path) != null) return path;
        }
        return null;
    }

    /** Notes that the mod needs the slot for {@code key}, once however many things name it. */
    private static void addMod(Map<String, List<String>> needs, String key, String mod) {
        List<String> mods = needs.computeIfAbsent(key, unused -> new ArrayList<>());
        if (!mods.contains(mod)) mods.add(mod);
    }

    /**
     * Hands out one slot per key from an allocator, so two things that draw the same texture take
     * one slot, and every thing with no texture takes the one fallback slot of its kind.
     */
    public static final class Slots {
        private final GrugSpriteSlots.Allocator allocator;
        private final Map<String, GrugSpriteSlots.Slot> slots = new HashMap<>();

        public Slots(GrugSpriteSlots.Allocator allocator) {
            this.allocator = allocator;
        }

        /** The slot of {@code key}, taking the next one the first time it is asked for. */
        public GrugSpriteSlots.Slot slotFor(String key) {
            GrugSpriteSlots.Slot existing = slots.get(key);
            if (existing != null) return existing;
            GrugSpriteSlots.Slot slot = allocator.next();
            slots.put(key, slot);
            return slot;
        }

        /**
         * Whether the mods' sprites fit, see {@link GrugSpriteSlots.Allocator#hasRoomForSprites}.
         */
        public boolean hasRoomForSprites(
                int needed, String kind, Map<String, ? extends Collection<String>> modsByKey) {
            return allocator.hasRoomForSprites(needed, kind, modsByKey);
        }
    }
}
