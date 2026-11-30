package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class AddEntityPacket extends Packet {
    public int id;
    public int x;
    public int y;
    public int z;
    public int type;

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.type = input.readByte();
        this.x = input.readInt();
        this.y = input.readInt();
        this.z = input.readInt();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeByte(this.type);
        output.writeInt(this.x);
        output.writeInt(this.y);
        output.writeInt(this.z);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleAddEntity(this);
    }

    @Override
    public int getSize() {
        return 17;
    }
}
