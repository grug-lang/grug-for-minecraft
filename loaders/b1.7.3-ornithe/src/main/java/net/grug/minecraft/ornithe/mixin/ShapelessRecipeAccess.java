package net.grug.minecraft.ornithe.mixin;

import net.minecraft.crafting.recipe.ShapelessRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes the ingredient list a Beta 1.7.3 shapeless recipe keeps private, which the recipe screen
 * places in the square grid its count calls for (#867).
 *
 * <p>See {@code ShapedRecipeAccess} for why an accessor rather than a field this repository
 * patches.
 */
@Mixin(ShapelessRecipe.class)
public interface ShapelessRecipeAccess {
    @Accessor("ingredients")
    List<?> grug$ingredients();
}
