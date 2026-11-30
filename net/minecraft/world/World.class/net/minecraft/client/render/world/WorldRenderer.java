package net.minecraft.client.render.world;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.particle.ExplosionParticle;
import net.minecraft.client.entity.particle.FlameParticle;
import net.minecraft.client.entity.particle.ItemParticle;
import net.minecraft.client.entity.particle.LavaParticle;
import net.minecraft.client.entity.particle.RedstoneParticle;
import net.minecraft.client.entity.particle.SmokeParticle;
import net.minecraft.client.entity.particle.WaterBubbleParticle;
import net.minecraft.client.entity.particle.WaterSplashParticle;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.texture.SkinImageProcessor;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldEventListener;

import org.lwjgl.opengl.ARBOcclusionQuery;
import org.lwjgl.opengl.GL11;

import java.nio.Buffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class WorldRenderer implements WorldEventListener {
    public List blockEntitiesToBeRendered = new ArrayList();
    private World world;
    private TextureManager textureManager;
    private List dirtyChunks = new ArrayList();
    private RenderChunk[] sortedChunks;
    private RenderChunk[] chunks;
    private int chunkCountX;
    private int chunkCountY;
    private int chunkCountZ;
    private int chunksGlList;
    private Minecraft minecraft;
    private BlockRenderer blockRenderer;
    private IntBuffer occlusionBuffer;
    private boolean occlusion = false;
    private int ticks = 0;
    private int starsGlList;
    private int lightSkyGlList;
    private int darkSkyGlList;
    private int minChunkX;
    private int minChunkY;
    private int minChunkZ;
    private int maxChunkX;
    private int maxChunkY;
    private int maxChunkZ;
    private int lastViewDistance = -1;
    private int entityRenderCooldown = 2;
    private int entityCount;
    private int renderedEntityCount;
    private int culledEntityCount;
    int[] f_82117152 = new int[50000];
    IntBuffer occlusionQueryBuffer = MemoryTracker.createIntBuffer(64);
    private int chunkCount;
    private int invisibleChunkCount;
    private int occludedChunkCount;
    private int compiledChunkCount;
    private int emptyChunkCount;
    private List chunksInCurrentLayer = new ArrayList();
    private ChunkRenderer[] chunkRenderers =
            new ChunkRenderer[] {
                new ChunkRenderer(), new ChunkRenderer(), new ChunkRenderer(), new ChunkRenderer()
            };
    int f_75491149 = 0;
    int f_70644475 = MemoryTracker.getLists(1);
    double prevCameraX = -9999.0;
    double prevCameraY = -9999.0;
    double prevCameraZ = -9999.0;
    public float miningProgress;
    int cullStep = 0;

    public WorldRenderer(Minecraft minecraft, TextureManager textureManager) {
        this.minecraft = minecraft;
        this.textureManager = textureManager;
        byte var3 = 64;
        this.chunksGlList = MemoryTracker.getLists(var3 * var3 * var3 * 3);
        this.occlusion = minecraft.getOpenGlCapabilities().glArbOcclusionQuery();
        if (this.occlusion) {
            ((Buffer) this.occlusionQueryBuffer).clear();
            this.occlusionBuffer = MemoryTracker.createIntBuffer(var3 * var3 * var3);
            ((Buffer) this.occlusionBuffer).clear();
            ((Buffer) this.occlusionBuffer).position(0);
            ((Buffer) this.occlusionBuffer).limit(var3 * var3 * var3);
            ARBOcclusionQuery.glGenQueriesARB(this.occlusionBuffer);
        }

        this.starsGlList = MemoryTracker.getLists(3);
        GL11.glPushMatrix();
        GL11.glNewList(this.starsGlList, 4864);
        this.renderStars();
        GL11.glEndList();
        GL11.glPopMatrix();
        Tesselator var4 = Tesselator.INSTANCE;
        this.lightSkyGlList = this.starsGlList + 1;
        GL11.glNewList(this.lightSkyGlList, 4864);
        byte var6 = 64;
        int var7 = 256 / var6 + 2;
        float var5 = 16.0F;

        for (int var8 = -var6 * var7; var8 <= var6 * var7; var8 += var6) {
            for (int var9 = -var6 * var7; var9 <= var6 * var7; var9 += var6) {
                var4.begin();
                var4.vertex(var8 + 0, var5, var9 + 0);
                var4.vertex(var8 + var6, var5, var9 + 0);
                var4.vertex(var8 + var6, var5, var9 + var6);
                var4.vertex(var8 + 0, var5, var9 + var6);
                var4.end();
            }
        }

        GL11.glEndList();
        this.darkSkyGlList = this.starsGlList + 2;
        GL11.glNewList(this.darkSkyGlList, 4864);
        var5 = -16.0F;
        var4.begin();

        for (int var11 = -var6 * var7; var11 <= var6 * var7; var11 += var6) {
            for (int var12 = -var6 * var7; var12 <= var6 * var7; var12 += var6) {
                var4.vertex(var11 + var6, var5, var12 + 0);
                var4.vertex(var11 + 0, var5, var12 + 0);
                var4.vertex(var11 + 0, var5, var12 + var6);
                var4.vertex(var11 + var6, var5, var12 + var6);
            }
        }

        var4.end();
        GL11.glEndList();
    }

    private void renderStars() {
        Random var1 = new Random(10842L);
        Tesselator var2 = Tesselator.INSTANCE;
        var2.begin();

        for (int var3 = 0; var3 < 1500; var3++) {
            double var4 = var1.nextFloat() * 2.0F - 1.0F;
            double var6 = var1.nextFloat() * 2.0F - 1.0F;
            double var8 = var1.nextFloat() * 2.0F - 1.0F;
            double var10 = 0.25F + var1.nextFloat() * 0.25F;
            double var12 = var4 * var4 + var6 * var6 + var8 * var8;
            if (var12 < 1.0 && var12 > 0.01) {
                var12 = 1.0 / Math.sqrt(var12);
                var4 *= var12;
                var6 *= var12;
                var8 *= var12;
                double var14 = var4 * 100.0;
                double var16 = var6 * 100.0;
                double var18 = var8 * 100.0;
                double var20 = Math.atan2(var4, var8);
                double var22 = Math.sin(var20);
                double var24 = Math.cos(var20);
                double var26 = Math.atan2(Math.sqrt(var4 * var4 + var8 * var8), var6);
                double var28 = Math.sin(var26);
                double var30 = Math.cos(var26);
                double var32 = var1.nextDouble() * Math.PI * 2.0;
                double var34 = Math.sin(var32);
                double var36 = Math.cos(var32);

                for (int var38 = 0; var38 < 4; var38++) {
                    double var39 = 0.0;
                    double var41 = ((var38 & 2) - 1) * var10;
                    double var43 = ((var38 + 1 & 2) - 1) * var10;
                    double var47 = var41 * var36 - var43 * var34;
                    double var49 = var43 * var36 + var41 * var34;
                    double var53 = var47 * var28 + var39 * var30;
                    double var55 = var39 * var28 - var47 * var30;
                    double var57 = var55 * var22 - var49 * var24;
                    double var61 = var49 * var22 + var55 * var24;
                    var2.vertex(var14 + var57, var16 + var53, var18 + var61);
                }
            }
        }

        var2.end();
    }

    public void setWorld(World world) {
        if (this.world != null) {
            this.world.removeEventListener(this);
        }

        this.prevCameraX = -9999.0;
        this.prevCameraY = -9999.0;
        this.prevCameraZ = -9999.0;
        EntityRenderDispatcher.INSTANCE.setWorld(world);
        this.world = world;
        this.blockRenderer = new BlockRenderer(world);
        if (world != null) {
            world.addEventListener(this);
            this.reload();
        }
    }

    public void reload() {
        Block.LEAVES.setCulling(this.minecraft.options.fancyGraphics);
        this.lastViewDistance = this.minecraft.options.viewDistance;
        if (this.chunks != null) {
            for (int var1 = 0; var1 < this.chunks.length; var1++) {
                this.chunks[var1].delete();
            }
        }

        int var7 = 64 << 3 - this.lastViewDistance;
        if (var7 > 400) {
            var7 = 400;
        }

        this.chunkCountX = var7 / 16 + 1;
        this.chunkCountY = 8;
        this.chunkCountZ = var7 / 16 + 1;
        this.chunks = new RenderChunk[this.chunkCountX * this.chunkCountY * this.chunkCountZ];
        this.sortedChunks = new RenderChunk[this.chunkCountX * this.chunkCountY * this.chunkCountZ];
        byte var2 = 0;
        int var3 = 0;
        this.minChunkX = 0;
        this.minChunkY = 0;
        this.minChunkZ = 0;
        this.maxChunkX = this.chunkCountX;
        this.maxChunkY = this.chunkCountY;
        this.maxChunkZ = this.chunkCountZ;

        for (int var4 = 0; var4 < this.dirtyChunks.size(); var4++) {
            ((RenderChunk) this.dirtyChunks.get(var4)).dirty = false;
        }

        this.dirtyChunks.clear();
        this.blockEntitiesToBeRendered.clear();

        for (int var8 = 0; var8 < this.chunkCountX; var8++) {
            for (int var5 = 0; var5 < this.chunkCountY; var5++) {
                for (int var6 = 0; var6 < this.chunkCountZ; var6++) {
                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8] =
                            new RenderChunk(
                                    this.world,
                                    this.blockEntitiesToBeRendered,
                                    var8 * 16,
                                    var5 * 16,
                                    var6 * 16,
                                    16,
                                    this.chunksGlList + var2);
                    if (this.occlusion) {
                        this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8]
                                        .occlusionQuery =
                                this.occlusionBuffer.get(var3);
                    }

                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8]
                                    .occlusionQueryPending =
                            false;
                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8]
                                    .occlusionVisible =
                            true;
                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8]
                                    .visible =
                            true;
                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8].id =
                            var3++;
                    this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8]
                            .markDirty();
                    this.sortedChunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8] =
                            this.chunks[(var6 * this.chunkCountY + var5) * this.chunkCountX + var8];
                    this.dirtyChunks.add(
                            this.chunks[
                                    (var6 * this.chunkCountY + var5) * this.chunkCountX + var8]);
                    var2 += 3;
                }
            }
        }

        if (this.world != null) {
            ClientPlayerEntity var9 = this.minecraft.player;
            this.sortChunks(
                    MathHelper.floor(var9.x), MathHelper.floor(var9.y), MathHelper.floor(var9.z));
            Arrays.sort(this.sortedChunks, new DistanceChunkSorter(var9));
        }

        this.entityRenderCooldown = 2;
    }

    public void renderEntities(Vec3d cameraPos, Culler culler, float tickDelta) {
        if (this.entityRenderCooldown > 0) {
            this.entityRenderCooldown--;
        } else {
            BlockEntityRenderDispatcher.INSTANCE.prepare(
                    this.world,
                    this.textureManager,
                    this.minecraft.textRenderer,
                    this.minecraft.player,
                    tickDelta);
            EntityRenderDispatcher.INSTANCE.prepare(
                    this.world,
                    this.textureManager,
                    this.minecraft.textRenderer,
                    this.minecraft.player,
                    this.minecraft.options,
                    tickDelta);
            this.entityCount = 0;
            this.renderedEntityCount = 0;
            this.culledEntityCount = 0;
            ClientPlayerEntity var4 = this.minecraft.player;
            EntityRenderDispatcher.offsetX = var4.prevX + (var4.x - var4.prevX) * tickDelta;
            EntityRenderDispatcher.offsetY = var4.prevY + (var4.y - var4.prevY) * tickDelta;
            EntityRenderDispatcher.offsetZ = var4.prevZ + (var4.z - var4.prevZ) * tickDelta;
            BlockEntityRenderDispatcher.offsetX = var4.prevX + (var4.x - var4.prevX) * tickDelta;
            BlockEntityRenderDispatcher.offsetY = var4.prevY + (var4.y - var4.prevY) * tickDelta;
            BlockEntityRenderDispatcher.offsetZ = var4.prevZ + (var4.z - var4.prevZ) * tickDelta;
            List var5 = this.world.getEntities();
            this.entityCount = var5.size();

            for (int var6 = 0; var6 < var5.size(); var6++) {
                Entity var7 = (Entity) var5.get(var6);
                if (var7.shouldRender(cameraPos)
                        && culler.isVisible(var7.shape)
                        && (var7 != this.minecraft.player || this.minecraft.options.perspective)) {
                    this.renderedEntityCount++;
                    EntityRenderDispatcher.INSTANCE.render(var7, tickDelta);
                }
            }

            for (int var8 = 0; var8 < this.blockEntitiesToBeRendered.size(); var8++) {
                BlockEntityRenderDispatcher.INSTANCE.render(
                        (BlockEntity) this.blockEntitiesToBeRendered.get(var8), tickDelta);
            }
        }
    }

    public String getChunkDebugInfo() {
        return "C: "
                + this.compiledChunkCount
                + "/"
                + this.chunkCount
                + ". F: "
                + this.invisibleChunkCount
                + ", O: "
                + this.occludedChunkCount
                + ", E: "
                + this.emptyChunkCount;
    }

    public String getEntityDebugInfo() {
        return "E: "
                + this.renderedEntityCount
                + "/"
                + this.entityCount
                + ". B: "
                + this.culledEntityCount
                + ", I: "
                + (this.entityCount - this.culledEntityCount - this.renderedEntityCount);
    }

    private void sortChunks(int cameraX, int cameraY, int cameraZ) {
        cameraX -= 8;
        cameraY -= 8;
        cameraZ -= 8;
        this.minChunkX = Integer.MAX_VALUE;
        this.minChunkY = Integer.MAX_VALUE;
        this.minChunkZ = Integer.MAX_VALUE;
        this.maxChunkX = Integer.MIN_VALUE;
        this.maxChunkY = Integer.MIN_VALUE;
        this.maxChunkZ = Integer.MIN_VALUE;
        int var4 = this.chunkCountX * 16;
        int var5 = var4 / 2;

        for (int var6 = 0; var6 < this.chunkCountX; var6++) {
            int var7 = var6 * 16;
            int var8 = var7 + var5 - cameraX;
            if (var8 < 0) {
                var8 -= var4 - 1;
            }

            var8 /= var4;
            var7 -= var8 * var4;
            if (var7 < this.minChunkX) {
                this.minChunkX = var7;
            }

            if (var7 > this.maxChunkX) {
                this.maxChunkX = var7;
            }

            for (int var9 = 0; var9 < this.chunkCountZ; var9++) {
                int var10 = var9 * 16;
                int var11 = var10 + var5 - cameraZ;
                if (var11 < 0) {
                    var11 -= var4 - 1;
                }

                var11 /= var4;
                var10 -= var11 * var4;
                if (var10 < this.minChunkZ) {
                    this.minChunkZ = var10;
                }

                if (var10 > this.maxChunkZ) {
                    this.maxChunkZ = var10;
                }

                for (int var12 = 0; var12 < this.chunkCountY; var12++) {
                    int var13 = var12 * 16;
                    if (var13 < this.minChunkY) {
                        this.minChunkY = var13;
                    }

                    if (var13 > this.maxChunkY) {
                        this.maxChunkY = var13;
                    }

                    RenderChunk var14 =
                            this.chunks[
                                    (var9 * this.chunkCountY + var12) * this.chunkCountX + var6];
                    boolean var15 = var14.dirty;
                    var14.setOrigin(var7, var13, var10);
                    if (!var15 && var14.dirty) {
                        this.dirtyChunks.add(var14);
                    }
                }
            }
        }
    }

    public int render(PlayerEntity camera, int layer, double tickDelta) {
        if (this.minecraft.options.viewDistance != this.lastViewDistance) {
            this.reload();
        }

        if (layer == 0) {
            this.chunkCount = 0;
            this.invisibleChunkCount = 0;
            this.occludedChunkCount = 0;
            this.compiledChunkCount = 0;
            this.emptyChunkCount = 0;
        }

        double var5 = camera.prevX + (camera.x - camera.prevX) * tickDelta;
        double var7 = camera.prevY + (camera.y - camera.prevY) * tickDelta;
        double var9 = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
        double var11 = camera.x - this.prevCameraX;
        double var13 = camera.y - this.prevCameraY;
        double var15 = camera.z - this.prevCameraZ;
        if (var11 * var11 + var13 * var13 + var15 * var15 > 16.0) {
            this.prevCameraX = camera.x;
            this.prevCameraY = camera.y;
            this.prevCameraZ = camera.z;
            this.sortChunks(
                    MathHelper.floor(camera.x),
                    MathHelper.floor(camera.y),
                    MathHelper.floor(camera.z));
            Arrays.sort(this.sortedChunks, new DistanceChunkSorter(camera));
        }

        int var17 = 0;
        if (this.occlusion && !this.minecraft.options.anaglyph && layer == 0) {
            int var18 = 0;
            int var19 = 16;
            this.checkOcclusionQueries(var18, var19);

            for (int var20 = var18; var20 < var19; var20++) {
                this.sortedChunks[var20].occlusionVisible = true;
            }

            var17 += this.renderChunks(var18, var19, layer, tickDelta);

            do {
                var18 = var19;
                var19 *= 2;
                if (var19 > this.sortedChunks.length) {
                    var19 = this.sortedChunks.length;
                }

                GL11.glDisable(3553);
                GL11.glDisable(2896);
                GL11.glDisable(3008);
                GL11.glDisable(2912);
                GL11.glColorMask(false, false, false, false);
                GL11.glDepthMask(false);
                this.checkOcclusionQueries(var18, var19);
                GL11.glPushMatrix();
                float var35 = 0.0F;
                float var21 = 0.0F;
                float var22 = 0.0F;

                for (int var23 = var18; var23 < var19; var23++) {
                    if (this.sortedChunks[var23].isEmpty()) {
                        this.sortedChunks[var23].visible = false;
                    } else {
                        if (!this.sortedChunks[var23].visible) {
                            this.sortedChunks[var23].occlusionVisible = true;
                        }

                        if (this.sortedChunks[var23].visible
                                && !this.sortedChunks[var23].occlusionQueryPending) {
                            float var24 =
                                    MathHelper.sqrt(
                                            this.sortedChunks[var23].squaredDistanceToCenter(
                                                    camera));
                            int var25 = (int) (1.0F + var24 / 128.0F);
                            if (this.ticks % var25 == var23 % var25) {
                                RenderChunk var26 = this.sortedChunks[var23];
                                float var27 = (float) (var26.renderX - var5);
                                float var28 = (float) (var26.renderY - var7);
                                float var29 = (float) (var26.renderZ - var9);
                                float var30 = var27 - var35;
                                float var31 = var28 - var21;
                                float var32 = var29 - var22;
                                if (var30 != 0.0F || var31 != 0.0F || var32 != 0.0F) {
                                    GL11.glTranslatef(var30, var31, var32);
                                    var35 += var30;
                                    var21 += var31;
                                    var22 += var32;
                                }

                                ARBOcclusionQuery.glBeginQueryARB(
                                        35092, this.sortedChunks[var23].occlusionQuery);
                                this.sortedChunks[var23].renderOcclusionTest();
                                ARBOcclusionQuery.glEndQueryARB(35092);
                                this.sortedChunks[var23].occlusionQueryPending = true;
                            }
                        }
                    }
                }

                GL11.glPopMatrix();
                GL11.glColorMask(true, true, true, true);
                GL11.glDepthMask(true);
                GL11.glEnable(3553);
                GL11.glEnable(3008);
                GL11.glEnable(2912);
                var17 += this.renderChunks(var18, var19, layer, tickDelta);
            } while (var19 < this.sortedChunks.length);
        } else {
            var17 += this.renderChunks(0, this.sortedChunks.length, layer, tickDelta);
        }

        return var17;
    }

    private void checkOcclusionQueries(int from, int to) {
        for (int var3 = from; var3 < to; var3++) {
            if (this.sortedChunks[var3].occlusionQueryPending) {
                ((Buffer) this.occlusionQueryBuffer).clear();
                ARBOcclusionQuery.glGetQueryObjectuARB(
                        this.sortedChunks[var3].occlusionQuery, 34919, this.occlusionQueryBuffer);
                if (this.occlusionQueryBuffer.get(0) != 0) {
                    this.sortedChunks[var3].occlusionQueryPending = false;
                    ((Buffer) this.occlusionQueryBuffer).clear();
                    ARBOcclusionQuery.glGetQueryObjectuARB(
                            this.sortedChunks[var3].occlusionQuery,
                            34918,
                            this.occlusionQueryBuffer);
                    this.sortedChunks[var3].occlusionVisible =
                            this.occlusionQueryBuffer.get(0) != 0;
                }
            }
        }
    }

    private int renderChunks(int from, int to, int layer, double tickDelta) {
        this.chunksInCurrentLayer.clear();
        int var6 = 0;

        for (int var7 = from; var7 < to; var7++) {
            if (layer == 0) {
                this.chunkCount++;
                if (this.sortedChunks[var7].empty[layer]) {
                    this.emptyChunkCount++;
                } else if (!this.sortedChunks[var7].visible) {
                    this.invisibleChunkCount++;
                } else if (this.occlusion && !this.sortedChunks[var7].occlusionVisible) {
                    this.occludedChunkCount++;
                } else {
                    this.compiledChunkCount++;
                }
            }

            if (!this.sortedChunks[var7].empty[layer]
                    && this.sortedChunks[var7].visible
                    && this.sortedChunks[var7].occlusionVisible) {
                int var8 = this.sortedChunks[var7].getGlList(layer);
                if (var8 >= 0) {
                    this.chunksInCurrentLayer.add(this.sortedChunks[var7]);
                    var6++;
                }
            }
        }

        ClientPlayerEntity var19 = this.minecraft.player;
        double var20 = var19.prevX + (var19.x - var19.prevX) * tickDelta;
        double var10 = var19.prevY + (var19.y - var19.prevY) * tickDelta;
        double var12 = var19.prevZ + (var19.z - var19.prevZ) * tickDelta;
        int var14 = 0;

        for (int var15 = 0; var15 < this.chunkRenderers.length; var15++) {
            this.chunkRenderers[var15].clear();
        }

        for (int var21 = 0; var21 < this.chunksInCurrentLayer.size(); var21++) {
            RenderChunk var16 = (RenderChunk) this.chunksInCurrentLayer.get(var21);
            int var17 = -1;

            for (int var18 = 0; var18 < var14; var18++) {
                if (this.chunkRenderers[var18].isAt(var16.renderX, var16.renderY, var16.renderZ)) {
                    var17 = var18;
                }
            }

            if (var17 < 0) {
                var17 = var14++;
                this.chunkRenderers[var17].init(
                        var16.renderX, var16.renderY, var16.renderZ, var20, var10, var12);
            }

            this.chunkRenderers[var17].addGlList(var16.getGlList(layer));
        }

        this.renderLastChunks(layer, tickDelta);
        return var6;
    }

    public void renderLastChunks(int layer, double tickDelta) {
        for (int var4 = 0; var4 < this.chunkRenderers.length; var4++) {
            this.chunkRenderers[var4].render();
        }
    }

    public void tick() {
        this.ticks++;
    }

    public void renderSky(float tickDelta) {
        GL11.glDisable(3553);
        Vec3d var2 = this.world.getSkyColor(tickDelta);
        float var3 = (float) var2.x;
        float var4 = (float) var2.y;
        float var5 = (float) var2.z;
        if (this.minecraft.options.anaglyph) {
            float var6 = (var3 * 30.0F + var4 * 59.0F + var5 * 11.0F) / 100.0F;
            float var7 = (var3 * 30.0F + var4 * 70.0F) / 100.0F;
            float var8 = (var3 * 30.0F + var5 * 70.0F) / 100.0F;
            var3 = var6;
            var4 = var7;
            var5 = var8;
        }

        GL11.glColor3f(var3, var4, var5);
        Tesselator var12 = Tesselator.INSTANCE;
        GL11.glDepthMask(false);
        GL11.glEnable(2912);
        GL11.glColor3f(var3, var4, var5);
        GL11.glCallList(this.lightSkyGlList);
        GL11.glEnable(3553);
        GL11.glDisable(2912);
        GL11.glDisable(3008);
        GL11.glEnable(3042);
        GL11.glBlendFunc(1, 1);
        GL11.glPushMatrix();
        float var13 = 0.0F;
        float var14 = 0.0F;
        float var9 = 0.0F;
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glTranslatef(var13, var14, var9);
        GL11.glRotatef(0.0F, 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(this.world.getTimeOfDay(tickDelta) * 360.0F, 1.0F, 0.0F, 0.0F);
        float var10 = 30.0F;
        GL11.glBindTexture(3553, this.textureManager.load("/terrain/sun.png"));
        var12.begin();
        var12.vertex(-var10, 100.0, -var10, 0.0, 0.0);
        var12.vertex(var10, 100.0, -var10, 1.0, 0.0);
        var12.vertex(var10, 100.0, var10, 1.0, 1.0);
        var12.vertex(-var10, 100.0, var10, 0.0, 1.0);
        var12.end();
        var10 = 20.0F;
        GL11.glBindTexture(3553, this.textureManager.load("/terrain/moon.png"));
        var12.begin();
        var12.vertex(-var10, -100.0, var10, 1.0, 1.0);
        var12.vertex(var10, -100.0, var10, 0.0, 1.0);
        var12.vertex(var10, -100.0, -var10, 0.0, 0.0);
        var12.vertex(-var10, -100.0, -var10, 1.0, 0.0);
        var12.end();
        GL11.glDisable(3553);
        float var11 = this.world.getStarBrightness(tickDelta);
        if (var11 > 0.0F) {
            GL11.glColor4f(var11, var11, var11, var11);
            GL11.glCallList(this.starsGlList);
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
        GL11.glEnable(3008);
        GL11.glEnable(2912);
        GL11.glPopMatrix();
        GL11.glColor3f(var3 * 0.2F + 0.04F, var4 * 0.2F + 0.04F, var5 * 0.6F + 0.1F);
        GL11.glDisable(3553);
        GL11.glCallList(this.darkSkyGlList);
        GL11.glEnable(3553);
        GL11.glDepthMask(true);
    }

    public void renderClouds(float tickDelta) {
        if (this.minecraft.options.fancyGraphics) {
            this.renderFancyClouds(tickDelta);
        } else {
            GL11.glDisable(2884);
            float var2 =
                    (float)
                            (this.minecraft.player.prevY
                                    + (this.minecraft.player.y - this.minecraft.player.prevY)
                                            * tickDelta);
            byte var3 = 32;
            int var4 = 256 / var3;
            Tesselator var5 = Tesselator.INSTANCE;
            GL11.glBindTexture(3553, this.textureManager.load("/clouds.png"));
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            Vec3d var6 = this.world.getCloudColor(tickDelta);
            float var7 = (float) var6.x;
            float var8 = (float) var6.y;
            float var9 = (float) var6.z;
            if (this.minecraft.options.anaglyph) {
                float var10 = (var7 * 30.0F + var8 * 59.0F + var9 * 11.0F) / 100.0F;
                float var11 = (var7 * 30.0F + var8 * 70.0F) / 100.0F;
                float var12 = (var7 * 30.0F + var9 * 70.0F) / 100.0F;
                var7 = var10;
                var8 = var11;
                var9 = var12;
            }

            float var22 = 4.8828125E-4F;
            double var23 =
                    this.minecraft.player.lastX
                            + (this.minecraft.player.x - this.minecraft.player.lastX) * tickDelta
                            + (this.ticks + tickDelta) * 0.03F;
            double var13 =
                    this.minecraft.player.lastZ
                            + (this.minecraft.player.z - this.minecraft.player.lastZ) * tickDelta;
            int var15 = MathHelper.floor(var23 / 2048.0);
            int var16 = MathHelper.floor(var13 / 2048.0);
            var23 -= var15 * 2048;
            var13 -= var16 * 2048;
            float var17 = 120.0F - var2 + 0.33F;
            float var18 = (float) (var23 * var22);
            float var19 = (float) (var13 * var22);
            var5.begin();
            var5.color(var7, var8, var9, 0.8F);

            for (int var20 = -var3 * var4; var20 < var3 * var4; var20 += var3) {
                for (int var21 = -var3 * var4; var21 < var3 * var4; var21 += var3) {
                    var5.vertex(
                            var20 + 0,
                            var17,
                            var21 + var3,
                            (var20 + 0) * var22 + var18,
                            (var21 + var3) * var22 + var19);
                    var5.vertex(
                            var20 + var3,
                            var17,
                            var21 + var3,
                            (var20 + var3) * var22 + var18,
                            (var21 + var3) * var22 + var19);
                    var5.vertex(
                            var20 + var3,
                            var17,
                            var21 + 0,
                            (var20 + var3) * var22 + var18,
                            (var21 + 0) * var22 + var19);
                    var5.vertex(
                            var20 + 0,
                            var17,
                            var21 + 0,
                            (var20 + 0) * var22 + var18,
                            (var21 + 0) * var22 + var19);
                }
            }

            var5.end();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDisable(3042);
            GL11.glEnable(2884);
        }
    }

    public void renderFancyClouds(float tickDelta) {
        GL11.glDisable(2884);
        float var2 =
                (float)
                        (this.minecraft.player.prevY
                                + (this.minecraft.player.y - this.minecraft.player.prevY)
                                        * tickDelta);
        Tesselator var3 = Tesselator.INSTANCE;
        float var4 = 12.0F;
        float var5 = 4.0F;
        double var6 =
                (this.minecraft.player.lastX
                                + (this.minecraft.player.x - this.minecraft.player.lastX)
                                        * tickDelta
                                + (this.ticks + tickDelta) * 0.03F)
                        / var4;
        double var8 =
                (this.minecraft.player.lastZ
                                        + (this.minecraft.player.z - this.minecraft.player.lastZ)
                                                * tickDelta)
                                / var4
                        + 0.33F;
        float var10 = 108.0F - var2 + 0.33F;
        int var11 = MathHelper.floor(var6 / 2048.0);
        int var12 = MathHelper.floor(var8 / 2048.0);
        var6 -= var11 * 2048;
        var8 -= var12 * 2048;
        GL11.glBindTexture(3553, this.textureManager.load("/clouds.png"));
        GL11.glEnable(3042);
        GL11.glBlendFunc(770, 771);
        Vec3d var13 = this.world.getCloudColor(tickDelta);
        float var14 = (float) var13.x;
        float var15 = (float) var13.y;
        float var16 = (float) var13.z;
        if (this.minecraft.options.anaglyph) {
            float var17 = (var14 * 30.0F + var15 * 59.0F + var16 * 11.0F) / 100.0F;
            float var18 = (var14 * 30.0F + var15 * 70.0F) / 100.0F;
            float var19 = (var14 * 30.0F + var16 * 70.0F) / 100.0F;
            var14 = var17;
            var15 = var18;
            var16 = var19;
        }

        float var35 = (float) (var6 * 0.0);
        float var37 = (float) (var8 * 0.0);
        float var39 = 0.00390625F;
        var35 = MathHelper.floor(var6) * var39;
        var37 = MathHelper.floor(var8) * var39;
        float var20 = (float) (var6 - MathHelper.floor(var6));
        float var21 = (float) (var8 - MathHelper.floor(var8));
        byte var22 = 8;
        byte var23 = 3;
        float var24 = 9.765625E-4F;
        GL11.glScalef(var4, 1.0F, var4);

        for (int var25 = 0; var25 < 2; var25++) {
            if (var25 == 0) {
                GL11.glColorMask(false, false, false, false);
            } else {
                GL11.glColorMask(true, true, true, true);
            }

            for (int var26 = -var23 + 1; var26 <= var23; var26++) {
                for (int var27 = -var23 + 1; var27 <= var23; var27++) {
                    var3.begin();
                    float var28 = var26 * var22;
                    float var29 = var27 * var22;
                    float var30 = var28 - var20;
                    float var31 = var29 - var21;
                    if (var10 > -var5 - 1.0F) {
                        var3.color(var14 * 0.7F, var15 * 0.7F, var16 * 0.7F, 0.8F);
                        var3.normal(0.0F, -1.0F, 0.0F);
                        var3.vertex(
                                var30 + 0.0F,
                                var10 + 0.0F,
                                var31 + var22,
                                (var28 + 0.0F) * var39 + var35,
                                (var29 + var22) * var39 + var37);
                        var3.vertex(
                                var30 + var22,
                                var10 + 0.0F,
                                var31 + var22,
                                (var28 + var22) * var39 + var35,
                                (var29 + var22) * var39 + var37);
                        var3.vertex(
                                var30 + var22,
                                var10 + 0.0F,
                                var31 + 0.0F,
                                (var28 + var22) * var39 + var35,
                                (var29 + 0.0F) * var39 + var37);
                        var3.vertex(
                                var30 + 0.0F,
                                var10 + 0.0F,
                                var31 + 0.0F,
                                (var28 + 0.0F) * var39 + var35,
                                (var29 + 0.0F) * var39 + var37);
                    }

                    if (var10 <= var5 + 1.0F) {
                        var3.color(var14, var15, var16, 0.8F);
                        var3.normal(0.0F, 1.0F, 0.0F);
                        var3.vertex(
                                var30 + 0.0F,
                                var10 + var5 - var24,
                                var31 + var22,
                                (var28 + 0.0F) * var39 + var35,
                                (var29 + var22) * var39 + var37);
                        var3.vertex(
                                var30 + var22,
                                var10 + var5 - var24,
                                var31 + var22,
                                (var28 + var22) * var39 + var35,
                                (var29 + var22) * var39 + var37);
                        var3.vertex(
                                var30 + var22,
                                var10 + var5 - var24,
                                var31 + 0.0F,
                                (var28 + var22) * var39 + var35,
                                (var29 + 0.0F) * var39 + var37);
                        var3.vertex(
                                var30 + 0.0F,
                                var10 + var5 - var24,
                                var31 + 0.0F,
                                (var28 + 0.0F) * var39 + var35,
                                (var29 + 0.0F) * var39 + var37);
                    }

                    var3.color(var14 * 0.9F, var15 * 0.9F, var16 * 0.9F, 0.8F);
                    if (var26 > -1) {
                        var3.normal(-1.0F, 0.0F, 0.0F);

                        for (int var32 = 0; var32 < var22; var32++) {
                            var3.vertex(
                                    var30 + var32 + 0.0F,
                                    var10 + 0.0F,
                                    var31 + var22,
                                    (var28 + var32 + 0.5F) * var39 + var35,
                                    (var29 + var22) * var39 + var37);
                            var3.vertex(
                                    var30 + var32 + 0.0F,
                                    var10 + var5,
                                    var31 + var22,
                                    (var28 + var32 + 0.5F) * var39 + var35,
                                    (var29 + var22) * var39 + var37);
                            var3.vertex(
                                    var30 + var32 + 0.0F,
                                    var10 + var5,
                                    var31 + 0.0F,
                                    (var28 + var32 + 0.5F) * var39 + var35,
                                    (var29 + 0.0F) * var39 + var37);
                            var3.vertex(
                                    var30 + var32 + 0.0F,
                                    var10 + 0.0F,
                                    var31 + 0.0F,
                                    (var28 + var32 + 0.5F) * var39 + var35,
                                    (var29 + 0.0F) * var39 + var37);
                        }
                    }

                    if (var26 <= 1) {
                        var3.normal(1.0F, 0.0F, 0.0F);

                        for (int var40 = 0; var40 < var22; var40++) {
                            var3.vertex(
                                    var30 + var40 + 1.0F - var24,
                                    var10 + 0.0F,
                                    var31 + var22,
                                    (var28 + var40 + 0.5F) * var39 + var35,
                                    (var29 + var22) * var39 + var37);
                            var3.vertex(
                                    var30 + var40 + 1.0F - var24,
                                    var10 + var5,
                                    var31 + var22,
                                    (var28 + var40 + 0.5F) * var39 + var35,
                                    (var29 + var22) * var39 + var37);
                            var3.vertex(
                                    var30 + var40 + 1.0F - var24,
                                    var10 + var5,
                                    var31 + 0.0F,
                                    (var28 + var40 + 0.5F) * var39 + var35,
                                    (var29 + 0.0F) * var39 + var37);
                            var3.vertex(
                                    var30 + var40 + 1.0F - var24,
                                    var10 + 0.0F,
                                    var31 + 0.0F,
                                    (var28 + var40 + 0.5F) * var39 + var35,
                                    (var29 + 0.0F) * var39 + var37);
                        }
                    }

                    var3.color(var14 * 0.8F, var15 * 0.8F, var16 * 0.8F, 0.8F);
                    if (var27 > -1) {
                        var3.normal(0.0F, 0.0F, -1.0F);

                        for (int var41 = 0; var41 < var22; var41++) {
                            var3.vertex(
                                    var30 + 0.0F,
                                    var10 + var5,
                                    var31 + var41 + 0.0F,
                                    (var28 + 0.0F) * var39 + var35,
                                    (var29 + var41 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + var22,
                                    var10 + var5,
                                    var31 + var41 + 0.0F,
                                    (var28 + var22) * var39 + var35,
                                    (var29 + var41 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + var22,
                                    var10 + 0.0F,
                                    var31 + var41 + 0.0F,
                                    (var28 + var22) * var39 + var35,
                                    (var29 + var41 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + 0.0F,
                                    var10 + 0.0F,
                                    var31 + var41 + 0.0F,
                                    (var28 + 0.0F) * var39 + var35,
                                    (var29 + var41 + 0.5F) * var39 + var37);
                        }
                    }

                    if (var27 <= 1) {
                        var3.normal(0.0F, 0.0F, 1.0F);

                        for (int var42 = 0; var42 < var22; var42++) {
                            var3.vertex(
                                    var30 + 0.0F,
                                    var10 + var5,
                                    var31 + var42 + 1.0F - var24,
                                    (var28 + 0.0F) * var39 + var35,
                                    (var29 + var42 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + var22,
                                    var10 + var5,
                                    var31 + var42 + 1.0F - var24,
                                    (var28 + var22) * var39 + var35,
                                    (var29 + var42 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + var22,
                                    var10 + 0.0F,
                                    var31 + var42 + 1.0F - var24,
                                    (var28 + var22) * var39 + var35,
                                    (var29 + var42 + 0.5F) * var39 + var37);
                            var3.vertex(
                                    var30 + 0.0F,
                                    var10 + 0.0F,
                                    var31 + var42 + 1.0F - var24,
                                    (var28 + 0.0F) * var39 + var35,
                                    (var29 + var42 + 0.5F) * var39 + var37);
                        }
                    }

                    var3.end();
                }
            }
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glDisable(3042);
        GL11.glEnable(2884);
    }

    public boolean compileChunks(PlayerEntity camera, boolean force) {
        Collections.sort(this.dirtyChunks, new DirtyChunkSorter(camera));
        int var3 = this.dirtyChunks.size() - 1;
        int var4 = this.dirtyChunks.size();

        for (int var5 = 0; var5 < var4; var5++) {
            RenderChunk var6 = (RenderChunk) this.dirtyChunks.get(var3 - var5);
            if (!force) {
                if (var6.squaredDistanceToCenter(camera) > 1024.0F) {
                    if (var6.visible) {
                        if (var5 >= 3) {
                            return false;
                        }
                    } else if (var5 >= 1) {
                        return false;
                    }
                }
            } else if (!var6.visible) {
                continue;
            }

            var6.compile();
            this.dirtyChunks.remove(var6);
            var6.dirty = false;
        }

        return this.dirtyChunks.size() == 0;
    }

    public void renderMiningProgress(
            PlayerEntity camera, HitResult hit, int i, ItemStack itemInHand, float tickDelta) {
        Tesselator var6 = Tesselator.INSTANCE;
        GL11.glEnable(3042);
        GL11.glEnable(3008);
        GL11.glBlendFunc(770, 1);
        GL11.glColor4f(
                1.0F,
                1.0F,
                1.0F,
                (MathHelper.sin((float) System.currentTimeMillis() / 100.0F) * 0.2F + 0.4F) * 0.5F);
        if (i == 0) {
            if (this.miningProgress > 0.0F) {
                GL11.glBlendFunc(774, 768);
                int var7 = this.textureManager.load("/terrain.png");
                GL11.glBindTexture(3553, var7);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
                GL11.glPushMatrix();
                int var8 = this.world.getBlock(hit.x, hit.y, hit.z);
                Block var9 = var8 > 0 ? Block.BY_ID[var8] : null;
                GL11.glDisable(3008);
                GL11.glPolygonOffset(-3.0F, -3.0F);
                GL11.glEnable(32823);
                var6.begin();
                double var10 = camera.prevX + (camera.x - camera.prevX) * tickDelta;
                double var12 = camera.prevY + (camera.y - camera.prevY) * tickDelta;
                double var14 = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
                var6.offset(-var10, -var12, -var14);
                var6.uncolored();
                if (var9 == null) {
                    var9 = Block.STONE;
                }

                this.blockRenderer.renderMiningProgress(
                        var9, hit.x, hit.y, hit.z, 240 + (int) (this.miningProgress * 10.0F));
                var6.end();
                var6.offset(0.0, 0.0, 0.0);
                GL11.glPolygonOffset(0.0F, 0.0F);
                GL11.glDisable(32823);
                GL11.glEnable(3008);
                GL11.glDepthMask(true);
                GL11.glPopMatrix();
            }
        } else if (itemInHand != null) {
            GL11.glBlendFunc(770, 771);
            float var16 = MathHelper.sin((float) System.currentTimeMillis() / 100.0F) * 0.2F + 0.8F;
            GL11.glColor4f(
                    var16,
                    var16,
                    var16,
                    MathHelper.sin((float) System.currentTimeMillis() / 200.0F) * 0.2F + 0.5F);
            int var17 = this.textureManager.load("/terrain.png");
            GL11.glBindTexture(3553, var17);
            int var18 = hit.x;
            int var20 = hit.y;
            int var11 = hit.z;
            if (hit.face == 0) {
                var20--;
            }

            if (hit.face == 1) {
                var20++;
            }

            if (hit.face == 2) {
                var11--;
            }

            if (hit.face == 3) {
                var11++;
            }

            if (hit.face == 4) {
                var18--;
            }

            if (hit.face == 5) {
                var18++;
            }
        }

        GL11.glDisable(3042);
        GL11.glDisable(3008);
    }

    public void renderBlockOutline(
            PlayerEntity camera, HitResult hit, int i, ItemStack itemInHand, float tickDelta) {
        if (i == 0 && hit.type == 0) {
            GL11.glEnable(3042);
            GL11.glBlendFunc(770, 771);
            GL11.glColor4f(0.0F, 0.0F, 0.0F, 0.4F);
            GL11.glLineWidth(2.0F);
            GL11.glDisable(3553);
            GL11.glDepthMask(false);
            float var6 = 0.002F;
            int var7 = this.world.getBlock(hit.x, hit.y, hit.z);
            if (var7 > 0) {
                Block.BY_ID[var7].updateShape(this.world, hit.x, hit.y, hit.z);
                double var8 = camera.prevX + (camera.x - camera.prevX) * tickDelta;
                double var10 = camera.prevY + (camera.y - camera.prevY) * tickDelta;
                double var12 = camera.prevZ + (camera.z - camera.prevZ) * tickDelta;
                this.renderOutline(
                        Block.BY_ID[var7]
                                .getOutlineShape(this.world, hit.x, hit.y, hit.z)
                                .grown(var6, var6, var6)
                                .moved(-var8, -var10, -var12));
            }

            GL11.glDepthMask(true);
            GL11.glEnable(3553);
            GL11.glDisable(3042);
        }
    }

    private void renderOutline(Box shape) {
        Tesselator var2 = Tesselator.INSTANCE;
        var2.begin(3);
        var2.vertex(shape.minX, shape.minY, shape.minZ);
        var2.vertex(shape.maxX, shape.minY, shape.minZ);
        var2.vertex(shape.maxX, shape.minY, shape.maxZ);
        var2.vertex(shape.minX, shape.minY, shape.maxZ);
        var2.vertex(shape.minX, shape.minY, shape.minZ);
        var2.end();
        var2.begin(3);
        var2.vertex(shape.minX, shape.maxY, shape.minZ);
        var2.vertex(shape.maxX, shape.maxY, shape.minZ);
        var2.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var2.vertex(shape.minX, shape.maxY, shape.maxZ);
        var2.vertex(shape.minX, shape.maxY, shape.minZ);
        var2.end();
        var2.begin(1);
        var2.vertex(shape.minX, shape.minY, shape.minZ);
        var2.vertex(shape.minX, shape.maxY, shape.minZ);
        var2.vertex(shape.maxX, shape.minY, shape.minZ);
        var2.vertex(shape.maxX, shape.maxY, shape.minZ);
        var2.vertex(shape.maxX, shape.minY, shape.maxZ);
        var2.vertex(shape.maxX, shape.maxY, shape.maxZ);
        var2.vertex(shape.minX, shape.minY, shape.maxZ);
        var2.vertex(shape.minX, shape.maxY, shape.maxZ);
        var2.end();
    }

    public void markDirty(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int var7 = MathHelper.floorDiv(minX, 16);
        int var8 = MathHelper.floorDiv(minY, 16);
        int var9 = MathHelper.floorDiv(minZ, 16);
        int var10 = MathHelper.floorDiv(maxX, 16);
        int var11 = MathHelper.floorDiv(maxY, 16);
        int var12 = MathHelper.floorDiv(maxZ, 16);

        for (int var13 = var7; var13 <= var10; var13++) {
            int var14 = var13 % this.chunkCountX;
            if (var14 < 0) {
                var14 += this.chunkCountX;
            }

            for (int var15 = var8; var15 <= var11; var15++) {
                int var16 = var15 % this.chunkCountY;
                if (var16 < 0) {
                    var16 += this.chunkCountY;
                }

                for (int var17 = var9; var17 <= var12; var17++) {
                    int var18 = var17 % this.chunkCountZ;
                    if (var18 < 0) {
                        var18 += this.chunkCountZ;
                    }

                    int var19 = (var18 * this.chunkCountY + var16) * this.chunkCountX + var14;
                    RenderChunk var20 = this.chunks[var19];
                    if (!var20.dirty) {
                        this.dirtyChunks.add(var20);
                    }

                    var20.markDirty();
                }
            }
        }
    }

    @Override
    public void notifyBlockChanged(int x, int y, int z) {
        this.markDirty(x - 1, y - 1, z - 1, x + 1, y + 1, z + 1);
    }

    @Override
    public void notifyRegionChanged(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.markDirty(minX - 1, minY - 1, minZ - 1, maxX + 1, maxY + 1, maxZ + 1);
    }

    public void cullChunks(Culler culler, float tickDelta) {
        for (int var3 = 0; var3 < this.chunks.length; var3++) {
            if (!this.chunks[var3].isEmpty()
                    && (!this.chunks[var3].visible || (var3 + this.cullStep & 15) == 0)) {
                this.chunks[var3].cull(culler);
            }
        }

        this.cullStep++;
    }

    @Override
    public void playRecordMusic(String record, int x, int y, int z) {
        if (record != null) {
            this.minecraft.gui.setRecordPlayingOverlay("C418 - " + record);
        }

        this.minecraft.soundEngine.playRecord(record, x, y, z, 1.0F, 1.0F);
    }

    @Override
    public void playSound(String name, double x, double y, double z, float volume, float pitch) {
        float var10 = 16.0F;
        if (volume > 1.0F) {
            var10 *= volume;
        }

        if (this.minecraft.player.squaredDistanceTo(x, y, z) < var10 * var10) {
            this.minecraft.soundEngine.play(name, (float) x, (float) y, (float) z, volume, pitch);
        }
    }

    @Override
    public void addParticle(
            String type,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ) {
        double var14 = this.minecraft.player.x - x;
        double var16 = this.minecraft.player.y - y;
        double var18 = this.minecraft.player.z - z;
        if (!(var14 * var14 + var16 * var16 + var18 * var18 > 256.0)) {
            if (type == "bubble") {
                this.minecraft.particleManager.add(
                        new WaterBubbleParticle(
                                this.world, x, y, z, velocityX, velocityY, velocityZ));
            } else if (type == "smoke") {
                this.minecraft.particleManager.add(new SmokeParticle(this.world, x, y, z));
            } else if (type == "explode") {
                this.minecraft.particleManager.add(
                        new ExplosionParticle(
                                this.world, x, y, z, velocityX, velocityY, velocityZ));
            } else if (type == "flame") {
                this.minecraft.particleManager.add(
                        new FlameParticle(this.world, x, y, z, velocityX, velocityY, velocityZ));
            } else if (type == "lava") {
                this.minecraft.particleManager.add(new LavaParticle(this.world, x, y, z));
            } else if (type == "splash") {
                this.minecraft.particleManager.add(
                        new WaterSplashParticle(
                                this.world, x, y, z, velocityX, velocityY, velocityZ));
            } else if (type == "largesmoke") {
                this.minecraft.particleManager.add(new SmokeParticle(this.world, x, y, z, 2.5F));
            } else if (type == "reddust") {
                this.minecraft.particleManager.add(new RedstoneParticle(this.world, x, y, z));
            } else if (type == "snowballpoof") {
                this.minecraft.particleManager.add(
                        new ItemParticle(this.world, x, y, z, Item.SNOWBALL));
            } else if (type == "slime") {
                this.minecraft.particleManager.add(
                        new ItemParticle(this.world, x, y, z, Item.SLIMEBALL));
            }
        }
    }

    @Override
    public void notifyEntityAdded(Entity entity) {
        if (entity.skin != null) {
            this.textureManager.addHttpTexture(entity.skin, new SkinImageProcessor());
        }
    }

    @Override
    public void notifyEntityRemoved(Entity entity) {
        if (entity.skin != null) {
            this.textureManager.removeHttpTexture(entity.skin);
        }
    }

    @Override
    public void notifyAmbientDarknessChanged() {
        for (int var1 = 0; var1 < this.chunks.length; var1++) {
            if (this.chunks[var1].hasSkyLight) {
                if (!this.chunks[var1].dirty) {
                    this.dirtyChunks.add(this.chunks[var1]);
                }

                this.chunks[var1].markDirty();
            }
        }
    }

    @Override
    public void notifyBlockEntityChanged(int x, int y, int z, BlockEntity blockEntity) {}
}
