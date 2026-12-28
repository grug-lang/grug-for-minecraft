package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugLightSweep;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/**
 * Recomputes both light fields of a box from the blocks that define them. This version lights
 * incrementally, so a rebuilt room can keep light from the rooms built before it, and each side
 * computes its own: see {@link GrugLightSweep}.
 */
final class GrugRoomLight1122 implements GrugLightSweep.Field {
    private final World world;

    private GrugRoomLight1122(World world) {
        this.world = world;
    }

    static void sweep(World world, int[] box) {
        GrugLightSweep.sweep(
                new GrugRoomLight1122(world), box[0], box[1], box[2], box[3], box[4], box[5]);
    }

    @Override
    public int opacity(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        return world.getBlockState(pos).getLightOpacity(world, pos);
    }

    @Override
    public int emission(int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        IBlockState state = world.getBlockState(pos);
        return state.getLightValue(world, pos);
    }

    @Override
    public boolean seesSky(int x, int y, int z) {
        return world.canSeeSky(new BlockPos(x, y, z));
    }

    @Override
    public int sky(int x, int y, int z) {
        return world.getLightFor(EnumSkyBlock.SKY, new BlockPos(x, y, z));
    }

    @Override
    public int block(int x, int y, int z) {
        return world.getLightFor(EnumSkyBlock.BLOCK, new BlockPos(x, y, z));
    }

    @Override
    public void setSky(int x, int y, int z, int value) {
        world.setLightFor(EnumSkyBlock.SKY, new BlockPos(x, y, z), value);
    }

    @Override
    public void setBlock(int x, int y, int z, int value) {
        world.setLightFor(EnumSkyBlock.BLOCK, new BlockPos(x, y, z), value);
    }

    @Override
    public int topY() {
        return world.getHeight() - 1;
    }
}
