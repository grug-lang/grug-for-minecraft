package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugLightSweep;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * Recomputes both light fields of a box from the blocks that define them. This version lights
 * incrementally, so a rebuilt room can keep light from the rooms built before it, and each side
 * computes its own: see {@link GrugLightSweep}.
 */
final class GrugRoomLight1710 implements GrugLightSweep.Field {
    private final World world;

    private GrugRoomLight1710(World world) {
        this.world = world;
    }

    static void sweep(World world, int[] box) {
        GrugLightSweep.sweep(
                new GrugRoomLight1710(world), box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    @Override
    public int opacity(int x, int y, int z) {
        return world.getBlock(x, y, z).getLightOpacity();
    }

    @Override
    public int emission(int x, int y, int z) {
        return world.getBlock(x, y, z).getLightValue();
    }

    @Override
    public boolean seesSky(int x, int y, int z) {
        return world.canBlockSeeTheSky(x, y, z);
    }

    @Override
    public int sky(int x, int y, int z) {
        return world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
    }

    @Override
    public int block(int x, int y, int z) {
        return world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
    }

    @Override
    public void setSky(int x, int y, int z, int value) {
        world.setLightValue(EnumSkyBlock.Sky, x, y, z, value);
    }

    @Override
    public void setBlock(int x, int y, int z, int value) {
        world.setLightValue(EnumSkyBlock.Block, x, y, z, value);
    }

    @Override
    public int topY() {
        return world.getHeight() - 1;
    }
}
