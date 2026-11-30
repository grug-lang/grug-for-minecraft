package net.minecraft.client;

import net.minecraft.block.Block;
import net.minecraft.client.entity.particle.BlockParticle;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ParticleManager {
    protected World world;
    private List[] particles = new List[4];
    private TextureManager textureManager;
    private Random random = new Random();

    public ParticleManager(World world, TextureManager textureManager) {
        if (world != null) {
            this.world = world;
        }

        this.textureManager = textureManager;

        for (int var3 = 0; var3 < 4; var3++) {
            this.particles[var3] = new ArrayList();
        }
    }

    public void add(Particle particle) {
        int var2 = particle.getAtlasType();
        this.particles[var2].add(particle);
    }

    public void tick() {
        for (int var1 = 0; var1 < 4; var1++) {
            for (int var2 = 0; var2 < this.particles[var1].size(); var2++) {
                Particle var3 = (Particle) this.particles[var1].get(var2);
                var3.tick();
                if (var3.removed) {
                    this.particles[var1].remove(var2--);
                }
            }
        }
    }

    public void render(Entity camera, float tickDelta) {
        float var3 = MathHelper.cos(camera.yaw * (float) Math.PI / 180.0F);
        float var4 = MathHelper.sin(camera.yaw * (float) Math.PI / 180.0F);
        float var5 = -var4 * MathHelper.sin(camera.pitch * (float) Math.PI / 180.0F);
        float var6 = var3 * MathHelper.sin(camera.pitch * (float) Math.PI / 180.0F);
        float var7 = MathHelper.cos(camera.pitch * (float) Math.PI / 180.0F);
        Particle.lerpCameraX = camera.prevX + (camera.x - camera.prevX) * tickDelta;
        Particle.lerpCameraY = camera.prevY + (camera.y - camera.prevY) * tickDelta;
        Particle.lerpCameraZ = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;

        for (int var8 = 0; var8 < 3; var8++) {
            if (this.particles[var8].size() != 0) {
                int var9 = 0;
                if (var8 == 0) {
                    var9 = this.textureManager.load("/particles.png");
                }

                if (var8 == 1) {
                    var9 = this.textureManager.load("/terrain.png");
                }

                if (var8 == 2) {
                    var9 = this.textureManager.load("/gui/items.png");
                }

                GL11.glBindTexture(3553, var9);
                Tesselator var10 = Tesselator.INSTANCE;
                var10.begin();

                for (int var11 = 0; var11 < this.particles[var8].size(); var11++) {
                    Particle var12 = (Particle) this.particles[var8].get(var11);
                    var12.render(var10, tickDelta, var3, var7, var4, var5, var6);
                }

                var10.end();
            }
        }
    }

    public void renderLit(Entity camera, float tickDelta) {
        byte var3 = 3;
        if (this.particles[var3].size() != 0) {
            Tesselator var4 = Tesselator.INSTANCE;

            for (int var5 = 0; var5 < this.particles[var3].size(); var5++) {
                Particle var6 = (Particle) this.particles[var3].get(var5);
                var6.render(var4, tickDelta, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
            }
        }
    }

    public void setWorld(World world) {
        this.world = world;

        for (int var2 = 0; var2 < 4; var2++) {
            this.particles[var2].clear();
        }
    }

    public void handleBlockBreaking(int x, int y, int z) {
        int var4 = this.world.getBlock(x, y, z);
        if (var4 != 0) {
            Block var5 = Block.BY_ID[var4];
            byte var6 = 4;

            for (int var7 = 0; var7 < var6; var7++) {
                for (int var8 = 0; var8 < var6; var8++) {
                    for (int var9 = 0; var9 < var6; var9++) {
                        double var10 = x + (var7 + 0.5) / var6;
                        double var12 = y + (var8 + 0.5) / var6;
                        double var14 = z + (var9 + 0.5) / var6;
                        this.add(
                                new BlockParticle(
                                        this.world,
                                        var10,
                                        var12,
                                        var14,
                                        var10 - x - 0.5,
                                        var12 - y - 0.5,
                                        var14 - z - 0.5,
                                        var5));
                    }
                }
            }
        }
    }

    public void handleBlockMining(int x, int y, int z, int face) {
        int var5 = this.world.getBlock(x, y, z);
        if (var5 != 0) {
            Block var6 = Block.BY_ID[var5];
            float var7 = 0.1F;
            double var8 =
                    x
                            + this.random.nextDouble() * (var6.maxX - var6.minX - var7 * 2.0F)
                            + var7
                            + var6.minX;
            double var10 =
                    y
                            + this.random.nextDouble() * (var6.maxY - var6.minY - var7 * 2.0F)
                            + var7
                            + var6.minY;
            double var12 =
                    z
                            + this.random.nextDouble() * (var6.maxZ - var6.minZ - var7 * 2.0F)
                            + var7
                            + var6.minZ;
            if (face == 0) {
                var10 = y + var6.minY - var7;
            }

            if (face == 1) {
                var10 = y + var6.maxY + var7;
            }

            if (face == 2) {
                var12 = z + var6.minZ - var7;
            }

            if (face == 3) {
                var12 = z + var6.maxZ + var7;
            }

            if (face == 4) {
                var8 = x + var6.minX - var7;
            }

            if (face == 5) {
                var8 = x + var6.maxX + var7;
            }

            this.add(
                    new BlockParticle(this.world, var8, var10, var12, 0.0, 0.0, 0.0, var6)
                            .multiplyVelocity(0.2F)
                            .multiplySize(0.6F));
        }
    }

    public String getDebugInfo() {
        return ""
                + (this.particles[0].size() + this.particles[1].size() + this.particles[2].size());
    }
}
