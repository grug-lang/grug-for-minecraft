package net.grug.minecraft.ornithe.mixin;

import net.minecraft.block.Block;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads a block's hardness, which the game keeps in a protected field (#2439). */
@Mixin(Block.class)
public interface BlockStrengthAccess {
    @Accessor("miningTime")
    float grug$miningTime();
}
