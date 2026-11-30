package net.minecraft.nbt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public class NbtIo {
    public static NbtCompound readCompressed(InputStream is) {
        DataInputStream var1 = new DataInputStream(new GZIPInputStream(is));

        NbtCompound var2;
        try {
            var2 = read(var1);
        } finally {
            var1.close();
        }

        return var2;
    }

    public static void writeCompressed(NbtCompound nbt, OutputStream os) {
        DataOutputStream var2 = new DataOutputStream(new GZIPOutputStream(os));

        try {
            write(nbt, var2);
        } finally {
            var2.close();
        }
    }

    public static NbtCompound readCompressed(byte[] data) {
        DataInputStream var1 =
                new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(data)));

        NbtCompound var2;
        try {
            var2 = read(var1);
        } finally {
            var1.close();
        }

        return var2;
    }

    public static byte[] writeCompressed(NbtCompound nbt) {
        ByteArrayOutputStream var1 = new ByteArrayOutputStream();
        DataOutputStream var2 = new DataOutputStream(new GZIPOutputStream(var1));

        try {
            write(nbt, var2);
        } finally {
            var2.close();
        }

        return var1.toByteArray();
    }

    public static NbtCompound read(DataInput input) {
        NbtElement var1 = NbtElement.deserialize(input);
        if (var1 instanceof NbtCompound) {
            return (NbtCompound) var1;
        } else {
            throw new IOException("Root tag must be a named compound tag");
        }
    }

    public static void write(NbtCompound nbt, DataOutput output) {
        NbtElement.serialize(nbt, output);
    }
}
