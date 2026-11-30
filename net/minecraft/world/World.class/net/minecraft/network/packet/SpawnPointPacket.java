package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class SpawnPointPacket extends Packet {
    public int x;
    public int y;
    public int z;

    @Override
    public void read(DataInputStream input) {
        this.x = input.readInt();
        this.y = input.readInt();
        this.z = input.readInt();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.x);
        output.writeInt(this.y);
        output.writeInt(this.z);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleSpawnPoint(this);
    }

    @Override
    public int getSize() {
        return 12;
    }
}
