package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.minecraft.src.CraftingManager;
import net.minecraft.src.FurnaceRecipes;
import net.minecraft.src.IRecipe;
import net.minecraft.src.Item;
import net.minecraft.src.ItemStack;
import net.minecraft.src.ShapedRecipes;
import net.minecraft.src.ShapelessRecipes;
import net.minecraft.src.TileEntityFurnace;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The recipe index the JEI port's recipe screen draws on 1.2.5 (#867): the crafting table, the
 * furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>1.2.5 has no recipe registry and no JSON recipes: the game keeps one list of {@code IRecipe}s
 * in {@code CraftingManager}, one map in {@code FurnaceRecipes} and the furnace's burn table in
 * {@code TileEntityFurnace}. Every recipe is turned into the slot lists and numbers the screen asks
 * for once, when the index is built, so a slot answers without asking the game again.
 *
 * <p>A recipe's ingredients are read through {@link Grug125RecipeAccess}, because the two recipe
 * classes keep their grid private and this version has no access widener or Mixin.
 */
final class Grug125RecipeIndex {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    private Grug125RecipeIndex() {}

    @SuppressWarnings("unchecked")
    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        List<IRecipe> recipes = (List<IRecipe>) CraftingManager.getInstance().getRecipeList();
        for (IRecipe recipe : recipes) {
            addCrafting(builder, recipe);
        }

        builder.category("cooking", "gui.jei.category.smelting");
        for (Map.Entry<Integer, ItemStack> entry :
                ((Map<Integer, ItemStack>) FurnaceRecipes.smelting().getSmeltingList())
                        .entrySet()) {
            int id = entry.getKey();
            ItemStack result = entry.getValue();
            if (id < 0 || id >= Item.itemsList.length || result == null) {
                continue;
            }
            Item input = Item.itemsList[id];
            Item output = result.getItem();
            if (input == null || output == null) {
                continue;
            }
            builder.cooking(input, output, result.stackSize, COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        for (int id = 1; id < Item.itemsList.length; id++) {
            Item item = Item.itemsList[id];
            if (item == null) {
                continue;
            }
            int burnTime = TileEntityFurnace.getItemBurnTime(new ItemStack(item));
            if (burnTime > 0) {
                builder.fuel(item, burnTime);
            }
        }
        return builder.build();
    }

    /**
     * A crafting recipe laid out as the reference's crafting category draws it: a shaped recipe's
     * own width and height place its ingredients as the reference's {@code CraftingGridHelper}
     * does, and a shapeless recipe's list grows the square grid its count calls for. A recipe that
     * yields nothing, or is a kind this version's screen has no layout for, is left out.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, IRecipe recipe) {
        ItemStack result = recipe.getRecipeOutput();
        if (result == null || result.getItem() == null) {
            return;
        }
        if (recipe instanceof ShapedRecipes) {
            ShapedRecipes shaped = (ShapedRecipes) recipe;
            ItemStack[] ingredients = Grug125RecipeAccess.ingredients(shaped);
            List<List<Object>> cells = new ArrayList<>();
            for (ItemStack stack : ingredients) {
                cells.add(itemsOf(stack));
            }
            builder.shaped(
                    result.getItem(),
                    result.stackSize,
                    Grug125RecipeAccess.width(shaped),
                    Grug125RecipeAccess.height(shaped),
                    cells);
        } else if (recipe instanceof ShapelessRecipes) {
            List<List<Object>> ingredients = new ArrayList<>();
            for (ItemStack stack :
                    Grug125RecipeAccess.shapelessIngredients((ShapelessRecipes) recipe)) {
                ingredients.add(itemsOf(stack));
            }
            builder.shapeless(result.getItem(), result.stackSize, ingredients);
        }
    }

    private static List<Object> itemsOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList(stack.getItem());
    }
}
