package net.grug.minecraft.ornithe.gui;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugStore;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The data of the stacks in a joined player's hotbar (#2439). Alpha's inventory packets carry an
 * item's id, count and damage only, so a client that draws from a stack's data, a tool that hides
 * facades for one, needs this beside them. Only a server sends it.
 */
@GrugGenerated("the game's packet type: only a joined client's run sends one")
public class GrugHotbarDataPacket extends Packet {
    /** The GUI packets take 152 to 155 and 157, and the use of a block 156. */
    public static final int ID = 158;

    public static final int SLOTS = 9;

    /** The client half, which only the a1 client entrypoint installs. */
    public interface Handler {
        void hotbarData(int[] itemIds, String[] dataIds, byte[][] bags);
    }

    public static volatile Handler clientHandler = null;

    private final int[] itemIds = new int[SLOTS];
    private final String[] dataIds = new String[SLOTS];
    private final byte[][] bags = new byte[SLOTS][];

    /** Empty, for the game's packet table, which makes one of each packet to read it into. */
    public GrugHotbarDataPacket() {}

    /** Names the stack in {@code slot}, which has the data id {@code dataId}. */
    public void put(int slot, int itemId, String dataId) {
        itemIds[slot] = itemId;
        dataIds[slot] = dataId;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            GrugStore.writeBag(dataId, new DataOutputStream(bytes));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        bags[slot] = bytes.toByteArray();
    }

    /** Writes a slot's bag, as it arrived, into this process's store. */
    public static void load(String dataId, byte[] bag) {
        try {
            GrugStore.readBag(dataId, new DataInputStream(new ByteArrayInputStream(bag)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void read(DataInputStream in) throws IOException {
        for (int slot = 0; slot < SLOTS; slot++) {
            if (!in.readBoolean()) {
                continue;
            }
            itemIds[slot] = in.readInt();
            dataIds[slot] = in.readUTF();
            int length = in.readInt();
            if (length < 0 || length > 1 << 20) {
                throw new IOException("A hotbar data packet names a bag of " + length + " bytes");
            }
            bags[slot] = new byte[length];
            in.readFully(bags[slot]);
        }
    }

    @Override
    public void write(DataOutputStream out) throws IOException {
        for (int slot = 0; slot < SLOTS; slot++) {
            out.writeBoolean(dataIds[slot] != null);
            if (dataIds[slot] != null) {
                out.writeInt(itemIds[slot]);
                out.writeUTF(dataIds[slot]);
                out.writeInt(bags[slot].length);
                out.write(bags[slot]);
            }
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        Handler target = clientHandler;
        if (target != null
                && (GrugCore.getAdapter() == null
                        || GrugCore.getAdapter().getSide() != GrugSide.DEDICATED_SERVER)) {
            target.hotbarData(itemIds, dataIds, bags);
        }
    }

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
