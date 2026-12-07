package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugCraftingGrid;
import net.grug.minecraft.core.GrugRecipeBook;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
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
 * <p>A recipe is built once, when the index is built, so a slot answers its items without touching
 * the game again. The index is thrown away when the level or its recipe manager changes, which is
 * what a world load does; a {@code /reload} on one level keeps both, and the index would then hold
 * the recipes of the reload before, which no test or run does.
 */
final class ForgeRecipeIndex {

    /**
     * Reads every category the port draws from the level's recipe manager and the game's own fuel,
     * compost and repair tables. The categories keep the reference's order, and a category is
     * always present even when this world holds no recipe of it, because the reference's tabs list
     * a category once it is focused rather than only when it has a recipe.
     */
    static GrugRecipeBook build(Level level) {
        HolderLookup.Provider registries = level.registryAccess();
        List<GrugRecipeBook.Category> categories = new ArrayList<>();
        GrugRecipeBook.Category crafting =
                new GrugRecipeBook.Category("crafting", "gui.jei.category.craftingTable");
        addCrafting(crafting, level, registries);
        categories.add(crafting);

        GrugRecipeBook.Category stonecutting =
                new GrugRecipeBook.Category("stonecutting", "gui.jei.category.stoneCutter");
        addCooking(stonecutting, level, RecipeType.STONECUTTING);
        categories.add(stonecutting);

        GrugRecipeBook.Category smelting =
                new GrugRecipeBook.Category("cooking", "gui.jei.category.smelting");
        addCooking(smelting, level, RecipeType.SMELTING);
        categories.add(smelting);

        GrugRecipeBook.Category smoking =
                new GrugRecipeBook.Category("cooking", "gui.jei.category.smoking");
        addCooking(smoking, level, RecipeType.SMOKING);
        categories.add(smoking);

        GrugRecipeBook.Category blasting =
                new GrugRecipeBook.Category("cooking", "gui.jei.category.blasting");
        addCooking(blasting, level, RecipeType.BLASTING);
        categories.add(blasting);

        GrugRecipeBook.Category campfire =
                new GrugRecipeBook.Category("campfire", "gui.jei.category.campfire");
        addCooking(campfire, level, RecipeType.CAMPFIRE_COOKING);
        categories.add(campfire);

        GrugRecipeBook.Category smithing =
                new GrugRecipeBook.Category("smithing", blockName("smithing_table"));
        addSmithing(smithing, level, registries);
        categories.add(smithing);

        GrugRecipeBook.Category composting =
                new GrugRecipeBook.Category("composting", "gui.jei.category.compostable");
        addComposting(composting);
        categories.add(composting);

        GrugRecipeBook.Category fuel = new GrugRecipeBook.Category("fuel", "gui.jei.category.fuel");
        addFuel(fuel);
        categories.add(fuel);

        GrugRecipeBook.Category anvil = new GrugRecipeBook.Category("anvil", blockName("anvil"));
        addAnvilRepairs(anvil);
        categories.add(anvil);
        return GrugRecipeBook.of(categories);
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
            GrugRecipeBook.Category category, Level level, HolderLookup.Provider registries) {
        for (RecipeHolder<CraftingRecipe> holder :
                level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            if (recipe.isSpecial()) {
                continue;
            }
            ItemStack result = recipe.getResultItem(registries);
            if (result.isEmpty()) {
                continue;
            }
            List<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 0;
            int height = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 0;
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            for (int cell = 0; cell < GrugCraftingGrid.INPUT_SLOTS; cell++) {
                slots.add(new GrugRecipeBook.Slot(new ArrayList<>(), 1));
            }
            if (width <= 0 || height <= 0) {
                width = GrugCraftingGrid.shapelessSize(ingredients.size());
                height = width;
            }
            for (int index = 0; index < ingredients.size(); index++) {
                int cell = GrugCraftingGrid.index(index, width, height);
                if (cell < 0 || cell >= 9) {
                    continue;
                }
                GrugRecipeBook.Slot slot = slots.get(cell);
                for (ItemStack stack : ingredients.get(index).getItems()) {
                    if (!stack.isEmpty() && !slot.items().contains(stack.getItem())) {
                        slot.items().add(stack.getItem());
                    }
                }
            }
            slots.add(new GrugRecipeBook.Slot(List.of(result.getItem()), result.getCount()));
            GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 9);
            made.put("shapeless", width == height && !(recipe instanceof ShapedRecipe) ? 1.0 : 0.0);
            category.recipes().add(made);
        }
    }

    /**
     * A single-input category: the ingredient and its result, with the cooking time and experience
     * of the three furnace types and the campfire. Stonecutting shares the two slots and answers
     * neither number.
     */
    private static void addCooking(
            GrugRecipeBook.Category category, Level level, RecipeType<?> type) {
        for (RecipeHolder<?> holder : level.getRecipeManager().getRecipes()) {
            if (holder.value().getType() != type) {
                continue;
            }
            net.minecraft.world.item.crafting.Recipe<?> recipe = holder.value();
            List<Ingredient> ingredients = recipe.getIngredients();
            if (ingredients.isEmpty()) {
                continue;
            }
            ItemStack result = recipe.getResultItem(level.registryAccess());
            if (result.isEmpty()) {
                continue;
            }
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            slots.add(ingredientSlot(ingredients.get(0)));
            slots.add(new GrugRecipeBook.Slot(List.of(result.getItem()), result.getCount()));
            GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
            if (recipe instanceof AbstractCookingRecipe cooking) {
                made.put("experience", (double) cooking.getExperience());
                made.put("cooking_time", (double) cooking.getCookingTime());
            }
            category.recipes().add(made);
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
            GrugRecipeBook.Category category, Level level, HolderLookup.Provider registries) {
        for (RecipeHolder<SmithingRecipe> holder :
                level.getRecipeManager().getAllRecipesFor(RecipeType.SMITHING)) {
            SmithingRecipe recipe = holder.value();
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            slots.add(matchingSlot(recipe::isTemplateIngredient));
            slots.add(matchingSlot(recipe::isBaseIngredient));
            slots.add(matchingSlot(recipe::isAdditionIngredient));
            ItemStack result = recipe.getResultItem(registries);
            slots.add(
                    result.isEmpty()
                            ? new GrugRecipeBook.Slot(new ArrayList<>(), 1)
                            : new GrugRecipeBook.Slot(
                                    List.of(result.getItem()), result.getCount()));
            category.recipes().add(new GrugRecipeBook.Entry(slots, 3));
        }
    }

    /** The items a smithing recipe's role predicate accepts, in registry order. */
    private static GrugRecipeBook.Slot matchingSlot(
            java.util.function.Predicate<ItemStack> accepts) {
        List<Object> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (accepts.test(new ItemStack(item))) {
                items.add(item);
            }
        }
        return new GrugRecipeBook.Slot(items, 1);
    }

    /** The compostable items and their chance, as the reference's composter category lists them. */
    private static void addComposting(GrugRecipeBook.Category category) {
        for (it.unimi.dsi.fastutil.objects.Object2FloatMap.Entry<net.minecraft.world.level.ItemLike>
                entry : ComposterBlock.COMPOSTABLES.object2FloatEntrySet()) {
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            slots.add(new GrugRecipeBook.Slot(List.of(entry.getKey().asItem()), 1));
            GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
            made.put("chance", (double) entry.getFloatValue());
            category.recipes().add(made);
        }
    }

    /**
     * The items the game burns in a furnace, with their burn time in ticks. Forge's own additions
     * through the fuel event are not listed: the game's table is the one that answers the same on
     * every run, and a mod that adds a fuel is outside the reference's vanilla category too.
     */
    private static void addFuel(GrugRecipeBook.Category category) {
        for (Map.Entry<Item, Integer> entry : AbstractFurnaceBlockEntity.getFuel().entrySet()) {
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            slots.add(new GrugRecipeBook.Slot(List.of(entry.getKey()), 1));
            GrugRecipeBook.Entry made = new GrugRecipeBook.Entry(slots, 1);
            made.put("burn_time", (double) entry.getValue());
            category.recipes().add(made);
        }
    }

    /**
     * The anvil's repair recipes: a damageable item and an item the game accepts as its repair
     * material, producing the item whole again. The game's own {@code isValidRepairItem} decides
     * both sides, so a tool tier's material and a piece of armor's are the game's, not a copy of
     * them. The reference also lists an enchanted book for every enchantment an item takes, which
     * the port cannot draw as a variant of the book (#892).
     */
    private static void addAnvilRepairs(GrugRecipeBook.Category category) {
        List<Item> items = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!new ItemStack(item).isEmpty() && new ItemStack(item).isDamageableItem()) {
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
            if (materials.isEmpty()) {
                continue;
            }
            List<GrugRecipeBook.Slot> slots = new ArrayList<>();
            slots.add(new GrugRecipeBook.Slot(List.of(item), 1));
            slots.add(new GrugRecipeBook.Slot(materials, 1));
            slots.add(new GrugRecipeBook.Slot(List.of(item), 1));
            category.recipes().add(new GrugRecipeBook.Entry(slots, 2));
        }
    }

    /** One ingredient's acceptable items, with the stack size the ingredient shows. */
    private static GrugRecipeBook.Slot ingredientSlot(Ingredient ingredient) {
        List<Object> items = new ArrayList<>();
        int amount = 1;
        for (ItemStack stack : ingredient.getItems()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (!items.contains(stack.getItem())) {
                items.add(stack.getItem());
            }
            amount = stack.getCount();
        }
        return new GrugRecipeBook.Slot(items, amount);
    }
}
