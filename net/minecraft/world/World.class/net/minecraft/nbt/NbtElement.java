package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;

public abstract class NbtElement {
    private String name = null;

    abstract void write(DataOutput output);

    abstract void read(DataInput input);

    public abstract byte getType();

    public String getName() {
        return this.name == null ? "" : this.name;
    }

    public NbtElement setName(String name) {
        this.name = name;
        return this;
    }

    public static NbtElement deserialize(DataInput input) {
        byte var1 = input.readByte();
        if (var1 == 0) {
            return new NbtEnd();
        } else {
            NbtElement var2 = create(var1);
            var2.name = input.readUTF();
            var2.read(input);
            return var2;
        }
    }

    public static void serialize(NbtElement nbt, DataOutput output) {
        output.writeByte(nbt.getType());
        if (nbt.getType() != 0) {
            output.writeUTF(nbt.getName());
            nbt.write(output);
        }
    }

    public static NbtElement create(byte type) {
        switch (type) {
            case 0:
                return new NbtEnd();
            case 1:
                return new NbtByte();
            case 2:
                return new NbtShort();
            case 3:
                return new NbtInt();
            case 4:
                return new NbtLong();
            case 5:
                return new NbtFloat();
            case 6:
                return new NbtDouble();
            case 7:
                return new NbtByteArray();
            case 8:
                return new NbtString();
            case 9:
                return new NbtList();
            case 10:
                return new NbtCompound();
            default:
                return null;
        }
    }

    public static String getName(byte type) {
        switch (type) {
            case 0:
                return "TAG_End";
            case 1:
                return "TAG_Byte";
            case 2:
                return "TAG_Short";
            case 3:
                return "TAG_Int";
            case 4:
                return "TAG_Long";
            case 5:
                return "TAG_Float";
            case 6:
                return "TAG_Double";
            case 7:
                return "TAG_Byte_Array";
            case 8:
                return "TAG_String";
            case 9:
                return "TAG_List";
            case 10:
                return "TAG_Compound";
            default:
                return "UNKNOWN";
        }
    }
}
