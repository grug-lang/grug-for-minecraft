package net.minecraft.client;

import net.minecraft.block.Block;
import net.minecraft.entity.mob.animal.AnimalEntity;
import net.minecraft.entity.mob.animal.ChickenEntity;
import net.minecraft.entity.mob.animal.CowEntity;
import net.minecraft.entity.mob.animal.PigEntity;
import net.minecraft.entity.mob.animal.SheepEntity;
import net.minecraft.entity.mob.monster.CreeperEntity;
import net.minecraft.entity.mob.monster.Monster;
import net.minecraft.entity.mob.monster.SkeletonEntity;
import net.minecraft.entity.mob.monster.SlimeEntity;
import net.minecraft.entity.mob.monster.SpiderEntity;
import net.minecraft.entity.mob.monster.ZombieEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.NaturalSpawner;
import net.minecraft.world.World;

public class SurvivalInteractionManager extends ClientPlayerInteractionManager {
    private int targetBlockX = -1;
    private int targetBlockY = -1;
    private int targetBlockZ = -1;
    private float miningProgress = 0.0F;
    private float lastMiningProgress = 0.0F;
    private float miningTicks = 0.0F;
    private int miningCooldown = 0;
    private NaturalSpawner monsterSpawner =
            new SurvivalInteractionManager$34191351(
                    this,
                    200,
                    Monster.class,
                    new Class[] {
                        ZombieEntity.class,
                        SkeletonEntity.class,
                        CreeperEntity.class,
                        SpiderEntity.class,
                        SlimeEntity.class
                    });
    private NaturalSpawner animalSpawner =
            new NaturalSpawner(
                    15,
                    AnimalEntity.class,
                    new Class[] {
                        SheepEntity.class, PigEntity.class, CowEntity.class, ChickenEntity.class
                    });

    public SurvivalInteractionManager(Minecraft minecraft) {
        super(minecraft);
    }

    @Override
    public void initPlayer(PlayerEntity player) {
        player.yaw = -180.0F;
    }

    @Override
    public boolean finishMiningBlock(int x, int y, int z, int face) {
        int var5 = this.minecraft.world.getBlock(x, y, z);
        int var6 = this.minecraft.world.getBlockMetadata(x, y, z);
        boolean var7 = super.finishMiningBlock(x, y, z, face);
        ItemStack var8 = this.minecraft.player.getItemInHand();
        boolean var9 = this.minecraft.player.canMineBlock(Block.BY_ID[var5]);
        if (var8 != null) {
            var8.mineBlock(var5, x, y, z);
            if (var8.size == 0) {
                var8.onRemoved(this.minecraft.player);
                this.minecraft.player.clearItemInHand();
            }
        }

        if (var7 && var9) {
            Block.BY_ID[var5].afterMinedByPlayer(this.minecraft.world, x, y, z, var6);
        }

        return var7;
    }

    @Override
    public void startMiningBlock(int x, int y, int z, int face) {
        int var5 = this.minecraft.world.getBlock(x, y, z);
        if (var5 > 0 && this.miningProgress == 0.0F) {
            Block.BY_ID[var5].startMining(this.minecraft.world, x, y, z, this.minecraft.player);
        }

        if (var5 > 0 && Block.BY_ID[var5].getMiningSpeed(this.minecraft.player) >= 1.0F) {
            this.finishMiningBlock(x, y, z, face);
        }
    }

    @Override
    public void stopMiningBlock() {
        this.miningProgress = 0.0F;
        this.miningCooldown = 0;
    }

    @Override
    public void tickBlockMining(int x, int y, int z, int face) {
        if (this.miningCooldown > 0) {
            this.miningCooldown--;
        } else {
            if (x == this.targetBlockX && y == this.targetBlockY && z == this.targetBlockZ) {
                int var5 = this.minecraft.world.getBlock(x, y, z);
                if (var5 == 0) {
                    return;
                }

                Block var6 = Block.BY_ID[var5];
                this.miningProgress =
                        this.miningProgress + var6.getMiningSpeed(this.minecraft.player);
                if (this.miningTicks % 4.0F == 0.0F && var6 != null) {
                    this.minecraft.soundEngine.play(
                            var6.sounds.getStepping(),
                            x + 0.5F,
                            y + 0.5F,
                            z + 0.5F,
                            (var6.sounds.getVolume() + 1.0F) / 8.0F,
                            var6.sounds.getPitch() * 0.5F);
                }

                this.miningTicks++;
                if (this.miningProgress >= 1.0F) {
                    this.finishMiningBlock(x, y, z, face);
                    this.miningProgress = 0.0F;
                    this.lastMiningProgress = 0.0F;
                    this.miningTicks = 0.0F;
                    this.miningCooldown = 5;
                }
            } else {
                this.miningProgress = 0.0F;
                this.lastMiningProgress = 0.0F;
                this.miningTicks = 0.0F;
                this.targetBlockX = x;
                this.targetBlockY = y;
                this.targetBlockZ = z;
            }
        }
    }

    @Override
    public void render(float tickDelta) {
        if (this.miningProgress <= 0.0F) {
            this.minecraft.gui.progress = 0.0F;
            this.minecraft.worldRenderer.miningProgress = 0.0F;
        } else {
            float var2 =
                    this.lastMiningProgress
                            + (this.miningProgress - this.lastMiningProgress) * tickDelta;
            this.minecraft.gui.progress = var2;
            this.minecraft.worldRenderer.miningProgress = var2;
        }
    }

    @Override
    public float getReach() {
        return 4.0F;
    }

    @Override
    public void initWorld(World world) {
        super.initWorld(world);
    }

    @Override
    public void tick() {
        this.lastMiningProgress = this.miningProgress;
        this.monsterSpawner.tick(this.minecraft.world);
        this.animalSpawner.tick(this.minecraft.world);
        this.minecraft.soundEngine.tickMusic();
    }
}
