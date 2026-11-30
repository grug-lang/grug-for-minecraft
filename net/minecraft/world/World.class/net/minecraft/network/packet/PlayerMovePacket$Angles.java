package net.minecraft.network.packet;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerMovePacket$Angles extends PlayerMovePacket {
    public PlayerMovePacket$Angles() {
        this.hasAngles = true;
    }

    public PlayerMovePacket$Angles(float yaw, float pitch, boolean onGround) {
        this.yaw = yaw;
        this.pitch = pitch;
        this.onGround = onGround;
        this.hasAngles = true;
    }

    @Override
    public void read(DataInputStream input) {
        this.yaw = input.readFloat();
        this.pitch = input.readFloat();
        super.read(input);
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeFloat(this.yaw);
        output.writeFloat(this.pitch);
        super.write(output);
    }

    @Override
    public int getSize() {
        return 9;
    }
}
