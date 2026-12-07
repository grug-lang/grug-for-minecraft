package net.grug.minecraft.stationapi.mixin;

import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes the furnace's burn table, which Beta 1.7.3 keeps in a private method under this loader's
 * yarn names, so the recipe screen's fuel category can ask what each item burns for instead of
 * repeating the table (#867).
 *
 * <p>See {@code BlockDropInvoker} for why an invoker.
 */
@Mixin(FurnaceBlockEntity.class)
public interface FurnaceBlockEntityInvoker {
    @Invoker("getFuelTime")
    int grug$getFuelTime(ItemStack stack);
}
