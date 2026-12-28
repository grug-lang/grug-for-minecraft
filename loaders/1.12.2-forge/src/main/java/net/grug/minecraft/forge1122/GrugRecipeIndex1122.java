package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.crafting.IShapedRecipe;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The recipe screen's index, read from this version's recipe registry and furnace tables. */
final class GrugRecipeIndex1122 {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    private GrugRecipeIndex1122() {}

    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        for (IRecipe recipe : ForgeRegistries.RECIPES.getValuesCollection()) {
            addCrafting(builder, recipe);
        }

        builder.category("cooking", "gui.jei.category.smelting");
        for (Map.Entry<ItemStack, ItemStack> entry :
                FurnaceRecipes.instance().getSmeltingList().entrySet()) {
            List<List<GrugRecipeStacks.Stack>> ingredients = new ArrayList<>();
            ingredients.add(GrugRecipeStacks.cell(stackOf(entry.getKey())));
            builder.cooking(ingredients, stackOf(entry.getValue()), null, COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        for (Item item : ForgeRegistries.ITEMS.getValuesCollection()) {
            builder.fuelIfBurning(item, TileEntityFurnace.getItemBurnTime(new ItemStack(item)));
        }
        return builder.build();
    }

    /**
     * A recipe with no shape of its own reports no size, and grows the grid its count calls for.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, IRecipe recipe) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            List<GrugRecipeStacks.Stack> cell = new ArrayList<>();
            for (ItemStack stack : ingredient.getMatchingStacks()) {
                GrugRecipeStacks.Stack read = stackOf(stack);
                if (read != null) cell.add(read);
            }
            cells.add(cell);
        }
        int width = 0;
        int height = 0;
        if (recipe instanceof IShapedRecipe) {
            width = ((IShapedRecipe) recipe).getRecipeWidth();
            height = ((IShapedRecipe) recipe).getRecipeHeight();
        }
        builder.crafting(
                stackOf(recipe.getRecipeOutput()), recipe.isDynamic(), width, height, cells);
    }

    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return stack.isEmpty()
                ? null
                : new GrugRecipeStacks.Stack(stack.getItem(), stack.getCount(), false);
    }
}
