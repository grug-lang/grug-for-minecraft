package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

import java.util.Random;

public class PlantBlock extends Block {
    protected PlantBlock(int id, int sprite) {
        super(id, Material.PLANT);
        this.sprite = sprite;
        this.setTicksRandomly(true);
        float var3 = 0.2F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, var3 * 3.0F, 0.5F + var3);
    }

    @Override
    public boolean canBePlaced(World world, int x, int y, int z) {
        return this.canBePlacedOn(world.getBlock(x, y - 1, z));
    }

    protected boolean canBePlacedOn(int block) {
        return block == Block.GRASS.id || block == Block.DIRT.id || block == Block.FARMLAND.id;
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        super.neighborChanged(world, x, y, z, neighborBlock);
        this.canSurviveOrBreak(world, x, y, z);
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        this.canSurviveOrBreak(world, x, y, z);
    }

    protected final void canSurviveOrBreak(World world, int x, int y, int z) {
        if (!this.canSurvive(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public boolean canSurvive(World world, int x, int y, int z) {
        return (world.getRawBrightness(x, y, z) >= 8 || world.hasSkyAccess(x, y, z))
                && this.canBePlacedOn(world.getBlock(x, y - 1, z));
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
        return 1;
    }
}
