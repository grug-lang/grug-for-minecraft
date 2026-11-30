package net.minecraft.client.render;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.client.CreativeInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.particle.RainSplashParticle;
import net.minecraft.client.render.platform.Lighting;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.util.glu.GLU;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Random;

public class GameRenderer {
    private Minecraft minecraft;
    private float renderDistance = 0.0F;
    public ItemInHandRenderer itemInHandRenderer;
    private int ticks;
    private Entity targetEntity = null;
    private long lastActiveTime = System.currentTimeMillis();
    private Random random = new Random();
    volatile int f_71399429 = 0;
    volatile int f_36908558 = 0;
    FloatBuffer colorBuffer = MemoryTracker.createFloatBuffer(16);
    float fogRed;
    float fogGreen;
    float fogBlue;
    private float lastFogBrightness;
    private float fogBrightness;

    public GameRenderer(Minecraft minecraft) {
        this.minecraft = minecraft;
        this.itemInHandRenderer = new ItemInHandRenderer(minecraft);
    }

    public void tick() {
        this.lastFogBrightness = this.fogBrightness;
        float var1 =
                this.minecraft.world.getBrightness(
                        MathHelper.floor(this.minecraft.player.x),
                        MathHelper.floor(this.minecraft.player.y),
                        MathHelper.floor(this.minecraft.player.z));
        float var2 = (3 - this.minecraft.options.viewDistance) / 3.0F;
        float var3 = var1 * (1.0F - var2) + var2;
        this.fogBrightness = this.fogBrightness + (var3 - this.fogBrightness) * 0.1F;
        this.ticks++;
        this.itemInHandRenderer.tick();
        if (this.minecraft.raining) {
            this.tickRain();
        }
    }

    public void pick(float tickDelta) {
        if (this.minecraft.player != null) {
            double var2 = this.minecraft.interactionManager.getReach();
            this.minecraft.crosshairTarget = this.minecraft.player.rayTrace(var2, tickDelta);
            double var4 = var2;
            Vec3d var6 = this.minecraft.player.getPosition(tickDelta);
            if (this.minecraft.crosshairTarget != null) {
                var4 = this.minecraft.crosshairTarget.facePos.distanceTo(var6);
            }

            if (this.minecraft.interactionManager instanceof CreativeInteractionManager) {
                var2 = 32.0;
                var4 = 32.0;
            } else {
                if (var4 > 3.0) {
                    var4 = 3.0;
                }

                var2 = var4;
            }

            Vec3d var7 = this.minecraft.player.getLookVector(tickDelta);
            Vec3d var8 = var6.add(var7.x * var2, var7.y * var2, var7.z * var2);
            this.targetEntity = null;
            List var9 =
                    this.minecraft.world.getEntities(
                            this.minecraft.player,
                            this.minecraft.player.shape.expanded(
                                    var7.x * var2, var7.y * var2, var7.z * var2));
            double var10 = 0.0;

            for (int var12 = 0; var12 < var9.size(); var12++) {
                Entity var13 = (Entity) var9.get(var12);
                if (var13.hasCollision()) {
                    float var14 = 0.1F;
                    Box var15 = var13.shape.grown(var14, var14, var14);
                    HitResult var16 = var15.clip(var6, var8);
                    if (var16 != null) {
                        double var17 = var6.distanceTo(var16.facePos);
                        if (var17 < var10 || var10 == 0.0) {
                            this.targetEntity = var13;
                            var10 = var17;
                        }
                    }
                }
            }

            if (this.targetEntity != null
                    && !(this.minecraft.interactionManager instanceof CreativeInteractionManager)) {
                this.minecraft.crosshairTarget = new HitResult(this.targetEntity);
            }
        }
    }

    private float getFov(float tickDelta) {
        ClientPlayerEntity var2 = this.minecraft.player;
        float var3 = 70.0F;
        if (var2.isSubmergedIn(Material.WATER)) {
            var3 = 60.0F;
        }

        if (var2.health <= 0) {
            float var4 = var2.deathTicks + tickDelta;
            var3 /= (1.0F - 500.0F / (var4 + 500.0F)) * 2.0F + 1.0F;
        }

        return var3;
    }

    private void applyHurtCam(float tickDelta) {
        ClientPlayerEntity var2 = this.minecraft.player;
        float var3 = var2.damagedTimer - tickDelta;
        if (var2.health <= 0) {
            float var4 = var2.deathTicks + tickDelta;
            GL11.glRotatef(40.0F - 8000.0F / (var4 + 200.0F), 0.0F, 0.0F, 1.0F);
        }

        if (!(var3 < 0.0F)) {
            var3 /= var2.damagedTime;
            var3 = MathHelper.sin(var3 * var3 * var3 * var3 * (float) Math.PI);
            float var7 = var2.damagedSwingDir;
            GL11.glRotatef(-var7, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(-var3 * 14.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(var7, 0.0F, 1.0F, 0.0F);
        }
    }

    private void applyViewBobbing(float tickDelta) {
        if (!this.minecraft.options.perspective) {
            ClientPlayerEntity var2 = this.minecraft.player;
            float var3 = var2.walkDistance - var2.lastWalkDistance;
            float var4 = var2.walkDistance + var3 * tickDelta;
            float var5 = var2.lastBob + (var2.bob - var2.lastBob) * tickDelta;
            float var6 = var2.lastTilt + (var2.tilt - var2.lastTilt) * tickDelta;
            GL11.glTranslatef(
                    MathHelper.sin(var4 * (float) Math.PI) * var5 * 0.5F,
                    -Math.abs(MathHelper.cos(var4 * (float) Math.PI) * var5),
                    0.0F);
            GL11.glRotatef(MathHelper.sin(var4 * (float) Math.PI) * var5 * 3.0F, 0.0F, 0.0F, 1.0F);
            GL11.glRotatef(
                    Math.abs(MathHelper.cos(var4 * (float) Math.PI + 0.2F) * var5) * 5.0F,
                    1.0F,
                    0.0F,
                    0.0F);
            GL11.glRotatef(var6, 1.0F, 0.0F, 0.0F);
        }
    }

    private void transformCamera(float tickDelta) {
        ClientPlayerEntity var2 = this.minecraft.player;
        double var3 = var2.lastX + (var2.x - var2.lastX) * tickDelta;
        double var5 = var2.lastY + (var2.y - var2.lastY) * tickDelta;
        double var7 = var2.lastZ + (var2.z - var2.lastZ) * tickDelta;
        if (this.minecraft.options.perspective) {
            double var9 = 4.0;
            float var11 = var2.yaw;
            float var12 = var2.pitch;
            double var13 =
                    -MathHelper.sin(var11 / 180.0F * (float) Math.PI)
                            * MathHelper.cos(var12 / 180.0F * (float) Math.PI)
                            * var9;
            double var15 =
                    MathHelper.cos(var11 / 180.0F * (float) Math.PI)
                            * MathHelper.cos(var12 / 180.0F * (float) Math.PI)
                            * var9;
            double var17 = -MathHelper.sin(var12 / 180.0F * (float) Math.PI) * var9;

            for (int var19 = 0; var19 < 8; var19++) {
                float var20 = (var19 & 1) * 2 - 1;
                float var21 = (var19 >> 1 & 1) * 2 - 1;
                float var22 = (var19 >> 2 & 1) * 2 - 1;
                var20 *= 0.1F;
                var21 *= 0.1F;
                var22 *= 0.1F;
                HitResult var23 =
                        this.minecraft.world.rayTrace(
                                Vec3d.fromPool(var3 + var20, var5 + var21, var7 + var22),
                                Vec3d.fromPool(
                                        var3 - var13 + var20 + var22,
                                        var5 - var17 + var21,
                                        var7 - var15 + var22));
                if (var23 != null) {
                    double var24 = var23.facePos.distanceTo(Vec3d.fromPool(var3, var5, var7));
                    if (var24 < var9) {
                        var9 = var24;
                    }
                }
            }

            GL11.glRotatef(var2.pitch - var12, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(var2.yaw - var11, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(0.0F, 0.0F, (float) (-var9));
            GL11.glRotatef(var11 - var2.yaw, 0.0F, 1.0F, 0.0F);
            GL11.glRotatef(var12 - var2.pitch, 1.0F, 0.0F, 0.0F);
        } else {
            GL11.glTranslatef(0.0F, 0.0F, -0.1F);
        }

        GL11.glRotatef(
                var2.lastPitch + (var2.pitch - var2.lastPitch) * tickDelta, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(
                var2.lastYaw + (var2.yaw - var2.lastYaw) * tickDelta + 180.0F, 0.0F, 1.0F, 0.0F);
    }

    private void setupCamera(float tickDelta, int anaglyphRenderPass) {
        this.renderDistance = 256 >> this.minecraft.options.viewDistance;
        GL11.glMatrixMode(5889);
        GL11.glLoadIdentity();
        float var3 = 0.07F;
        if (this.minecraft.options.anaglyph) {
            GL11.glTranslatef(-(anaglyphRenderPass * 2 - 1) * var3, 0.0F, 0.0F);
        }

        GLU.gluPerspective(
                this.getFov(tickDelta),
                (float) this.minecraft.width / this.minecraft.height,
                0.05F,
                this.renderDistance);
        GL11.glMatrixMode(5888);
        GL11.glLoadIdentity();
        if (this.minecraft.options.anaglyph) {
            GL11.glTranslatef((anaglyphRenderPass * 2 - 1) * 0.1F, 0.0F, 0.0F);
        }

        this.applyHurtCam(tickDelta);
        if (this.minecraft.options.viewBobbing) {
            this.applyViewBobbing(tickDelta);
        }

        this.transformCamera(tickDelta);
    }

    private void renderItemInHand(float tickDelta, int anaglyphRenderPass) {
        GL11.glLoadIdentity();
        if (this.minecraft.options.anaglyph) {
            GL11.glTranslatef((anaglyphRenderPass * 2 - 1) * 0.1F, 0.0F, 0.0F);
        }

        GL11.glPushMatrix();
        this.applyHurtCam(tickDelta);
        if (this.minecraft.options.viewBobbing) {
            this.applyViewBobbing(tickDelta);
        }

        if (!this.minecraft.options.perspective) {
            this.itemInHandRenderer.renderHand(tickDelta);
        }

        GL11.glPopMatrix();
        if (!this.minecraft.options.perspective) {
            this.itemInHandRenderer.renderScreenEffects(tickDelta);
            this.applyHurtCam(tickDelta);
        }

        if (this.minecraft.options.viewBobbing) {
            this.applyViewBobbing(tickDelta);
        }
    }

    public void render(float tickDelta) {
        if (!Display.isActive()) {
            if (System.currentTimeMillis() - this.lastActiveTime > 500L) {
                this.minecraft.pauseGame();
            }
        } else {
            this.lastActiveTime = System.currentTimeMillis();
        }

        if (this.minecraft.focused) {
            this.minecraft.mouse.tick();
            float var2 = this.minecraft.options.mouseSensitivity * 0.6F + 0.2F;
            float var3 = var2 * var2 * var2 * 8.0F;
            float var4 = this.minecraft.mouse.x * var3;
            float var5 = this.minecraft.mouse.y * var3;
            byte var6 = 1;
            if (this.minecraft.options.invertMouseY) {
                var6 = -1;
            }

            this.minecraft.player.updateLocalPlayerCamera(var4, var5 * var6);
        }

        if (!this.minecraft.skipGameRender) {
            Window var7 = new Window(this.minecraft.width, this.minecraft.height);
            int var8 = var7.getWidth();
            int var9 = var7.getHeight();
            int var10 = Mouse.getX() * var8 / this.minecraft.width;
            int var11 = var9 - Mouse.getY() * var9 / this.minecraft.height - 1;
            if (this.minecraft.world != null) {
                this.renderWorld(tickDelta);
                this.minecraft.gui.render(tickDelta, this.minecraft.screen != null, var10, var11);
            } else {
                GL11.glViewport(0, 0, this.minecraft.width, this.minecraft.height);
                GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
                GL11.glClear(16640);
                GL11.glMatrixMode(5889);
                GL11.glLoadIdentity();
                GL11.glMatrixMode(5888);
                GL11.glLoadIdentity();
                this.setupGuiState();
            }

            if (this.minecraft.screen != null) {
                GL11.glClear(256);
                this.minecraft.screen.render(var10, var11, tickDelta);
            }
        }
    }

    public void renderWorld(float tickDelta) {
        this.pick(tickDelta);
        ClientPlayerEntity var2 = this.minecraft.player;
        WorldRenderer var3 = this.minecraft.worldRenderer;
        ParticleManager var4 = this.minecraft.particleManager;
        double var5 = var2.prevX + (var2.x - var2.prevX) * tickDelta;
        double var7 = var2.prevY + (var2.y - var2.prevY) * tickDelta;
        double var9 = var2.prevZ + (var2.z - var2.prevZ) * tickDelta;

        for (int var11 = 0; var11 < 2; var11++) {
            if (this.minecraft.options.anaglyph) {
                if (var11 == 0) {
                    GL11.glColorMask(false, true, true, false);
                } else {
                    GL11.glColorMask(true, false, false, false);
                }
            }

            GL11.glViewport(0, 0, this.minecraft.width, this.minecraft.height);
            this.setupClearColor(tickDelta);
            GL11.glClear(16640);
            GL11.glEnable(2884);
            this.setupCamera(tickDelta, var11);
            Frustum.getInstance();
            if (this.minecraft.options.viewDistance < 2) {
                this.setupFog(-1);
                var3.renderSky(tickDelta);
            }

            GL11.glEnable(2912);
            this.setupFog(1);
            FrustumCuller var12 = new FrustumCuller();
            var12.prepare(var5, var7, var9);
            this.minecraft.worldRenderer.cullChunks(var12, tickDelta);
            this.minecraft.worldRenderer.compileChunks(var2, false);
            this.setupFog(0);
            GL11.glEnable(2912);
            GL11.glBindTexture(3553, this.minecraft.textureManager.load("/terrain.png"));
            Lighting.turnOff();
            var3.render(var2, 0, tickDelta);
            Lighting.turnOn();
            var3.renderEntities(var2.getPosition(tickDelta), var12, tickDelta);
            var4.renderLit(var2, tickDelta);
            Lighting.turnOff();
            this.setupFog(0);
            var4.render(var2, tickDelta);
            if (this.minecraft.crosshairTarget != null && var2.isSubmergedIn(Material.WATER)) {
                GL11.glDisable(3008);
                var3.renderMiningProgress(
                        var2,
                        this.minecraft.crosshairTarget,
                        0,
                        var2.inventory.getSelectedItem(),
                        tickDelta);
                var3.renderBlockOutline(
                        var2,
                        this.minecraft.crosshairTarget,
                        0,
                        var2.inventory.getSelectedItem(),
                        tickDelta);
                GL11.glEnable(3008);
            }

            GL11.glBlendFunc(770, 771);
            this.setupFog(0);
            GL11.glEnable(3042);
            GL11.glDisable(2884);
            GL11.glBindTexture(3553, this.minecraft.textureManager.load("/terrain.png"));
            if (this.minecraft.options.fancyGraphics) {
                GL11.glColorMask(false, false, false, false);
                int var13 = var3.render(var2, 1, tickDelta);
                GL11.glColorMask(true, true, true, true);
                if (this.minecraft.options.anaglyph) {
                    if (var11 == 0) {
                        GL11.glColorMask(false, true, true, false);
                    } else {
                        GL11.glColorMask(true, false, false, false);
                    }
                }

                if (var13 > 0) {
                    var3.renderLastChunks(1, tickDelta);
                }
            } else {
                var3.render(var2, 1, tickDelta);
            }

            GL11.glDepthMask(true);
            GL11.glEnable(2884);
            GL11.glDisable(3042);
            if (this.minecraft.crosshairTarget != null && !var2.isSubmergedIn(Material.WATER)) {
                GL11.glDisable(3008);
                var3.renderMiningProgress(
                        var2,
                        this.minecraft.crosshairTarget,
                        0,
                        var2.inventory.getSelectedItem(),
                        tickDelta);
                var3.renderBlockOutline(
                        var2,
                        this.minecraft.crosshairTarget,
                        0,
                        var2.inventory.getSelectedItem(),
                        tickDelta);
                GL11.glEnable(3008);
            }

            GL11.glDisable(2912);
            if (this.minecraft.world.snowCovered) {
                this.renderRain(tickDelta);
            }

            if (this.targetEntity != null) {}

            this.setupFog(0);
            GL11.glEnable(2912);
            var3.renderClouds(tickDelta);
            GL11.glDisable(2912);
            this.setupFog(1);
            GL11.glClear(256);
            this.renderItemInHand(tickDelta, var11);
            if (!this.minecraft.options.anaglyph) {
                return;
            }
        }

        GL11.glColorMask(true, true, true, false);
    }

    private void tickRain() {
        if (this.minecraft.options.fancyGraphics) {
            ClientPlayerEntity var1 = this.minecraft.player;
            World var2 = this.minecraft.world;
            int var3 = MathHelper.floor(var1.x);
            int var4 = MathHelper.floor(var1.y);
            int var5 = MathHelper.floor(var1.z);
            byte var6 = 16;

            for (int var7 = 0; var7 < 150; var7++) {
                int var8 = var3 + this.random.nextInt(var6) - this.random.nextInt(var6);
                int var9 = var5 + this.random.nextInt(var6) - this.random.nextInt(var6);
                int var10 = var2.getPrecipitationHeight(var8, var9);
                int var11 = var2.getBlock(var8, var10 - 1, var9);
                if (var10 <= var4 + var6 && var10 >= var4 - var6) {
                    float var12 = this.random.nextFloat();
                    float var13 = this.random.nextFloat();
                    if (var11 > 0) {
                        this.minecraft.particleManager.add(
                                new RainSplashParticle(
                                        var2,
                                        var8 + var12,
                                        var10 + 0.1F - Block.BY_ID[var11].minY,
                                        var9 + var13));
                    }
                }
            }
        }
    }

    private void renderRain(float tickDelta) {
        ClientPlayerEntity var2 = this.minecraft.player;
        World var3 = this.minecraft.world;
        int var4 = MathHelper.floor(var2.x);
        int var5 = MathHelper.floor(var2.y);
        int var6 = MathHelper.floor(var2.z);
        Tesselator var7 = Tesselator.INSTANCE;
        GL11.glDisable(2884);
        GL11.glNormal3f(0.0F, 1.0F, 0.0F);
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        GL11.glBindTexture(3553, this.minecraft.textureManager.load("/snow.png"));
        double var8 = var2.prevX + (var2.x - var2.prevX) * tickDelta;
        double var10 = var2.prevY + (var2.y - var2.prevY) * tickDelta;
        double var12 = var2.prevZ + (var2.z - var2.prevZ) * tickDelta;
        byte var14 = 5;
        if (this.minecraft.options.fancyGraphics) {
            var14 = 10;
        }

        for (int var15 = var4 - var14; var15 <= var4 + var14; var15++) {
            for (int var16 = var6 - var14; var16 <= var6 + var14; var16++) {
                int var17 = var3.getSurfaceHeight(var15, var16);
                if (var17 < 0) {
                    var17 = 0;
                }

                int var18 = var5 - var14;
                int var19 = var5 + var14;
                if (var18 < var17) {
                    var18 = var17;
                }

                if (var19 < var17) {
                    var19 = var17;
                }

                float var20 = 2.0F;
                if (var18 != var19) {
                    this.random.setSeed(
                            var15 * var15 * 3121
                                    + var15 * 45238971
                                    + var16 * var16 * 418711
                                    + var16 * 13761);
                    float var21 = this.ticks + tickDelta;
                    float var22 = ((this.ticks & 511) + tickDelta) / 512.0F;
                    float var23 =
                            this.random.nextFloat()
                                    + var21 * 0.01F * (float) this.random.nextGaussian();
                    float var24 =
                            this.random.nextFloat()
                                    + var21 * (float) this.random.nextGaussian() * 0.001F;
                    double var25 = var15 + 0.5F - var2.x;
                    double var27 = var16 + 0.5F - var2.z;
                    float var29 = MathHelper.sqrt(var25 * var25 + var27 * var27) / var14;
                    var7.begin();
                    float var30 = var3.getBrightness(var15, 128, var16);
                    GL11.glColor4f(var30, var30, var30, (1.0F - var29 * var29) * 0.7F);
                    var7.offset(-var8 * 1.0, -var10 * 1.0, -var12 * 1.0);
                    var7.vertex(
                            var15 + 0,
                            var18,
                            var16 + 0,
                            0.0F * var20 + var23,
                            var18 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 1,
                            var18,
                            var16 + 1,
                            1.0F * var20 + var23,
                            var18 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 1,
                            var19,
                            var16 + 1,
                            1.0F * var20 + var23,
                            var19 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 0,
                            var19,
                            var16 + 0,
                            0.0F * var20 + var23,
                            var19 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 0,
                            var18,
                            var16 + 1,
                            0.0F * var20 + var23,
                            var18 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 1,
                            var18,
                            var16 + 0,
                            1.0F * var20 + var23,
                            var18 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 1,
                            var19,
                            var16 + 0,
                            1.0F * var20 + var23,
                            var19 * var20 / 8.0F + var22 * var20 + var24);
                    var7.vertex(
                            var15 + 0,
                            var19,
                            var16 + 1,
                            0.0F * var20 + var23,
                            var19 * var20 / 8.0F + var22 * var20 + var24);
                    var7.offset(0.0, 0.0, 0.0);
                    var7.end();
                }
            }
        }

        GL11.glEnable(2884);
        GL11.glDisable(3042);
    }

    public void setupGuiState() {
        Window var1 = new Window(this.minecraft.width, this.minecraft.height);
        int var2 = var1.getWidth();
        int var3 = var1.getHeight();
        GL11.glClear(256);
        GL11.glMatrixMode(5889);
        GL11.glLoadIdentity();
        GL11.glOrtho(0.0, var2, var3, 0.0, 1000.0, 3000.0);
        GL11.glMatrixMode(5888);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0.0F, 0.0F, -2000.0F);
    }

    private void setupClearColor(float tickDelta) {
        World var2 = this.minecraft.world;
        ClientPlayerEntity var3 = this.minecraft.player;
        float var4 = 1.0F / (4 - this.minecraft.options.viewDistance);
        var4 = 1.0F - (float) Math.pow(var4, 0.25);
        Vec3d var5 = var2.getSkyColor(tickDelta);
        float var6 = (float) var5.x;
        float var7 = (float) var5.y;
        float var8 = (float) var5.z;
        Vec3d var9 = var2.getFogColor(tickDelta);
        this.fogRed = (float) var9.x;
        this.fogGreen = (float) var9.y;
        this.fogBlue = (float) var9.z;
        this.fogRed = this.fogRed + (var6 - this.fogRed) * var4;
        this.fogGreen = this.fogGreen + (var7 - this.fogGreen) * var4;
        this.fogBlue = this.fogBlue + (var8 - this.fogBlue) * var4;
        if (var3.isSubmergedIn(Material.WATER)) {
            this.fogRed = 0.02F;
            this.fogGreen = 0.02F;
            this.fogBlue = 0.2F;
        } else if (var3.isSubmergedIn(Material.LAVA)) {
            this.fogRed = 0.6F;
            this.fogGreen = 0.1F;
            this.fogBlue = 0.0F;
        }

        float var10 =
                this.lastFogBrightness + (this.fogBrightness - this.lastFogBrightness) * tickDelta;
        this.fogRed *= var10;
        this.fogGreen *= var10;
        this.fogBlue *= var10;
        if (this.minecraft.options.anaglyph) {
            float var11 =
                    (this.fogRed * 30.0F + this.fogGreen * 59.0F + this.fogBlue * 11.0F) / 100.0F;
            float var12 = (this.fogRed * 30.0F + this.fogGreen * 70.0F) / 100.0F;
            float var13 = (this.fogRed * 30.0F + this.fogBlue * 70.0F) / 100.0F;
            this.fogRed = var11;
            this.fogGreen = var12;
            this.fogBlue = var13;
        }

        GL11.glClearColor(this.fogRed, this.fogGreen, this.fogBlue, 0.0F);
    }

    private void setupFog(int type) {
        ClientPlayerEntity var2 = this.minecraft.player;
        GL11.glFog(2918, this.updateColorBuffer(this.fogRed, this.fogGreen, this.fogBlue, 1.0F));
        GL11.glNormal3f(0.0F, -1.0F, 0.0F);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        if (var2.isSubmergedIn(Material.WATER)) {
            GL11.glFogi(2917, 2048);
            GL11.glFogf(2914, 0.1F);
            float var3 = 0.4F;
            float var4 = 0.4F;
            float var5 = 0.9F;
            if (this.minecraft.options.anaglyph) {
                float var6 = (var3 * 30.0F + var4 * 59.0F + var5 * 11.0F) / 100.0F;
                float var7 = (var3 * 30.0F + var4 * 70.0F) / 100.0F;
                float var8 = (var3 * 30.0F + var5 * 70.0F) / 100.0F;
            }
        } else if (var2.isSubmergedIn(Material.LAVA)) {
            GL11.glFogi(2917, 2048);
            GL11.glFogf(2914, 2.0F);
            float var9 = 0.4F;
            float var10 = 0.3F;
            float var11 = 0.3F;
            if (this.minecraft.options.anaglyph) {
                float var12 = (var9 * 30.0F + var10 * 59.0F + var11 * 11.0F) / 100.0F;
                float var13 = (var9 * 30.0F + var10 * 70.0F) / 100.0F;
                float var14 = (var9 * 30.0F + var11 * 70.0F) / 100.0F;
            }
        } else {
            GL11.glFogi(2917, 9729);
            GL11.glFogf(2915, this.renderDistance * 0.25F);
            GL11.glFogf(2916, this.renderDistance);
            if (type < 0) {
                GL11.glFogf(2915, 0.0F);
                GL11.glFogf(2916, this.renderDistance * 0.8F);
            }

            if (GLContext.getCapabilities().GL_NV_fog_distance) {
                GL11.glFogi(34138, 34139);
            }
        }

        GL11.glEnable(2903);
        GL11.glColorMaterial(1028, 4608);
    }

    private FloatBuffer updateColorBuffer(float f1, float f2, float f3, float f4) {
        ((Buffer) this.colorBuffer).clear();
        this.colorBuffer.put(f1).put(f2).put(f3).put(f4);
        ((Buffer) this.colorBuffer).flip();
        return this.colorBuffer;
    }
}
