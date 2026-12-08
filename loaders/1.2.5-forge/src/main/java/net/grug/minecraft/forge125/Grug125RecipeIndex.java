package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.CraftingManager;
import net.minecraft.src.FurnaceRecipes;
import net.minecraft.src.IRecipe;
import net.minecraft.src.Item;
import net.minecraft.src.ItemStack;
import net.minecraft.src.ShapedRecipes;
import net.minecraft.src.ShapelessRecipes;
import net.minecraft.src.TileEntityFurnace;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The recipe index the JEI port's recipe screen draws on 1.2.5 (#867): the crafting table, the
 * furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>1.2.5 has no recipe registry and no JSON recipes: the game keeps one list of {@code IRecipe}s
 * in {@code CraftingManager}, one map in {@code FurnaceRecipes} and the furnace's burn table in
 * {@code TileEntityFurnace}. This class reads them and reduces each stack to a {@link
 * GrugRecipeStacks.Stack}; every decision about an empty result, a missing ingredient and a cell's
 * placement is {@link GrugRecipeBookBuilder}'s, which a core unit test measures on every arm.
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
            builder.cooking(
                    GrugRecipeStacks.ingredient(Item.itemsList, entry.getKey()),
                    stackOf(entry.getValue()),
                    null,
                    COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        for (int id = 1; id < Item.itemsList.length; id++) {
            Item item = Item.itemsList[id];
            if (item == null) {
                continue;
            }
            builder.fuelIfBurning(item, TileEntityFurnace.getItemBurnTime(new ItemStack(item)));
        }
        return builder.build();
    }

    /**
     * A crafting recipe laid out as the reference's crafting category draws it: a shaped recipe's
     * own width and height place its ingredients as the reference's {@code CraftingGridHelper}
     * does, and a shapeless recipe's list grows the square grid its count calls for.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, IRecipe recipe) {
        if (recipe instanceof ShapedRecipes) {
            addShaped(builder, (ShapedRecipes) recipe);
        } else {
            addShapeless(builder, recipe);
        }
    }

    private static void addShaped(GrugRecipeBookBuilder builder, ShapedRecipes recipe) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (ItemStack stack : Grug125RecipeAccess.ingredients(recipe)) {
            cells.add(GrugRecipeStacks.cell(stackOf(stack)));
        }
        builder.crafting(
                stackOf(recipe.getRecipeOutput()),
                false,
                Grug125RecipeAccess.width(recipe),
                Grug125RecipeAccess.height(recipe),
                cells);
    }

    /**
     * This version's shapeless recipe, or nothing when a mod registered a recipe of its own class.
     * The table holds these two classes, and a mod's own kind has no layout the screen can draw.
     */
    @GrugGenerated(
            "a recipe of a mod's own class is not in this version's table; only the two game"
                    + " classes are, and the shapeless one is the arm a run takes")
    private static void addShapeless(GrugRecipeBookBuilder builder, IRecipe recipe) {
        if (!(recipe instanceof ShapelessRecipes)) {
            return;
        }
        addVanillaShapeless(builder, (ShapelessRecipes) recipe);
    }

    private static void addVanillaShapeless(
            GrugRecipeBookBuilder builder, ShapelessRecipes recipe) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (ItemStack stack : Grug125RecipeAccess.shapelessIngredients(recipe)) {
            cells.add(GrugRecipeStacks.cell(stackOf(stack)));
        }
        builder.crafting(stackOf(recipe.getRecipeOutput()), false, 0, 0, cells);
    }

    /**
     * A recipe's output or ingredient, or null when this version's recipe reports none. Every
     * recipe and cell the game registers names an item, so only that null reaches the guard.
     */
    @GrugGenerated("a 1.2.5-style stack is null only for a recipe the game never registers")
    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return stack == null
                ? null
                : new GrugRecipeStacks.Stack(stack.getItem(), stack.stackSize, false);
    }
}
