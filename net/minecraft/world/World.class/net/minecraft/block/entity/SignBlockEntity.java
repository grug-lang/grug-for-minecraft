package net.minecraft.block.entity;

import net.minecraft.nbt.NbtCompound;

public class SignBlockEntity extends BlockEntity {
    public String[] lines = new String[] {"", "", "", ""};
    public int currentRow = -1;

    @Override
    public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putString("Text1", this.lines[0]);
        nbt.putString("Text2", this.lines[1]);
        nbt.putString("Text3", this.lines[2]);
        nbt.putString("Text4", this.lines[3]);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);

        for (int var2 = 0; var2 < 4; var2++) {
            this.lines[var2] = nbt.getString("Text" + (var2 + 1));
            if (this.lines[var2].length() > 15) {
                this.lines[var2] = this.lines[var2].substring(0, 15);
            }
        }
    }
}
