package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityMovePacket$Angles extends EntityMovePacket {
    public EntityMovePacket$Angles() {
        this.hasAngles = true;
    }

    @Override
    public void read(DataInputStream input) {
        super.read(input);
        this.yaw = input.readByte();
        this.pitch = input.readByte();
    }

    @Override
    public void write(DataOutputStream output) {
        super.write(output);
        output.writeByte(this.yaw);
        output.writeByte(this.pitch);
    }

    @Override
    public int getSize() {
        return 6;
    }
}
