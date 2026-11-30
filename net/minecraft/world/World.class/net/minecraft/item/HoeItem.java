package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class HoeItem extends Item {
    public HoeItem(int id, int tier) {
        super(id);
        this.maxStackSize = 1;
        this.maxDamage = 32 << tier;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        int var8 = world.getBlock(x, y, z);
        Material var9 = world.getMaterial(x, y + 1, z);
        if ((var9.isSolid() || var8 != Block.GRASS.id) && var8 != Block.DIRT.id) {
            return false;
        } else {
            Block var10 = Block.FARMLAND;
            world.playSound(
                    x + 0.5F,
                    y + 0.5F,
                    z + 0.5F,
                    var10.sounds.getStepping(),
                    (var10.sounds.getVolume() + 1.0F) / 2.0F,
                    var10.sounds.getPitch() * 0.8F);
            world.setBlock(x, y, z, var10.id);
            stack.takeDamageAndBreak(1);
            if (world.random.nextInt(8) == 0 && var8 == Block.GRASS.id) {
                byte var11 = 1;

                for (int var12 = 0; var12 < var11; var12++) {
                    float var13 = 0.7F;
                    float var14 = world.random.nextFloat() * var13 + (1.0F - var13) * 0.5F;
                    float var15 = 1.2F;
                    float var16 = world.random.nextFloat() * var13 + (1.0F - var13) * 0.5F;
                    ItemEntity var17 =
                            new ItemEntity(
                                    world,
                                    x + var14,
                                    y + var15,
                                    z + var16,
                                    new ItemStack(Item.WHEAT_SEEDS));
                    var17.pickUpDelay = 10;
                    world.addEntity(var17);
                }
            }

            return true;
        }
    }

    @Override
    public boolean isHandheld() {
        return true;
    }
}
