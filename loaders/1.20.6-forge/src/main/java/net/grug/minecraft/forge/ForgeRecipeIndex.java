package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * The vanilla recipe index the JEI port's recipe screen draws (#867): the ten vanilla categories
 * whose recipes the port's item model can show, in the reference's order, each with its recipes
 * already turned into the slot lists and numbers the screen asks for.
 *
 * <p>The reference registers eleven categories plus an internal information one. Brewing is left
 * out because its output is a potion variant, and the port lists one item per registry entry
 * without the component that names the potion, so every brewing page would draw the same picture
 * (#892). The information category holds no recipe with the reference's defaults, so a tab for it
 * would be empty. Both are recorded in the mod's deviations.
 *
 * <p>This class only reads the game's tables and reduces each stack to a {@link
 * GrugRecipeStacks.Stack}: every decision about an empty result, a missing ingredient and the
 * placement of a cell's items is {@link GrugRecipeBookBuilder}'s, which a core unit test measures
 * on every arm.
 *
 * <p>A recipe is built once, when the index is built, so a slot answers its items without touching
 * the game again. The index is thrown away when the level or its recipe manager changes, which is
 * what a world load does; a {@code /reload} on one level keeps both, and the index would then hold
 * the recipes of the reload before, which no test or run does.
 */
final class ForgeRecipeIndex {

    private ForgeRecipeIndex() {}

    /**
     * Reads every category the port draws from the level's recipe manager and the game's own fuel,
     * compost and repair tables. The categories keep the reference's order, and a category is
     * always present even when this world holds no recipe of it, because the reference's tabs list
     * a category once it is focused rather than only when it has a recipe.
     */
    static GrugRecipeBook build(Level level) {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();
        HolderLookup.Provider registries = level.registryAccess();

        builder.category("crafting", "gui.jei.category.craftingTable");
        addCrafting(builder, level, registries);
        builder.catalyst(item("crafting_table"));

        builder.category("stonecutting", "gui.jei.category.stoneCutter");
        addCooking(builder, level, RecipeType.STONECUTTING);
        builder.catalyst(item("stonecutter"));

        builder.category("cooking", "gui.jei.category.smelting");
        addCooking(builder, level, RecipeType.SMELTING);
        builder.catalyst(item("furnace"));

        builder.category("cooking", "gui.jei.category.smoking");
        addCooking(builder, level, RecipeType.SMOKING);
        builder.catalyst(item("smoker"));

        builder.category("cooking", "gui.jei.category.blasting");
        addCooking(builder, level, RecipeType.BLASTING);
        builder.catalyst(item("blast_furnace"));

        builder.category("campfire", "gui.jei.category.campfire");
        addCooking(builder, level, RecipeType.CAMPFIRE_COOKING);
        builder.catalyst(item("campfire"));
        builder.catalyst(item("soul_campfire"));

        builder.category("smithing", blockName("smithing_table"));
        addSmithing(builder, level, registries);
        builder.catalyst(item("smithing_table"));

        builder.category("composting", "gui.jei.category.compostable");
        addComposting(builder);
        builder.catalyst(item("composter"));

        builder.category("fuel", "gui.jei.category.fuel");
        addFuel(builder);
        builder.catalyst(item("furnace"));
        builder.catalyst(item("smoker"));
        builder.catalyst(item("blast_furnace"));

        builder.category("anvil", blockName("anvil"));
        addAnvilRepairs(builder);
        builder.catalyst(item("anvil"));
        return builder.build();
    }

    /** The item the game registers under a vanilla name, for a catalyst. */
    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(
                new net.minecraft.resources.ResourceLocation("minecraft", path));
    }

    private static String blockName(String path) {
        return new ItemStack(
                        BuiltInRegistries.BLOCK.get(
                                new net.minecraft.resources.ResourceLocation("minecraft", path)))
                .getHoverName()
                .getString();
    }

    /**
     * The crafting grid as the reference lays it out: nine cells in row-major order and the result.
     * A shaped recipe's ingredients are placed where the reference's {@code CraftingGridHelper}
     * puts them, so a one-cell recipe sits in the grid's middle and a two-by-two in its top left; a
     * shapeless recipe's list fills the same oversized grid in order.
     */
    private static void addCrafting(
            GrugRecipeBookBuilder builder, Level level, HolderLookup.Provider registries) {
        for (RecipeHolder<CraftingRecipe> holder :
                level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            ItemStack result = recipe.getResultItem(registries);
            List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
            for (Ingredient ingredient : recipe.getIngredients()) {
                cells.add(stacks(ingredient));
            }
            int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 0;
            int height = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 0;
            builder.crafting(stackOf(result), recipe.isSpecial(), width, height, cells);
        }
    }

    /**
     * A single-input category: the ingredient and its result, with the cooking time and experience
     * of the three furnace types and the campfire. Stonecutting shares the two slots and answers
     * neither number.
     */
    private static void addCooking(GrugRecipeBookBuilder builder, Level level, RecipeType<?> type) {
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            if (holder.value().getType() != type) {
                continue;
            }
            Recipe<?> recipe = holder.value();
            List<List<GrugRecipeStacks.Stack>> ingredients = new ArrayList<>();
            for (Ingredient ingredient : recipe.getIngredients()) {
                ingredients.add(stacks(ingredient));
            }
            ItemStack result = recipe.getResultItem(level.registryAccess());
            AbstractCookingRecipe cooking = recipe instanceof AbstractCookingRecipe c ? c : null;
            builder.cooking(
                    ingredients,
                    stackOf(result),
                    cooking == null ? null : (double) cooking.getExperience(),
                    cooking == null ? null : cooking.getCookingTime());
        }
    }

    /**
     * The smithing table: the template, the base, the addition and the result. The game keeps those
     * three ingredients in fields no code outside its package may read, and its predicates are the
     * public answer, so each role lists the items that predicate accepts. A trim recipe has no
     * result item until a base is chosen, so its output slot stays empty, as the reference draws
     * it.
     */
    private static void addSmithing(
            GrugRecipeBookBuilder builder, Level level, HolderLookup.Provider registries) {
        for (RecipeHolder<SmithingRecipe> holder :
                level.getRecipeManager().getAllRecipesFor(RecipeType.SMITHING)) {
            SmithingRecipe recipe = holder.value();
            List<List<GrugRecipeStacks.Stack>> roles = new ArrayList<>();
            roles.add(matchingStacks(recipe::isTemplateIngredient));
            roles.add(matchingStacks(recipe::isBaseIngredient));
            roles.add(matchingStacks(recipe::isAdditionIngredient));
            builder.smithing(roles, stackOf(recipe.getResultItem(registries)));
        }
    }

    /** The items a smithing recipe's role predicate accepts, in registry order. */
    private static List<GrugRecipeStacks.Stack> matchingStacks(Predicate<ItemStack> accepts) {
        List<GrugRecipeStacks.Stack> stacks = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (accepts.test(new ItemStack(item))) {
                stacks.add(new GrugRecipeStacks.Stack(item, 1, false));
            }
        }
        return stacks;
    }

    /** The compostable items and their chance, as the reference's composter category lists them. */
    private static void addComposting(GrugRecipeBookBuilder builder) {
        for (it.unimi.dsi.fastutil.objects.Object2FloatMap.Entry<net.minecraft.world.level.ItemLike>
                entry : ComposterBlock.COMPOSTABLES.object2FloatEntrySet()) {
            builder.composting(entry.getKey().asItem(), entry.getFloatValue());
        }
    }

    /**
     * The items the game burns in a furnace, with their burn time in ticks. Forge's own additions
     * through the fuel event are not listed: the game's table is the one that answers the same on
     * every run, and a mod that adds a fuel is outside the reference's vanilla category too.
     */
    private static void addFuel(GrugRecipeBookBuilder builder) {
        for (Map.Entry<Item, Integer> entry : AbstractFurnaceBlockEntity.getFuel().entrySet()) {
            builder.fuelIfBurning(entry.getKey(), entry.getValue());
        }
    }

    /**
     * The anvil's repair recipes: a damageable item and an item the game accepts as its repair
     * material, producing the item whole again. The game's own {@code isValidRepairItem} decides
     * both sides, so a tool tier's material and a piece of armor's are the game's, not a copy of
     * them. The reference also lists an enchanted book for every enchantment an item takes, which
     * the port cannot draw as a variant of the book (#892).
     */
    private static void addAnvilRepairs(GrugRecipeBookBuilder builder) {
        List<Item> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (new ItemStack(item).isDamageableItem()) {
                items.add(item);
            }
        }
        List<Item> all = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            all.add(item);
        }
        for (Item item : items) {
            ItemStack stack = new ItemStack(item);
            List<Object> materials = new ArrayList<>();
            for (Item candidate : all) {
                if (item.isValidRepairItem(stack, new ItemStack(candidate))) {
                    materials.add(candidate);
                }
            }
            builder.anvilRepair(item, materials);
        }
    }

    /** One ingredient's matching stacks, as the plain values the book keeps. */
    private static List<GrugRecipeStacks.Stack> stacks(Ingredient ingredient) {
        List<GrugRecipeStacks.Stack> stacks = new ArrayList<>();
        for (ItemStack stack : ingredient.getItems()) {
            stacks.add(stackOf(stack));
        }
        return stacks;
    }

    /** One game stack, reduced to what the book keeps. Its item is never null in 1.20.6. */
    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        return new GrugRecipeStacks.Stack(stack.getItem(), stack.getCount(), stack.isEmpty());
    }
}
