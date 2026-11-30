package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityPickupPacket extends Packet {
    public int id;
    public int collectorId;

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.collectorId = input.readInt();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeInt(this.collectorId);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleEntityPickup(this);
    }

    @Override
    public int getSize() {
        return 8;
    }
}
