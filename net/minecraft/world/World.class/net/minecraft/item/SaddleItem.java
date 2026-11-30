package net.minecraft.item;

import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.PigEntity;

public class SaddleItem extends Item {
    public SaddleItem(int i) {
        super(i);
        this.maxStackSize = 1;
        this.maxDamage = 64;
    }

    @Override
    public void interact(ItemStack stack, MobEntity entity) {
        if (entity instanceof PigEntity) {
            PigEntity var3 = (PigEntity) entity;
            if (!var3.saddled) {
                var3.saddled = true;
                stack.size--;
            }
        }
    }

    @Override
    public void attack(ItemStack stack, MobEntity target) {
        this.interact(stack, target);
    }
}
