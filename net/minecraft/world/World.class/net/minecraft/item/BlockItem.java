package net.minecraft.item;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

public class BlockItem extends Item {
    private int block;

    public BlockItem(int i) {
        super(i);
        this.block = i + 256;
        this.setSprite(Block.BY_ID[i + 256].getSprite(2));
    }

    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        if (world.getBlock(x, y, z) == Block.SNOW_LAYER.id) {
            face = 0;
        } else {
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
        }

        if (stack.size == 0) {
            return false;
        } else {
            if (world.canPlace(this.block, x, y, z, false)) {
                Block var8 = Block.BY_ID[this.block];
                if (world.setBlock(x, y, z, this.block)) {
                    Block.BY_ID[this.block].updateMetadataOnPlaced(world, x, y, z, face);
                    world.playSound(
                            x + 0.5F,
                            y + 0.5F,
                            z + 0.5F,
                            var8.sounds.getStepping(),
                            (var8.sounds.getVolume() + 1.0F) / 2.0F,
                            var8.sounds.getPitch() * 0.8F);
                    stack.size--;
                }
            }

            return true;
        }
    }
}
