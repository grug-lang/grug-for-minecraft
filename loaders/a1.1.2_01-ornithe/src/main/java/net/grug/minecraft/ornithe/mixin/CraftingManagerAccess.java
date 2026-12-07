package net.grug.minecraft.ornithe.mixin;

import net.minecraft.crafting.CraftingManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/**
 * Exposes Alpha 1.1.2_01's crafting recipe list, which the game keeps in a private field and never
 * answers through a getter, so the recipe screen can index the recipes the version registers
 * (#867).
 *
 * <p>This loader's game classes come from its own mappings rather than from a patch this repository
 * keeps, so an accessor is the one way to read them without reflecting on a mapped name.
 */
@Mixin(CraftingManager.class)
public interface CraftingManagerAccess {
    @Accessor("recipes")
    List<?> grug$recipes();
}
