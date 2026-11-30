package net.minecraft.util.math;

public class BlockPos {
    public final int x;
    public final int y;
    public final int z;

    public BlockPos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof BlockPos)) {
            return false;
        } else {
            BlockPos var2 = (BlockPos) object;
            return var2.x == this.x && var2.y == this.y && var2.z == this.z;
        }
    }

    @Override
    public int hashCode() {
        return this.x * 8976890 + this.y * 981131 + this.z;
    }
}
