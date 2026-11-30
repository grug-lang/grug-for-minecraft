package net.minecraft.util.math;

public class ChunkPos {
    public int x;
    public int z;

    public ChunkPos(int x, int z) {
        this.x = x;
        this.z = z;
    }

    @Override
    public int hashCode() {
        return this.x << 8 | this.z;
    }

    @Override
    public boolean equals(Object object) {
        ChunkPos var2 = (ChunkPos) object;
        return var2.x == this.x && var2.z == this.z;
    }
}
