package net.grug.minecraft.grug;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which sprite slot of which grug sheet a loader may hand to a grug block or item on Alpha and
 * Beta.
 *
 * <p>Alpha and Beta draw every block from one 16 by 16 atlas, {@code terrain.png}, and every item
 * from {@code gui/items.png}, and neither game can add a texture to an atlas after it is stitched.
 * The slots grug used to write from 160 are not free: tile 160 is lapis ore and tile 176 is
 * sandstone's top face, so a pack painted vanilla blocks with its own sprites wherever it landed
 * (#3035). Grug therefore owns sheets of its own, laid out exactly like {@code terrain.png} and
 * uploaded beside it, and the game's atlases are never written. A block face or an item icon names
 * the sheet it lives on, and the renderer binds that sheet for the face or icon it draws.
 *
 * <p>Each sheet is 256 tiles of 16 by 16, so slots 160 to 255 are usable, 96 per sheet. The game
 * repaints some slots of {@code terrain.png} every frame with an animated texture, but it does that
 * through the game's own atlas and never through a grug sheet, so no slot has to be skipped here
 * and a sheet holds 96 sprites whatever the game animates.
 *
 * <p>When a sheet is full the allocator spills to the next one, so a pack with more distinct
 * textures than one sheet holds still registers rather than failing (#3035). A cap keeps the
 * graceful refusal #1858 records for a pack that is genuinely too large, and a loader counts what a
 * pack needs first so an over-large pack reaches its title screen with a recorded shortage instead
 * of a refusal halfway through registration.
 */
public final class GrugSpriteSlots {

    /** The last slot of the 16 by 16 grid a grug sheet is laid out as. */
    public static final int LAST_SLOT = 255;

    /** The first slot a grug sheet hands out, above the vanilla tiles grug never writes. */
    public static final int FIRST_SLOT = 160;

    /**
     * How many sheets a kind may spill onto before the allocator refuses.
     *
     * <p>Eight sheets hold 768 sprites of either kind, far more than any pack this repository
     * ships, so a pack that reaches the cap is genuinely over-large and the recorded shortage is
     * the right answer (#1858). The cap also keeps a bug that allocates in a loop from creating
     * sheets forever.
     */
    public static final int MAX_SHEETS = 8;

    @GrugGenerated("utility class: never instantiated")
    private GrugSpriteSlots() {}

    /** One slot of one grug sheet: the sheet a renderer binds, and the tile index within it. */
    public static final class Slot {
        private final int sheet;
        private final int index;

        Slot(int sheet, int index) {
            this.sheet = sheet;
            this.index = index;
        }

        /** Which grug sheet the sprite lives on, counted from 0. */
        public int sheet() {
            return sheet;
        }

        /** The tile index within the sheet, which the renderer's atlas arithmetic reads. */
        public int index() {
            return index;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Slot)) return false;
            Slot slot = (Slot) other;
            return sheet == slot.sheet && index == slot.index;
        }

        @Override
        public int hashCode() {
            return sheet * 256 + index;
        }

        @Override
        public String toString() {
            return "sheet " + sheet + " slot " + index;
        }
    }

    /**
     * Hands out one (sheet, index) pair after another and spills to the next sheet when one is
     * full, so a loader keeps no counter of its own to get wrong.
     */
    public static final class Allocator {
        private final String kind;
        private final int first;
        private int sheet;
        private int cursor;

        /** An allocator for a block sheet. */
        public Allocator(int first) {
            this("block sheet", first);
        }

        private Allocator(String kind, int first) {
            this.kind = kind;
            this.first = first;
            this.sheet = 0;
            this.cursor = first;
        }

        /** An allocator for an item sheet. */
        public static Allocator items(int first) {
            return new Allocator("item sheet", first);
        }

        /** The next usable slot, or a refusal once every sheet up to the cap is full. */
        public Slot next() {
            while (sheet < MAX_SHEETS) {
                if (cursor <= LAST_SLOT) {
                    return new Slot(sheet, cursor++);
                }
                sheet++;
                cursor = first;
            }
            throw Grug.fatal(
                    "No slot is left on any of the "
                            + MAX_SHEETS
                            + " grug "
                            + kind
                            + "s for a grug sprite: every slot from "
                            + first
                            + " on is taken.");
        }

        /** How many usable slots the allocator has not handed out yet, on every sheet left. */
        public int remaining() {
            int remaining = slotsFrom(cursor);
            for (int later = sheet + 1; later < MAX_SHEETS; later++) {
                remaining += slotsFrom(first);
            }
            return remaining;
        }

        /** How many usable slots one sheet holds from {@code from} to its last slot. */
        private int slotsFrom(int from) {
            return from > LAST_SLOT ? 0 : LAST_SLOT - from + 1;
        }

        /**
         * Whether the mods' sprites fit in the slots left on every sheet. When they do not, the
         * shortage is recorded for the mod manager's screen (see {@link GrugIdShortage}) and the
         * loader writes no sprite of this kind.
         *
         * <p>Run before the first slot is taken, so the screen shows what all the mods need rather
         * than where the sheets happened to run out, and so no block is registered with no sprite
         * to draw. {@link #next()} keeps refusing a caller that ignores this and allocates anyway.
         * A key two mods share is one slot but is recorded for both, so the screen does not free it
         * while either mod still needs it (#1921).
         *
         * @param needed how many slots the mods need together
         * @param kind what the slots hold, such as "block sprite", which the screen shows
         * @param modsByKey the mods of each thing that takes a slot, keyed by what the slot is for:
         *     two blocks that name the same texture take one slot, so it is counted once
         */
        public boolean hasRoomForSprites(
                int needed, String kind, Map<String, ? extends Collection<String>> modsByKey) {
            if (needed <= remaining()) return true;

            GrugIdShortage.recordSlots(kind, needed, remaining(), modsByKey);
            return false;
        }

        /**
         * Whether each thing that takes a slot, one mod to a name, fits in the slots left. See
         * {@link #hasRoomForSprites}, which a texture two mods share needs.
         *
         * @param needed how many slots the mods need together
         * @param kind what the slots hold, such as "item sprite", which the screen shows
         * @param modByKey the mod of each thing that takes a slot, keyed by what the slot is for
         */
        public boolean hasRoomFor(int needed, String kind, Map<String, String> modByKey) {
            if (needed <= remaining()) return true;

            Map<String, List<String>> modsByKey = new HashMap<>();
            for (Map.Entry<String, String> key : modByKey.entrySet()) {
                modsByKey.put(key.getKey(), Collections.singletonList(key.getValue()));
            }
            return hasRoomForSprites(needed, kind, modsByKey);
        }
    }
}
