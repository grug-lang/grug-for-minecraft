package net.grug.minecraft.forge125.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugPacketDirection;
import net.grug.minecraft.core.GrugSavedDataAck;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge125.control.GrugPacketRegister;
import net.grug.minecraft.grug.GrugGenerated;
import net.minecraft.src.NBTTagCompound;
import net.minecraft.src.NetHandler;
import net.minecraft.src.Packet;
import net.minecraft.src.TileEntity;
import net.minecraft.src.World;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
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

    private NBTTagCompound data = new NBTTagCompound();

    /**
     * Whether the client is also told to build the block's mesh again, which a chunk-mesh block
     * needs before it reads the data. A change to saved data is sent without it, so the client only
     * reads the data and no section is rebuilt; a block that draws per frame reads it on the next
     * frame.
     */
    private boolean redraw;

    /**
     * A travel's resent packet carries a positive sequence, and the client remembers the highest it
     * applied at that packet's block position in each world, so the wait that resent it can ask
     * whether its packets arrived, position by position (#3101). Zero is every ordinary send: those
     * are not part of any wait.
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
     * The saved data of {@code blockEntity}, tagged with the sequence a travel's wait uses to tell
     * whether this client applied it (#3101). Only a resend uses a tagged packet: the client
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
        data = readNBTTagCompound(in);
    }

    @Override
    public void writePacketData(DataOutputStream out) throws IOException {
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
        out.writeInt(blockId);
        out.writeBoolean(redraw);
        out.writeLong(sequence);
        writeNBTTagCompound(data, out);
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
        // The client holds the block this packet is for, and a grug block entity is about to read
        // the data, so a travel's wait may count the position as applied (#3101). The answer is
        // recorded after the read, because a position whose block is not a grug block entity has
        // no copy that could have read the data, and the wait must resend rather than count it.
        // The position's block matching is what proves the client's chunk arrived: a packet for a
        // chunk the client does not hold reads as air here and is dropped, and the wait then keeps
        // asking rather than reporting arrival with the data lost.
        TileEntity blockEntity = world.getBlockTileEntity(x, y, z);
        if (blockEntity instanceof GrugBlockEntity) {
            ((GrugBlockEntity) blockEntity).readSavedData(data);
            appliedTo(world, x, y, z, sequence);
            if (redraw) {
                // The client builds its own mesh again from the data it just read, which is the
                // local world's mark, not a packet: the data travels server to client only.
                GrugCore.getAdapter().redraw(blockEntity);
            }
        }
    }

    /**
     * The highest tagged sequence this client applied at each block position of each world. A
     * travel's wait resends the destination's block entities tagged with numbers it made up itself
     * and asks for each position, because a packet can be dropped for a block the client does not
     * hold yet, so an answer at one position proves nothing about another (#3101). It belongs to
     * one world object, so a respawn that replaces the client's world starts empty again and the
     * answer about the level it left cannot end the wait.
     */
    private static final Map<World, Map<Long, Long>> APPLIED = new WeakHashMap<>();

    private static synchronized void appliedTo(World world, int x, int y, int z, long sequence) {
        if (sequence <= 0) {
            return;
        }
        long position = GrugSavedDataAck.position(x, y, z);
        Map<Long, Long> at = APPLIED.get(world);
        if (at == null) {
            at = new HashMap<>();
            APPLIED.put(world, at);
        }
        Long applied = at.get(position);
        if (applied == null || applied < sequence) {
            at.put(position, sequence);
        }
    }

    /**
     * The highest tagged sequence this client applied at the block position of the world, or 0 when
     * it applied none there. A travel's wait asks this for every position it resent (#3101).
     */
    public static synchronized long applied(World world, int x, int y, int z) {
        Map<Long, Long> at = APPLIED.get(world);
        Long applied = at == null ? null : at.get(GrugSavedDataAck.position(x, y, z));
        return applied == null ? 0L : applied;
    }

    /** The highest tagged sequence this client applied anywhere in the world, or 0 when none. */
    public static synchronized long applied(World world) {
        Map<Long, Long> at = APPLIED.get(world);
        long highest = 0;
        if (at != null) {
            for (long applied : at.values()) {
                highest = Math.max(highest, applied);
            }
        }
        return highest;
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
