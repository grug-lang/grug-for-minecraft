package net.grug.minecraft.gui;

import net.grug.minecraft.grug.GrugGenerated;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;

public class GrugGuiBuilder {
    public final String texturePath;
    public final List<CraftingGridDef> craftingGrids = new ArrayList<>();
    public final List<CraftingResultDef> craftingResults = new ArrayList<>();
    public final List<SlotDef> slots = new ArrayList<>();
    public final List<ProgressBarDef> progressBars = new ArrayList<>();
    public final List<LiquidGaugeDef> liquidGauges = new ArrayList<>();
    public final List<ImageDef> images = new ArrayList<>();
    public final List<TextDef> texts = new ArrayList<>();

    public int playerInvX, playerInvY, hotbarX, hotbarY;
    public boolean hasPlayerInventory = false;

    public GrugGuiBuilder(String texturePath) {
        this.texturePath = texturePath;
    }

    /**
     * The first block inventory slot used by this GUI that is not in [0, inventorySize), if any.
     *
     * <p>A crafting result is not checked: it is not an inventory slot. The block entity holds it
     * in a dedicated container, so only crafting grids and plain slots name inventory slots.
     */
    public OptionalInt firstSlotOutsideInventory(int inventorySize) {
        for (CraftingGridDef grid : craftingGrids) {
            for (int i = 0; i < 9; i++) {
                if (isOutside(grid.startSlot() + i, inventorySize)) {
                    return OptionalInt.of(grid.startSlot() + i);
                }
            }
        }
        for (SlotDef slot : slots) {
            if (isOutside(slot.slot(), inventorySize)) {
                return OptionalInt.of(slot.slot());
            }
        }
        return OptionalInt.empty();
    }

    private static boolean isOutside(int slot, int inventorySize) {
        return slot < 0 || slot >= inventorySize;
    }

    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class CraftingGridDef {
        private final int startSlot;
        private final int x;
        private final int y;

        public CraftingGridDef(int startSlot, int x, int y) {
            this.startSlot = startSlot;
            this.x = x;
            this.y = y;
        }

        public int startSlot() {
            return startSlot;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CraftingGridDef)) return false;
            CraftingGridDef other = (CraftingGridDef) o;
            return startSlot == other.startSlot && x == other.x && y == other.y;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(startSlot, x, y);
        }

        @Override
        public String toString() {
            return "CraftingGridDef[startSlot=" + startSlot + ", x=" + x + ", y=" + y + "]";
        }
    }

    /**
     * A crafting result position. The result itself is not an inventory slot: the block entity
     * holds it in a dedicated container that the GUI result slot is bound to.
     */
    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class CraftingResultDef {
        private final int x;
        private final int y;

        public CraftingResultDef(int x, int y) {
            this.x = x;
            this.y = y;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CraftingResultDef)) return false;
            CraftingResultDef other = (CraftingResultDef) o;
            return x == other.x && y == other.y;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(x, y);
        }

        @Override
        public String toString() {
            return "CraftingResultDef[x=" + x + ", y=" + y + "]";
        }
    }

    /**
     * One block inventory slot, drawn where the mod puts it.
     *
     * <p>Unlike a crafting grid, a plain slot has no recipe or shift-click meaning of its own: it
     * is how a furnace-like machine shows its fuel or input slot.
     */
    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class SlotDef {
        private final int slot;
        private final int x;
        private final int y;

        public SlotDef(int slot, int x, int y) {
            this.slot = slot;
            this.x = x;
            this.y = y;
        }

        public int slot() {
            return slot;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof SlotDef)) return false;
            SlotDef other = (SlotDef) o;
            return slot == other.slot && x == other.x && y == other.y;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(slot, x, y);
        }

        @Override
        public String toString() {
            return "SlotDef[slot=" + slot + ", x=" + x + ", y=" + y + "]";
        }
    }

    /**
     * A bar whose filled part is read from a saving block entity's number on every frame.
     *
     * <p>The number is the height in pixels of the filled part, counted from the bottom of the bar,
     * and the mod does the scaling: the reference's own draw code multiplies the remaining fuel by
     * a fraction and rounds, and the rounding is the mod's to reproduce. The filled rows come from
     * the bottom of the source rectangle {@code (u, v, width, height)}, so a bar whose texture
     * fills from the bottom needs no second image.
     */
    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class ProgressBarDef {
        private final String savedNumber;
        private final int x;
        private final int y;
        private final int width;
        private final int height;
        private final int u;
        private final int v;

        public ProgressBarDef(
                String savedNumber, int x, int y, int width, int height, int u, int v) {
            this.savedNumber = savedNumber;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.u = u;
            this.v = v;
        }

        public String savedNumber() {
            return savedNumber;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        public int u() {
            return u;
        }

        public int v() {
            return v;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ProgressBarDef)) return false;
            ProgressBarDef other = (ProgressBarDef) o;
            return x == other.x
                    && y == other.y
                    && width == other.width
                    && height == other.height
                    && u == other.u
                    && v == other.v
                    && java.util.Objects.equals(savedNumber, other.savedNumber);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(savedNumber, x, y, width, height, u, v);
        }

        @Override
        public String toString() {
            return "ProgressBarDef[savedNumber="
                    + savedNumber
                    + ", x="
                    + x
                    + ", y="
                    + y
                    + ", width="
                    + width
                    + ", height="
                    + height
                    + ", u="
                    + u
                    + ", v="
                    + v
                    + "]";
        }
    }

    /**
     * A 16-pixel-wide gauge that draws a saved liquid's own still texture from the bottom up.
     *
     * <p>The reference's GuiCombustionEngine does not draw a texture of the mod's: it reads the
     * liquid's still tile out of the game's terrain atlas and tiles it up the gauge in 16-pixel
     * bands, so the gauge shows whichever liquid the machine holds. The number is the height in
     * pixels of the filled part, counted from the bottom, as for a progress bar, and the name is
     * the saved text the block entity keeps the liquid's canonical name under.
     */
    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class LiquidGaugeDef {
        private final String savedNumber;
        private final String savedLiquid;
        private final int x;
        private final int y;
        private final int height;

        public LiquidGaugeDef(String savedNumber, String savedLiquid, int x, int y, int height) {
            this.savedNumber = savedNumber;
            this.savedLiquid = savedLiquid;
            this.x = x;
            this.y = y;
            this.height = height;
        }

        public String savedNumber() {
            return savedNumber;
        }

        public String savedLiquid() {
            return savedLiquid;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int height() {
            return height;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof LiquidGaugeDef)) return false;
            LiquidGaugeDef other = (LiquidGaugeDef) o;
            return x == other.x
                    && y == other.y
                    && height == other.height
                    && java.util.Objects.equals(savedNumber, other.savedNumber)
                    && java.util.Objects.equals(savedLiquid, other.savedLiquid);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(savedNumber, savedLiquid, x, y, height);
        }

        @Override
        public String toString() {
            return "LiquidGaugeDef[savedNumber="
                    + savedNumber
                    + ", savedLiquid="
                    + savedLiquid
                    + ", x="
                    + x
                    + ", y="
                    + y
                    + ", height="
                    + height
                    + "]";
        }
    }

    /**
     * A still image from the GUI's own background texture, drawn at a GUI position.
     *
     * <p>The reference's screens use the panel texture for their static art as well as their
     * background, such as the tick marks a combustion engine's gauge scale draws over the liquid,
     * and this is that rectangle. Images are drawn after the progress bars and the liquid gauges,
     * so an image can sit over what they drew.
     */
    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class ImageDef {
        private final int x;
        private final int y;
        private final int u;
        private final int v;
        private final int width;
        private final int height;

        public ImageDef(int x, int y, int u, int v, int width, int height) {
            this.x = x;
            this.y = y;
            this.u = u;
            this.v = v;
            this.width = width;
            this.height = height;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int u() {
            return u;
        }

        public int v() {
            return v;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof ImageDef)) return false;
            ImageDef other = (ImageDef) o;
            return x == other.x
                    && y == other.y
                    && u == other.u
                    && v == other.v
                    && width == other.width
                    && height == other.height;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(x, y, u, v, width, height);
        }

        @Override
        public String toString() {
            return "ImageDef[x="
                    + x
                    + ", y="
                    + y
                    + ", u="
                    + u
                    + ", v="
                    + v
                    + ", width="
                    + width
                    + ", height="
                    + height
                    + "]";
        }
    }

    @GrugGenerated(
            "record-equivalent: JaCoCo filtered the generated members of the record this replaced")
    public static final class TextDef {
        private final String text;
        private final int x;
        private final int y;
        private final int color;

        public TextDef(String text, int x, int y, int color) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
        }

        public String text() {
            return text;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int color() {
            return color;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof TextDef)) return false;
            TextDef other = (TextDef) o;
            return x == other.x
                    && y == other.y
                    && color == other.color
                    && java.util.Objects.equals(text, other.text);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(text, x, y, color);
        }

        @Override
        public String toString() {
            return "TextDef[text=" + text + ", x=" + x + ", y=" + y + ", color=" + color + "]";
        }
    }
}
