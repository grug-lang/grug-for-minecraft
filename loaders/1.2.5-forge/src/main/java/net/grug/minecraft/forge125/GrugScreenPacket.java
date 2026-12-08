package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugPacketDirection;
import net.grug.minecraft.forge125.control.GrugPacketRegister;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.minecraft.src.NetHandler;
import net.minecraft.src.Packet;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Opens a grug GUI on the client of the player a server opened it for (#1098).
 *
 * <p>1.2.5's {@code GUI.open} used to build a screen and a container on the client alone, so a
 * click from it carried slot ids for a container the server did not have. The server now builds the
 * block entity's container itself and installs it as the player's open one, and this packet carries
 * what the client cannot work out for itself: the layout the container was built from, the window
 * id its click and content packets carry, and the block entity's position, so the client can find
 * its own copy of the inventory or fall back to a placeholder (#425).
 *
 * <p>Vanilla's own open packet cannot carry this: {@code Packet100OpenWindow} names a window type
 * the client switches on, and a grug GUI's slot positions, texture and labels differ per mod. The
 * layout crosses the wire with {@link GrugGuiLayoutCodec}, the serializer every GUI-carrying loader
 * shares, so this loader's fields (the plain slots and the progress bars included) cannot drift
 * behind the others' and the two containers number their slots the same way.
 *
 * <p>Both ends register it under {@link #ID} ({@link #register}), because a packet id the receiver
 * does not know closes the connection, but only a server sends it and only a client applies it.
 */
@GrugGenerated(
        "the game's packet type: only the dispatch-only multiplayer job opens a GUI on a server")
public class GrugScreenPacket extends Packet {
    /**
     * Vanilla and Forge use 0 to 26, 28 to 43, 50 to 54, 60, 61, 70, 71 and 100 to 108; 150 is the
     * control channel and 151 a block entity's saved data, so 152 is the next free id.
     */
    public static final int ID = 152;

    /**
     * The client half of the packet, which the client installs when it loads. A dedicated server
     * only sends, so it never sets one, and the packet does nothing there.
     */
    public interface Handler {
        void openScreen(int x, int y, int z, int windowId, GrugGuiBuilder layout);
    }

    public static volatile Handler clientHandler = null;

    private int x;
    private int y;
    private int z;

    /** The window id the server installed its container under, which the click packets carry. */
    private int windowId;

    private GrugGuiBuilder layout = new GrugGuiBuilder("");

    /** Empty, for the game's packet table, which makes one of each packet to read it into. */
    public GrugScreenPacket() {}

    /**
     * The GUI {@code layout} for the block entity at {@code (x, y, z)}, in window {@code windowId}.
     */
    public GrugScreenPacket(int windowId, int x, int y, int z, GrugGuiBuilder layout) {
        this.windowId = windowId;
        this.x = x;
        this.y = y;
        this.z = z;
        this.layout = layout;
    }

    /**
     * Registers the packet in the game's packet table. Both ends need it there, because an id the
     * receiver does not know closes the connection.
     */
    public static void register() {
        GrugPacketRegister.register(
                ID, GrugScreenPacket.class, GrugPacketDirection.SERVER_TO_CLIENT);
    }

    @Override
    public void readPacketData(DataInputStream in) throws IOException {
        x = in.readInt();
        y = in.readInt();
        z = in.readInt();
        windowId = in.readInt();
        layout = GrugGuiLayoutCodec.read(in);
    }

    @Override
    public void writePacketData(DataOutputStream out) throws IOException {
        out.writeInt(x);
        out.writeInt(y);
        out.writeInt(z);
        out.writeInt(windowId);
        GrugGuiLayoutCodec.write(out, layout);
    }

    /**
     * Builds the client's screen from the layout, which is the client's own business and lives in
     * its half of this loader: a server installs no handler, so this does nothing there.
     */
    @Override
    public void processPacket(NetHandler handler) {
        Handler target = clientHandler;
        if (target != null) {
            target.openScreen(x, y, z, windowId, layout);
        }
    }

    /**
     * The size the game's network queue counts this packet as, worked out from what is written
     * because the layout is a variable amount of text and records.
     */
    @Override
    public int getPacketSize() {
        ByteArrayOutputStream counted = new ByteArrayOutputStream();
        try {
            writePacketData(new DataOutputStream(counted));
        } catch (IOException e) {
            throw new IllegalStateException("cannot measure a screen packet", e);
        }
        return counted.size();
    }
}
