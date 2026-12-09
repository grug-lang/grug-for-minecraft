package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The rectangles of the game's own container screens that open the recipe screen, and the reference
 * recipe types each asks for (#867).
 *
 * <p>The reference's {@code VanillaPlugin.registerGuiHandlers} registers one click area per vanilla
 * container screen, in the screen's GUI-relative coordinates, and a press inside one opens the
 * recipe screen on the recipe types it names: the crafting table's and the inventory's 2 by 2
 * grid's arrow open crafting, a furnace's arrow opens smelting and fueling, a smoker's smoking and
 * fueling, a blast furnace's blasting and fueling, and the brewing stand, anvil and smithing table
 * open their own category. The numbers are the reference's, copied from {@code addRecipeClickArea}
 * so a port cannot drift from the screen it draws on.
 *
 * <p>Only the screen's own class decides whether an area applies, so a loader names the kind of the
 * screen it is drawing and this table does the rest. That keeps the containment rule, the one thing
 * that decides whether a press opens the screen, a pure function a unit test measures without a
 * game. A loader whose version has no screen of a kind simply never answers that kind.
 */
public final class GrugClickAreas {

    /** One click area: its GUI-relative rectangle and the reference recipe types it opens. */
    public static final class Area {
        private final int x;
        private final int y;
        private final int width;
        private final int height;
        private final String types;

        Area(int x, int y, int width, int height, String types) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.types = types;
        }

        /**
         * Whether a GUI-relative point is inside the area: the reference's {@code
         * MathUtil.contains}, which includes the left and top edges and excludes the right and
         * bottom ones, the same rule a slot's hover uses.
         */
        boolean contains(double x, double y) {
            return x >= this.x
                    && y >= this.y
                    && x < this.x + this.width
                    && y < this.y + this.height;
        }
    }

    private static final Map<String, List<Area>> AREAS = areas();

    @net.grug.minecraft.grug.GrugGenerated("utility class: never instantiated")
    private GrugClickAreas() {}

    private static Map<String, List<Area>> areas() {
        Map<String, List<Area>> areas = new LinkedHashMap<>();

        // CraftingScreen: the arrow between the 3 by 3 grid and its result.
        areas.put("crafting", one(88, 32, 28, 23, "crafting"));
        // InventoryScreen: the arrow of the player's own 2 by 2 grid.
        areas.put("inventory", one(137, 29, 10, 13, "crafting"));
        // BrewingStandScreen: the column between the bottles and the stand.
        areas.put("brewing_stand", one(97, 16, 14, 30, "brewing"));
        // The three furnaces: the arrow, which opens both the cooking type and fueling.
        areas.put("furnace", one(78, 32, 28, 23, "smelting,fuel"));
        areas.put("smoker", one(78, 32, 28, 23, "smoking,fuel"));
        areas.put("blast_furnace", one(78, 32, 28, 23, "blasting,fuel"));
        // AnvilScreen and SmithingScreen: the arrow between the inputs and the result.
        areas.put("anvil", one(102, 48, 22, 15, "anvil"));
        areas.put("smithing", one(68, 49, 22, 15, "smithing"));
        return Collections.unmodifiableMap(areas);
    }

    private static List<Area> one(int x, int y, int width, int height, String types) {
        List<Area> areas = new ArrayList<>(1);
        areas.add(new Area(x, y, width, height, types));
        return Collections.unmodifiableList(areas);
    }

    /**
     * The reference recipe types a press at a GUI-relative point asks for, comma separated, or the
     * empty string when no click area of the screen holds the point. A screen kind this table does
     * not name, or no screen at all, has no click area.
     */
    public static String recipeTypesAt(String screenKind, double x, double y) {
        if (screenKind == null || !isPosition(x, y)) {
            return "";
        }
        List<Area> screenAreas = AREAS.get(screenKind);
        if (screenAreas == null) {
            return "";
        }
        for (Area area : screenAreas) {
            if (area.contains(x, y)) {
                return area.types;
            }
        }
        return "";
    }

    /**
     * Whether a point is a finite number the table can compare: a click's coordinates come from the
     * pointer and the screen's own layout, so a value a loader could not compute is reported rather
     * than compared as if it were a position.
     */
    public static boolean isPosition(double x, double y) {
        return Double.isFinite(x) && Double.isFinite(y);
    }

    /** Every screen kind the table names, for the loaders and the tests that map their screens. */
    public static List<String> screenKinds() {
        return Collections.unmodifiableList(new ArrayList<>(AREAS.keySet()));
    }
}
