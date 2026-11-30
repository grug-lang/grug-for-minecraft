package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityMovePacket extends Packet {
    public int id;
    public byte dx;
    public byte dy;
    public byte dz;
    public byte yaw;
    public byte pitch;
    public boolean hasAngles = false;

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
        handler.handleEntityMove(this);
    }

    @Override
    public int getSize() {
        return 4;
    }
}
