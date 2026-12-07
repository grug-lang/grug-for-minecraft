package net.grug.minecraft.forge125;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.ItemStack;
import net.minecraft.src.ShapedRecipes;
import net.minecraft.src.ShapelessRecipes;

import java.lang.reflect.Field;
import java.util.List;

/**
 * Reads the grid 1.2.5's two crafting recipe classes keep private (#867).
 *
 * <p>1.2.5 has no access widener or Mixin and its recipe classes answer only their output size and
 * whether a grid matches, so the recipe screen's crafting layout has no public route to the width,
 * the height or the cells themselves. Reflection is the one way in, as {@code GrugGuiAccess} reads
 * {@code GuiContainer}'s protected rectangle.
 *
 * <p>The runtime jar is launched reobfuscated, so the MCP name is not there; a development run that
 * kept the names resolves the first one. The pairs are the pinned snapshot's own {@code
 * client.srg}, which names the fields this class needs: {@code ShapedRecipes.field_21138_b} is the
 * width, {@code field_21142_c} its height and {@code field_21141_d} its cells, and {@code
 * ShapelessRecipes.field_21143_b} its ingredient list.
 */
final class Grug125RecipeAccess {

    private static final Field WIDTH = field(ShapedRecipes.class, "recipeWidth", "b");
    private static final Field HEIGHT = field(ShapedRecipes.class, "recipeHeight", "c");
    private static final Field CELLS = field(ShapedRecipes.class, "recipeItems", "d");
    private static final Field SHAPELESS_CELLS = field(ShapelessRecipes.class, "recipeItems", "b");

    @GrugGenerated("utility class: never instantiated")
    private Grug125RecipeAccess() {}

    private static Field field(Class<?> owner, String mcpName, String obfuscatedName) {
        try {
            Field found;
            try {
                found = owner.getDeclaredField(mcpName);
            } catch (NoSuchFieldException missing) {
                found = owner.getDeclaredField(obfuscatedName);
            }
            found.setAccessible(true);
            return found;
        } catch (NoSuchFieldException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static int width(ShapedRecipes recipe) {
        return readInt(WIDTH, recipe);
    }

    static int height(ShapedRecipes recipe) {
        return readInt(HEIGHT, recipe);
    }

    static ItemStack[] ingredients(ShapedRecipes recipe) {
        try {
            return (ItemStack[]) CELLS.get(recipe);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    static List<ItemStack> shapelessIngredients(ShapelessRecipes recipe) {
        try {
            return (List<ItemStack>) SHAPELESS_CELLS.get(recipe);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int readInt(Field field, ShapedRecipes recipe) {
        try {
            return field.getInt(recipe);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
