package net.grug.minecraft.ornithe.mixin;

import net.minecraft.crafting.recipe.ShapedRecipe;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the grid a Beta 1.7.3 shaped recipe keeps private: its width and height place its
 * ingredients in the recipe screen's three by three grid, and the ingredient array is the cells
 * themselves (#867).
 *
 * <p>This loader's game classes come from its own mappings rather than from a patch this repository
 * keeps, so an accessor is the one way to read them without reflecting on a mapped name. See {@code
 * OrnitheRecipeIndex}.
 */
@Mixin(ShapedRecipe.class)
public interface ShapedRecipeAccess {
    @Accessor("width")
    int grug$width();

    @Accessor("height")
    int grug$height();

    @Accessor("ingredients")
    ItemStack[] grug$ingredients();
}
