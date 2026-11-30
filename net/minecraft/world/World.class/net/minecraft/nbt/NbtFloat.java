package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtFloat extends NbtElement {
    public float value;

    public NbtFloat() {}

    public NbtFloat(float value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeFloat(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readFloat();
    }

    @Override
    public byte getType() {
        return 5;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
