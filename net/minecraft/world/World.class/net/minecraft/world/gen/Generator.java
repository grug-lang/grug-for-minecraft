package net.minecraft.world.gen;

import net.minecraft.world.World;
import net.minecraft.world.gen.chunk.OverworldChunkGenerator;

import java.util.Random;

public class Generator {
    protected int range = 8;
    protected Random random = new Random();

    public void place(
            OverworldChunkGenerator generator, World world, int chunkX, int chunkZ, byte[] blocks) {
        int var6 = this.range;
        this.random.setSeed(world.seed);
        long var7 = this.random.nextLong() / 2L * 2L + 1L;
        long var9 = this.random.nextLong() / 2L * 2L + 1L;

        for (int var11 = chunkX - var6; var11 <= chunkX + var6; var11++) {
            for (int var12 = chunkZ - var6; var12 <= chunkZ + var6; var12++) {
                this.random.setSeed(var11 * var7 + var12 * var9 ^ world.seed);
                this.place(world, var11, var12, chunkX, chunkZ, blocks);
            }
        }
    }

    protected void place(
            World world, int startChunkX, int startChunkZ, int chunkX, int chunkZ, byte[] blocks) {}
}
