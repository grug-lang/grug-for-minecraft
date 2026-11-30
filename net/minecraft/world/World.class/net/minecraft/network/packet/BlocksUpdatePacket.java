package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class BlocksUpdatePacket extends Packet {
    public int chunkX;
    public int chunkZ;
    public short[] positions;
    public byte[] blockIds;
    public byte[] blockMetadata;
    public int blockChangeCount;

    public BlocksUpdatePacket() {
        this.shouldDelay = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.chunkX = input.readInt();
        this.chunkZ = input.readInt();
        this.blockChangeCount = input.readShort() & '\uffff';
        this.positions = new short[this.blockChangeCount];
        this.blockIds = new byte[this.blockChangeCount];
        this.blockMetadata = new byte[this.blockChangeCount];

        for (int var2 = 0; var2 < this.blockChangeCount; var2++) {
            this.positions[var2] = input.readShort();
        }

        input.readFully(this.blockIds);
        input.readFully(this.blockMetadata);
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.chunkX);
        output.writeInt(this.chunkZ);
        output.writeShort((short) this.blockChangeCount);

        for (int var2 = 0; var2 < this.blockChangeCount; var2++) {
            output.writeShort(this.positions[var2]);
        }

        output.write(this.blockIds);
        output.write(this.blockMetadata);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleBlocksUpdate(this);
    }

    @Override
    public int getSize() {
        return 10 + this.blockChangeCount * 4;
    }
}
