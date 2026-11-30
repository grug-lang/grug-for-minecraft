package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

import java.util.Random;

public class TorchBlock extends Block {
    protected TorchBlock(int id, int sprite) {
        super(id, sprite, Material.DECORATION);
        this.setTicksRandomly(true);
    }

    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        return null;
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
        return 2;
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        if (world.isSolidBlock(x - 1, y, z)) {
            return true;
        } else if (world.isSolidBlock(x + 1, y, z)) {
            return true;
        } else if (world.isSolidBlock(x, y, z - 1)) {
            return true;
        } else {
            return world.isSolidBlock(x, y, z + 1) ? true : world.isSolidBlock(x, y - 1, z);
        }
    }

    @Override
    public void updateMetadataOnPlaced(World world, int x, int y, int z, int face) {
        int var6 = world.getBlockMetadata(x, y, z);
        if (face == 1 && world.isSolidBlock(x, y - 1, z)) {
            var6 = 5;
        }

        if (face == 2 && world.isSolidBlock(x, y, z + 1)) {
            var6 = 4;
        }

        if (face == 3 && world.isSolidBlock(x, y, z - 1)) {
            var6 = 3;
        }

        if (face == 4 && world.isSolidBlock(x + 1, y, z)) {
            var6 = 2;
        }

        if (face == 5 && world.isSolidBlock(x - 1, y, z)) {
            var6 = 1;
        }

        world.setBlockMetadata(x, y, z, var6);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        super.tick(world, x, y, z, random);
        if (world.getBlockMetadata(x, y, z) == 0) {
            this.onAdded(world, x, y, z);
        }
    }

    @Override
    public void onAdded(World world, int x, int y, int z) {
        if (world.isSolidBlock(x - 1, y, z)) {
            world.setBlockMetadata(x, y, z, 1);
        } else if (world.isSolidBlock(x + 1, y, z)) {
            world.setBlockMetadata(x, y, z, 2);
        } else if (world.isSolidBlock(x, y, z - 1)) {
            world.setBlockMetadata(x, y, z, 3);
        } else if (world.isSolidBlock(x, y, z + 1)) {
            world.setBlockMetadata(x, y, z, 4);
        } else if (world.isSolidBlock(x, y - 1, z)) {
            world.setBlockMetadata(x, y, z, 5);
        }

        this.canSurviveOrBreak(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        if (this.canSurviveOrBreak(world, x, y, z)) {
            int var6 = world.getBlockMetadata(x, y, z);
            boolean var7 = false;
            if (!world.isSolidBlock(x - 1, y, z) && var6 == 1) {
                var7 = true;
            }

            if (!world.isSolidBlock(x + 1, y, z) && var6 == 2) {
                var7 = true;
            }

            if (!world.isSolidBlock(x, y, z - 1) && var6 == 3) {
                var7 = true;
            }

            if (!world.isSolidBlock(x, y, z + 1) && var6 == 4) {
                var7 = true;
            }

            if (!world.isSolidBlock(x, y - 1, z) && var6 == 5) {
                var7 = true;
            }

            if (var7) {
                this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
                world.setBlock(x, y, z, 0);
            }
        }
    }

    private boolean canSurviveOrBreak(World world, int x, int y, int z) {
        if (!this.canBePlaced(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
            return false;
        } else {
            return true;
        }
    }

    @Override
    public HitResult rayTrace(World world, int x, int y, int z, Vec3d from, Vec3d to) {
        int var7 = world.getBlockMetadata(x, y, z) & 7;
        float var8 = 0.15F;
        if (var7 == 1) {
            this.setShape(0.0F, 0.2F, 0.5F - var8, var8 * 2.0F, 0.8F, 0.5F + var8);
        } else if (var7 == 2) {
            this.setShape(1.0F - var8 * 2.0F, 0.2F, 0.5F - var8, 1.0F, 0.8F, 0.5F + var8);
        } else if (var7 == 3) {
            this.setShape(0.5F - var8, 0.2F, 0.0F, 0.5F + var8, 0.8F, var8 * 2.0F);
        } else if (var7 == 4) {
            this.setShape(0.5F - var8, 0.2F, 1.0F - var8 * 2.0F, 0.5F + var8, 0.8F, 1.0F);
        } else {
            var8 = 0.1F;
            this.setShape(0.5F - var8, 0.0F, 0.5F - var8, 0.5F + var8, 0.6F, 0.5F + var8);
        }

        return super.rayTrace(world, x, y, z, from, to);
    }

    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        int var6 = world.getBlockMetadata(x, y, z);
        double var7 = x + 0.5F;
        double var9 = y + 0.7F;
        double var11 = z + 0.5F;
        double var13 = 0.22F;
        double var15 = 0.27F;
        if (var6 == 1) {
            world.addParticle("smoke", var7 - var15, var9 + var13, var11, 0.0, 0.0, 0.0);
            world.addParticle("flame", var7 - var15, var9 + var13, var11, 0.0, 0.0, 0.0);
        } else if (var6 == 2) {
            world.addParticle("smoke", var7 + var15, var9 + var13, var11, 0.0, 0.0, 0.0);
            world.addParticle("flame", var7 + var15, var9 + var13, var11, 0.0, 0.0, 0.0);
        } else if (var6 == 3) {
            world.addParticle("smoke", var7, var9 + var13, var11 - var15, 0.0, 0.0, 0.0);
            world.addParticle("flame", var7, var9 + var13, var11 - var15, 0.0, 0.0, 0.0);
        } else if (var6 == 4) {
            world.addParticle("smoke", var7, var9 + var13, var11 + var15, 0.0, 0.0, 0.0);
            world.addParticle("flame", var7, var9 + var13, var11 + var15, 0.0, 0.0, 0.0);
        } else {
            world.addParticle("smoke", var7, var9, var11, 0.0, 0.0, 0.0);
            world.addParticle("flame", var7, var9, var11, 0.0, 0.0, 0.0);
        }
    }
}
