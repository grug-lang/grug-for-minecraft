package net.grug.minecraft.ornithe.mixin;

import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.nbt.NbtCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game saves the block an arrow is stuck in as a byte, so an arrow in a block above 255 would
 * come loose once its chunk is loaded again (#3196).
 */
@Mixin(ArrowEntity.class)
public class ArrowEntityExtendedIdsMixin {
    @Shadow private int block;

    @Inject(method = "writeCustomNbt", at = @At("TAIL"))
    private void grug$saveHighBlock(NbtCompound nbt, CallbackInfo ci) {
        if (block > 255) {
            nbt.putByte("inTileAdd", (byte) (block >> 8));
        }
    }

    @Inject(method = "readCustomNbt", at = @At("TAIL"))
    private void grug$loadHighBlock(NbtCompound nbt, CallbackInfo ci) {
        block |= (nbt.getByte("inTileAdd") & 15) << 8;
    }
}
