package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class BlockUpdatePacket extends Packet {
    public int x;
    public int y;
    public int z;
    public int block;
    public int metadata;

    public BlockUpdatePacket() {
        this.shouldDelay = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.x = input.readInt();
        this.y = input.read();
        this.z = input.readInt();
        this.block = input.read();
        this.metadata = input.read();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.x);
        output.write(this.y);
        output.writeInt(this.z);
        output.write(this.block);
        output.write(this.metadata);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleBlockUpdate(this);
    }

    @Override
    public int getSize() {
        return 11;
    }
}
