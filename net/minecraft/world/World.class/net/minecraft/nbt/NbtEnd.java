package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public class NbtEnd extends NbtElement {
    @Override
    void read(DataInput input) {}

    @Override
    void write(DataOutput output) {}

    @Override
    public byte getType() {
        return 0;
    }

    @Override
    public String toString() {
        return "END";
    }
}
