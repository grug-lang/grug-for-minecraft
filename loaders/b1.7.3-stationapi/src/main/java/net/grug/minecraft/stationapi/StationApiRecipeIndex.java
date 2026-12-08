package net.grug.minecraft.stationapi;

import com.mojang.datafixers.util.Either;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.stationapi.mixin.FurnaceBlockEntityInvoker;
import net.grug.minecraft.stationapi.mixin.ShapedRecipeAccess;
import net.grug.minecraft.stationapi.mixin.ShapelessRecipeAccess;
import net.grug.minecraft.stationapi.mixin.StationShapedRecipeAccess;
import net.grug.minecraft.stationapi.mixin.StationShapelessRecipeAccess;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.CraftingRecipeManager;
import net.minecraft.recipe.ShapedRecipe;
import net.minecraft.recipe.ShapelessRecipe;
import net.minecraft.recipe.SmeltingRecipeManager;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import net.modificationstation.stationapi.api.registry.RegistryEntry;
import net.modificationstation.stationapi.api.tag.TagKey;
import net.modificationstation.stationapi.impl.recipe.StationShapedRecipe;
import net.modificationstation.stationapi.impl.recipe.StationShapelessRecipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The recipe index the JEI port's recipe screen draws on Beta 1.7.3 under StationAPI (#867): the
 * crafting table, the furnace's smelting and the furnace's fuel, which are the categories this
 * version holds.
 *
 * <p>The game keeps one list of recipes in {@code CraftingRecipeManager}, one map in {@code
 * SmeltingRecipeManager} and the furnace's burn table in {@code FurnaceBlockEntity}. Every recipe
 * is turned into the slot lists and numbers the screen asks for once, when the index is built, so a
 * slot answers without asking the game again.
 */
final class StationApiRecipeIndex {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    private StationApiRecipeIndex() {}

    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        for (Object recipe : CraftingRecipeManager.getInstance().getRecipes()) {
            addCrafting(builder, recipe);
        }

        builder.category("cooking", "gui.jei.category.smelting");
        for (Object entryObj :
                ((Map<?, ?>) SmeltingRecipeManager.getInstance().getRecipes()).entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) entryObj;
            int id = ((Number) entry.getKey()).intValue();
            ItemStack result = (ItemStack) entry.getValue();
            if (id < 0 || id >= Item.ITEMS.length || result == null) {
                continue;
            }
            Item input = Item.ITEMS[id];
            Item output = result.getItem();
            if (input == null || output == null) {
                continue;
            }
            builder.cooking(input, output, result.count, COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        FurnaceBlockEntityInvoker furnace = (FurnaceBlockEntityInvoker) new FurnaceBlockEntity();
        for (int id = 1; id < Item.ITEMS.length; id++) {
            Item item = Item.ITEMS[id];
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
        // StationAPI loads the game's own recipes from JSON as its own class, which implements the
        // recipe interface instead of extending the vanilla class, so they are read first. Its own
        // shaped and shapeless recipes keep their cells private, hence the accessors.
        if (recipe instanceof StationShapedRecipe) {
            StationShapedRecipe station = (StationShapedRecipe) recipe;
            ItemStack result = station.output;
            if (result == null || result.getItem() == null) {
                return;
            }
            List<List<Object>> cells = new ArrayList<>();
            for (Either<TagKey<Item>, ItemStack> cell :
                    ((StationShapedRecipeAccess) station).grug$grid()) {
                cells.add(itemsOf(cell));
            }
            builder.shaped(result.getItem(), result.count, station.width, station.height, cells);
        } else if (recipe instanceof StationShapelessRecipe) {
            StationShapelessRecipe station = (StationShapelessRecipe) recipe;
            ItemStack result = station.output;
            if (result == null || result.getItem() == null) {
                return;
            }
            List<List<Object>> ingredients = new ArrayList<>();
            for (Either<TagKey<Item>, ItemStack> ingredient :
                    ((StationShapelessRecipeAccess) station).grug$ingredients()) {
                ingredients.add(itemsOf(ingredient));
            }
            builder.shapeless(result.getItem(), result.count, ingredients);
        } else if (recipe instanceof ShapedRecipe) {
            ShapedRecipe shaped = (ShapedRecipe) recipe;
            ItemStack result = shaped.getOutput();
            if (result == null || result.getItem() == null) {
                return;
            }
            ShapedRecipeAccess access = (ShapedRecipeAccess) shaped;
            List<List<Object>> cells = new ArrayList<>();
            for (ItemStack stack : access.grug$input()) {
                cells.add(itemsOf(stack));
            }
            builder.shaped(
                    result.getItem(),
                    result.count,
                    access.grug$width(),
                    access.grug$height(),
                    cells);
        } else if (recipe instanceof ShapelessRecipe) {
            ShapelessRecipe shapeless = (ShapelessRecipe) recipe;
            ItemStack result = shapeless.getOutput();
            if (result == null || result.getItem() == null) {
                return;
            }
            List<List<Object>> ingredients = new ArrayList<>();
            for (Object stack : ((ShapelessRecipeAccess) shapeless).grug$input()) {
                ingredients.add(itemsOf((ItemStack) stack));
            }
            builder.shapeless(result.getItem(), result.count, ingredients);
        }
    }

    private static List<Object> itemsOf(ItemStack stack) {
        if (stack == null || stack.getItem() == null) {
            return Collections.emptyList();
        }
        return Collections.singletonList((Object) stack.getItem());
    }

    /**
     * A cell of a StationAPI recipe: the items of its tag, or its one item, in the order the
     * registry answers them, so a screen draws the first plank of a recipe that accepts every
     * plank.
     */
    private static List<Object> itemsOf(Either<TagKey<Item>, ItemStack> cell) {
        if (cell == null) {
            return Collections.emptyList();
        }
        Optional<TagKey<Item>> tag = cell.left();
        if (tag.isPresent()) {
            List<Object> items = new ArrayList<>();
            for (RegistryEntry<Item> entry : ItemRegistry.INSTANCE.iterateEntries(tag.get())) {
                Item item = entry.value();
                if (item != null) {
                    items.add(item);
                }
            }
            return items;
        }
        Optional<ItemStack> stack = cell.right();
        if (stack.isPresent()) {
            return itemsOf(stack.get());
        }
        return Collections.emptyList();
    }
}
