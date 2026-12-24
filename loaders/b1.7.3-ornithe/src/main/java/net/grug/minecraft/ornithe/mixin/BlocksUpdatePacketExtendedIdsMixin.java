package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.GrugHighBlockIds;
import net.minecraft.network.packet.BlocksUpdatePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Adds the high bits of 12-bit ids to a multi block change, one byte per change (#3196). */
@Mixin(BlocksUpdatePacket.class)
public class BlocksUpdatePacketExtendedIdsMixin implements GrugHighBlockIds {
    @Shadow public byte[] blockIds;
    @Shadow public int blockChangeCount;

    @Unique byte[] grug$highIds;

    @Override
    public void grug$setHighIds(byte[] high) {
        grug$highIds = high;
    }

    @Override
    public int grug$blockId(int change) {
        return (blockIds[change] & 255) | (grug$highIds[change] & 0xF) << 8;
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void grug$readHighIds(DataInputStream input, CallbackInfo ci) throws IOException {
        grug$highIds = new byte[blockChangeCount];
        input.readFully(grug$highIds);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void grug$writeHighIds(DataOutputStream output, CallbackInfo ci) throws IOException {
        output.write(grug$highIds);
    }

    @Inject(method = "getSize", at = @At("RETURN"), cancellable = true)
    private void grug$size(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(cir.getReturnValue() + blockChangeCount);
    }
}
