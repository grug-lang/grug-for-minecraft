package net.grug.minecraft.ornithe.gui;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.ornithe.ServerOrnitheAdapter;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * A press on a button, grid or ticker of a server-held grug menu (#2439): which menu, what it says
 * to the block's {@code gui_button} export, and whether shift was held. Registered on both ends as
 * {@link GrugScreenClickPacket} is.
 */
@GrugGenerated(
        "the game's packet type: only the dispatch-only multiplayer job opens a GUI on a server")
public class GrugScreenPressPacket extends Packet {
    /** The next free id after the screen packets. */
    public static final int ID = 157;

    private int windowId;
    private String press = "";
    private boolean shift;

    /** Empty, for the game's packet table, which makes one of each packet to read it into. */
    public GrugScreenPressPacket() {}

    public GrugScreenPressPacket(int windowId, String press, boolean shift) {
        this.windowId = windowId;
        this.press = press;
        this.shift = shift;
    }

    @Override
    public void read(DataInputStream in) throws IOException {
        windowId = in.readInt();
        press = in.readUTF();
        shift = in.readBoolean();
    }

    @Override
    public void write(DataOutputStream out) throws IOException {
        out.writeInt(windowId);
        out.writeUTF(press);
        out.writeBoolean(shift);
    }

    @Override
    public void handle(PacketHandler handler) {
        if (GrugCore.getAdapter() == null
                || GrugCore.getAdapter().getSide() != GrugSide.DEDICATED_SERVER) {
            return;
        }
        ServerOrnitheAdapter.pressFromClient(handler, windowId, press, shift);
    }

    @Override
    public int getSize() {
        return 7 + press.length() * 3;
    }
}
