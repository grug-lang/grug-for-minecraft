package net.grug.minecraft.stationapi.mixin;

import com.mojang.datafixers.util.Either;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.tag.TagKey;
import net.modificationstation.stationapi.impl.recipe.StationShapelessRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the ingredient list a StationAPI shapeless recipe keeps private, which the recipe screen
 * places in the square grid its count calls for (#867).
 *
 * <p>See {@code StationShapedRecipeAccess} for why these recipes need their own accessor, and
 * {@code ShapelessRecipeAccess} for why an accessor rather than a copy of the game's recipe.
 */
@Mixin(StationShapelessRecipe.class)
public interface StationShapelessRecipeAccess {
    @Accessor("ingredients")
    Either<TagKey<Item>, ItemStack>[] grug$ingredients();
}
