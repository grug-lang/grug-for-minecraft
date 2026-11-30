package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerHandActionPacket extends Packet {
    public int x;
    public int y;
    public int z;
    public int face;
    public int action;

    public PlayerHandActionPacket() {}

    public PlayerHandActionPacket(int action, int x, int y, int z, int face) {
        this.action = action;
        this.x = x;
        this.y = y;
        this.z = z;
        this.face = face;
    }

    @Override
    public void read(DataInputStream input) {
        this.action = input.read();
        this.x = input.readInt();
        this.y = input.read();
        this.z = input.readInt();
        this.face = input.read();
    }

    @Override
    public void write(DataOutputStream output) {
        output.write(this.action);
        output.writeInt(this.x);
        output.write(this.y);
        output.writeInt(this.z);
        output.write(this.face);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handlePlayerHandAction(this);
    }

    @Override
    public int getSize() {
        return 11;
    }
}
