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
 * <p>Each sheet is 256 tiles of 16 by 16, so slots 160 to 255 are usable. The game repaints a few
 * slots of {@code terrain.png} every frame with an animated texture (water, lava and their flowing
 * frames), and those ten slots are skipped on every sheet so a grug sprite never has to be
 * re-uploaded to stay the animated tile: a block's texture on tile 205 would be painted over by
 * water on the game's own sheet, and a sheet laid out the same way keeps that arithmetic simple. A
 * block sheet therefore holds 86 sprites and an item sheet 96, because nothing animates the item
 * grid.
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
     * <p>Eight sheets hold 688 block sprites or 768 item icons, far more than any pack this
     * repository ships, so a pack that reaches the cap is genuinely over-large and the recorded
     * shortage is the right answer (#1858). The cap also keeps a bug that allocates in a loop from
     * creating sheets forever.
     */
    public static final int MAX_SHEETS = 8;

    @GrugGenerated("utility class: never instantiated")
    private GrugSpriteSlots() {}

    /** Whether the game animates this terrain.png slot, which a grug sprite must not use. */
    public static boolean isAnimated(int slot) {
        // The flowing frames are replicated over a 2x2 block of tiles: 206 covers 206, 207, 222
        // and 223, and 238 covers 238, 239, 254 and 255.
        switch (slot) {
            case 205:
            case 206:
            case 207:
            case 222:
            case 223:
            case 237:
            case 238:
            case 239:
            case 254:
            case 255:
                return true;
            default:
                return false;
        }
    }

    /** The first slot at or after {@code slot} that the game does not animate. */
    public static int firstUsable(int slot) {
        int result = slot;
        while (isAnimated(result)) {
            result++;
        }
        return result;
    }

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
     * Hands out one (sheet, index) pair after another, skipping the slots the game repaints in
     * place and spilling to the next sheet when one is full, so a loader keeps no counter of its
     * own to get wrong.
     */
    public static final class Allocator {
        private final String kind;
        private final int first;
        private final boolean skipsAnimated;
        private int sheet;
        private int cursor;

        /** An allocator for a block sheet, which skips the slots the game animates. */
        public Allocator(int first) {
            this("block sheet", first, true);
        }

        private Allocator(String kind, int first, boolean skipsAnimated) {
            this.kind = kind;
            this.first = first;
            this.skipsAnimated = skipsAnimated;
            this.sheet = 0;
            this.cursor = first;
        }

        /**
         * An allocator for an item sheet, whose slots the game never repaints, so every one of them
         * is usable.
         */
        public static Allocator items(int first) {
            return new Allocator("item sheet", first, false);
        }

        /** The next usable slot, or a refusal once every sheet up to the cap is full. */
        public Slot next() {
            while (sheet < MAX_SHEETS) {
                while (cursor <= LAST_SLOT) {
                    int index = cursor++;
                    if (!skipsAnimated || !isAnimated(index)) {
                        return new Slot(sheet, index);
                    }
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
                            + " on is taken"
                            + (skipsAnimated ? " or animated by the game" : "")
                            + ".");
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
            int slots = 0;
            for (int index = from; index <= LAST_SLOT; index++) {
                if (!skipsAnimated || !isAnimated(index)) slots++;
            }
            return slots;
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
