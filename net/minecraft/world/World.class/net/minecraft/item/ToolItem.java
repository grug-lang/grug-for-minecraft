package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;

public class ToolItem extends Item {
    private Block[] effectiveBlocks;
    private float miningSpeed = 4.0F;
    private int attackDamage;
    protected int tier;

    public ToolItem(int id, int attackDamage, int tier, Block[] effectiveBlocks) {
        super(id);
        this.tier = tier;
        this.effectiveBlocks = effectiveBlocks;
        this.maxStackSize = 1;
        this.maxDamage = 32 << tier;
        if (tier == 3) {
            this.maxDamage *= 4;
        }

        this.miningSpeed = (tier + 1) * 2;
        this.attackDamage = attackDamage + tier;
    }

    @Override
    public float getMiningSpeed(ItemStack stack, Block block) {
        for (int var3 = 0; var3 < this.effectiveBlocks.length; var3++) {
            if (this.effectiveBlocks[var3] == block) {
                return this.miningSpeed;
            }
        }

        return 1.0F;
    }

    @Override
    public void attack(ItemStack stack, MobEntity target) {
        stack.takeDamageAndBreak(2);
    }

    @Override
    public void mineBlock(ItemStack stack, int x, int y, int z, int face) {
        stack.takeDamageAndBreak(1);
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
