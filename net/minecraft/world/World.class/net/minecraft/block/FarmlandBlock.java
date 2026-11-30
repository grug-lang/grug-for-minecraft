package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Random;

public class FarmlandBlock extends Block {
    protected FarmlandBlock(int id) {
        super(id, Material.GRASS);
        this.sprite = 87;
        this.setTicksRandomly(true);
        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.9375F, 1.0F);
        this.setOpacity(255);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return Box.fromPool(x + 0, y + 0, z + 0, x + 1, y + 1, z + 1);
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
    public int getSprite(int face, int metadata) {
        if (face == 1 && metadata > 0) {
            return this.sprite - 1;
        } else {
            return face == 1 ? this.sprite : 2;
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (random.nextInt(5) == 0) {
            if (this.isNearWater(world, x, y, z)) {
                world.setBlockMetadata(x, y, z, 7);
            } else {
                int var6 = world.getBlockMetadata(x, y, z);
                if (var6 > 0) {
                    world.setBlockMetadata(x, y, z, var6 - 1);
                } else if (!this.isUnderCrop(world, x, y, z)) {
                    world.setBlock(x, y, z, Block.DIRT.id);
                }
            }
        }
    }

    @Override
    public void onSteppedOn(World world, int x, int y, int z, Entity entity) {
        if (world.random.nextInt(4) == 0) {
            world.setBlock(x, y, z, Block.DIRT.id);
        }
    }

    private boolean isUnderCrop(World world, int x, int y, int z) {
        byte var5 = 0;

        for (int var6 = x - var5; var6 <= x + var5; var6++) {
            for (int var7 = z - var5; var7 <= z + var5; var7++) {
                if (world.getBlock(var6, y + 1, var7) == Block.WHEAT.id) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean isNearWater(World world, int x, int y, int z) {
        for (int var5 = x - 4; var5 <= x + 4; var5++) {
            for (int var6 = y; var6 <= y + 1; var6++) {
                for (int var7 = z - 4; var7 <= z + 4; var7++) {
                    if (world.getMaterial(var5, var6, var7) == Material.WATER) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        super.neighborChanged(world, x, y, z, neighborBlock);
        Material var6 = world.getMaterial(x, y + 1, z);
        if (var6.isSolid()) {
            world.setBlock(x, y, z, Block.DIRT.id);
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.DIRT.getDropItem(0, random);
    }
}
