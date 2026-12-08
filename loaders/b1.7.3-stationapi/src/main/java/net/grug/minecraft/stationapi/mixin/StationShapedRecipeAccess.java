package net.grug.minecraft.stationapi.mixin;

import com.mojang.datafixers.util.Either;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.modificationstation.stationapi.api.tag.TagKey;
import net.modificationstation.stationapi.impl.recipe.StationShapedRecipe;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes the grid a StationAPI shaped recipe keeps private, which the recipe screen places in its
 * three by three grid (#867).
 *
 * <p>StationAPI loads vanilla and modded recipes from JSON as its own recipe class, which
 * implements the game's recipe interface rather than extending the vanilla class, so the recipe
 * screen cannot read it the way it reads the game's own recipes.
 *
 * <p>See {@code ShapedRecipeAccess} for why an accessor.
 */
@Mixin(StationShapedRecipe.class)
public interface StationShapedRecipeAccess {
    @Accessor("grid")
    Either<TagKey<Item>, ItemStack>[] grug$grid();
}
