package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.Random;

public class SnowLayerBlock extends Block {
    protected SnowLayerBlock(int id, int sprite) {
        super(id, sprite, Material.SNOW_LAYER);
        this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 0.125F, 1.0F);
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
    public boolean canBePlaced(World world, int x, int y, int z) {
        int var5 = world.getBlock(x, y - 1, z);
        return var5 != 0 && Block.BY_ID[var5].isSolid()
                ? world.getMaterial(x, y - 1, z).blocksMovement()
                : false;
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int neighborBlock) {
        this.canBePlacedOrBreak(world, x, y, z);
    }

    private boolean canBePlacedOrBreak(World world, int x, int y, int z) {
        if (!this.canBePlaced(world, x, y, z)) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
            return false;
        } else {
            return true;
        }
    }

    @Override
    public void afterMinedByPlayer(World world, int x, int y, int z, int metadata) {
        int var6 = Item.SNOWBALL.id;
        float var7 = 0.7F;
        double var8 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5;
        double var10 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5;
        double var12 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5;
        ItemEntity var14 =
                new ItemEntity(world, x + var8, y + var10, z + var12, new ItemStack(var6));
        var14.pickUpDelay = 10;
        world.addEntity(var14);
        world.setBlock(x, y, z, 0);
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        return Item.SNOWBALL.id;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 0;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        if (world.getLight(LightType.BLOCK, x, y, z) > 11) {
            this.dropItems(world, x, y, z, world.getBlockMetadata(x, y, z));
            world.setBlock(x, y, z, 0);
        }
    }

    @Override
    public boolean shouldRenderFace(WorldView world, int x, int y, int z, int face) {
        Material var6 = world.getMaterial(x, y, z);
        if (face == 1) {
            return true;
        } else {
            return var6 == this.material ? false : super.shouldRenderFace(world, x, y, z, face);
        }
    }
}
