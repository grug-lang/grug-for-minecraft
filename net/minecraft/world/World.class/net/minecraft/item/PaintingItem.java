package net.minecraft.item;

import net.minecraft.entity.decoration.PaintingEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class PaintingItem extends Item {
    public PaintingItem(int i) {
        super(i);
        this.maxDamage = 64;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (face == 0) {
            return false;
        } else if (face == 1) {
            return false;
        } else {
            byte var8 = 0;
            if (face == 4) {
                var8 = 1;
            }

            if (face == 3) {
                var8 = 2;
            }

            if (face == 5) {
                var8 = 3;
            }

            PaintingEntity var9 = new PaintingEntity(world, x, y, z, var8);
            if (var9.canSurvive()) {
                world.addEntity(var9);
                stack.size--;
            }

            return true;
        }
    }
}
