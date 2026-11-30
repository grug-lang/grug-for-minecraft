package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

import java.util.Random;

public class LeavesBlock extends TranslucentBlock {
    private int spriteIndex;
    private int updatesThisTick = 0;

    protected LeavesBlock(int id, int sprite) {
        super(id, sprite, Material.LEAVES, false);
        this.spriteIndex = sprite;
        this.setTicksRandomly(true);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        this.updatesThisTick = 0;
        this.updateLogProximity(world, x, y, z);
        super.neighborChanged(world, x, y, z, neighborBlock);
    }

    public void updateNeighborLogProximity(
            World world, int neighborX, int neighborY, int neighborZ, int proximity) {
        if (world.getBlock(neighborX, neighborY, neighborZ) == this.id) {
            int var6 = world.getBlockMetadata(neighborX, neighborY, neighborZ);
            if (var6 != 0 && var6 == proximity - 1) {
                this.updateLogProximity(world, neighborX, neighborY, neighborZ);
            }
        }
    }

    public void updateLogProximity(World world, int x, int y, int z) {
        if (this.updatesThisTick++ < 100) {
            int var5 = world.getMaterial(x, y - 1, z).isSolid() ? 16 : 0;
            int var6 = world.getBlockMetadata(x, y, z);
            if (var6 == 0) {
                var6 = 1;
                world.setBlockMetadata(x, y, z, 1);
            }

            var5 = this.getLogProximity(world, x, y - 1, z, var5);
            var5 = this.getLogProximity(world, x, y, z - 1, var5);
            var5 = this.getLogProximity(world, x, y, z + 1, var5);
            var5 = this.getLogProximity(world, x - 1, y, z, var5);
            var5 = this.getLogProximity(world, x + 1, y, z, var5);
            int var7 = var5 - 1;
            if (var7 < 10) {
                var7 = 1;
            }

            if (var7 != var6) {
                world.setBlockMetadata(x, y, z, var7);
                this.updateNeighborLogProximity(world, x, y - 1, z, var6);
                this.updateNeighborLogProximity(world, x, y + 1, z, var6);
                this.updateNeighborLogProximity(world, x, y, z - 1, var6);
                this.updateNeighborLogProximity(world, x, y, z + 1, var6);
                this.updateNeighborLogProximity(world, x - 1, y, z, var6);
                this.updateNeighborLogProximity(world, x + 1, y, z, var6);
            }
        }
    }

    private int getLogProximity(
            World world, int neighborX, int neighborY, int neighborZ, int proximity) {
        int var6 = world.getBlock(neighborX, neighborY, neighborZ);
        if (var6 == Block.LOG.id) {
            return 16;
        } else {
            if (var6 == this.id) {
                int var7 = world.getBlockMetadata(neighborX, neighborY, neighborZ);
                if (var7 != 0 && var7 > proximity) {
                    return var7;
                }
            }

            return proximity;
        }
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        int var6 = world.getBlockMetadata(x, y, z);
        if (var6 == 0) {
            this.updatesThisTick = 0;
            this.updateLogProximity(world, x, y, z);
        } else if (var6 == 1) {
            this.breakLeaves(world, x, y, z);
        } else if (random.nextInt(10) == 0) {
            this.updateLogProximity(world, x, y, z);
        }
    }

    private void breakLeaves(World world, int x, int y, int z) {
        this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
        world.setBlock(x, y, z, 0);
    }

    @Override
    public int getBaseDropCount(Random random) {
        return random.nextInt(20) == 0 ? 1 : 0;
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Block.SAPLING.id;
    }

    @Override
    public boolean isSolid() {
        return !this.culling;
    }

    public void setCulling(boolean culling) {
        this.culling = culling;
        this.sprite = this.spriteIndex + (culling ? 0 : 1);
    }

    @Override
    public void onSteppedOn(World world, int x, int y, int z, Entity entity) {
        super.onSteppedOn(world, x, y, z, entity);
    }
}
