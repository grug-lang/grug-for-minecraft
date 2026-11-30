package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;

public class SwordItem extends Item {
    private int attackDamage;

    public SwordItem(int id, int tier) {
        super(id);
        this.maxStackSize = 1;
        this.maxDamage = 32 << tier;
        if (tier == 3) {
            this.maxDamage *= 4;
        }

        this.attackDamage = 4 + tier * 2;
    }

    @Override
    public float getMiningSpeed(ItemStack stack, Block block) {
        return 1.5F;
    }

    @Override
    public void attack(ItemStack stack, MobEntity target) {
        stack.takeDamageAndBreak(1);
    }

    @Override
    public void mineBlock(ItemStack stack, int x, int y, int z, int face) {
        stack.takeDamageAndBreak(2);
    }

    @Override
    public int getAttackDamage(Entity target) {
        return this.attackDamage;
    }

    @Override
    public boolean isHandheld() {
        return true;
    }
}
