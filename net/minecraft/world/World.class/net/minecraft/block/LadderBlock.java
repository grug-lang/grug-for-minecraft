package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Random;

public class LadderBlock extends Block {
    protected LadderBlock(int id, int sprite) {
        super(id, sprite, Material.DECORATION);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        float var6 = 0.125F;
        if (var5 == 2) {
            this.setShape(0.0F, 0.0F, 1.0F - var6, 1.0F, 1.0F, 1.0F);
        }

        if (var5 == 3) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, var6);
        }

        if (var5 == 4) {
            this.setShape(1.0F - var6, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        if (var5 == 5) {
            this.setShape(0.0F, 0.0F, 0.0F, var6, 1.0F, 1.0F);
        }

        return super.getCollisionShape(world, x, y, z);
    }

    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        int var5 = world.getBlockMetadata(x, y, z);
        float var6 = 0.125F;
        if (var5 == 2) {
            this.setShape(0.0F, 0.0F, 1.0F - var6, 1.0F, 1.0F, 1.0F);
        }

        if (var5 == 3) {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, var6);
        }

        if (var5 == 4) {
            this.setShape(1.0F - var6, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }

        if (var5 == 5) {
            this.setShape(0.0F, 0.0F, 0.0F, var6, 1.0F, 1.0F);
        }

        return super.getOutlineShape(world, x, y, z);
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    public boolean isCube() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 8;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        if (world.isSolidBlock(x - 1, y, z)) {
            return true;
        } else if (world.isSolidBlock(x + 1, y, z)) {
            return true;
        } else {
            return world.isSolidBlock(x, y, z - 1) ? true : world.isSolidBlock(x, y, z + 1);
        }
    }

    @Override
    public void updateMetadataOnPlaced(World world, int x, int y, int z, int face) {
        int var6 = world.getBlockMetadata(x, y, z);
        if ((var6 == 0 || face == 2) && world.isSolidBlock(x, y, z + 1)) {
            var6 = 2;
        }

        if ((var6 == 0 || face == 3) && world.isSolidBlock(x, y, z - 1)) {
            var6 = 3;
        }

        if ((var6 == 0 || face == 4) && world.isSolidBlock(x + 1, y, z)) {
            var6 = 4;
        }

        if ((var6 == 0 || face == 5) && world.isSolidBlock(x - 1, y, z)) {
            var6 = 5;
        }

        world.setBlockMetadata(x, y, z, var6);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        int var6 = world.getBlockMetadata(x, y, z);
        boolean var7 = false;
        if (var6 == 2 && world.isSolidBlock(x, y, z + 1)) {
            var7 = true;
        }

        if (var6 == 3 && world.isSolidBlock(x, y, z - 1)) {
            var7 = true;
        }

        if (var6 == 4 && world.isSolidBlock(x + 1, y, z)) {
            var7 = true;
        }

        if (var6 == 5 && world.isSolidBlock(x - 1, y, z)) {
            var7 = true;
        }

        if (!var7) {
            this.dropItems(world, x, y, z, var6);
            world.setBlock(x, y, z, 0);
        }

        super.neighborChanged(world, x, y, z, neighborBlock);
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }
}
