package net.grug.minecraft.ornithe.mixin;

import net.minecraft.network.packet.BlockUpdatePacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Sends the block id of a block change as two bytes, for 12-bit ids (#3196). */
@Mixin(BlockUpdatePacket.class)
public class BlockUpdatePacketExtendedIdsMixin {

    @Redirect(
            method = "read",
            at = @At(value = "INVOKE", target = "Ljava/io/DataInputStream;read()I", ordinal = 1))
    private int grug$readId(DataInputStream input) throws IOException {
        return input.readUnsignedShort();
    }

    @Redirect(
            method = "write",
            at = @At(value = "INVOKE", target = "Ljava/io/DataOutputStream;write(I)V", ordinal = 1))
    private void grug$writeId(DataOutputStream output, int id) throws IOException {
        output.writeShort(id);
    }

    @ModifyConstant(method = "getSize", constant = @Constant(intValue = 11))
    private int grug$size(int size) {
        return size + 1;
    }
}
