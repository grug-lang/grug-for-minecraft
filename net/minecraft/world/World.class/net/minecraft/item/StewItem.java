package net.minecraft.item;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class StewItem extends FoodItem {
    public StewItem(int id, int hungerPoints) {
        super(id, hungerPoints);
    }

    @Override
    public ItemStack startUsing(ItemStack stack, World world, PlayerEntity player) {
        super.startUsing(stack, world, player);
        return new ItemStack(Item.BOWL);
    }
}
