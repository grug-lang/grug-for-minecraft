package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.ornithe.mixin.CraftingManagerAccess;
import net.grug.minecraft.ornithe.mixin.FurnaceBlockEntityInvoker;
import net.grug.minecraft.ornithe.mixin.RecipeAccess;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The recipe index the JEI port's recipe screen draws on Alpha 1.1.2_01 (#867): the crafting table,
 * the furnace's smelting and the furnace's fuel, which are the categories this version holds.
 *
 * <p>The game keeps its recipes in one private list in {@code CraftingManager} and its furnace
 * tables in two private methods of {@code FurnaceBlockEntity}. Every recipe is turned into the slot
 * lists and numbers the screen asks for once, when the index is built, so a slot answers without
 * asking the game again.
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
            Item input = Item.BY_ID[id];
            if (input == null) {
                continue;
            }
            int out = furnace.grug$getResult(id);
            if (out <= 0 || out >= Item.BY_ID.length) {
                continue;
            }
            Item output = Item.BY_ID[out];
            if (output != null) {
                builder.cooking(input, output, 1, COOK_TIME);
            }
        }

        builder.category("fuel", "gui.jei.category.fuel");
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
     * A crafting recipe laid out as the reference's crafting category draws it: the recipe's own
     * width and height place its ingredients as the reference's {@code CraftingGridHelper} does,
     * and an ingredient id of -1 is an empty cell.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, Object recipe) {
        RecipeAccess access = (RecipeAccess) recipe;
        ItemStack result = access.grug$result();
        if (result == null || result.getItem() == null) {
            return;
        }
        List<List<Object>> cells = new ArrayList<>();
        for (int ingredientId : access.grug$ingredients()) {
            cells.add(itemsOf(ingredientId));
        }
        builder.shaped(
                result.getItem(), result.size, access.grug$width(), access.grug$height(), cells);
    }

    private static List<Object> itemsOf(int ingredientId) {
        if (ingredientId < 0 || ingredientId >= Item.BY_ID.length) {
            return Collections.emptyList();
        }
        Item item = Item.BY_ID[ingredientId];
        if (item == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList((Object) item);
    }
}
