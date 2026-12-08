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
            List<List<GrugRecipeStacks.Stack>> inputs = new ArrayList<>();
            inputs.add(ingredients(entry.getKey()));
            builder.cooking(inputs, stackOf((ItemStack) entry.getValue()), null, COOK_TIME);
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
     * The items one smelting map key names, read against the game's own item table.
     *
     * <p>The map is keyed three ways. {@code SmeltingRecipeManager} itself keys an integer id, and
     * StationAPI's {@code SmeltingRegistry} keys the stack or the tag a mod registered, which is
     * what {@code JsonRecipeParserInit.parseSmelting} adds for a datapack or mod recipe. Reading
     * every key as a number crashed the whole book on a JSON smelting recipe (#3048), so a key that
     * names no ingredient here names none and its entry is skipped.
     */
    static List<GrugRecipeStacks.Stack> ingredients(Object key) {
        return ingredients(key, Item.ITEMS);
    }

    /**
     * The same read against {@code items}, which is {@code Item.ITEMS} in a game and a fake table
     * in a unit test: the game's item class cannot finish its own static initialization in a JVM
     * with no game, so the test passes the table the id is looked up in. A tag reads the registry
     * instead, so its array is unused.
     *
     * <p>An {@link ItemStack} key goes through {@code itemId}, the field its {@code getItem()}
     * indexes, so the read is the stack's own item without touching that class; the stack's count
     * is kept, which is what the slot shows. A tag becomes the stacks its items are read as, in the
     * registry's order, which is what a crafting cell of a tag already is: one ingredient listing
     * every item of the tag, so the slot cycles them, rather than one entry per item.
     */
    @SuppressWarnings("unchecked")
    static List<GrugRecipeStacks.Stack> ingredients(Object key, Object[] items) {
        List<GrugRecipeStacks.Stack> ingredients = new ArrayList<>();
        if (key instanceof Number) {
            GrugRecipeStacks.Stack stack =
                    GrugRecipeStacks.itemAt(items, ((Number) key).intValue());
            if (stack != null) {
                ingredients.add(stack);
            }
            return ingredients;
        }
        if (key instanceof ItemStack) {
            ItemStack stack = (ItemStack) key;
            GrugRecipeStacks.Stack item = GrugRecipeStacks.itemAt(items, stack.itemId);
            if (item != null) {
                ingredients.add(new GrugRecipeStacks.Stack(item.item(), stack.count, false));
            }
            return ingredients;
        }
        if (key instanceof TagKey) {
            return tagStacks((TagKey<Item>) key);
        }
        return ingredients;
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
            return tagStacks(tag.get());
        }
        return Collections.singletonList(stackOf(cell.right().orElse(null)));
    }

    /** Every item of a tag, in the registry's order, as the one ingredient that tag names. */
    private static List<GrugRecipeStacks.Stack> tagStacks(TagKey<Item> tag) {
        List<GrugRecipeStacks.Stack> items = new ArrayList<>();
        for (RegistryEntry<Item> entry : ItemRegistry.INSTANCE.iterateEntries(tag)) {
            items.add(new GrugRecipeStacks.Stack(entry.value(), 1, false));
        }
        return items;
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
