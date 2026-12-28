package net.grug.minecraft.forge1122.block.entity;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.client.GrugContainer1122;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.WorldServer;

/**
 * Sends a grug block entity's saved data to the client's copy of it, which is where {@link
 * GrugSavedDataSync} asks. 1.12.2 always simulates on a server, integrated or dedicated, and the
 * client keeps its own copy of the block entity, so this is installed on both.
 */
public final class GrugBlockEntitySync1122 implements GrugSavedDataSync.Transport {

    @Override
    public boolean onServer(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        return entity.getWorld() != null && !entity.getWorld().isRemote;
    }

    @Override
    public boolean drawsFrame(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        GrugBlock block = (GrugBlock) entity.getBlockType();
        return block.drawsCustomGeometry();
    }

    @Override
    public boolean guiOpen(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        for (EntityPlayer player : entity.getWorld().playerEntities) {
            if (player.openContainer instanceof GrugContainer1122
                    && ((GrugContainer1122) player.openContainer).blockInventory() == entity) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void send(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        broadcast(entity, entity.getUpdatePacket());
    }

    @Override
    public void redraw(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        NBTTagCompound tag = entity.getUpdateTag();
        tag.setBoolean(GrugBlockEntity.REDRAW_TAG, true);
        broadcast(entity, new SPacketUpdateTileEntity(entity.getPos(), 0, tag));
    }

    /** Sends one packet to the players watching the chunk the block entity is in. */
    private static void broadcast(GrugBlockEntity entity, SPacketUpdateTileEntity packet) {
        PlayerChunkMapEntry entry =
                ((WorldServer) entity.getWorld())
                        .getPlayerChunkMap()
                        .getEntry(entity.getPos().getX() >> 4, entity.getPos().getZ() >> 4);
        if (entry != null) {
            entry.sendPacket(packet);
        }
    }
}
