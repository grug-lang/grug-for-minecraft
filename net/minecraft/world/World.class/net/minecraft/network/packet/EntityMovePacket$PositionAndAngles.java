package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityMovePacket$PositionAndAngles extends EntityMovePacket {
    public EntityMovePacket$PositionAndAngles() {
        this.hasAngles = true;
    }

    @Override
    public void read(DataInputStream input) {
        super.read(input);
        this.dx = input.readByte();
        this.dy = input.readByte();
        this.dz = input.readByte();
        this.yaw = input.readByte();
        this.pitch = input.readByte();
    }

    @Override
    public void write(DataOutputStream output) {
        super.write(output);
        output.writeByte(this.dx);
        output.writeByte(this.dy);
        output.writeByte(this.dz);
        output.writeByte(this.yaw);
        output.writeByte(this.pitch);
    }

    @Override
    public int getSize() {
        return 9;
    }
}
