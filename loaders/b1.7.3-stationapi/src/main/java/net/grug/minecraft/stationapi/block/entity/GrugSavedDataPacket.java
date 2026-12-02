package net.grug.minecraft.stationapi.block.entity;

import net.grug.minecraft.core.GrugClientDataCache;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.NetworkHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Sends a grug block entity's saved data to the client's copy of it on StationAPI (#1093), which is
 * where {@link net.grug.minecraft.core.GrugSavedDataSync} asks.
 *
 * <p>This version has no packet that carries a block entity's data, so grug has one of its own. The
 * data is what the frame pass reads, and not the block entity's inventory: the inventory has its
 * own window packets, and a client that holds an open GUI would have it reset by a copy of the
 * server's.
 *
 * <p>Both ends register it under {@link #ID} (see {@code InitListener}), because a packet id the
 * receiver does not know closes the connection with "Bad packet id".
 */
@GrugGenerated(
        "the game's packet type: its registration and its hand-off to the game's handlers need a"
                + " running game")
public class GrugSavedDataPacket extends Packet {
    /** Vanilla uses 0 to 6, 10 to 34, 50 to 53, 59, 100 to 108, 130, 255 and more; 151 is free. */
    public static final int ID = 151;

    private int x;
    private int y;
    private int z;

    /** The block the data belongs to, so a packet cannot write it into a different block. */
    private int blockId;

    private NbtCompound data = new NbtCompound();

    /**
     * The data this client last received per position and block, as bytes so a copy that reads it
     * shares nothing with the copy that was given it (#1354). See {@link GrugClientDataCache}.
     */
    private static final GrugClientDataCache<byte[]> RECEIVED = new GrugClientDataCache<>(4096);

    /**
     * Whether the client is also told to build the block's mesh again, which a chunk-mesh block
     * needs before it reads the data. A change to saved data is sent without it, so the client only
     * reads the data and no section is rebuilt; a block that draws per frame reads it on the next
     * frame.
     */
    private boolean redraw;

    /** Remembers data received for a block at a position, in a world, before it is applied. */
    @GrugGenerated("reaches the game's NBT writer, which only a running game has")
    private static void remember(World world, int x, int y, int z, int blockId, NbtCompound data) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            NbtIo.write(data, new DataOutputStream(bytes));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        RECEIVED.put(world, x, y, z, blockId, bytes.toByteArray());
    }

    /** A copy of the data last received at the position for that block, or null when none. */
    @GrugGenerated("reaches the game's NBT reader, which only a running game has")
    public static NbtCompound lastReceived(World world, int x, int y, int z, int blockId) {
        byte[] bytes = RECEIVED.get(world, x, y, z, blockId);
        if (bytes == null) return null;
        try {
            return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Forgets what this client received at a position, so a block placed there later starts with no
     * data even when it is the same block id (#2086). The loader calls this when the block at the
     * position goes, which is what tells a block made again for the same block from a different
     * block that uses the same id.
     */
    public static void forget(World world, int x, int y, int z) {
        RECEIVED.remove(world, x, y, z);
    }

    /** Empty, for the game's packet table, which makes one of each packet to read it into. */
    public GrugSavedDataPacket() {}

    /** The saved data of {@code blockEntity}, for the clients that hold its chunk. */
    public GrugSavedDataPacket(GrugBlockEntity blockEntity) {
        this(blockEntity, false);
    }

    /**
     * The saved data of {@code blockEntity}, and whether the client also has to build the block's
     * mesh again with it.
     */
    public GrugSavedDataPacket(GrugBlockEntity blockEntity, boolean redraw) {
        // The game queues a block change as delayed data, and this packet describes that block, so
        // it has to share the queue: a packet on the normal queue is drained first and arrives
        // before the block exists, and the handler below drops it for a different block at the
        // position. Vanilla's block change and chunk packets set the same field.
        this.worldPacket = true;
        this.x = blockEntity.x;
        this.y = blockEntity.y;
        this.z = blockEntity.z;
        this.blockId = blockEntity.world.getBlockId(blockEntity.x, blockEntity.y, blockEntity.z);
        this.redraw = redraw;
        blockEntity.writeSavedData(data);
    }

    @Override
    public void read(DataInputStream in) {
        // The mapped signature declares no IOException; the connection's reader catches any
        // Exception and closes the connection, so a wrapped one ends it the same way.
        try {
            x = in.readInt();
            y = in.readInt();
            z = in.readInt();
            blockId = in.readInt();
            redraw = in.readBoolean();
            data = NbtIo.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void write(DataOutputStream out) {
        try {
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            out.writeInt(blockId);
            out.writeBoolean(redraw);
            NbtIo.write(data, out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Applies the data to the client's copy of the block entity, which the frame pass reads from
     * the next frame on. A client that has not loaded the block's chunk yet has no copy to update,
     * and reads the data the chunk carries when it does. The block at the position has to be the
     * one the packet was sent for, or a packet that arrives after the block changed, which the next
     * test's fixture does, would write one block's data into another's.
     */
    @Override
    public void apply(NetworkHandler handler) {
        if (!GrugSavedDataSync.appliesOn(GrugCore.getAdapter().getSide())) {
            return;
        }
        Object level = GrugCore.getAdapter().getLevel();
        if (!(level instanceof World)) {
            return;
        }
        World world = (World) level;
        // Remembered before the block check, for the block the packet was sent for: a copy made
        // later for that block starts from it, which a packet that arrived first would otherwise
        // have lost.
        remember(world, x, y, z, blockId, data);
        if (world.getBlockId(x, y, z) != blockId) {
            return;
        }
        BlockEntity blockEntity = world.getBlockEntity(x, y, z);
        if (blockEntity instanceof GrugBlockEntity) {
            ((GrugBlockEntity) blockEntity).readSavedData(data);
            if (redraw) {
                // The client builds its own mesh again from the data it just read, which is the
                // local world's mark, not a packet: the data travels server to client only.
                GrugCore.getAdapter().redraw(blockEntity);
            }
        }
    }

    /**
     * The size the game's network queue counts this packet as. It is worked out from what is
     * written, because the data is a variable amount of NBT and the queue's limit decides when the
     * server sends the next chunk.
     */
    @Override
    public int size() {
        ByteArrayOutputStream counted = new ByteArrayOutputStream();
        write(new DataOutputStream(counted));
        return counted.size();
    }
}
