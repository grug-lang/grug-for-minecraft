package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.mixin.CraftingManagerAccess;
import net.grug.minecraft.ornithe.mixin.FurnaceBlockEntityInvoker;
import net.grug.minecraft.ornithe.mixin.RecipeAccess;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * The recipe index the JEI port's recipe screen draws on Alpha 1.1.2_01 (#867): the crafting table,
 * the furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>The game keeps its recipes in one private list in {@code CraftingManager} and its furnace
 * tables in two private methods of {@code FurnaceBlockEntity}. This class reads them and reduces
 * each stack to a {@link GrugRecipeStacks.Stack}; every decision about an empty result, a missing
 * ingredient and a cell's placement is {@link GrugRecipeBookBuilder}'s, which a core unit test
 * measures on every arm.
 *
 * <p>This version has shaped recipes only: its recipe class has no shapeless sibling and {@code
 * CraftingManager} registers no shapeless list, so a mod's shapeless recipes are matched by the
 * loader's own mixin and are not part of this version's own table.
 */
final class OrnitheRecipeIndex {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    private OrnitheRecipeIndex() {}

    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        CraftingManager manager = CraftingManager.getInstance();
        for (Object recipe : ((CraftingManagerAccess) manager).grug$recipes()) {
            addCrafting(builder, recipe);
        }

        FurnaceBlockEntityInvoker furnace = (FurnaceBlockEntityInvoker) new FurnaceBlockEntity();

        builder.category("cooking", "gui.jei.category.smelting");
        for (int id = 1; id < Item.BY_ID.length; id++) {
            if (Item.BY_ID[id] == null) {
                continue;
            }
            builder.cooking(
                    GrugRecipeStacks.ingredient(Item.BY_ID, id),
                    GrugRecipeStacks.itemAt(Item.BY_ID, furnace.grug$getResult(id)),
                    null,
                    COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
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
     * A crafting recipe laid out as the reference's crafting category draws it: the recipe's own
     * width and height place its ingredients as the reference's {@code CraftingGridHelper} does.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, Object recipe) {
        RecipeAccess access = (RecipeAccess) recipe;
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (int ingredientId : access.grug$ingredients()) {
            cells.add(GrugRecipeStacks.cell(GrugRecipeStacks.itemAt(Item.BY_ID, ingredientId)));
        }
        builder.crafting(
                stackOf(access.grug$result()),
                false,
                access.grug$width(),
                access.grug$height(),
                cells);
    }

    /**
     * A recipe's output, or null when this version's recipe reports none. This version's crafting
     * manager registers no recipe without a result, so a run never reads a null one.
     */
    @GrugGenerated(
            "this version's crafting manager registers no recipe without a result, so no run"
                    + " reaches the null output guard")
    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return stack == null
                ? null
                : new GrugRecipeStacks.Stack(stack.getItem(), stack.size, false);
    }
}
