package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerUsePacket extends Packet {
    public int x;
    public int y;
    public int z;
    public int face;
    public int item;

    public PlayerUsePacket() {}

    public PlayerUsePacket(int x, int y, int z, int face, int item) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.face = face;
        this.item = item;
    }

    @Override
    public void read(DataInputStream input) {
        this.x = input.readShort();
        this.y = input.readInt();
        this.z = input.read();
        this.face = input.readInt();
        this.item = input.read();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeShort(this.x);
        output.writeInt(this.y);
        output.write(this.z);
        output.writeInt(this.face);
        output.write(this.item);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handlePlayerUse(this);
    }

    @Override
    public int getSize() {
        return 12;
    }
}
