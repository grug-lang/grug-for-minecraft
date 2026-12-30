package net.grug.minecraft.ornithe.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.ServerOrnitheAdapter;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.control.GrugControlAlpha;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketHandler;
import net.minecraft.world.World;

import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * Sends a grug block entity's saved data to the joined clients on an Alpha dedicated server, which
 * is where {@link GrugSavedDataSync} asks.
 *
 * <p>The players are reached through the block entity's own world, and each player's connection by
 * type: this layer is compiled against the a1.1.2_01 client, which has no server classes, so the
 * server's player manager and player handler cannot be named here. The fields are found the way
 * {@code GrugControlAlpha} finds a connection, by what they hold rather than by what they are
 * called, since the game's names are obfuscated at run time.
 *
 * <p>A singleplayer Alpha game has no server and no second copy of the world, so it installs none:
 * the copy the script writes is the one the frame pass reads.
 */
@GrugGenerated(
        "only the dedicated-server entrypoint installs this transport, and the coverage gate counts"
                + " the pull request's client runs, not the dispatch-only server legs; its player"
                + " list is reachable only through the game's own classes, which this layer is not"
                + " compiled against")
public final class GrugSavedDataAlpha implements GrugSavedDataSync.Transport {

    @Override
    public boolean onServer(Object blockEntity) {
        // A GUI can open on a game's own block entity, a chest say, which holds no saved data.
        return blockEntity instanceof GrugBlockEntity
                && GrugCore.getAdapter().getSide() == GrugSide.DEDICATED_SERVER;
    }

    /**
     * A test can tick the level a thousand times inside one of its own ticks (#780), and a pipe
     * that saves a travelling item every game tick would then queue a packet per saved field per
     * tick, which overruns this connection's megabyte and drops the player (#1191). Core holds one
     * change per block entity until {@code GrugServerRun} flushes it, so the client is sent the
     * state the burst ended in, which is the only one its frame pass can draw.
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
    public boolean drawsFrame(Object blockEntity) {
        GrugBlockEntity entity = (GrugBlockEntity) blockEntity;
        if (entity.world == null) {
            return false;
        }
        Block block = Block.BY_ID[entity.world.getBlock(entity.x, entity.y, entity.z)];
        return block instanceof GrugBlock && ((GrugBlock) block).drawsCustomGeometry();
    }

    /**
     * Whether a joined player has this block entity's GUI open, whose progress bars read its saved
     * numbers. A plain-cube machine draws no frame, so its screen would otherwise keep the values
     * its copy held when it opened (#3037).
     */
    @Override
    public boolean guiOpen(Object blockEntity) {
        return ServerOrnitheAdapter.hasOpenGui(blockEntity);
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
        sendPacket(entity.world, new GrugSavedDataPacket(entity));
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
        sendPacket(entity.world, new GrugSavedDataPacket(entity, true));
    }

    /**
     * Sends {@code packet} to every player in {@code world}, and to no one else: the packet carries
     * a position, and a client in another world applies it to whatever block sits at those
     * coordinates in its own. That is the block entity's own world rather than the server's first
     * one, the same rule the other four loaders follow through their server's player manager; Alpha
     * has one world, so the two agree there today, and the block entity's is the one that stays
     * right if it ever has more.
     */
    private static void sendPacket(World world, GrugSavedDataPacket packet) {
        if (world == null) {
            return;
        }
        for (Object player : new ArrayList<>(world.players)) {
            Connection connection = connectionOf(player);
            if (connection == null) {
                connection = GrugControlAlpha.connectionFor((PlayerEntity) player);
            }
            if (connection != null) {
                connection.send(packet);
            }
        }
    }

    /** The connection a player holds, or null before it has one. */
    private static Connection connectionOf(Object player) {
        for (Class<?> type = player.getClass();
                type != null && !isJdk(type);
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                field.setAccessible(true);
                if (field.getType() == Connection.class) {
                    return (Connection) get(field, player);
                }
                if (PacketHandler.class.isAssignableFrom(field.getType())) {
                    Connection connection = connectionIn(get(field, player));
                    if (connection != null) {
                        return connection;
                    }
                }
            }
        }
        return null;
    }

    /** The connection a network handler holds, or null. */
    private static Connection connectionIn(Object holder) {
        if (holder == null) {
            return null;
        }
        for (Class<?> type = holder.getClass();
                type != null && !isJdk(type);
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getType() == Connection.class) {
                    field.setAccessible(true);
                    return (Connection) get(field, holder);
                }
            }
        }
        return null;
    }

    private static Object get(Field field, Object holder) {
        try {
            return field.get(holder);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("cannot read " + field + " to find the connection", e);
        }
    }

    /** Whether the walk has left the game's classes, whose fields are not ours to open. */
    private static boolean isJdk(Class<?> type) {
        return type.getName().startsWith("java.");
    }
}
