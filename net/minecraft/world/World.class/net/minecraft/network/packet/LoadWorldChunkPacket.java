package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class LoadWorldChunkPacket extends Packet {
    public int chunkX;
    public int chunkZ;
    public boolean load;

    @Override
    public void read(DataInputStream input) {
        this.chunkX = input.readInt();
        this.chunkZ = input.readInt();
        this.load = input.read() != 0;
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.chunkX);
        output.writeInt(this.chunkZ);
        output.write(this.load ? 1 : 0);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleLoadWorldChunk(this);
    }

    @Override
    public int getSize() {
        return 9;
    }
}
