package net.grug.minecraft.forge125.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugPacketDirection;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge125.control.GrugPacketRegister;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.CompressedStreamTools;
import net.minecraft.src.NBTTagCompound;
import net.minecraft.src.NetHandler;
import net.minecraft.src.Packet;
import net.minecraft.src.TileEntity;
import net.minecraft.src.World;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Sends a grug block entity's saved data to the client's copy of it (#1093), which is where {@link
 * net.grug.minecraft.core.GrugSavedDataSync} asks on 1.2.5.
 *
 * <p>The packet is grug's own because this version has none that carries data: {@code
 * Packet132TileEntityData} holds three ints and an action type, and its handler only hands those to
 * a sign, a mob spawner or a tile entity's own {@code onDataPacket}. The data is what the frame
 * pass reads, and not the block entity's inventory: the inventory has its own window packets, and a
 * client that holds an open GUI would have it reset by a copy of the server's.
 *
 * <p>Both ends register it under {@link #ID} ({@link #register}), because a packet id the receiver
 * does not know closes the connection.
 */
@GrugGenerated(
        "the game's packet type: its registration and its hand-off to the game's handlers need a"
                + " running game")
public class GrugSavedDataPacket extends Packet {
    /**
     * Vanilla and Forge use 0 to 26, 28 to 43, 50 to 54, 60, 61, 70, 71 and 100 to 108; 151 is
     * free.
     */
    public static final int ID = 151;

    private int x;
    private int y;
    private int z;

    /** The block the data belongs to, so a packet cannot write it into a different block. */
    private int blockId;

    NBTTagCompound data = new NBTTagCompound();

    /**
     * Whether the client is also told to build the block's mesh again, which a chunk-mesh block
     * needs before it reads the data. A change to saved data is sent without it, so the client only
     * reads the data and no section is rebuilt; a block that draws per frame reads it on the next
     * frame.
     */
    private boolean redraw;

    /**
     * A travel's resent packet carries a positive sequence, which marks it as part of a wait: the
     * client remembers the position of every tagged packet it applied to each world, so the wait
     * that resent it can ask how many arrived (#3101). Zero is every ordinary send: those are not
     * part of any wait.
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
        // The game queues a block change as chunk data, and this packet describes that block, so
        // it has to share the queue: a packet on the normal queue is drained first and arrives
        // before the block exists, and the handler below drops it for a different block at the
        // position. Vanilla's Packet53BlockChange sets the same field.
        this.isChunkDataPacket = true;
        this.x = blockEntity.xCoord;
        this.y = blockEntity.yCoord;
        this.z = blockEntity.zCoord;
        this.blockId =
                blockEntity.worldObj.getBlockId(
                        blockEntity.xCoord, blockEntity.yCoord, blockEntity.zCoord);
        this.redraw = redraw;
        blockEntity.writeSavedData(data);
    }

    /**
     * The saved data of {@code blockEntity}, tagged with the sequence that tells a travel's wait
     * this packet belongs to it (#3101). Only a resend uses a tagged packet: the client records the
     * position it applied, and the record belongs to the world it was applied to, so a packet from
     * before a respawn cannot satisfy a wait for the new world.
     */
    public GrugSavedDataPacket(GrugBlockEntity blockEntity, boolean redraw, long sequence) {
        this(blockEntity, redraw);
        this.sequence = sequence;
    }

    /** The next sequence a resent packet may carry, increasing with every call. */
    public static synchronized long nextSequence() {
        return ++lastSequence;
    }

    /**
     * Registers the packet in the game's packet table. Both ends need it there, because an id the
     * receiver does not know closes the connection, but only the server may send it and only a
     * client applies it.
     */
    public static void register() {
        GrugPacketRegister.register(
                ID, GrugSavedDataPacket.class, GrugPacketDirection.SERVER_TO_CLIENT);
    }

    @Override
    public void readPacketData(DataInputStream in) throws IOException {
        x = in.readInt();
        y = in.readInt();
        z = in.readInt();
        blockId = in.readInt();
        redraw = in.readBoolean();
        sequence = in.readLong();
        byte[] compressed = new byte[in.readInt()];
        in.readFully(compressed);
        data = CompressedStreamTools.decompress(compressed);
    }

    @Override
    public void writePacketData(DataOutputStream out) throws IOException {
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
        out.writeInt(blockId);
        out.writeBoolean(redraw);
        out.writeLong(sequence);
        // Not the game's writeNBTTagCompound, whose signed short length cannot hold more than
        // 32767 compressed bytes (#3184).
        byte[] compressed = CompressedStreamTools.compress(data);
        out.writeInt(compressed.length);
        out.write(compressed);
    }

    /**
     * Applies the data to the client's copy of the block entity, which the frame pass reads from
     * the next frame on. A client that has not loaded the block's chunk yet has no copy to update,
     * and reads the data the chunk carries when it does. The block at the position has to be the
     * one the packet was sent for, or a packet that arrives after the block changed, which the next
     * test's fixture does, would write one block's data into another's.
     */
    @Override
    public void processPacket(NetHandler handler) {
        if (!GrugSavedDataSync.appliesOn(GrugCore.getAdapter().getSide())) {
            return;
        }
        Object level = GrugCore.getAdapter().getLevel();
        if (!(level instanceof World)) {
            return;
        }
        World world = (World) level;
        if (world.getBlockId(x, y, z) != blockId) {
            return;
        }
        // The client holds the block this packet is for, so a travel's wait may count it as applied
        // (#3101). The position's block matching is what proves the client's chunk arrived: a
        // packet for a chunk the client does not hold reads as air here and is dropped, and the
        // wait then keeps asking rather than reporting arrival with the data lost.
        appliedTo(world, x, y, z, sequence);
        TileEntity blockEntity = world.getBlockTileEntity(x, y, z);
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
     * The set of positions this client applied a tagged packet to, for each world. A travel's wait
     * resends the destination's data tagged, and asks how many distinct positions its resent set
     * reached (#3101): the count is what proves every block entity of the room arrived, where a
     * highest sequence could be satisfied by a later packet while an earlier one was dropped. A
     * position sent twice counts once, and the set belongs to one world object, so a respawn that
     * replaces the client's world starts at 0 again and the answer about the level it left cannot
     * end the wait.
     */
    private static final Map<World, Set<Long>> APPLIED = new WeakHashMap<>();

    /**
     * One key for a block position, from the three ints the packet carries. The scales are the
     * game's own: 26 bits for x and z, so a coordinate far outside a world still fits, and 12 for
     * y, which holds every height this version has.
     */
    public static long positionKey(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (y & 0xFFF) << 26) | (z & 0x3FFFFFF);
    }

    private static synchronized void appliedTo(World world, int x, int y, int z, long sequence) {
        if (sequence <= 0) {
            return;
        }
        Set<Long> applied = APPLIED.get(world);
        if (applied == null) {
            applied = new HashSet<>();
            APPLIED.put(world, applied);
        }
        applied.add(positionKey(x, y, z));
    }

    /**
     * How many distinct positions this client applied a tagged packet to in the world, or 0 when it
     * applied none. A travel's wait reads this as the number of the room's block entities the
     * client holds, per world.
     */
    public static synchronized long applied(World world) {
        Set<Long> applied = APPLIED.get(world);
        return applied == null ? 0L : (long) applied.size();
    }

    /**
     * The size the game's network queue counts this packet as. It is worked out from what is
     * written, because the data is a variable amount of NBT and the queue's limit decides when the
     * server sends the next chunk.
     */
    @Override
    public int getPacketSize() {
        ByteArrayOutputStream counted = new ByteArrayOutputStream();
        try {
            writePacketData(new DataOutputStream(counted));
        } catch (IOException e) {
            throw new IllegalStateException("cannot measure a saved data packet", e);
        }
        return counted.size();
    }
}
