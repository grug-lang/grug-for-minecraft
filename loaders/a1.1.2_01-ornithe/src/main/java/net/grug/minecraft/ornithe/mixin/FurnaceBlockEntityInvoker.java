package net.grug.minecraft.ornithe.mixin;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes Alpha 1.1.2_01's furnace tables, which the version keeps in two private methods: the one
 * that maps an input id to its smelted output and the one that answers an item's burn time. The
 * recipe screen's smelting and fuel categories ask them instead of repeating the tables (#867).
 *
 * <p>See {@code CraftingManagerAccess} for why an invoker.
 */
@Mixin(FurnaceBlockEntity.class)
public interface FurnaceBlockEntityInvoker {
    @Invoker("getResult")
    int grug$getResult(int inputId);

    @Invoker("getFuelTime")
    int grug$getFuelTime(ItemStack stack);
}
