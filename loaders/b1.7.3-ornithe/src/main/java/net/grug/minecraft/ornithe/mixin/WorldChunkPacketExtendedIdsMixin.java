package net.grug.minecraft.ornithe.mixin;

import net.minecraft.network.packet.WorldChunkPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Inflates the chunk data with room for the high bits of 12-bit ids (#3196). */
@Mixin(WorldChunkPacket.class)
public class WorldChunkPacketExtendedIdsMixin {

    @ModifyConstant(method = "read", constant = @Constant(intValue = 5))
    private int grug$halfBytesPerBlock(int halves) {
        return halves + 1;
    }
}
