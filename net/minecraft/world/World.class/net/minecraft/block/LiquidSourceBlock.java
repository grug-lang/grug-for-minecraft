package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.world.World;

import java.util.Random;

public class LiquidSourceBlock extends LiquidBlock {
    protected LiquidSourceBlock(int i, Material material) {
        super(i, material);
        this.setTicksRandomly(false);
        if (material == Material.LAVA) {
            this.setTicksRandomly(true);
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        super.neighborChanged(world, x, y, z, neighborBlock);
        if (world.getBlock(x, y, z) == this.id) {
            this.convertToFlowing(world, x, y, z);
        }
    }

    private void convertToFlowing(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        world.suppressNeighborChangedUpdates = true;
        world.setBlockWithMetadataQuietly(x, y, z, this.id - 1, var5);
        world.notifyRegionChanged(x, y, z, x, y, z);
        world.scheduleTick(x, y, z, this.id - 1);
        world.suppressNeighborChangedUpdates = false;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (this.material == Material.LAVA) {
            int var6 = random.nextInt(3);

            for (int var7 = 0; var7 < var6; var7++) {
                x += random.nextInt(3) - 1;
                y++;
                z += random.nextInt(3) - 1;
                int var8 = world.getBlock(x, y, z);
                if (var8 == 0) {
                    if (this.isFlammable(world, x - 1, y, z)
                            || this.isFlammable(world, x + 1, y, z)
                            || this.isFlammable(world, x, y, z - 1)
                            || this.isFlammable(world, x, y, z + 1)
                            || this.isFlammable(world, x, y - 1, z)
                            || this.isFlammable(world, x, y + 1, z)) {
                        world.setBlock(x, y, z, Block.FIRE.id);
                        return;
                    }
                } else if (Block.BY_ID[var8].material.blocksMovement()) {
                    return;
                }
            }
        }
    }

    private boolean isFlammable(World world, int x, int y, int z) {
        return world.getMaterial(x, y, z).isFlammable();
    }
}
