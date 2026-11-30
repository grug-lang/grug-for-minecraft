package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class ChatMessagePacket extends Packet {
    public String message;

    public ChatMessagePacket() {}

    public ChatMessagePacket(String message) {
        this.message = message;
    }

    @Override
    public void read(DataInputStream input) {
        this.message = input.readUTF();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeUTF(this.message);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleChatMessage(this);
    }

    @Override
    public int getSize() {
        return this.message.length();
    }
}
