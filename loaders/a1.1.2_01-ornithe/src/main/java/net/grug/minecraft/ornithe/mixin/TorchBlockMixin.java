package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.minecraft.block.Block;
import net.minecraft.block.TorchBlock;
import net.minecraft.world.World;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps a torch off a block that draws its own geometry or declares a shape. This version's torch
 * attaches to any block whose {@code isSolid} answers true, which a grug block does, and a torch
 * attached to a block does not power it, so a torch placed beside a Tiny TNT never primed it
 * (#2439). Later versions attach only to full cubes. {@code isSolid} itself stays as it is: {@code
 * World.hasSignal} asks it too.
 */
@GrugGenerated("a mixin: the game runs its merged body, which JaCoCo does not count here")
@Mixin(TorchBlock.class)
public class TorchBlockMixin {

    @Redirect(
            method = {"canBePlaced", "updateMetadataOnPlaced", "onAdded", "neighborChanged"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;isSolidBlock(III)Z"))
    private boolean grug$supports(World world, int x, int y, int z) {
        Block block = Block.BY_ID[world.getBlock(x, y, z)];
        if (block instanceof GrugBlock
                && (((GrugBlock) block).declaredSeeThrough()
                        || ((GrugBlock) block).declaredShape())) {
            return false;
        }
        return world.isSolidBlock(x, y, z);
    }
}
