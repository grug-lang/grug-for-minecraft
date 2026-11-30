package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class HandshakePacket extends Packet {
    public String key;

    public HandshakePacket() {}

    public HandshakePacket(String key) {
        this.key = key;
    }

    @Override
    public void read(DataInputStream input) {
        this.key = input.readUTF();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeUTF(this.key);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleHandshake(this);
    }

    @Override
    public int getSize() {
        return 4 + this.key.length() + 4;
    }
}
