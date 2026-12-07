package net.grug.minecraft.stationapi.mixin;

import net.minecraft.item.ItemStack;
import net.minecraft.recipe.ShapedRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the grid a Beta 1.7.3 shaped recipe keeps private under this loader's yarn names: its
 * width and height place its ingredients in the recipe screen's three by three grid, and the
 * ingredient array is the cells themselves (#867).
 *
 * <p>See {@code SoundManagerAccess} for why an accessor rather than a field this repository
 * patches.
 */
@Mixin(ShapedRecipe.class)
public interface ShapedRecipeAccess {
    @Accessor("width")
    int grug$width();

    @Accessor("height")
    int grug$height();

    @Accessor("input")
    ItemStack[] grug$input();
}
