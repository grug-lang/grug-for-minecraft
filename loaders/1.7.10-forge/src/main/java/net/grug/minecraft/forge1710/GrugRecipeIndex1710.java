package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookBuilder;
import net.grug.minecraft.core.GrugRecipeStacks;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraftforge.oredict.ShapelessOreRecipe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The recipe index the JEI port's recipe screen draws on 1.7.10 (#2438): the crafting table, the
 * furnace's smelting and the furnace's fuel, read from the game's own tables the way the 1.2.5
 * loader reads them. 1.7.10 adds Forge's two ore dictionary recipes, which hold most vanilla wood
 * recipes and whose ingredient can name a list of stacks.
 *
 * <p>Every decision about an empty result, a missing ingredient and a cell's placement is {@link
 * GrugRecipeBookBuilder}'s, which a core unit test measures.
 */
final class GrugRecipeIndex1710 {

    /** The ticks this version's furnace takes to cook one item. */
    private static final int COOK_TIME = 200;

    @GrugGenerated("utility class: never instantiated")
    private GrugRecipeIndex1710() {}

    static GrugRecipeBook build() {
        GrugRecipeBookBuilder builder = new GrugRecipeBookBuilder();

        builder.category("crafting", "gui.jei.category.craftingTable");
        for (Object recipe : CraftingManager.getInstance().getRecipeList()) {
            addCrafting(builder, (IRecipe) recipe);
        }

        builder.category("cooking", "gui.jei.category.smelting");
        for (Object raw : FurnaceRecipes.instance().getSmeltingList().entrySet()) {
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) raw;
            builder.cooking(
                    ingredient((ItemStack) entry.getKey()),
                    stackOf((ItemStack) entry.getValue()),
                    null,
                    COOK_TIME);
        }

        builder.category("fuel", "gui.jei.category.fuel");
        for (Object registered : Item.itemRegistry) {
            Item item = (Item) registered;
            builder.fuelIfBurning(item, TileEntityFurnace.getItemBurnTime(new ItemStack(item)));
        }
        return builder.build();
    }

    /**
     * A recipe laid out as the reference's crafting category draws it. A recipe of another class,
     * such as the game's armor dyeing and map copying, has no fixed ingredients to draw.
     */
    @GrugGenerated("which classes the game's table holds is the game's choice, not a run's")
    private static void addCrafting(GrugRecipeBookBuilder builder, IRecipe recipe) {
        if (recipe instanceof ShapedRecipes) {
            add(
                    builder,
                    recipe,
                    Fields.WIDTH,
                    Fields.HEIGHT,
                    (Object[]) read(Fields.CELLS, recipe));
        } else if (recipe instanceof ShapelessRecipes) {
            add(builder, recipe, ((List<?>) read(Fields.SHAPELESS_CELLS, recipe)).toArray());
        } else if (recipe instanceof ShapedOreRecipe) {
            add(
                    builder,
                    recipe,
                    Fields.ORE_WIDTH,
                    Fields.ORE_HEIGHT,
                    ((ShapedOreRecipe) recipe).getInput());
        } else if (recipe instanceof ShapelessOreRecipe) {
            add(builder, recipe, ((ShapelessOreRecipe) recipe).getInput().toArray());
        }
    }

    private static void add(
            GrugRecipeBookBuilder builder,
            IRecipe recipe,
            Field width,
            Field height,
            Object[] ingredients) {
        builder.crafting(
                stackOf(recipe.getRecipeOutput()),
                false,
                (Integer) read(width, recipe),
                (Integer) read(height, recipe),
                cells(ingredients));
    }

    /** A shapeless recipe, whose list grows the square grid its count calls for. */
    private static void add(GrugRecipeBookBuilder builder, IRecipe recipe, Object[] ingredients) {
        builder.crafting(stackOf(recipe.getRecipeOutput()), false, 0, 0, cells(ingredients));
    }

    /** One cell an ingredient: a stack, a list of stacks an ore name stands for, or nothing. */
    @GrugGenerated("which kinds of ingredient the game's recipes hold is the game's choice")
    private static List<List<GrugRecipeStacks.Stack>> cells(Object[] ingredients) {
        List<List<GrugRecipeStacks.Stack>> cells = new ArrayList<>();
        for (Object ingredient : ingredients) {
            List<GrugRecipeStacks.Stack> cell = new ArrayList<>();
            if (ingredient instanceof ItemStack) {
                cell.add(stackOf((ItemStack) ingredient));
            } else if (ingredient instanceof List) {
                for (Object alternative : (List<?>) ingredient) {
                    cell.add(stackOf((ItemStack) alternative));
                }
            }
            cells.add(cell);
        }
        return cells;
    }

    private static List<List<GrugRecipeStacks.Stack>> ingredient(ItemStack stack) {
        List<List<GrugRecipeStacks.Stack>> ingredients = new ArrayList<>();
        ingredients.add(GrugRecipeStacks.cell(stackOf(stack)));
        return ingredients;
    }

    private static GrugRecipeStacks.Stack stackOf(ItemStack stack) {
        // Some of the game's ingredient stacks carry no count, and a recipe takes one of each.
        return new GrugRecipeStacks.Stack(stack.getItem(), Math.max(1, stack.stackSize), false);
    }

    @GrugGenerated("the field is made accessible before it is read, so a read cannot be refused")
    private static Object read(Field field, Object recipe) {
        try {
            return field.get(recipe);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The recipe classes' private grids, resolved the first time the index is built. */
    private static final class Fields {
        static final Field WIDTH = field(ShapedRecipes.class, "recipeWidth", "field_77576_b");
        static final Field HEIGHT = field(ShapedRecipes.class, "recipeHeight", "field_77577_c");
        static final Field CELLS = field(ShapedRecipes.class, "recipeItems", "field_77574_d");
        static final Field SHAPELESS_CELLS =
                field(ShapelessRecipes.class, "recipeItems", "field_77579_b");
        // Forge's own classes are not reobfuscated, so one name each.
        static final Field ORE_WIDTH = field(ShapedOreRecipe.class, "width", "width");
        static final Field ORE_HEIGHT = field(ShapedOreRecipe.class, "height", "height");

        @GrugGenerated("holder class: never instantiated")
        private Fields() {}

        /** The field by its MCP name, or by the SRG name the launched jar gives it. */
        @GrugGenerated("which of the two names the runtime has is fixed by how it was launched")
        private static Field field(Class<?> owner, String mcpName, String srgName) {
            try {
                Field found;
                try {
                    found = owner.getDeclaredField(mcpName);
                } catch (NoSuchFieldException missing) {
                    found = owner.getDeclaredField(srgName);
                }
                found.setAccessible(true);
                return found;
            } catch (NoSuchFieldException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
