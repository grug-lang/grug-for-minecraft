package net.minecraft.network.packet;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketHandler;

import java.io.DataInputStream;
import java.io.DataOutputStream;

public class PlayerInventoryPacket extends Packet {
    public int type;
    public ItemStack[] items;

    public PlayerInventoryPacket() {}

    public PlayerInventoryPacket(int type, ItemStack[] items) {
        this.type = type;
        this.items = new ItemStack[items.length];

        for (int var3 = 0; var3 < this.items.length; var3++) {
            this.items[var3] = items[var3] == null ? null : items[var3].copy();
        }
    }

    @Override
    public void read(DataInputStream input) {
        this.type = input.readInt();
        short var2 = input.readShort();
        this.items = new ItemStack[var2];

        for (int var3 = 0; var3 < var2; var3++) {
            short var4 = input.readShort();
            if (var4 >= 0) {
                byte var5 = input.readByte();
                short var6 = input.readShort();
                this.items[var3] = new ItemStack(var4, var5, var6);
            }
        }
    }

    @Override
    public void write(DataOutputStream output) {
        output.writeInt(this.type);
        output.writeShort(this.items.length);

        for (int var2 = 0; var2 < this.items.length; var2++) {
            if (this.items[var2] == null) {
                output.writeShort(-1);
            } else {
                output.writeShort((short) this.items[var2].id);
                output.writeByte((byte) this.items[var2].size);
                output.writeShort((short) this.items[var2].metadata);
            }
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        handler.handlePlayerInventory(this);
    }

    @Override
    public int getSize() {
        return 6 + this.items.length * 5;
    }
}
