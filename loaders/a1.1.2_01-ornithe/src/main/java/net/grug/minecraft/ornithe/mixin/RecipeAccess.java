package net.grug.minecraft.ornithe.mixin;

import net.minecraft.crafting.Recipe;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the grid Alpha 1.1.2_01 keeps private in its one recipe class: its width and height place
 * its ingredients in the recipe screen's three by three grid, the ingredient ids are the cells
 * themselves, and the result is the stack the recipe yields (#867).
 *
 * <p>See {@code CraftingManagerAccess} for why an accessor.
 */
@Mixin(Recipe.class)
public interface RecipeAccess {
    @Accessor("width")
    int grug$width();

    @Accessor("height")
    int grug$height();

    @Accessor("ingredients")
    int[] grug$ingredients();

    @Accessor("result")
    ItemStack grug$result();
}
