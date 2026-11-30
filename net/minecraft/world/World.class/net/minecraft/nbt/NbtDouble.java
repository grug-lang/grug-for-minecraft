package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtDouble extends NbtElement {
    public double value;

    public NbtDouble() {}

    public NbtDouble(double value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeDouble(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readDouble();
    }

    @Override
    public byte getType() {
        return 6;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
