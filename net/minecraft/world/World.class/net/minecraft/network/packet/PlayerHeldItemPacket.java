package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerHeldItemPacket extends Packet {
    public int id;
    public int item;

    public PlayerHeldItemPacket() {}

    public PlayerHeldItemPacket(int id, int item) {
        this.id = id;
        this.item = item;
    }

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.item = input.readShort();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeShort(this.item);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handlePlayerHeldItem(this);
    }

    @Override
    public int getSize() {
        return 6;
    }
}
