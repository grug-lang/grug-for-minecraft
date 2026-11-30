package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public class WorldChunkPacket extends Packet {
    public int x;
    public int y;
    public int z;
    public int sizeX;
    public int sizeY;
    public int sizeZ;
    public byte[] data;
    private int compressedSize;

    public WorldChunkPacket() {
        this.shouldDelay = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.x = input.readInt();
        this.y = input.readShort();
        this.z = input.readInt();
        this.sizeX = input.read() + 1;
        this.sizeY = input.read() + 1;
        this.sizeZ = input.read() + 1;
        int var2 = input.readInt();
        byte[] var3 = new byte[var2];
        input.readFully(var3);
        this.data = new byte[this.sizeX * this.sizeY * this.sizeZ * 5 / 2];
        Inflater var4 = new Inflater();
        var4.setInput(var3);

        try {
            var4.inflate(this.data);
        } catch (DataFormatException var9) {
            throw new IOException("Bad compressed data format");
        } finally {
            var4.end();
        }
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.x);
        output.writeShort(this.y);
        output.writeInt(this.z);
        output.write(this.sizeX - 1);
        output.write(this.sizeY - 1);
        output.write(this.sizeZ - 1);
        output.writeInt(this.compressedSize);
        output.write(this.data, 0, this.compressedSize);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleWorldChunk(this);
    }

    @Override
    public int getSize() {
        return 17 + this.compressedSize;
    }
}
