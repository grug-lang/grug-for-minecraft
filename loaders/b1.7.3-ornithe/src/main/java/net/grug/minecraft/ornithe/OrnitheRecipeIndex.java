package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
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
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * The recipe index the JEI port's recipe screen draws on Beta 1.7.3 (#867): the crafting table, the
 * furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>The game keeps one list of recipes in {@code CraftingManager}, one map in {@code
 * SmeltingManager} and the furnace's burn table in {@code FurnaceBlockEntity}. Every recipe is
 * turned into the slot lists and numbers the screen asks for once, when the index is built, so a
 * slot answers without asking the game again.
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
            ItemStack result = (ItemStack) entry.getValue();
            if (id < 0 || id >= Item.BY_ID.length || result == null) {
                continue;
            }
            Item input = Item.BY_ID[id];
            Item output = result.getItem();
            if (input == null || output == null) {
                continue;
            }
            builder.cooking(input, output, result.size, COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        FurnaceBlockEntityInvoker furnace = (FurnaceBlockEntityInvoker) new FurnaceBlockEntity();
        for (int id = 1; id < Item.BY_ID.length; id++) {
            Item item = Item.BY_ID[id];
            if (item == null) {
                continue;
            }
            int burnTime = furnace.grug$getFuelTime(new ItemStack(item));
            if (burnTime > 0) {
                builder.fuel(item, burnTime);
            }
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
            ShapedRecipe shaped = (ShapedRecipe) recipe;
            ItemStack result = shaped.getResult();
            if (result == null || result.getItem() == null) {
                return;
            }
            ShapedRecipeAccess access = (ShapedRecipeAccess) shaped;
            List<List<Object>> cells = new ArrayList<>();
            for (ItemStack stack : access.grug$ingredients()) {
                cells.add(itemsOf(stack));
            }
            builder.shaped(
                    result.getItem(),
                    result.size,
                    access.grug$width(),
                    access.grug$height(),
                    cells);
        } else if (recipe instanceof ShapelessRecipe) {
            ShapelessRecipe shapeless = (ShapelessRecipe) recipe;
            ItemStack result = shapeless.getResult();
            if (result == null || result.getItem() == null) {
                return;
            }
            List<List<Object>> ingredients = new ArrayList<>();
            for (Object stack : ((ShapelessRecipeAccess) shapeless).grug$ingredients()) {
                ingredients.add(itemsOf((ItemStack) stack));
            }
            builder.shapeless(result.getItem(), result.size, ingredients);
        }
    }

    private static List<Object> itemsOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList((Object) stack.getItem());
    }
}
