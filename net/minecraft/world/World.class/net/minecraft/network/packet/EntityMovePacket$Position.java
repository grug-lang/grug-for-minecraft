package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityMovePacket$Position extends EntityMovePacket {
    @Override
    public void read(DataInputStream input) {
        super.read(input);
        this.dx = input.readByte();
        this.dy = input.readByte();
        this.dz = input.readByte();
    }

    @Override
    public void write(DataOutputStream output) {
        super.write(output);
        output.writeByte(this.dx);
        output.writeByte(this.dy);
        output.writeByte(this.dz);
    }

    @Override
    public int getSize() {
        return 7;
    }
}
