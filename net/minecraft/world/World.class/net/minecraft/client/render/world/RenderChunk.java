package net.minecraft.client.render.world;

import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldRegion;
import net.minecraft.world.chunk.WorldChunk;

import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public class RenderChunk {
    public World world;
    private int glList = -1;
    private static Tesselator TESSELATOR = Tesselator.INSTANCE;
    public static int updateCounter = 0;
    public int originX;
    public int originY;
    public int originZ;
    public int sizeX;
    public int sizeY;
    public int sizeZ;
    public int renderX;
    public int renderY;
    public int renderZ;
    public int renderOffsetX;
    public int renderOffsetY;
    public int renderOffsetZ;
    public boolean visible = false;
    public boolean[] empty = new boolean[2];
    public int centerX;
    public int centerY;
    public int centerZ;
    public float radius;
    public boolean dirty;
    public Box bounds;
    public int id;
    public boolean occlusionVisible = true;
    public boolean occlusionQueryPending;
    public int occlusionQuery;
    public boolean hasSkyLight;
    private boolean compiled = false;
    public List renderableBlockEntities = new ArrayList();
    private List blockEntitiesToBeRendered;

    public RenderChunk(
            World world,
            List blockEntitiesToBeRendered,
            int originX,
            int originY,
            int originZ,
            int size,
            int glList) {
        this.world = world;
        this.blockEntitiesToBeRendered = blockEntitiesToBeRendered;
        this.sizeX = this.sizeY = this.sizeZ = size;
        this.radius =
                MathHelper.sqrt(
                                (float)
                                        (this.sizeX * this.sizeX
                                                + this.sizeY * this.sizeY
                                                + this.sizeZ * this.sizeZ))
                        / 2.0F;
        this.glList = glList;
        this.originX = -999;
        this.setOrigin(originX, originY, originZ);
        this.dirty = false;
    }

    public void setOrigin(int x, int y, int z) {
        if (x != this.originX || y != this.originY || z != this.originZ) {
            this.reset();
            this.originX = x;
            this.originY = y;
            this.originZ = z;
            this.centerX = x + this.sizeX / 2;
            this.centerY = y + this.sizeY / 2;
            this.centerZ = z + this.sizeZ / 2;
            this.renderOffsetX = x & 1023;
            this.renderOffsetY = y;
            this.renderOffsetZ = z & 1023;
            this.renderX = x - this.renderOffsetX;
            this.renderY = y - this.renderOffsetY;
            this.renderZ = z - this.renderOffsetZ;
            float var4 = 2.0F;
            this.bounds =
                    Box.of(
                            x - var4,
                            y - var4,
                            z - var4,
                            x + this.sizeX + var4,
                            y + this.sizeY + var4,
                            z + this.sizeZ + var4);
            GL11.glNewList(this.glList + 2, 4864);
            ItemRenderer.renderShapeFlat(
                    Box.fromPool(
                            this.renderOffsetX - var4,
                            this.renderOffsetY - var4,
                            this.renderOffsetZ - var4,
                            this.renderOffsetX + this.sizeX + var4,
                            this.renderOffsetY + this.sizeY + var4,
                            this.renderOffsetZ + this.sizeZ + var4));
            GL11.glEndList();
            this.markDirty();
        }
    }

    private void glTranslate() {
        GL11.glTranslatef(this.renderOffsetX, this.renderOffsetY, this.renderOffsetZ);
    }

    public void compile() {
        if (this.dirty) {
            updateCounter++;
            int var1 = this.originX;
            int var2 = this.originY;
            int var3 = this.originZ;
            int var4 = this.originX + this.sizeX;
            int var5 = this.originY + this.sizeY;
            int var6 = this.originZ + this.sizeZ;

            for (int var7 = 0; var7 < 2; var7++) {
                this.empty[var7] = true;
            }

            WorldChunk.hasSkyLight = false;
            HashSet var21 = new HashSet();
            var21.addAll(this.renderableBlockEntities);
            this.renderableBlockEntities.clear();
            byte var8 = 1;
            WorldRegion var9 =
                    new WorldRegion(
                            this.world,
                            var1 - var8,
                            var2 - var8,
                            var3 - var8,
                            var4 + var8,
                            var5 + var8,
                            var6 + var8);
            BlockRenderer var10 = new BlockRenderer(var9);

            for (int var11 = 0; var11 < 2; var11++) {
                boolean var12 = false;
                boolean var13 = false;
                boolean var14 = false;

                for (int var15 = var2; var15 < var5; var15++) {
                    for (int var16 = var3; var16 < var6; var16++) {
                        for (int var17 = var1; var17 < var4; var17++) {
                            int var18 = var9.getBlock(var17, var15, var16);
                            if (var18 > 0) {
                                if (!var14) {
                                    var14 = true;
                                    GL11.glNewList(this.glList + var11, 4864);
                                    GL11.glPushMatrix();
                                    this.glTranslate();
                                    float var19 = 1.000001F;
                                    GL11.glTranslatef(
                                            -this.sizeZ / 2.0F,
                                            -this.sizeY / 2.0F,
                                            -this.sizeZ / 2.0F);
                                    GL11.glScalef(var19, var19, var19);
                                    GL11.glTranslatef(
                                            this.sizeZ / 2.0F,
                                            this.sizeY / 2.0F,
                                            this.sizeZ / 2.0F);
                                    TESSELATOR.begin();
                                    TESSELATOR.offset(-this.originX, -this.originY, -this.originZ);
                                }

                                if (var11 == 0 && Block.HAS_BLOCK_ENTITY[var18]) {
                                    BlockEntity var23 = var9.getBlockEntity(var17, var15, var16);
                                    if (BlockEntityRenderDispatcher.INSTANCE.hasRenderer(var23)) {
                                        this.renderableBlockEntities.add(var23);
                                    }
                                }

                                Block var24 = Block.BY_ID[var18];
                                int var20 = var24.getRenderLayer();
                                if (var20 != var11) {
                                    var12 = true;
                                } else if (var20 == var11) {
                                    var13 |= var10.tesselateInWorld(var24, var17, var15, var16);
                                }
                            }
                        }
                    }
                }

                if (var14) {
                    TESSELATOR.end();
                    GL11.glPopMatrix();
                    GL11.glEndList();
                    TESSELATOR.offset(0.0, 0.0, 0.0);
                } else {
                    var13 = false;
                }

                if (var13) {
                    this.empty[var11] = false;
                }

                if (!var12) {
                    break;
                }
            }

            HashSet var22 = new HashSet();
            var22.addAll(this.renderableBlockEntities);
            var22.removeAll(var21);
            this.blockEntitiesToBeRendered.addAll(var22);
            var21.removeAll(this.renderableBlockEntities);
            this.blockEntitiesToBeRendered.removeAll(var21);
            this.hasSkyLight = WorldChunk.hasSkyLight;
            this.compiled = true;
        }
    }

    public float squaredDistanceToCenter(Entity camera) {
        float var2 = (float) (camera.x - this.centerX);
        float var3 = (float) (camera.y - this.centerY);
        float var4 = (float) (camera.z - this.centerZ);
        return var2 * var2 + var3 * var3 + var4 * var4;
    }

    public void reset() {
        for (int var1 = 0; var1 < 2; var1++) {
            this.empty[var1] = true;
        }

        this.visible = false;
        this.compiled = false;
    }

    public void delete() {
        this.reset();
        this.world = null;
    }

    public int getGlList(int layer) {
        if (!this.visible) {
            return -1;
        } else {
            return !this.empty[layer] ? this.glList + layer : -1;
        }
    }

    public void cull(Culler culler) {
        this.visible = culler.isVisible(this.bounds);
    }

    public void renderOcclusionTest() {
        GL11.glCallList(this.glList + 2);
    }

    public boolean isEmpty() {
        return !this.compiled ? false : this.empty[0] && this.empty[1];
    }

    public void markDirty() {
        this.dirty = true;
    }
}
