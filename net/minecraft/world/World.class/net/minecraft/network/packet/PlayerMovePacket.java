package net.minecraft.network.packet;

import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerMovePacket extends Packet {
    public double x;
    public double minY;
    public double z;
    public double y;
    public float yaw;
    public float pitch;
    public boolean onGround;
    public boolean hasPos;
    public boolean hasAngles;

    public PlayerMovePacket() {}

    public PlayerMovePacket(boolean onGround) {
        this.onGround = onGround;
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handlePlayerMove(this);
    }

    @Override
    public void read(DataInputStream input) {
        this.onGround = input.read() != 0;
    }

    @Override
    public void write(DataOutputStream output) {
        output.write(this.onGround ? 1 : 0);
    }

    @Override
    public int getSize() {
        return 1;
    }
}
