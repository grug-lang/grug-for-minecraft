package net.grug.minecraft.stationapi.mixin;

import net.minecraft.recipe.ShapelessRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes the ingredient list a Beta 1.7.3 shapeless recipe keeps private under this loader's yarn
 * names, which the recipe screen places in the square grid its count calls for (#867).
 *
 * <p>See {@code ShapedRecipeAccess} for why an accessor.
 */
@Mixin(ShapelessRecipe.class)
public interface ShapelessRecipeAccess {
    @Accessor("input")
    List<?> grug$input();
}
