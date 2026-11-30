package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class DisconnectPacket extends Packet {
    public String reason;

    public DisconnectPacket() {}

    public DisconnectPacket(String reason) {
        this.reason = reason;
    }

    @Override
    public void read(DataInputStream input) {
        this.reason = input.readUTF();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeUTF(this.reason);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleDisconnect(this);
    }

    @Override
    public int getSize() {
        return this.reason.length();
    }
}
