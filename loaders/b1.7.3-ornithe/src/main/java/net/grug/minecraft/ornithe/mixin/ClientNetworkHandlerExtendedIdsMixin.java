package net.grug.minecraft.ornithe.mixin;

import net.grug.minecraft.ornithe.GrugHighBlockIds;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.network.packet.BlocksUpdatePacket;
import net.minecraft.world.chunk.WorldChunk;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;

/** Applies a multi block change with its 12-bit ids (#3196). */
@Mixin(ClientNetworkHandler.class)
public class ClientNetworkHandlerExtendedIdsMixin {
    @Shadow private MultiplayerWorld world;

    /**
     * @reason ids above 255 (#3196) @author grug
     */
    @Overwrite
    public void handleBlocksUpdate(BlocksUpdatePacket packet) {
        WorldChunk chunk = world.getChunkAt(packet.chunkX, packet.chunkZ);
        int originX = packet.chunkX * 16;
        int originZ = packet.chunkZ * 16;

        for (int i = 0; i < packet.blockChangeCount; i++) {
            int position = packet.positions[i];
            int x = position >> 12 & 15;
            int z = position >> 8 & 15;
            int y = position & 0xFF;
            chunk.setBlockWithMetadataAt(
                    x, y, z, ((GrugHighBlockIds) packet).grug$blockId(i), packet.blockMetadata[i]);
            world.clearBlockResets(x + originX, y, z + originZ, x + originX, y, z + originZ);
            world.notifyRegionChanged(x + originX, y, z + originZ, x + originX, y, z + originZ);
        }
    }
}
