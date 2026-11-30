package net.minecraft.world;

import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.SkeletonEntity;
import net.minecraft.entity.mob.monster.SpiderEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.ProgressListener;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.MathHelper;

import java.util.HashSet;
import java.util.Set;

public class NaturalSpawner {
    private int cap;
    private Class baseType;
    private Class[] types;
    private Set mobSpawningChunks = new HashSet();

    public NaturalSpawner(int cap, Class baseType, Class[] types) {
        this.cap = cap;
        this.baseType = baseType;
        this.types = types;
    }

    public void tick(World world) {
        int var2 = world.getEntityCount(this.baseType);
        if (var2 < this.cap) {
            for (int var3 = 0; var3 < 3; var3++) {
                this.run(world, 1, null);
            }
        }
    }

    protected BlockPos getRandomPosInChunk(World world, int chunkX, int chunkZ) {
        int var4 = chunkX + world.random.nextInt(16);
        int var5 = world.random.nextInt(128);
        int var6 = chunkZ + world.random.nextInt(16);
        return new BlockPos(var4, var5, var6);
    }

    private int run(World world, int i, ProgressListener listener) {
        this.mobSpawningChunks.clear();

        for (int var4 = 0; var4 < world.players.size(); var4++) {
            PlayerEntity var5 = (PlayerEntity) world.players.get(var4);
            int var6 = MathHelper.floor(var5.x / 16.0);
            int var7 = MathHelper.floor(var5.z / 16.0);
            byte var8 = 4;

            for (int var9 = -var8; var9 <= var8; var9++) {
                for (int var10 = -var8; var10 <= var8; var10++) {
                    this.mobSpawningChunks.add(new ChunkPos(var9 + var6, var10 + var7));
                }
            }
        }

        int var26 = 0;

        for (ChunkPos var28 : this.mobSpawningChunks) {
            if (world.random.nextInt(10) == 0) {
                int var29 = world.random.nextInt(this.types.length);
                BlockPos var30 = this.getRandomPosInChunk(world, var28.x * 16, var28.z * 16);
                int var31 = var30.x;
                int var32 = var30.y;
                int var11 = var30.z;
                if (world.isSolidBlock(var31, var32, var11)) {
                    return 0;
                }

                if (world.getMaterial(var31, var32, var11) != Material.AIR) {
                    return 0;
                }

                for (int var12 = 0; var12 < 3; var12++) {
                    int var13 = var31;
                    int var14 = var32;
                    int var15 = var11;
                    byte var16 = 6;

                    for (int var17 = 0; var17 < 2; var17++) {
                        var13 += world.random.nextInt(var16) - world.random.nextInt(var16);
                        var14 += world.random.nextInt(1) - world.random.nextInt(1);
                        var15 += world.random.nextInt(var16) - world.random.nextInt(var16);
                        if (world.isSolidBlock(var13, var14 - 1, var15)
                                && !world.isSolidBlock(var13, var14, var15)
                                && !world.getMaterial(var13, var14, var15).isLiquid()
                                && !world.isSolidBlock(var13, var14 + 1, var15)) {
                            float var18 = var13 + 0.5F;
                            float var19 = var14;
                            float var20 = var15 + 0.5F;
                            if (world.getNearestPlayer(var18, var19, var20, 24.0) == null) {
                                float var21 = var18 - world.spawnPointX;
                                float var22 = var19 - world.spawnPointY;
                                float var23 = var20 - world.spawnPointZ;
                                float var24 = var21 * var21 + var22 * var22 + var23 * var23;
                                if (!(var24 < 576.0F)) {
                                    try {
                                        var33 =
                                                (MobEntity)
                                                        this.types[var29]
                                                                .getConstructor(World.class)
                                                                .newInstance(world);
                                    } catch (Exception var25) {
                                        var25.printStackTrace();
                                        return var26;
                                    }

                                    var33.setPositionAndAngles(
                                            var18,
                                            var19,
                                            var20,
                                            world.random.nextFloat() * 360.0F,
                                            0.0F);
                                    if (var33.canSpawn()) {
                                        var26++;
                                        world.addEntity(var33);
                                        if (var33 instanceof SpiderEntity
                                                && world.random.nextInt(100) == 0) {
                                            SkeletonEntity var34 = new SkeletonEntity(world);
                                            var34.setPositionAndAngles(
                                                    var18, var19, var20, var33.yaw, 0.0F);
                                            world.addEntity(var34);
                                            var34.startRiding(var33);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        return var26;
    }
}
