package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class WorldTimePacket extends Packet {
    public long time;

    @Override
    public void read(DataInputStream input) {
        this.time = input.readLong();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeLong(this.time);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleWorldTime(this);
    }

    @Override
    public int getSize() {
        return 8;
    }
}
