package net.minecraft.item;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.world.World;

public class BowItem extends Item {
    public BowItem(int i) {
        super(i);
        this.maxStackSize = 1;
    }

    @Override
    public ItemStack startUsing(ItemStack stack, World world, PlayerEntity player) {
        if (player.inventory.removeOne(Item.ARROW.id)) {
            world.playSound(player, "random.bow", 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
            world.addEntity(new ArrowEntity(world, player));
        }

        return stack;
    }
}
