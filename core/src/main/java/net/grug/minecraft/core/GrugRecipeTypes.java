package net.grug.minecraft.core;

/**
 * The reference recipe type a category of the port's recipe book stands for (#867).
 *
 * <p>The reference names a recipe type with the game's own registry name, such as {@code smelting},
 * and its click areas and transfer handlers talk in those names rather than in the port's layout
 * kinds. The port's kinds are fewer than the reference's types: one {@code cooking} kind draws
 * smelting, smoking and blasting, and its title's language key is what says which one it is. This
 * class is that translation, written once so the click areas, the catalysts and the transfer
 * handlers cannot drift from the tabs.
 *
 * <p>A kind the port does not draw a recipe for answers the empty string, which no reference type
 * is, so a caller that asks about the internal information category never matches a press or a
 * handler. The names are the reference's own, copied from {@code RecipeTypes}.
 */
public final class GrugRecipeTypes {

    public static final String CRAFTING = "crafting";
    public static final String STONECUTTING = "stonecutting";
    public static final String SMELTING = "smelting";
    public static final String SMOKING = "smoking";
    public static final String BLASTING = "blasting";
    public static final String CAMPFIRE_COOKING = "campfire_cooking";
    public static final String FUEL = "fuel";
    public static final String BREWING = "brewing";
    public static final String ANVIL = "anvil";
    public static final String SMITHING = "smithing";
    public static final String COMPOSTING = "composting";
    public static final String INFORMATION = "information";

    @net.grug.minecraft.grug.GrugGenerated("utility class: never instantiated")
    private GrugRecipeTypes() {}

    /**
     * The reference type a category's kind and title name, or the empty string when the port draws
     * no reference recipe for it. A {@code cooking} category is told apart by its title, because
     * the reference gives smelting, smoking and blasting the same layout.
     */
    public static String reference(String kind, String name) {
        if ("crafting".equals(kind)) {
            return CRAFTING;
        }
        if ("stonecutting".equals(kind)) {
            return STONECUTTING;
        }
        if ("cooking".equals(kind)) {
            if ("gui.jei.category.smoking".equals(name)) {
                return SMOKING;
            }
            if ("gui.jei.category.blasting".equals(name)) {
                return BLASTING;
            }
            return SMELTING;
        }
        if ("campfire".equals(kind)) {
            return CAMPFIRE_COOKING;
        }
        if ("fuel".equals(kind)) {
            return FUEL;
        }
        if ("brewing".equals(kind)) {
            return BREWING;
        }
        if ("anvil".equals(kind)) {
            return ANVIL;
        }
        if ("smithing".equals(kind)) {
            return SMITHING;
        }
        if ("composting".equals(kind)) {
            return COMPOSTING;
        }
        if ("information".equals(kind)) {
            return INFORMATION;
        }
        return "";
    }

    /**
     * Whether {@code type} names a reference recipe type a transfer handler can be registered for,
     * which is every one the reference registers {@code addRecipeTransferHandler} for.
     */
    public static boolean isTransferable(String type) {
        return CRAFTING.equals(type)
                || SMELTING.equals(type)
                || SMOKING.equals(type)
                || BLASTING.equals(type)
                || BREWING.equals(type)
                || ANVIL.equals(type)
                || SMITHING.equals(type)
                || FUEL.equals(type);
    }
}
