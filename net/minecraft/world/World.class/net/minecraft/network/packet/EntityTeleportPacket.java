package net.minecraft.network.packet;

import net.minecraft.entity.Entity;
import net.minecraft.network.PacketHandler;
import net.minecraft.util.math.MathHelper;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityTeleportPacket extends Packet {
    public int id;
    public int x;
    public int y;
    public int z;
    public byte yaw;
    public byte pitch;

    public EntityTeleportPacket() {}

    public EntityTeleportPacket(Entity entity) {
        this.id = entity.networkId;
        this.x = MathHelper.floor(entity.x * 32.0);
        this.y = MathHelper.floor(entity.y * 32.0);
        this.z = MathHelper.floor(entity.z * 32.0);
        this.yaw = (byte) (entity.yaw * 256.0F / 360.0F);
        this.pitch = (byte) (entity.pitch * 256.0F / 360.0F);
    }

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.x = input.readInt();
        this.y = input.readInt();
        this.z = input.readInt();
        this.yaw = (byte) input.read();
        this.pitch = (byte) input.read();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeInt(this.x);
        output.writeInt(this.y);
        output.writeInt(this.z);
        output.write(this.yaw);
        output.write(this.pitch);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleEntityTeleport(this);
    }

    @Override
    public int getSize() {
        return 34;
    }
}
