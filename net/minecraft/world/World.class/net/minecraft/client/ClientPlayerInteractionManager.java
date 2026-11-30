package net.minecraft.client;

import net.minecraft.block.Block;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ClientPlayerInteractionManager {
    protected final Minecraft minecraft;
    public boolean creative = false;

    public ClientPlayerInteractionManager(Minecraft minecraft) {
        this.minecraft = minecraft;
    }

    public void initWorld(World world) {}

    public void startMiningBlock(int x, int y, int z, int face) {
        this.finishMiningBlock(x, y, z, face);
    }

    public boolean finishMiningBlock(int x, int y, int z, int face) {
        this.minecraft.particleManager.handleBlockBreaking(x, y, z);
        World var5 = this.minecraft.world;
        Block var6 = Block.BY_ID[var5.getBlock(x, y, z)];
        int var7 = var5.getBlockMetadata(x, y, z);
        boolean var8 = var5.setBlock(x, y, z, 0);
        if (var6 != null && var8) {
            this.minecraft.soundEngine.play(
                    var6.sounds.getBreaking(),
                    x + 0.5F,
                    y + 0.5F,
                    z + 0.5F,
                    (var6.sounds.getVolume() + 1.0F) / 2.0F,
                    var6.sounds.getPitch() * 0.8F);
            var6.onBroken(var5, x, y, z, var7);
        }

        return var8;
    }

    public void tickBlockMining(int x, int y, int z, int face) {}

    public void stopMiningBlock() {}

    public void render(float tickDelta) {}

    public float getReach() {
        return 5.0F;
    }

    public void initPlayer(PlayerEntity player) {}

    public void tick() {}

    public boolean hasStatusBars() {
        return true;
    }

    public void adjustPlayer(PlayerEntity player) {}

    public boolean useBlock(
            PlayerEntity player, World world, ItemStack itemInHand, int x, int y, int z, int face) {
        int var8 = world.getBlock(x, y, z);
        if (var8 > 0 && Block.BY_ID[var8].use(world, x, y, z, player)) {
            return true;
        } else {
            return itemInHand == null ? false : itemInHand.useOn(player, world, x, y, z, face);
        }
    }

    public PlayerEntity createPlayer(World world) {
        return new ClientPlayerEntity(this.minecraft, world, this.minecraft.session);
    }
}
