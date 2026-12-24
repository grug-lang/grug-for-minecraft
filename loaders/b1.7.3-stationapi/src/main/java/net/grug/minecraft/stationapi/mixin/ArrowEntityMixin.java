package net.grug.minecraft.stationapi.mixin;

import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.nbt.NbtCompound;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game saves the block an arrow is stuck in as a byte, and every grug block's id is above 255,
 * so an arrow in one would come loose once its chunk is loaded again (#3219). StationAPI does not
 * change this. Its block ids have no upper bound worth a narrower mask than a whole byte.
 */
@Mixin(ArrowEntity.class)
public class ArrowEntityMixin {
    @Shadow private int blockId;

    @Inject(method = "writeNbt", at = @At("TAIL"))
    private void grug$saveHighBlock(NbtCompound nbt, CallbackInfo ci) {
        if (blockId > 255) {
            nbt.putByte("inTileAdd", (byte) (blockId >> 8));
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void grug$loadHighBlock(NbtCompound nbt, CallbackInfo ci) {
        blockId |= (nbt.getByte("inTileAdd") & 255) << 8;
    }
}
