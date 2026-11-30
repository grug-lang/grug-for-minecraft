package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class ItemPickupPacket extends Packet {
    public int id;
    public int count;
    public int metadata;

    @Override
    public void read(DataInputStream input) {
        this.id = input.readShort();
        this.count = input.readByte();
        this.metadata = input.readShort();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeShort(this.id);
        output.writeByte(this.count);
        output.writeShort(this.metadata);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleItemPickup(this);
    }

    @Override
    public int getSize() {
        return 5;
    }
}
