package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Covers which blocks and items share a sprite slot (#3033). */
class GrugSpriteSharingTest {

    @TempDir Path mods;

    /**
     * Drains the defect the model reader reports and the fatal a broken model provokes, so neither
     * can reach the next test on this thread.
     */
    @BeforeEach
    @AfterEach
    void drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        try {
            GrugErrors.throwPendingFatal();
        } catch (IllegalStateException expected) {
            // The fatal the test provoked, cleared so it cannot outlive it.
        }
    }

    /** The one defect the model reader reported. */
    private static String defect() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            assertEquals(1, GrugErrors.runtimeErrorQueue.size(), "reported defects");
            return GrugErrors.runtimeErrorQueue.peek();
        }
    }

    private static String[] cube(String texture) {
        String[] faces = new String[6];
        for (int face = 0; face < 6; face++) faces[face] = texture;
        return faces;
    }

    private static void write(Path file, String json) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void twoModelledBlocksNamingOneTextureShareASlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("roof", "a");
        mods.put("wall", "b");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("roof", cube("grug:block/stone"));
        faces.put("wall", cube("grug:block/stone"));

        Map<String, List<String>> needs =
                GrugSpriteSharing.blockSpriteNeeds(mods, faces, keys(mods, faces));

        assertEquals(1, needs.size());
        assertEquals(List.of("a", "b"), needs.get("grug:block/stone"));
    }

    @Test
    void twoModelledBlocksNamingDifferentTexturesTakeTwoSlots() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("roof", "a");
        mods.put("floor", "b");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("roof", cube("grug:block/stone"));
        faces.put("floor", cube("grug:block/plank"));

        Map<String, List<String>> needs =
                GrugSpriteSharing.blockSpriteNeeds(mods, faces, keys(mods, faces));

        assertEquals(2, needs.size());
        assertEquals(List.of("a"), needs.get("grug:block/stone"));
        assertEquals(List.of("b"), needs.get("grug:block/plank"));
    }

    @Test
    void aBlockWhoseSixFacesNameOneTextureNeedsOneSlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("roof", "a");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("roof", cube("grug:block/stone"));

        assertEquals(1, GrugSpriteSharing.blockSpriteNeeds(mods, faces, keys(mods, faces)).size());
    }

    @Test
    void modelLessBlocksWithNoTextureShareOneFallbackSlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("first", "a");
        mods.put("second", "b");
        mods.put("third", "a");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("first", null);
        faces.put("second", null);
        faces.put("third", null);

        Map<String, List<String>> needs =
                GrugSpriteSharing.blockSpriteNeeds(mods, faces, keys(mods, faces));

        // No block takes the blank slot, so none is counted (#3270).
        assertEquals(1, needs.size());
        assertEquals(List.of("a", "b"), needs.get(GrugSpriteSharing.BLOCK_FALLBACK));
    }

    /** The keys of model-less blocks that ship no texture and draw nothing themselves. */
    private static Map<String, String> keys(Map<String, String> mods, Map<String, String[]> faces) {
        Map<String, String> keys = new HashMap<>();
        for (String name : mods.keySet()) {
            if (faces.get(name) == null) keys.put(name, GrugSpriteSharing.BLOCK_FALLBACK);
        }
        return keys;
    }

    @Test
    void aModelLessBlockThatShipsItsOwnTextureKeepsItsOwnSlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("textured", "a");
        mods.put("plain", "b");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("textured", null);
        faces.put("plain", null);

        Map<String, List<String>> needs =
                GrugSpriteSharing.blockSpriteNeeds(
                        mods,
                        faces,
                        Map.of(
                                "textured",
                                "block textured",
                                "plain",
                                GrugSpriteSharing.BLOCK_FALLBACK));

        assertEquals(2, needs.size());
        assertEquals(List.of("a"), needs.get("block textured"));
        assertEquals(List.of("b"), needs.get(GrugSpriteSharing.BLOCK_FALLBACK));
    }

    @Test
    void twoItemsNamingOneTextureShareASlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("gear_a", "a");
        mods.put("gear_b", "b");
        mods.put("gear_c", "a");
        Map<String, GrugSpriteSharing.ItemSprite> sprites = new HashMap<>();
        sprites.put("gear_a", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));
        sprites.put("gear_b", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));
        sprites.put("gear_c", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));

        Map<String, List<String>> needs = GrugSpriteSharing.itemSpriteNeeds(mods, sprites);

        assertEquals(1, needs.size());
        assertEquals(List.of("a", "b"), needs.get("grug:item/gear"));
    }

    @Test
    void anItemWithNoTextureSharesTheFallbackSlot() {
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("geared", "a");
        mods.put("plain", "b");
        Map<String, GrugSpriteSharing.ItemSprite> sprites = new HashMap<>();
        sprites.put("geared", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));
        sprites.put(
                "plain", new GrugSpriteSharing.ItemSprite(GrugSpriteSharing.ITEM_FALLBACK, null));

        Map<String, List<String>> needs = GrugSpriteSharing.itemSpriteNeeds(mods, sprites);

        assertEquals(2, needs.size());
        assertEquals(List.of("a"), needs.get("grug:item/gear"));
        assertEquals(List.of("b"), needs.get(GrugSpriteSharing.ITEM_FALLBACK));
    }

    @Test
    void theCountedNeedsAreTheSlotsTheAllocatorHandsOut() {
        Map<String, String> blockMods = new LinkedHashMap<>();
        blockMods.put("roof", "a");
        blockMods.put("wall", "b");
        blockMods.put("floor", "b");
        blockMods.put("plain", "a");
        blockMods.put("textured", "b");
        Map<String, String[]> faces = new HashMap<>();
        faces.put("roof", cube("grug:block/stone"));
        faces.put("wall", cube("grug:block/stone"));
        faces.put("floor", cube("grug:block/plank"));
        faces.put("plain", null);
        faces.put("textured", null);

        Map<String, List<String>> blockNeeds =
                GrugSpriteSharing.blockSpriteNeeds(
                        blockMods,
                        faces,
                        Map.of(
                                "textured",
                                "block textured",
                                "plain",
                                GrugSpriteSharing.BLOCK_BLANK));
        // stone, plank, the textured block's own slot and the blank one
        assertEquals(4, blockNeeds.size());

        GrugSpriteSharing.Slots blockSlots =
                new GrugSpriteSharing.Slots(new GrugSpriteSlots.Allocator(160));
        Set<GrugSpriteSlots.Slot> handedOut = new HashSet<>();
        for (String key : blockNeeds.keySet()) handedOut.add(blockSlots.slotFor(key));
        assertEquals(blockNeeds.size(), handedOut.size());
        assertEquals(
                blockSlots.slotFor("grug:block/stone"), blockSlots.slotFor("grug:block/stone"));

        Map<String, String> itemMods = new LinkedHashMap<>();
        itemMods.put("gear_a", "a");
        itemMods.put("gear_b", "b");
        itemMods.put("plain", "a");
        Map<String, GrugSpriteSharing.ItemSprite> sprites = new HashMap<>();
        sprites.put("gear_a", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));
        sprites.put("gear_b", new GrugSpriteSharing.ItemSprite("grug:item/gear", "gear.png"));
        sprites.put(
                "plain", new GrugSpriteSharing.ItemSprite(GrugSpriteSharing.ITEM_FALLBACK, null));

        Map<String, List<String>> itemNeeds = GrugSpriteSharing.itemSpriteNeeds(itemMods, sprites);
        // the shared icon and the one fallback
        assertEquals(2, itemNeeds.size());

        GrugSpriteSharing.Slots itemSlots =
                new GrugSpriteSharing.Slots(GrugSpriteSlots.Allocator.items(160));
        assertEquals(itemSlots.slotFor("grug:item/gear"), itemSlots.slotFor("grug:item/gear"));
        Set<GrugSpriteSlots.Slot> itemSlotsUsed = new HashSet<>();
        for (String key : itemNeeds.keySet()) itemSlotsUsed.add(itemSlots.slotFor(key));
        assertEquals(itemNeeds.size(), itemSlotsUsed.size());
        assertNotEquals(
                itemSlots.slotFor("grug:item/gear"),
                itemSlots.slotFor(GrugSpriteSharing.ITEM_FALLBACK));
    }

    @Test
    void twoItemsWhoseModelsNameOneTextureShareIt() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/gear_a.json"),
                "{\"parent\": \"item/generated\", \"textures\": {\"layer0\": \"grug:item/gear\"}}");
        // A grug parent contributes the texture, so the chain is followed rather than only the
        // item's own file being read.
        write(
                mods.resolve("testmod/assets/grug/models/item/gear_b.json"),
                "{\"parent\": \"grug:item/base\"}");
        write(
                mods.resolve("testmod/assets/grug/models/item/base.json"),
                "{\"parent\": \"grug:item/icon\", \"textures\": {\"layer0\": \"#icon\"}}");
        write(
                mods.resolve("testmod/assets/grug/models/item/icon.json"),
                "{\"textures\": {\"icon\": \"grug:item/gear\"}}");

        Map<String, GrugSpriteSharing.ItemSprite> sprites =
                GrugSpriteSharing.itemSprites(mods.toFile(), List.of("gear_a", "gear_b", "plain"));

        assertEquals("grug:item/gear", sprites.get("gear_a").key());
        assertEquals("grug:item/gear", sprites.get("gear_b").key());
        assertEquals("assets/grug/textures/item/gear.png", sprites.get("gear_a").path());
        assertEquals(GrugSpriteSharing.ITEM_FALLBACK, sprites.get("plain").key());
        assertNull(sprites.get("plain").path());
    }

    @Test
    void aVanillaParentEndsTheChainAtTheTextureTheModelNames() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/cube.json"),
                "{\"parent\": \"minecraft:item/generated\","
                        + " \"textures\": {\"layer0\": \"grug:item/gear\"}}");

        assertEquals("grug:item/gear", GrugItemTextures.resolve(mods.toFile(), "cube"));
    }

    @Test
    void aChainThatNeverEndsStopsAtTheDepthLimit() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/loop_a.json"),
                "{\"parent\": \"grug:item/loop_b\"}");
        write(
                mods.resolve("testmod/assets/grug/models/item/loop_b.json"),
                "{\"parent\": \"grug:item/loop_a\"}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "loop_a"));
    }

    @Test
    void aParentThatIsNotAStringIsADefect() throws IOException {
        write(mods.resolve("testmod/assets/grug/models/item/bad_parent.json"), "{\"parent\": 3}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "bad_parent"));
        String message = defect();
        assertTrue(message.contains("'parent' that is not a string"), message);
    }

    @Test
    void aParentThatIsAnObjectIsADefect() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/object_parent.json"),
                "{\"parent\": {}}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "object_parent"));
        String message = defect();
        assertTrue(message.contains("'parent' that is not a string"), message);
    }

    @Test
    void aTexturesFieldThatIsNotAnObjectIsADefect() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/bad_textures.json"),
                "{\"textures\": []}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "bad_textures"));
        String message = defect();
        assertTrue(message.contains("'textures' that is not an object"), message);
    }

    @Test
    void aTextureValueThatIsANumberIsADefect() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/number_layer.json"),
                "{\"textures\": {\"layer0\": 3}}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "number_layer"));
        String message = defect();
        assertTrue(message.contains("'layer0' a value that is not a string"), message);
    }

    @Test
    void aTextureValueThatIsAnObjectIsADefect() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/models/item/object_layer.json"),
                "{\"textures\": {\"layer0\": {}}}");

        assertNull(GrugItemTextures.resolve(mods.toFile(), "object_layer"));
        String message = defect();
        assertTrue(message.contains("'layer0' a value that is not a string"), message);
    }

    @Test
    void aModelThatIsNotJsonIsFatal() throws IOException {
        write(mods.resolve("testmod/assets/grug/models/item/broken.json"), "{");

        IllegalStateException error =
                assertThrows(
                        IllegalStateException.class,
                        () -> GrugItemTextures.resolve(mods.toFile(), "broken"));
        assertTrue(error.getMessage().contains("Failed to read the model"), error.getMessage());
    }

    @Test
    void anItemMissingFromTheSpriteMapSharesTheFallback() {
        Map<String, GrugSpriteSharing.ItemSprite> sprites = new HashMap<>();
        Map<String, String> mods = new LinkedHashMap<>();
        mods.put("plain", "a");

        Map<String, List<String>> needs = GrugSpriteSharing.itemSpriteNeeds(mods, sprites);

        assertEquals(List.of("a"), needs.get(GrugSpriteSharing.ITEM_FALLBACK));
    }

    @Test
    void theSlotsHelperAnswersTheFitQuestionTheAllocatorAnswers() {
        GrugSpriteSharing.Slots slots =
                new GrugSpriteSharing.Slots(new GrugSpriteSlots.Allocator(160));
        Map<String, List<String>> needs = new HashMap<>();
        needs.put("grug:block/stone", List.of("a"));

        assertTrue(slots.hasRoomForSprites(1, "block sprite", needs));
    }

    @Test
    void aModelLessItemKeepsTheTextureShipsUnderItsOwnName() throws IOException {
        write(
                mods.resolve("testmod/assets/grug/textures/item/legacy_side.png"),
                "not really a png");

        assertEquals(
                "assets/grug/textures/item/legacy_side.png",
                GrugSpriteSharing.ownTexturePath(mods.toFile(), "item", "legacy"));

        Map<String, GrugSpriteSharing.ItemSprite> sprites =
                GrugSpriteSharing.itemSprites(mods.toFile(), List.of("legacy"));
        assertEquals("item legacy", sprites.get("legacy").key());
        assertNull(sprites.get("legacy").path());
    }

    @Test
    void aModelLessBlockFallsBackOnlyWhenNoTextureShipsUnderItsName() throws IOException {
        write(mods.resolve("testmod/assets/grug/textures/block/plain.png"), "not really a png");

        assertEquals(
                "assets/grug/textures/block/plain.png",
                GrugSpriteSharing.ownTexturePath(mods.toFile(), "block", "plain"));
        assertNull(GrugSpriteSharing.ownTexturePath(mods.toFile(), "block", "missing"));
    }

    @Test
    void aBlockOnTheSharedFallbackIsNotUploadedFromItsOwnName() {
        GrugSpriteSlots.Allocator allocator =
                new GrugSpriteSlots.Allocator(GrugSpriteSlots.FIRST_SLOT);
        GrugSpriteSlots.Slot plain = allocator.next();
        GrugSpriteSlots.Slot own = allocator.next();

        // Two model-less blocks with no texture of their own share one slot, so an upload from
        // either name would paint the other. A block with its own texture has a slot of its own.
        assertTrue(GrugSpriteSharing.isSharedFallback(plain, plain), "the fallback block");
        assertFalse(GrugSpriteSharing.isSharedFallback(own, plain), "a block with its own texture");
        assertFalse(
                GrugSpriteSharing.isSharedFallback(plain, null), "no block needed the fallback");
    }

    @Test
    void anItemOnTheSharedFallbackIsNotUploadedFromItsOwnName() {
        GrugSpriteSlots.Allocator allocator =
                GrugSpriteSlots.Allocator.items(GrugSpriteSlots.FIRST_SLOT);
        GrugSpriteSlots.Slot plain = allocator.next();
        GrugSpriteSlots.Slot own = allocator.next();

        assertTrue(GrugSpriteSharing.isSharedFallback(plain, plain), "the fallback item");
        assertFalse(GrugSpriteSharing.isSharedFallback(own, plain), "an item with its own icon");
        assertFalse(GrugSpriteSharing.isSharedFallback(plain, null), "no item needed the fallback");
    }

    @Test
    void theFallbackKeysNeverLookLikeATextureReference() {
        // A texture reference always carries a namespace, and the by-name keys never do.
        for (String key :
                new String[] {GrugSpriteSharing.BLOCK_FALLBACK, GrugSpriteSharing.ITEM_FALLBACK}) {
            assertTrue(key.indexOf(':') > 0, key);
            assertTrue(key.contains(" "), key);
        }
    }

    @Test
    void onlyABlockWithNothingToDrawWithIsTextureless() throws java.io.IOException {
        File dir = mods.toFile();
        assertTrue(GrugSpriteSharing.isTextureless(dir, "plain", null, false));
        assertFalse(GrugSpriteSharing.isTextureless(dir, "plain", new String[6], false));
        assertFalse(GrugSpriteSharing.isTextureless(dir, "plain", null, true), "custom render");

        ship("textures/block/painted.png");
        assertFalse(GrugSpriteSharing.isTextureless(dir, "painted", null, false));
        // A model of elements resolves to no face textures, and is still a model (#3270).
        ship("models/block/engine.json");
        assertFalse(GrugSpriteSharing.isTextureless(dir, "engine", null, false));
        ship("blockstates/turned.json");
        assertFalse(GrugSpriteSharing.isTextureless(dir, "turned", null, false));
    }

    @Test
    void aModellessBlockTakesItsOwnTheMissingOrTheBlankSlot() throws java.io.IOException {
        File dir = mods.toFile();
        ship("models/block/engine.json");

        assertEquals(
                "block painted", GrugSpriteSharing.modellessBlockKey(dir, "painted", true, false));
        assertEquals(
                GrugSpriteSharing.BLOCK_FALLBACK,
                GrugSpriteSharing.modellessBlockKey(dir, "plain", false, false));
        assertEquals(
                GrugSpriteSharing.BLOCK_BLANK,
                GrugSpriteSharing.modellessBlockKey(dir, "engine", false, false));
        assertEquals(
                GrugSpriteSharing.BLOCK_BLANK,
                GrugSpriteSharing.modellessBlockKey(dir, "drawn", false, true));
    }

    @Test
    void aBlockThatIsNoLongerTexturelessGetsItsOwnIndexBack() {
        assertEquals(40, GrugSpriteSharing.terrainIndex(true, () -> 40, 3));
        assertEquals(
                3,
                GrugSpriteSharing.terrainIndex(
                        false,
                        () -> {
                            throw new AssertionError("nothing registers the missing texture");
                        },
                        3));
    }

    private void ship(String asset) throws java.io.IOException {
        Path file = mods.resolve("m/assets/grug/" + asset);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[0]);
    }
}
