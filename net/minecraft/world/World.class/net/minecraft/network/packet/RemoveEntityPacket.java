package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class RemoveEntityPacket extends Packet {
    public int id;

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleRemoveEntity(this);
    }

    @Override
    public int getSize() {
        return 4;
    }
}
