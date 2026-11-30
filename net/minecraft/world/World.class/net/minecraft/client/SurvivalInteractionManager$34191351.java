package net.minecraft.client;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.NaturalSpawner;
import net.minecraft.world.World;

class SurvivalInteractionManager$34191351 extends NaturalSpawner {
    SurvivalInteractionManager$34191351(
            SurvivalInteractionManager survivalInteractionManager,
            int i,
            Class class_,
            Class[] classs) {
        super(i, class_, classs);
        this.f_21167840 = survivalInteractionManager;
    }

    @Override
    protected BlockPos getRandomPosInChunk(World world, int chunkX, int chunkZ) {
        int var4 = chunkX + world.random.nextInt(16);
        int var5 = world.random.nextInt(world.random.nextInt(120) + 8);
        int var6 = chunkZ + world.random.nextInt(16);
        return new BlockPos(var4, var5, var6);
    }
}
