package net.grug.minecraft.stationapi;

import com.mojang.datafixers.util.Either;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.grug.minecraft.grug.GrugGenerated;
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
 * SmeltingRecipeManager} and the furnace's burn table in {@code FurnaceBlockEntity}. This class
 * reads them and reduces each stack to a {@link GrugRecipeStacks.Stack}; every decision about an
 * empty result, a missing ingredient and a cell's placement is {@link GrugRecipeBookBuilder}'s,
 * which a core unit test measures on every arm.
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
            builder.cooking(
                    GrugRecipeStacks.ingredient(Item.ITEMS, id),
                    stackOf((ItemStack) entry.getValue()),
                    null,
                    COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        FurnaceBlockEntityInvoker furnace = (FurnaceBlockEntityInvoker) new FurnaceBlockEntity();
        for (int id = 1; id < Item.ITEMS.length; id++) {
            Item item = Item.ITEMS[id];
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
     *
     * <p>StationAPI converts a vanilla shaped recipe whose ingredients carry a tag into its own
     * class, which implements the recipe interface instead of extending the vanilla class, so the
     * manager holds both kinds and each is read for what it is. Its own shaped and shapeless
     * recipes keep their cells private, hence the accessors.
     */
    private static void addCrafting(GrugRecipeBookBuilder builder, Object recipe) {
        if (recipe instanceof StationShapedRecipe) {
            addStationShaped(builder, (StationShapedRecipe) recipe);
        } else if (recipe instanceof ShapedRecipe) {
            addShaped(builder, (ShapedRecipe) recipe);
        } else {
            addShapeless(builder, recipe);
        }
    }

    private static void addStationShaped(
            GrugRecipeBookBuilder builder, StationShapedRecipe recipe) {
        builder.crafting(
                stackOf(recipe.output),
                false,
                recipe.width,
                recipe.height,
                cells(((StationShapedRecipeAccess) recipe).grug$grid()));
    }

    private static void addShaped(GrugRecipeBookBuilder builder, ShapedRecipe recipe) {
        ShapedRecipeAccess access = (ShapedRecipeAccess) recipe;
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (ItemStack stack : access.grug$input()) {
            cells.add(GrugRecipeStacks.cell(stackOf(stack)));
        }
        builder.crafting(
                stackOf(recipe.getOutput()),
                false,
                access.grug$width(),
                access.grug$height(),
                cells);
    }

    /**
     * StationAPI's own shapeless recipe when a mod's JSON recipes add one, the game's shapeless
     * recipe otherwise, and nothing for a mod's own recipe class, which has no layout the screen
     * can draw.
     *
     * <p>This version's data holds only the game's: the mixins that convert a vanilla recipe into a
     * StationAPI one wrap the shaped registration alone, so no {@code StationShapelessRecipe} is
     * registered without a JSON recipe. The vanilla shapeless recipes take the arm the run takes.
     */
    @GrugGenerated(
            "this version's data registers no StationAPI shapeless recipe, since only a JSON mod"
                    + " recipe would, and a mod's own recipe class is not in the table; the vanilla"
                    + " shapeless recipes are the game's own class, which a run reads")
    private static void addShapeless(GrugRecipeBookBuilder builder, Object recipe) {
        if (recipe instanceof StationShapelessRecipe) {
            StationShapelessRecipe station = (StationShapelessRecipe) recipe;
            builder.crafting(
                    stackOf(station.output),
                    false,
                    0,
                    0,
                    cells(((StationShapelessRecipeAccess) station).grug$ingredients()));
            return;
        }
        if (recipe instanceof ShapelessRecipe) {
            addVanillaShapeless(builder, (ShapelessRecipe) recipe);
        }
    }

    private static void addVanillaShapeless(GrugRecipeBookBuilder builder, ShapelessRecipe recipe) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (Object stack : ((ShapelessRecipeAccess) recipe).grug$input()) {
            cells.add(GrugRecipeStacks.cell(stackOf((ItemStack) stack)));
        }
        builder.crafting(stackOf(recipe.getOutput()), false, 0, 0, cells);
    }

    /**
     * A StationAPI recipe's cells reduced to the plain stacks the book keeps: a tag cell becomes
     * every item of its tag in registry order, and an item cell its one stack.
     */
    private static List<List<GrugRecipeStacks.Stack>> cells(
            Either<TagKey<Item>, ItemStack>[] grid) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (Either<TagKey<Item>, ItemStack> cell : grid) {
            cells.add(cell(cell));
        }
        return cells;
    }

    /**
     * One cell of a StationAPI recipe: the items of its tag, or its one item, in the order the
     * registry answers them, so a screen draws the first plank of a recipe that accepts every
     * plank. A shaped recipe's layout pads its rows with null cells, which stay one empty cell so
     * the rest of the grid keeps its place.
     */
    private static List<GrugRecipeStacks.Stack> cell(Either<TagKey<Item>, ItemStack> cell) {
        if (cell == null) {
            return new ArrayList<>();
        }
        Optional<TagKey<Item>> tag = cell.left();
        if (tag.isPresent()) {
            List<GrugRecipeStacks.Stack> items = new ArrayList<>();
            for (RegistryEntry<Item> entry : ItemRegistry.INSTANCE.iterateEntries(tag.get())) {
                items.add(new GrugRecipeStacks.Stack(entry.value(), 1, false));
            }
            return items;
        }
        return Collections.singletonList(stackOf(cell.right().orElse(null)));
    }

    /**
     * A recipe's output or ingredient, or null when this version's recipe reports none: a shaped
     * recipe pads its rows with null cells, which stay one empty cell so the grid keeps its shape.
     */
    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return stack == null
                ? null
                : new GrugRecipeStacks.Stack(stack.getItem(), stack.count, false);
    }
}
