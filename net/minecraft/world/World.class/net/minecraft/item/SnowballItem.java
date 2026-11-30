package net.minecraft.item;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.world.World;

public class SnowballItem extends Item {
    public SnowballItem(int i) {
        super(i);
        this.maxStackSize = 16;
    }

    @Override
    public ItemStack startUsing(ItemStack stack, World world, PlayerEntity player) {
        stack.size--;
        world.playSound(player, "random.bow", 0.5F, 0.4F / (random.nextFloat() * 0.4F + 0.8F));
        world.addEntity(new SnowballEntity(world, player));
        return stack;
    }
}
