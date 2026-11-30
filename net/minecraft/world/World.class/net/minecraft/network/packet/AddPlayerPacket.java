package net.minecraft.network.packet;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketHandler;
import net.minecraft.util.math.MathHelper;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class AddPlayerPacket extends Packet {
    public int id;
    public String name;
    public int x;
    public int y;
    public int z;
    public byte yaw;
    public byte pitch;
    public int itemInHand;

    public AddPlayerPacket() {}

    public AddPlayerPacket(PlayerEntity player) {
        this.id = player.networkId;
        this.name = player.name;
        this.x = MathHelper.floor(player.x * 32.0);
        this.y = MathHelper.floor(player.y * 32.0);
        this.z = MathHelper.floor(player.z * 32.0);
        this.yaw = (byte) (player.yaw * 256.0F / 360.0F);
        this.pitch = (byte) (player.pitch * 256.0F / 360.0F);
        ItemStack var2 = player.inventory.getSelectedItem();
        this.itemInHand = var2 == null ? 0 : var2.id;
    }

    @Override
    public void read(DataInputStream input) {
        this.id = input.readInt();
        this.name = input.readUTF();
        this.x = input.readInt();
        this.y = input.readInt();
        this.z = input.readInt();
        this.yaw = input.readByte();
        this.pitch = input.readByte();
        this.itemInHand = input.readShort();
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.id);
        output.writeUTF(this.name);
        output.writeInt(this.x);
        output.writeInt(this.y);
        output.writeInt(this.z);
        output.writeByte(this.yaw);
        output.writeByte(this.pitch);
        output.writeShort(this.itemInHand);
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handleAddPlayer(this);
    }

    @Override
    public int getSize() {
        return 28;
    }
}
