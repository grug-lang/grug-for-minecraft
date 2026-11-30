package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.world.World;

public class MinecartItem extends Item {
    public int type;

    public MinecartItem(int id, int i) {
        super(id);
        this.maxStackSize = 1;
        this.type = i;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        int var8 = world.getBlock(x, y, z);
        if (var8 == Block.RAIL.id) {
            world.addEntity(new MinecartEntity(world, x + 0.5F, y + 0.5F, z + 0.5F, this.type));
            stack.size--;
            return true;
        } else {
            return false;
        }
    }
}
