package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtLong extends NbtElement {
    public long value;

    public NbtLong() {}

    public NbtLong(long value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeLong(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readLong();
    }

    @Override
    public byte getType() {
        return 4;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
