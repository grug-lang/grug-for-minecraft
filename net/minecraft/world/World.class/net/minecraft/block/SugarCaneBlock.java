package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Random;

public class SugarCaneBlock extends Block {
    protected SugarCaneBlock(int id, int sprite) {
        super(id, Material.PLANT);
        this.sprite = sprite;
        float var3 = 0.375F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, 1.0F, 0.5F + var3);
        this.setTicksRandomly(true);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getBlock(x, y + 1, z) == 0) {
            int var6 = 1;

            while (world.getBlock(x, y - var6, z) == this.id) {
                var6++;
            }

            if (var6 < 3) {
                int var7 = world.getBlockMetadata(x, y, z);
                if (var7 == 15) {
                    world.setBlock(x, y + 1, z, this.id);
                    world.setBlockMetadata(x, y, z, 0);
                } else {
                    world.setBlockMetadata(x, y, z, var7 + 1);
                }
            }
        }
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y - 1, z);
        if (var5 == this.id) {
            return true;
        } else if (var5 != Block.GRASS.id && var5 != Block.DIRT.id) {
            return false;
        } else if (world.getMaterial(x - 1, y - 1, z) == Material.WATER) {
            return true;
        } else if (world.getMaterial(x + 1, y - 1, z) == Material.WATER) {
            return true;
        } else {
            return world.getMaterial(x, y - 1, z - 1) == Material.WATER
                    ? true
                    : world.getMaterial(x, y - 1, z + 1) == Material.WATER;
        }
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        this.tryBreak(world, x, y, z);
    }

    protected final void tryBreak(World world, int x, int y, int z) {
        if (!this.canSurvive(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public boolean canSurvive(World world, int x, int y, int z) {
        return this.canBePlaced(world, x, y, z);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.REEDS.id;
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
        return 1;
    }
}
