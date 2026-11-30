package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtByteArray extends NbtElement {
    public byte[] value;

    public NbtByteArray() {}

    public NbtByteArray(byte[] value) {
        this.value = value;
    }

    @Override
    void write(DataOutput output) {
        output.writeInt(this.value.length);
        output.write(this.value);
    }

    @Override
    void read(DataInput input) {
        int var2 = input.readInt();
        this.value = new byte[var2];
        input.readFully(this.value);
    }

    @Override
    public byte getType() {
        return 7;
    }

    @Override
    public String toString() {
        return "[" + this.value.length + " bytes]";
    }
}
