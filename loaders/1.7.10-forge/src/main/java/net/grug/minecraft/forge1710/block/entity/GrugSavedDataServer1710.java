package net.grug.minecraft.forge1710.block.entity;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.Packet;
import net.minecraft.world.WorldServer;

/**
 * Sends a grug block entity's saved data to the clients that hold its chunk, which is where {@link
 * GrugSavedDataSync} asks on 1.7.10. A client's integrated server has a copy of the world of its
 * own, so both a client and a dedicated server install it.
 */
@GrugGenerated(
        "it acts on a server's block entity alone, and no 1.7.10 leg has one with a joined client;"
                + " every decision in it lives in core's GrugSavedDataSync")
public final class GrugSavedDataServer1710 implements GrugSavedDataSync.Transport {

    @Override
    public boolean onServer(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        return entity.getWorld() != null && !entity.getWorld().isRemote;
    }

    @Override
    public boolean drawsFrame(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        Block block = entity.getWorld().getBlock(entity.xCoord, entity.yCoord, entity.zCoord);
        return block instanceof GrugBlock && ((GrugBlock) block).drawsCustomGeometry();
    }

    @Override
    public void send(Object blockEntity) {
        broadcast((GrugBlockEntity) blockEntity, false);
    }

    @Override
    public void redraw(Object blockEntity) {
        broadcast((GrugBlockEntity) blockEntity, true);
    }

    private static void broadcast(GrugBlockEntity entity, boolean redraw) {
        WorldServer world = (WorldServer) entity.getWorld();
        Packet packet = entity.savedDataPacket(redraw);
        for (Object one : world.playerEntities) {
            EntityPlayerMP player = (EntityPlayerMP) one;
            if (world.getPlayerManager()
                    .isPlayerWatchingChunk(player, entity.xCoord >> 4, entity.zCoord >> 4)) {
                player.playerNetServerHandler.sendPacket(packet);
            }
        }
    }
}
