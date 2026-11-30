package net.minecraft.block;

import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class JukeboxBlock extends Block {
    protected JukeboxBlock(int id, int sprite) {
        super(id, sprite, Material.WOOD);
    }

    @Override
    public int getSprite(int face) {
        return this.sprite + (face == 1 ? 1 : 0);
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        int var6 = world.getBlockMetadata(x, y, z);
        if (var6 > 0) {
            this.removeRecord(world, x, y, z, var6);
            return true;
        } else {
            return false;
        }
    }

    public void removeRecord(World world, int x, int y, int z, int metadata) {
        world.playRecordMusic(null, x, y, z);
        world.setBlockMetadata(x, y, z, 0);
        int var6 = Item.RECORD_13.id + metadata - 1;
        float var7 = 0.7F;
        double var8 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5;
        double var10 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.2 + 0.6;
        double var12 = world.random.nextFloat() * var7 + (1.0F - var7) * 0.5;
        ItemEntity var14 =
                new ItemEntity(world, x + var8, y + var10, z + var12, new ItemStack(var6));
        var14.pickUpDelay = 10;
        world.addEntity(var14);
    }

    @Override
    public void dropItems(World world, int x, int y, int z, int metadata, float luck) {
        if (!world.isMultiplayer) {
            if (metadata > 0) {
                this.removeRecord(world, x, y, z, metadata);
            }

            super.dropItems(world, x, y, z, metadata, luck);
        }
    }
}
