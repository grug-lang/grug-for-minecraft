package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtInt extends NbtElement {
    public int value;

    public NbtInt() {}

    public NbtInt(int value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeInt(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readInt();
    }

    @Override
    public byte getType() {
        return 3;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
