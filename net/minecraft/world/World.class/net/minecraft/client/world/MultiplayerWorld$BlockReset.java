package net.minecraft.client.world;

class MultiplayerWorld$BlockReset {
    int x;
    int y;
    int z;
    int delay;
    int block;
    int metadata;

    public MultiplayerWorld$BlockReset(
            MultiplayerWorld multiplayerWorld, int x, int y, int z, int block, int metadata) {
        this.f_47167417 = multiplayerWorld;
        this.x = x;
        this.y = y;
        this.z = z;
        this.delay = 80;
        this.block = block;
        this.metadata = metadata;
    }
}
