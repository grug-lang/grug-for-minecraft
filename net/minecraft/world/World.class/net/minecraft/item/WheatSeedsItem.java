package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class WheatSeedsItem extends Item {
    private int plantBlock;

    public WheatSeedsItem(int item, int plantBlock) {
        super(item);
        this.plantBlock = plantBlock;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (face != 1) {
            return false;
        } else {
            int var8 = world.getBlock(x, y, z);
            if (var8 == Block.FARMLAND.id) {
                world.setBlock(x, y + 1, z, this.plantBlock);
                stack.size--;
                return true;
            } else {
                return false;
            }
        }
    }
}
