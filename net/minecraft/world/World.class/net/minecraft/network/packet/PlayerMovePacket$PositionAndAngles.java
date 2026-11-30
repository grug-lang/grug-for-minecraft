package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerMovePacket$PositionAndAngles extends PlayerMovePacket {
    public PlayerMovePacket$PositionAndAngles() {
        this.hasAngles = true;
        this.hasPos = true;
    }

    public PlayerMovePacket$PositionAndAngles(
            double x, double minY, double y, double z, float yaw, float pitch, boolean onGround) {
        this.x = x;
        this.minY = minY;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
        this.onGround = onGround;
        this.hasAngles = true;
        this.hasPos = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.x = input.readDouble();
        this.minY = input.readDouble();
        this.y = input.readDouble();
        this.z = input.readDouble();
        this.yaw = input.readFloat();
        this.pitch = input.readFloat();
        super.read(input);
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeDouble(this.x);
        output.writeDouble(this.minY);
        output.writeDouble(this.y);
        output.writeDouble(this.z);
        output.writeFloat(this.yaw);
        output.writeFloat(this.pitch);
        super.write(output);
    }

    @Override
    public int getSize() {
        return 41;
    }
}
