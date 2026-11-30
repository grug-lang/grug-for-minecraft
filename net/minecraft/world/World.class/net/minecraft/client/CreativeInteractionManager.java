package net.minecraft.client;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class CreativeInteractionManager extends ClientPlayerInteractionManager {
    public CreativeInteractionManager(Minecraft minecraft) {
        super(minecraft);
        this.creative = true;
    }

    @Override
    public void adjustPlayer(PlayerEntity player) {
        for (int var2 = 0; var2 < 9; var2++) {
            if (player.inventory.items[var2] == null) {
                this.minecraft.player.inventory.items[var2] =
                        new ItemStack(((Block) Session.CREATIVE_INVENTORY.get(var2)).id);
            } else {
                this.minecraft.player.inventory.items[var2].size = 1;
            }
        }
    }

    @Override
    public boolean hasStatusBars() {
        return false;
    }

    @Override
    public void initWorld(World world) {
        super.initWorld(world);
    }

    @Override
    public void tick() {}
}
