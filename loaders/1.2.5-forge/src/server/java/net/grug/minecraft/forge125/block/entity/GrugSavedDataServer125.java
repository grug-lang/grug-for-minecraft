package net.grug.minecraft.forge125.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.forge125.GrugServerRun;
import net.grug.minecraft.forge125.block.GrugBlock;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.Block;

/**
 * Sends a grug block entity's saved data to the joined clients on a 1.2.5 dedicated server, which
 * is where {@link GrugSavedDataSync} asks.
 *
 * <p>This half lives in the server's own sources because the player list is in classes a client
 * never loads. A singleplayer 1.2.5 game has no server and no second copy of the world, so it
 * installs none: the copy the script writes is the one the frame pass reads.
 */
@GrugGenerated(
        "the 1.2.5 dedicated server's saved-data transport: no test the coverage gate counts can"
                + " reach it, since only the multiplayer job runs a server and a pull request skips"
                + " that job; every decision in it lives in core's GrugSavedDataSync")
public final class GrugSavedDataServer125 implements GrugSavedDataSync.Transport {

    @Override
    public boolean onServer(Object blockEntity) {
        // A GUI can open on a game's own block entity, a chest say, which holds no saved data.
        return blockEntity instanceof GrugBlockEntity
                && GrugCore.getAdapter().getSide() == GrugSide.DEDICATED_SERVER;
    }

    @Override
    public boolean drawsFrame(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        if (entity.worldObj == null) {
            return false;
        }
        Block block =
                Block.blocksList[
                        entity.worldObj.getBlockId(entity.xCoord, entity.yCoord, entity.zCoord)];
        return block instanceof GrugBlock && ((GrugBlock) block).drawsCustomGeometry();
    }

    /**
     * Whether a joined player has this block entity's GUI open, whose progress bars read its saved
     * numbers. A plain-cube machine draws no frame, so its screen would otherwise keep the values
     * its copy held when it opened (#3037).
     */
    @Override
    public boolean guiOpen(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        return entity.worldObj != null && GrugServerRun.hasOpenGui(entity);
    }

    @Override
    public void send(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        GrugServerRun.sendToWorld(entity.worldObj, new GrugSavedDataPacket(entity));
    }

    @Override
    public void redraw(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        GrugServerRun.sendToWorld(entity.worldObj, new GrugSavedDataPacket(entity, true));
    }
}
