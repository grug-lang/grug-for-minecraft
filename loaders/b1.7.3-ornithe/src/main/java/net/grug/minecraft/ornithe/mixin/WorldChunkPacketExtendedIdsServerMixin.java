package net.grug.minecraft.ornithe.mixin;

import net.minecraft.network.packet.WorldChunkPacket;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Deflates the chunk data into room for the high bits of 12-bit ids (#3196). */
@Mixin(WorldChunkPacket.class)
public class WorldChunkPacketExtendedIdsServerMixin {

    @ModifyConstant(
            method = "<init>(IIIIIILnet/minecraft/world/World;)V",
            constant = @Constant(intValue = 5))
    private int grug$halfBytesPerBlock(int halves) {
        return halves + 1;
    }
}
