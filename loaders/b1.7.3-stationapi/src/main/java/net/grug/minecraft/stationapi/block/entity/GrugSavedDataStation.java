package net.grug.minecraft.stationapi.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.grug.minecraft.stationapi.gui.GrugScreenHandler;
import net.grug.minecraft.stationapi.server.GrugServerRun;
import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Sends a grug block entity's saved data to the joined clients on a b1.7.3 StationAPI dedicated
 * server, which is where {@link GrugSavedDataSync} asks.
 *
 * <p>A singleplayer game has no server and no second copy of the world, so it installs none: the
 * copy the script writes is the one the frame pass reads.
 */
@GrugGenerated(
        "only the dedicated-server entrypoint from #163 installs this transport, and the coverage"
                + " gate counts the pull request's client runs, not the dispatch-only server legs")
public final class GrugSavedDataStation implements GrugSavedDataSync.Transport {

    @Override
    public boolean onServer(Object blockEntity) {
        // A GUI can open on a game's own block entity, a chest say, which holds no saved data.
        return blockEntity instanceof GrugBlockEntity
                && GrugCore.getAdapter().getSide() == GrugSide.DEDICATED_SERVER;
    }

    @Override
    public boolean drawsFrame(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        if (entity.world == null) {
            return false;
        }
        Block block = Block.BLOCKS[entity.world.getBlockId(entity.x, entity.y, entity.z)];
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
        if (entity.world == null) {
            return false;
        }
        for (Object player : GrugServerRun.players()) {
            if (player instanceof PlayerEntity joined
                    && joined.currentScreenHandler instanceof GrugScreenHandler handler
                    && handler.holds(entity)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A test can tick the level a thousand times inside one of its own ticks (#780), and a pipe
     * that saves a travelling item every game tick would then queue a packet per saved field per
     * tick, which overruns this connection's megabyte and drops the player (#1191). Core holds one
     * change per block entity until the server flushes it at the end of the tick.
     */
    @Override
    public boolean defersSends() {
        return true;
    }

    @Override
    public Object levelOf(Object blockEntity) {
        return ((GrugBlockEntity) blockEntity).world;
    }

    @Override
    public void send(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        // A flush after the burst can reach a block entity the burst itself broke or replaced,
        // whose world is gone or which is no longer the one at its position by then; its data has
        // no client copy left to reach.
        if (entity.world == null
                || entity.world.getBlockEntity(entity.x, entity.y, entity.z) != entity) {
            return;
        }
        GrugServerRun.sendToWorld(entity.world, new GrugSavedDataPacket(entity));
    }

    @Override
    public void redraw(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        // Held until the flush, so like a send it can reach a block entity the tick replaced: its
        // data and its rebuild have no client copy left to reach.
        if (entity.world == null
                || entity.world.getBlockEntity(entity.x, entity.y, entity.z) != entity) {
            return;
        }
        GrugServerRun.sendToWorld(entity.world, new GrugSavedDataPacket(entity, true));
    }
}
