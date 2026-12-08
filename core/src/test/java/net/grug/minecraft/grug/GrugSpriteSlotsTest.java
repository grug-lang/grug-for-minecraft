package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

class GrugSpriteSlotsTest {

    /**
     * Forgets the shortage a test recorded, and drains the fatal an exhausted allocator provoked.
     * {@code Grug.fatal} remembers the first error per thread and rethrows it at the next native
     * call boundary, so leaving one set would fail the next test on this JVM that drives an export
     * function, for a reason unrelated to that test.
     */
    @AfterEach
    void clearShortageAndDrainPendingFatal() {
        GrugIdShortage.clear();
        try {
            GrugErrors.throwPendingFatal();
        } catch (IllegalStateException expected) {
            // The fatal the test provoked, cleared so it cannot outlive the test.
        }
    }

    @Test
    void theAllocatorHandsOutEverySlotOnceUpToTheLastOfASheet() {
        GrugSpriteSlots.Allocator allocator = new GrugSpriteSlots.Allocator(160);
        java.util.Set<GrugSpriteSlots.Slot> seen = new java.util.HashSet<>();
        int previous = 159;
        for (int block = 0; block < 72; block++) {
            GrugSpriteSlots.Slot slot = allocator.next();
            assertEquals(0, slot.sheet(), "block " + block + " left the first sheet");
            assertTrue(slot.index() > previous, "block " + block + " got " + slot.index());
            assertTrue(seen.add(slot), "block " + block + " repeated " + slot);
            previous = slot.index();
        }
        // No slot is skipped, so 72 slots from 160 end at 231.
        assertEquals(231, previous);
    }

    @Test
    void aPackWithMoreTexturesThanOneSheetHoldsSpillsToTheSecondInsteadOfFailing() {
        // The 16 by 16 grid has 256 slots and the sheet hands out 160 to 255, so it holds 96
        // sprites. The 97th distinct texture goes to the first slot of the second sheet.
        GrugSpriteSlots.Allocator allocator = new GrugSpriteSlots.Allocator(160);
        assertEquals(96 * GrugSpriteSlots.MAX_SHEETS, allocator.remaining());

        GrugSpriteSlots.Slot lastOfFirst = null;
        for (int texture = 0; texture < 96; texture++) {
            GrugSpriteSlots.Slot slot = allocator.next();
            assertEquals(0, slot.sheet(), "texture " + texture);
            lastOfFirst = slot;
        }
        assertEquals(255, lastOfFirst.index(), "the last usable slot of the first sheet");

        GrugSpriteSlots.Slot spilled = allocator.next();
        assertEquals(1, spilled.sheet(), "the 97th texture leaves the first sheet");
        assertEquals(160, spilled.index(), "the second sheet starts where the first did");

        Map<String, String> mods = new LinkedHashMap<>();
        Map<String, List<String>> needs = new LinkedHashMap<>();
        for (int texture = 0; texture < 97; texture++) {
            String key = "grug:block/texture" + texture;
            mods.put(key, "coverage");
            needs.put(key, List.of("coverage"));
        }

        GrugSpriteSlots.Allocator counted = new GrugSpriteSlots.Allocator(160);
        assertTrue(counted.hasRoomForSprites(needs.size(), "block sprite", needs));
        assertTrue(GrugIdShortage.all().isEmpty(), "97 textures must not record a shortage");
    }

    @Test
    void aSyntheticPackOfMoreTexturesThanOneSheetHoldsRegistersOnTwoSheets() {
        // What a loader does for a pack: ask the sharing wrapper for one slot per distinct texture
        // after the registration gate has said the pack fits. 97 distinct block textures are 97
        // slots, and the last one is the first of the second sheet rather than a refusal (#3035).
        GrugSpriteSlots.Allocator allocator = new GrugSpriteSlots.Allocator(160);
        GrugSpriteSharing.Slots slots = new GrugSpriteSharing.Slots(allocator);

        Map<String, List<String>> needs = new LinkedHashMap<>();
        for (int texture = 0; texture < 97; texture++) {
            needs.put("grug:coverage/block/texture" + texture, List.of("coverage"));
        }
        assertTrue(allocator.hasRoomForSprites(needs.size(), "block sprite", needs));
        assertTrue(GrugIdShortage.all().isEmpty());

        for (int texture = 0; texture < 96; texture++) {
            assertEquals(
                    0,
                    slots.slotFor("grug:coverage/block/texture" + texture).sheet(),
                    "texture " + texture);
        }
        GrugSpriteSlots.Slot spilled = slots.slotFor("grug:coverage/block/texture96");
        assertEquals(1, spilled.sheet(), "the 97th texture is drawn from the second sheet");
        assertEquals(160, spilled.index());

        // A second block naming the same texture takes the slot that texture already has.
        assertEquals(spilled, slots.slotFor("grug:coverage/block/texture96"));
        assertEquals(1, slots.slotFor("grug:coverage/block/texture96").sheet());
    }

    @Test
    void theAllocatorRefusesOnlyWhenEverySheetUpToTheCapIsFull() {
        GrugSpriteSlots.Allocator allocator = new GrugSpriteSlots.Allocator(160);
        GrugSpriteSlots.Slot last = null;
        for (int sprite = 0; sprite < 96 * GrugSpriteSlots.MAX_SHEETS; sprite++) {
            last = allocator.next();
        }
        assertEquals(GrugSpriteSlots.MAX_SHEETS - 1, last.sheet(), "the last sheet of the cap");
        assertEquals(255, last.index(), "the last usable slot of a sheet");
        assertEquals(0, allocator.remaining());

        IllegalStateException full = assertThrows(IllegalStateException.class, allocator::next);
        assertTrue(full.getMessage().contains("grug block sheets"), full.getMessage());
        assertTrue(full.getMessage().contains("160"), full.getMessage());
    }

    @Test
    void anExactFitIsRoomAndLeavesNoShortage() {
        GrugSpriteSlots.Allocator blocks = new GrugSpriteSlots.Allocator(160);
        Map<String, String> needs = new LinkedHashMap<>();
        for (int texture = 0; texture < blocks.remaining(); texture++) {
            needs.put("grug:block/texture" + texture, "coverage");
        }

        assertTrue(blocks.hasRoomFor(needs.size(), "block sprite", needs));
        assertTrue(GrugIdShortage.all().isEmpty());
    }

    @Test
    void spritesTwoModsShareAreCountedOnceAndFitTogether() {
        GrugSpriteSlots.Allocator blocks = new GrugSpriteSlots.Allocator(160);
        Map<String, List<String>> needs = new LinkedHashMap<>();
        for (int texture = 0; texture < blocks.remaining(); texture++) {
            needs.put("grug:block/texture" + texture, List.of("a", "b"));
        }

        assertTrue(blocks.hasRoomForSprites(needs.size(), "block sprite", needs));
        assertTrue(GrugIdShortage.all().isEmpty());
    }

    @Test
    void oneSlotOverTheLastSheetRecordsTheShortageAndWhatEachModNeeds() {
        GrugSpriteSlots.Allocator items = GrugSpriteSlots.Allocator.items(160);
        Map<String, String> needs = new LinkedHashMap<>();
        for (int item = 0; item < 300; item++) needs.put("a" + item, "a");
        for (int item = 0; item < 300; item++) needs.put("b" + item, "b");
        for (int item = 0; item < 168; item++) needs.put("c" + item, "c");
        // 300 + 300 + 168 is 768, the eight item sheets the cap allows, and one more is 769.
        needs.put("shared", "a");
        assertEquals(769, needs.size());

        assertFalse(items.hasRoomFor(needs.size(), "item sprite", needs));

        assertEquals(1, GrugIdShortage.all().size());
        GrugIdShortage shortage = GrugIdShortage.all().get(0);
        assertEquals("item sprite", shortage.kind());
        assertEquals(769, shortage.needed());
        assertEquals(96 * GrugSpriteSlots.MAX_SHEETS, shortage.free());
        assertEquals(1, shortage.missing());
        assertEquals(301, shortage.needs("a")); // 300, and the shared entry's slot counts once
        assertEquals(300, shortage.needs("b"));
        assertEquals(168, shortage.needs("c"));
    }

    @Test
    void aSlotNamesItsSheetAndIndexAndComparesByBoth() {
        GrugSpriteSlots.Slot slot = new GrugSpriteSlots.Allocator(160).next();

        assertEquals("sheet 0 slot 160", slot.toString());
        assertEquals(new GrugSpriteSlots.Slot(0, 160), slot);
        assertEquals(new GrugSpriteSlots.Slot(0, 160).hashCode(), slot.hashCode());
        assertFalse(slot.equals(new GrugSpriteSlots.Slot(1, 160)), "another sheet is another slot");
        assertFalse(slot.equals(new GrugSpriteSlots.Slot(0, 161)), "another tile is another slot");
        assertFalse(slot.equals("sheet 0 slot 160"), "a slot is not its own name");
    }

    @Test
    void theItemAllocatorSpillsToASecondSheetAndKeepsItsOwnGrid() {
        // gui/items.png is a 16 by 16 grid too, and the game repaints none of the slots grug
        // starts after, so every one from 160 to 255 is usable on each sheet.
        GrugSpriteSlots.Allocator allocator = GrugSpriteSlots.Allocator.items(160);
        assertEquals(96 * GrugSpriteSlots.MAX_SHEETS, allocator.remaining());
        for (int item = 0; item < 96; item++) {
            GrugSpriteSlots.Slot slot = allocator.next();
            assertEquals(0, slot.sheet(), "item " + item);
            assertEquals(160 + item, slot.index(), "item " + item);
        }
        GrugSpriteSlots.Slot spilled = allocator.next();
        assertEquals(1, spilled.sheet(), "the 97th icon leaves the first sheet");
        assertEquals(160, spilled.index());
    }
}
