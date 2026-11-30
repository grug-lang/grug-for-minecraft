package net.minecraft.nbt;

import java.io.DataInput;
import java.io.DataOutput;
import java.util.ArrayList;
import java.util.List;

public class NbtList extends NbtElement {
    private List elements = new ArrayList();
    private byte type;

    @Override
    void write(DataOutput output) {
        if (this.elements.size() > 0) {
            this.type = ((NbtElement) this.elements.get(0)).getType();
        } else {
            this.type = 1;
        }

        output.writeByte(this.type);
        output.writeInt(this.elements.size());

        for (int var2 = 0; var2 < this.elements.size(); var2++) {
            ((NbtElement) this.elements.get(var2)).write(output);
        }
    }

    @Override
    void read(DataInput input) {
        this.type = input.readByte();
        int var2 = input.readInt();
        this.elements = new ArrayList();

        for (int var3 = 0; var3 < var2; var3++) {
            NbtElement var4 = NbtElement.create(this.type);
            var4.read(input);
            this.elements.add(var4);
        }
    }

    @Override
    public byte getType() {
        return 9;
    }

    @Override
    public String toString() {
        return "" + this.elements.size() + " entries of type " + NbtElement.getName(this.type);
    }

    public void addElement(NbtElement element) {
        this.type = element.getType();
        this.elements.add(element);
    }

    public NbtElement get(int index) {
        return (NbtElement) this.elements.get(index);
    }

    public int size() {
        return this.elements.size();
    }
}
