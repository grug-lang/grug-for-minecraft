package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerMovePacket$Position extends PlayerMovePacket {
    public PlayerMovePacket$Position() {
        this.hasPos = true;
    }

    public PlayerMovePacket$Position(double x, double minY, double y, double z, boolean onGround) {
        this.x = x;
        this.minY = minY;
        this.y = y;
        this.z = z;
        this.onGround = onGround;
        this.hasPos = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.x = input.readDouble();
        this.minY = input.readDouble();
        this.y = input.readDouble();
        this.z = input.readDouble();
        super.read(input);
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeDouble(this.x);
        output.writeDouble(this.minY);
        output.writeDouble(this.y);
        output.writeDouble(this.z);
        super.write(output);
    }

    @Override
    public int getSize() {
        return 33;
    }
}
