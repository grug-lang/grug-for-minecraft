package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtByte extends NbtElement {
    public byte value;

    public NbtByte() {}

    public NbtByte(byte value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeByte(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readByte();
    }

    @Override
    public byte getType() {
        return 1;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
