package net.grug.minecraft.ornithe.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Sends a grug block entity's saved data to the client's copy of it on Beta (#1093), which is where
 * {@link net.grug.minecraft.core.GrugSavedDataSync} asks.
 *
 * <p>Beta has no packet that carries a block entity's data, so grug has one of its own. The data is
 * what the frame pass reads, and not the block entity's inventory: the inventory has its own window
 * packets, and a client that holds an open GUI would have it reset by a copy of the server's.
 *
 * <p>Both ends register it under {@link #ID} (see {@code PacketRegisterMixin}), because a packet id
 * the receiver does not know closes the connection with "Bad packet id".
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
     * Whether the client is also told to build the block's mesh again, which a chunk-mesh block
     * needs before it reads the data. A change to saved data is sent without it, so the client only
     * reads the data and no section is rebuilt; a block that draws per frame reads it on the next
     * frame.
     */
    private boolean redraw;

    /**
     * A travel's resent packet carries a positive sequence, and the client remembers the highest it
     * applied to each world, so the wait that resent it can ask whether its packets arrived
     * (#2306). Zero is every ordinary send: those are not part of any wait.
     */
    private long sequence;

    /** The last sequence handed to a resent packet, so a later resend is always a later number. */
    private static long lastSequence;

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
        // position. Vanilla's BlockUpdatePacket and WorldChunkPacket set the same field.
        this.shouldDelay = true;
        this.x = blockEntity.x;
        this.y = blockEntity.y;
        this.z = blockEntity.z;
        this.blockId = blockEntity.world.getBlock(blockEntity.x, blockEntity.y, blockEntity.z);
        this.redraw = redraw;
        blockEntity.writeSavedData(data);
    }

    /**
     * The saved data of {@code blockEntity}, tagged with the sequence a travel's wait uses to tell
     * whether this client applied it (#2306). Only a resend uses a tagged packet: the client
     * records the number it applied, and a packet's number is never handed out twice, so a wait for
     * a later number cannot be satisfied by a packet from before the respawn.
     */
    public GrugSavedDataPacket(GrugBlockEntity blockEntity, boolean redraw, long sequence) {
        this(blockEntity, redraw);
        this.sequence = sequence;
    }

    /** The next sequence a resent packet may carry, increasing with every call. */
    public static synchronized long nextSequence() {
        return ++lastSequence;
    }

    @Override
    public void read(DataInputStream in) throws IOException {
        x = in.readInt();
        y = in.readInt();
        z = in.readInt();
        blockId = in.readInt();
        redraw = in.readBoolean();
        sequence = in.readLong();
        data = NbtIo.read(in);
    }

    @Override
    public void write(DataOutputStream out) throws IOException {
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
        out.writeInt(blockId);
        out.writeBoolean(redraw);
        out.writeLong(sequence);
        NbtIo.write(data, out);
    }

    /**
     * Applies the data to the client's copy of the block entity, which the frame pass reads from
     * the next frame on. A client that has not loaded the block's chunk yet has no copy to update,
     * and reads the data the chunk carries when it does. The block at the position has to be the
     * one the packet was sent for, or a packet that arrives after the block changed, which the next
     * test's fixture does, would write one block's data into another's.
     */
    @Override
    public void handle(PacketHandler handler) {
        if (!GrugSavedDataSync.appliesOn(GrugCore.getAdapter().getSide())) {
            return;
        }
        Object level = GrugCore.getAdapter().getLevel();
        if (!(level instanceof World)) {
            return;
        }
        World world = (World) level;
        if (world.getBlock(x, y, z) != blockId) {
            return;
        }
        // The client holds the block this packet is for, so a travel's wait may count it as applied
        // (#2306). The position's block matching is what proves the client's chunk arrived: a
        // packet for a chunk the client does not hold reads as air here and is dropped, and the
        // wait then keeps asking rather than reporting arrival with the data lost.
        appliedTo(world, sequence);
        BlockEntity blockEntity = world.getBlockEntity(x, y, z);
        if (blockEntity instanceof GrugBlockEntity) {
            ((GrugBlockEntity) blockEntity).readSavedData(data);
            remember(world, x, y, z, blockId, data);
            if (redraw) {
                // The client builds its own mesh again from the data it just read, which is the
                // local world's mark, not a packet: the data travels server to client only.
                GrugCore.getAdapter().redraw(blockEntity);
            }
        }
    }

    /**
     * The last data this client received for each grug block entity of the world it is joined to,
     * so a copy the game makes again at the same place for the same block starts from it. The
     * client drops and remakes its block entities in a chunk region a later region packet covers,
     * which leaves the new copy empty and waiting for a send that already came, and a chunk-mesh
     * block such as the redstone engine then stays drawn from empty data (#1040).
     *
     * <p>The cache belongs to one world object, so a reconnect or a world change starts with none,
     * and it holds at most one entry per position: data for another block at the position replaces
     * it, so it never grows past the grug block entities the world holds.
     */
    private static final java.util.Map<
                    World, java.util.Map<Long, java.util.Map.Entry<Integer, NbtCompound>>>
            RECEIVED = new java.util.WeakHashMap<>();

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    /**
     * The highest tagged sequence this client applied to each world. A travel's wait resends the
     * destination's data tagged with numbers it made up itself and waits for this to reach the last
     * one (#2306). It belongs to one world object, so a respawn that replaces the client's world
     * starts at 0 again and the answer about the level it left cannot end the wait.
     */
    private static final java.util.Map<World, Long> APPLIED = new java.util.WeakHashMap<>();

    private static synchronized void appliedTo(World world, long sequence) {
        if (sequence <= 0) {
            return;
        }
        Long applied = APPLIED.get(world);
        if (applied == null || applied < sequence) {
            APPLIED.put(world, sequence);
        }
    }

    /** The highest tagged sequence this client applied to the world, or 0 when it applied none. */
    public static synchronized long applied(World world) {
        Long applied = APPLIED.get(world);
        return applied == null ? 0L : applied;
    }

    private static synchronized void remember(
            World world, int x, int y, int z, int blockId, NbtCompound data) {
        RECEIVED.computeIfAbsent(world, w -> new java.util.HashMap<>())
                .put(key(x, y, z), new java.util.AbstractMap.SimpleEntry<>(blockId, data));
    }

    /** The data this client last received for the block at the position, or null. */
    public static synchronized NbtCompound received(World world, int x, int y, int z, int blockId) {
        java.util.Map<Long, java.util.Map.Entry<Integer, NbtCompound>> held = RECEIVED.get(world);
        java.util.Map.Entry<Integer, NbtCompound> entry =
                held == null ? null : held.get(key(x, y, z));
        return entry != null && entry.getKey() == blockId ? entry.getValue() : null;
    }

    /**
     * Forgets what this client received at a position, so a block placed there later starts with no
     * data even when it is the same block id (#2086). The loader calls this when the block at the
     * position goes, which is what tells a block made again for the same block from a different
     * block that uses the same id.
     */
    public static synchronized void forget(World world, int x, int y, int z) {
        java.util.Map<Long, java.util.Map.Entry<Integer, NbtCompound>> held = RECEIVED.get(world);
        if (held != null) {
            held.remove(key(x, y, z));
        }
    }

    /**
     * The size the game's network queue counts this packet as. It is worked out from what is
     * written, because the data is a variable amount of NBT and the queue's limit decides when the
     * server sends the next chunk.
     */
    @Override
    public int getSize() {
        ByteArrayOutputStream counted = new ByteArrayOutputStream();
        try {
            write(new DataOutputStream(counted));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return counted.size();
    }
}
