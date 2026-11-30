package net.grug.minecraft.stationapi.mixin;

import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@code Block.getDroppedItemMeta}, which this version leaves protected: it is the damage a
 * block's drop carries, which BuildCraft 2.2.14's {@code BuildCraftBlockUtil.getItemStackFromBlock}
 * reads alongside the item and the count.
 *
 * <p>See {@code StationApiAdapter.getBlockDrop}.
 */
@Mixin(Block.class)
public interface BlockDropInvoker {
    @Invoker("getDroppedItemMeta")
    int grug$getDroppedItemMeta(int metadata);
}
