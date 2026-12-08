package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.mixin.FurnaceBlockEntityInvoker;
import net.grug.minecraft.ornithe.mixin.ShapedRecipeAccess;
import net.grug.minecraft.ornithe.mixin.ShapelessRecipeAccess;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.crafting.recipe.ShapelessRecipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The recipe index the JEI port's recipe screen draws on Beta 1.7.3 (#867): the crafting table, the
 * furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>The game keeps one list of recipes in {@code CraftingManager}, one map in {@code
 * SmeltingManager} and the furnace's burn table in {@code FurnaceBlockEntity}. This class reads
 * them and reduces each stack to a {@link GrugRecipeStacks.Stack}; every decision about an empty
 * result, a missing ingredient and a cell's placement is {@link GrugRecipeBookBuilder}'s, which a
 * core unit test measures on every arm.
 */
final class OrnitheRecipeIndex {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    private OrnitheRecipeIndex() {}

    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        for (Object recipe : CraftingManager.getInstance().getRecipes()) {
            addCrafting(builder, recipe);
        }

        builder.category("cooking", "gui.jei.category.smelting");
        for (Object entryObj :
                ((Map<?, ?>) SmeltingManager.getInstance().getRecipes()).entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) entryObj;
            int id = ((Number) entry.getKey()).intValue();
            builder.cooking(
                    GrugRecipeStacks.ingredient(Item.BY_ID, id),
                    stackOf((ItemStack) entry.getValue()),
                    null,
                    COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        FurnaceBlockEntityInvoker furnace = (FurnaceBlockEntityInvoker) new FurnaceBlockEntity();
        for (int id = 1; id < Item.BY_ID.length; id++) {
            Item item = Item.BY_ID[id];
            if (item == null) {
                continue;
            }
            builder.fuelIfBurning(item, furnace.grug$getFuelTime(new ItemStack(item)));
        }
        return builder.build();
    }

    /**
     * A crafting recipe laid out as the reference's crafting category draws it: a shaped recipe's
     * own width and height place its ingredients as the reference's {@code CraftingGridHelper}
     * does, and a shapeless recipe's list grows the square grid its count calls for.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, Object recipe) {
        if (recipe instanceof ShapedRecipe) {
            addShaped(builder, (ShapedRecipe) recipe);
        } else {
            addShapeless(builder, recipe);
        }
    }

    private static void addShaped(GrugRecipeBookBuilder builder, ShapedRecipe recipe) {
        ShapedRecipeAccess access = (ShapedRecipeAccess) recipe;
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (ItemStack stack : access.grug$ingredients()) {
            cells.add(GrugRecipeStacks.cell(stackOf(stack)));
        }
        builder.crafting(
                stackOf(recipe.getResult()),
                false,
                access.grug$width(),
                access.grug$height(),
                cells);
    }

    /**
     * This version's shapeless recipe, or nothing when a mod put a recipe of its own class in the
     * table. The game's recipe list holds these two classes, and a mod's own kind has no layout the
     * screen can draw.
     */
    @GrugGenerated(
            "a recipe of a mod's own class is not in this version's table; only the two game"
                    + " classes are, and the shapeless one is the arm a run takes")
    private static void addShapeless(GrugRecipeBookBuilder builder, Object recipe) {
        if (!(recipe instanceof ShapelessRecipe)) {
            return;
        }
        addVanillaShapeless(builder, (ShapelessRecipe) recipe);
    }

    private static void addVanillaShapeless(GrugRecipeBookBuilder builder, ShapelessRecipe recipe) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (Object stack : ((ShapelessRecipeAccess) recipe).grug$ingredients()) {
            cells.add(GrugRecipeStacks.cell(stackOf((ItemStack) stack)));
        }
        builder.crafting(stackOf(recipe.getResult()), false, 0, 0, cells);
    }

    /**
     * A recipe's output or ingredient, or null when this version's recipe reports none. Every
     * recipe and cell the game registers names an item, so only that null reaches the guard.
     */
    @GrugGenerated("a 1.2.5-style stack is null only for a recipe the game never registers")
    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return stack == null
                ? null
                : new GrugRecipeStacks.Stack(stack.getItem(), stack.size, false);
    }
}
