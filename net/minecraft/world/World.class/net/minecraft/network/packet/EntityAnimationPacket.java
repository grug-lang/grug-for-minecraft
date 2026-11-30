package net.minecraft.network.packet;

import net.minecraft.entity.Entity;
import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class EntityAnimationPacket extends Packet {
    public int id;
    public int action;

    public EntityAnimationPacket() {}

    public EntityAnimationPacket(Entity entity, int action) {
        this.id = entity.networkId;
        this.action = action;
    }

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.action = input.readByte();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeByte(this.action);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleEntityAnimation(this);
    }

    @Override
    public int getSize() {
        return 5;
    }
}
