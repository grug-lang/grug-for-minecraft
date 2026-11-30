package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PingHostPacket extends Packet {
    @Override
    public void handle(PacketHandler handler) {}

    @Override
    public void read(DataInputStream input) {}

    @Override
    public void write(DataOutputStream output) {}

    @Override
    public int getSize() {
        return 0;
    }
}
