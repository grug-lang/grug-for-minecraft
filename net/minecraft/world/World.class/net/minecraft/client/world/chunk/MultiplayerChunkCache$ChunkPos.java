package net.minecraft.client.world.chunk;

final class MultiplayerChunkCache$ChunkPos {
    public final int x;
    public final int z;

    public MultiplayerChunkCache$ChunkPos(int x, int z) {
        this.x = x;
        this.z = z;
    }

    @Override
    public boolean equals(Object object) {
        if (!(object instanceof MultiplayerChunkCache$ChunkPos)) {
            return false;
        } else {
            MultiplayerChunkCache$ChunkPos var2 = (MultiplayerChunkCache$ChunkPos) object;
            return this.x == var2.x && this.z == var2.z;
        }
    }

    @Override
    public int hashCode() {
        return this.x << 16 ^ this.z;
    }
}
