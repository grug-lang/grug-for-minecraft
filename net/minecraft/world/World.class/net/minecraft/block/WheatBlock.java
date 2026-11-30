package net.minecraft.block;

import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

import java.util.Random;

public class WheatBlock extends PlantBlock {
    protected WheatBlock(int i, int j) {
        super(i, j);
        this.sprite = j;
        this.setTicksRandomly(true);
        float var3 = 0.5F;
        this.setShape(0.5F - var3, 0.0F, 0.5F - var3, 0.5F + var3, 0.25F, 0.5F + var3);
    }

    @Override
    protected boolean canBePlacedOn(int block) {
        return block == Block.FARMLAND.id;
    }

    @Override
    public void tick(World world, int x, int y, int z, Random random) {
        super.tick(world, x, y, z, random);
        if (world.getRawBrightness(x, y + 1, z) >= 9) {
            int var6 = world.getBlockMetadata(x, y, z);
            if (var6 < 7) {
                float var7 = this.getGrowthSpeed(world, x, y, z);
                if (random.nextInt((int) (100.0F / var7)) == 0) {
                    world.setBlockMetadata(x, y, z, ++var6);
                }
            }
        }
    }

    private float getGrowthSpeed(World world, int x, int y, int z) {
        float var5 = 1.0F;
        int var6 = world.getBlock(x, y, z - 1);
        int var7 = world.getBlock(x, y, z + 1);
        int var8 = world.getBlock(x - 1, y, z);
        int var9 = world.getBlock(x + 1, y, z);
        int var10 = world.getBlock(x - 1, y, z - 1);
        int var11 = world.getBlock(x + 1, y, z - 1);
        int var12 = world.getBlock(x + 1, y, z + 1);
        int var13 = world.getBlock(x - 1, y, z + 1);
        boolean var14 = var8 == this.id || var9 == this.id;
        boolean var15 = var6 == this.id || var7 == this.id;
        boolean var16 =
                var10 == this.id || var11 == this.id || var12 == this.id || var13 == this.id;

        for (int var17 = x - 1; var17 <= x + 1; var17++) {
            for (int var18 = z - 1; var18 <= z + 1; var18++) {
                int var19 = world.getBlock(var17, y - 1, var18);
                float var20 = 0.0F;
                if (var19 == Block.FARMLAND.id) {
                    var20 = 1.0F;
                    if (world.getBlockMetadata(var17, y - 1, var18) > 0) {
                        var20 = 3.0F;
                    }
                }

                if (var17 != x || var18 != z) {
                    var20 /= 4.0F;
                }

                var5 += var20;
            }
        }

        if (var16 || var14 && var15) {
            var5 /= 2.0F;
        }

        return var5;
    }

    @Override
    public int getSprite(int face, int metadata) {
        if (metadata < 0) {
            metadata = 7;
        }

        return this.sprite + metadata;
    }

    @Override
    public int getRenderType() {
        return 6;
    }

    @Override
    public void onBroken(World world, int x, int y, int z, int metadata) {
        super.onBroken(world, x, y, z, metadata);

        for (int var6 = 0; var6 < 3; var6++) {
            if (world.random.nextInt(15) <= metadata) {
                float var7 = 0.7F;
                float var8 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5F;
                float var9 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5F;
                float var10 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5F;
                ItemEntity var11 =
                        new ItemEntity(
                                world,
                                x + var8,
                                y + var9,
                                z + var10,
                                new ItemStack(Item.WHEAT_SEEDS));
                var11.pickUpDelay = 10;
                world.addEntity(var11);
            }
        }
    }

    @Override
    public int getDropItem(int metadata, Random random) {
        System.out.println("Get resource: " + metadata);
        return metadata == 7 ? Item.WHEAT.id : -1;
    }

    @Override
    public int getBaseDropCount(Random random) {
        return 1;
    }
}
