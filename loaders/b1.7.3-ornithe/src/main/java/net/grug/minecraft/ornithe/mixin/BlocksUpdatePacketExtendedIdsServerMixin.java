package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.GrugHighBlockIds;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fills the high bits the server sends with a multi block change (#3196). */
@Mixin(BlocksUpdatePacket.class)
public class BlocksUpdatePacketExtendedIdsServerMixin {
    @Inject(method = "<init>(II[SILnet/minecraft/world/World;)V", at = @At("RETURN"))
    private void grug$highIds(
            int chunkX,
            int chunkZ,
            short[] positions,
            int blockChangeCount,
            World world,
            CallbackInfo ci) {
        byte[] high = new byte[blockChangeCount];
        WorldChunk chunk = world.getChunkAt(chunkX, chunkZ);
        for (int i = 0; i < blockChangeCount; i++) {
            int x = positions[i] >> 12 & 15;
            int z = positions[i] >> 8 & 15;
            int y = positions[i] & 255;
            high[i] = (byte) (chunk.getBlockAt(x, y, z) >> 8);
        }
        // Added by BlocksUpdatePacketExtendedIdsMixin.
        ((GrugHighBlockIds) (Object) this).grug$setHighIds(high);
    }
}
