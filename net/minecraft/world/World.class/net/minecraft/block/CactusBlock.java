package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Random;

public class CactusBlock extends Block {
    protected CactusBlock(int id, int sprite) {
        super(id, sprite, Material.CACTUS);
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
    public Box getCollisionShape(World world, int x, int y, int z) {
        float var5 = 0.0625F;
        return Box.fromPool(x + var5, y, z + var5, x + 1 - var5, y + 1 - var5, z + 1 - var5);
    }

    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        float var5 = 0.0625F;
        return Box.fromPool(x + var5, y, z + var5, x + 1 - var5, y + 1, z + 1 - var5);
    }

    @Override
    public int getSprite(int face) {
        if (face == 1) {
            return this.sprite - 1;
        } else {
            return face == 0 ? this.sprite + 1 : this.sprite;
        }
    }

    @Override
    public boolean isCube() {
        return false;
    }

    @Override
    public boolean isSolid() {
        return false;
    }

    @Override
    public int getRenderType() {
        return 13;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return !super.canBePlaced(world, x, y, z) ? false : this.canSurvive(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (!this.canSurvive(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public boolean canSurvive(World world, int x, int y, int z) {
        if (world.getMaterial(x - 1, y, z).isSolid()) {
            return false;
        } else if (world.getMaterial(x + 1, y, z).isSolid()) {
            return false;
        } else if (world.getMaterial(x, y, z - 1).isSolid()) {
            return false;
        } else if (world.getMaterial(x, y, z + 1).isSolid()) {
            return false;
        } else {
            int var5 = world.getBlock(x, y - 1, z);
            return var5 == Block.CACTUS.id || var5 == Block.SAND.id;
        }
    }

    @Override
    public void onEntityCollision(World world, int x, int y, int z, Entity entity) {
        entity.takeDamage(null, 1);
    }
}
