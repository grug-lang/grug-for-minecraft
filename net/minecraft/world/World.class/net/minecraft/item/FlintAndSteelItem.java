package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class FlintAndSteelItem extends Item {
    public FlintAndSteelItem(int i) {
        super(i);
        this.maxStackSize = 1;
        this.maxDamage = 64;
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (face == 0) {
            y--;
        }

        if (face == 1) {
            y++;
        }

        if (face == 2) {
            z--;
        }

        if (face == 3) {
            z++;
        }

        if (face == 4) {
            x--;
        }

        if (face == 5) {
            x++;
        }

        int var8 = world.getBlock(x, y, z);
        if (var8 == 0) {
            world.playSound(
                    x + 0.5,
                    y + 0.5,
                    z + 0.5,
                    "fire.ignite",
                    1.0F,
                    random.nextFloat() * 0.4F + 0.8F);
            world.setBlock(x, y, z, Block.FIRE.id);
        }

        stack.takeDamageAndBreak(1);
        return true;
    }
}
