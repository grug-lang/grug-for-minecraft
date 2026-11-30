package net.grug.minecraft.ornithe.mixin;

import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Exposes {@code Block.getDropItemMetadata}, which is protected: it is the damage a block's drop
 * carries, which BuildCraft 2.2.14's {@code BuildCraftBlockUtil.getItemStackFromBlock} reads
 * alongside the item and the count.
 *
 * <p>This loader's game classes come from its own mappings rather than from a patch this repository
 * keeps, so an invoker is the one way to call a protected method from the adapter without
 * reflecting on a mapped name. See {@code OrnitheAdapter.getBlockDrop}.
 */
@Mixin(Block.class)
public interface BlockDropInvoker {
    @Invoker("getDropItemMetadata")
    int grug$getDropItemMetadata(int metadata);
}
