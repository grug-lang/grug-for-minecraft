package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtShort extends NbtElement {
    public short value;

    public NbtShort() {}

    public NbtShort(short value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeShort(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readShort();
    }

    @Override
    public byte getType() {
        return 2;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
