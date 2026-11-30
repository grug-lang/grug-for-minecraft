package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtString extends NbtElement {
    public String value;

    public NbtString() {}

    public NbtString(String value) {
        this.value = value;
        if (value == null) {
            throw new IllegalArgumentException("Empty string not allowed");
        }
    }

    @Override
    void write(DataOutput output) {
        output.writeUTF(this.value);
    }

    @Override
    void read(DataInput input) {
        this.value = input.readUTF();
    }

    @Override
    public byte getType() {
        return 8;
    }

    @Override
    public String toString() {
        return "" + this.value;
    }
}
