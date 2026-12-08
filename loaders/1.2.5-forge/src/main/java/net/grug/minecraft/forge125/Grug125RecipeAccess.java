package net.grug.minecraft.forge125;

import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.ItemStack;
import net.minecraft.src.ShapedRecipes;
import net.minecraft.src.ShapelessRecipes;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;

/**
 * Reads the grid 1.2.5's two crafting recipe classes keep private (#867).
 *
 * <p>1.2.5 has no access widener or Mixin and its recipe classes answer only their output size and
 * whether a grid matches, so the recipe screen's crafting layout has no public route to the width,
 * the height or the cells themselves. Reflection is the one way in, as {@code GrugGuiAccess} reads
 * {@code GuiContainer}'s protected rectangle.
 *
 * <p>The game always runs the reobfuscated jar ({@code prepareRunDir} stages it), so a field has
 * the name the pinned snapshot's own {@code client.srg} gives it, not its MCP name: {@code
 * ShapedRecipes.b} is the width, {@code c} its height and {@code d} its cells, and {@code
 * ShapelessRecipes.b} its ingredient list. The development names are not in that jar and are not
 * read.
 *
 * <p>The fields live in a holder class so a unit test can drive {@link #field} and the two readers
 * against a fixture without the game classes, which only a run has.
 */
final class Grug125RecipeAccess {

    private Grug125RecipeAccess() {}

    /** The game's fields, resolved the first time a recipe asks for one. */
    private static final class Fields {
        static final Field WIDTH = field(ShapedRecipes.class, "b");
        static final Field HEIGHT = field(ShapedRecipes.class, "c");
        static final Field CELLS = field(ShapedRecipes.class, "d");
        static final Field SHAPELESS_CELLS = field(ShapelessRecipes.class, "b");

        private Fields() {}
    }

    static Field field(Class<?> owner, String name) {
        Field found =
                Arrays.stream(owner.getDeclaredFields())
                        .filter(candidate -> candidate.getName().equals(name))
                        .findFirst()
                        .get();
        found.setAccessible(true);
        return found;
    }

    static int width(ShapedRecipes recipe) {
        return readInt(Fields.WIDTH, recipe);
    }

    static int height(ShapedRecipes recipe) {
        return readInt(Fields.HEIGHT, recipe);
    }

    static ItemStack[] ingredients(ShapedRecipes recipe) {
        return (ItemStack[]) read(Fields.CELLS, recipe);
    }

    @SuppressWarnings("unchecked")
    static List<ItemStack> shapelessIngredients(ShapelessRecipes recipe) {
        return (List<ItemStack>) read(Fields.SHAPELESS_CELLS, recipe);
    }

    static int readInt(Field field, Object recipe) {
        return ((Number) read(field, recipe)).intValue();
    }

    static Object read(Field field, Object recipe) {
        return get(field, recipe);
    }

    /** The read itself. {@link #field} makes the field accessible, so it cannot be refused. */
    @GrugGenerated("the field is made accessible before it is read, so a read cannot be refused")
    private static Object get(Field field, Object recipe) {
        try {
            return field.get(recipe);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
