package net.minecraft.client.render.model;

import net.minecraft.client.render.platform.MemoryTracker;
import net.minecraft.client.render.vertex.Tesselator;

import org.lwjgl.opengl.GL11;

public class ModelPart {
    private Vertex[] vertices;
    private Polygon[] polygons;
    private int u;
    private int v;
    public float x;
    public float y;
    public float z;
    public float rotationX;
    public float rotationY;
    public float rotationZ;
    private boolean compiled = false;
    private int glList = 0;
    public boolean flipped = false;
    public boolean visible = true;
    public boolean invisible = false;

    public ModelPart(int u, int v) {
        this.u = u;
        this.v = v;
    }

    public void addBox(float x, float y, float z, int sizeX, int sizeY, int sizeZ) {
        this.addBox(x, y, z, sizeX, sizeY, sizeZ, 0.0F);
    }

    public void addBox(float x, float y, float z, int sizeX, int sizeY, int sizeZ, float increase) {
        this.vertices = new Vertex[8];
        this.polygons = new Polygon[6];
        float var8 = x + sizeX;
        float var9 = y + sizeY;
        float var10 = z + sizeZ;
        x -= increase;
        y -= increase;
        z -= increase;
        var8 += increase;
        var9 += increase;
        var10 += increase;
        if (this.flipped) {
            float var11 = var8;
            var8 = x;
            x = var11;
        }

        Vertex var26 = new Vertex(x, y, z, 0.0F, 0.0F);
        Vertex var12 = new Vertex(var8, y, z, 0.0F, 8.0F);
        Vertex var13 = new Vertex(var8, var9, z, 8.0F, 8.0F);
        Vertex var14 = new Vertex(x, var9, z, 8.0F, 0.0F);
        Vertex var15 = new Vertex(x, y, var10, 0.0F, 0.0F);
        Vertex var16 = new Vertex(var8, y, var10, 0.0F, 8.0F);
        Vertex var17 = new Vertex(var8, var9, var10, 8.0F, 8.0F);
        Vertex var18 = new Vertex(x, var9, var10, 8.0F, 0.0F);
        this.vertices[0] = var26;
        this.vertices[1] = var12;
        this.vertices[2] = var13;
        this.vertices[3] = var14;
        this.vertices[4] = var15;
        this.vertices[5] = var16;
        this.vertices[6] = var17;
        this.vertices[7] = var18;
        this.polygons[0] =
                new Polygon(
                        new Vertex[] {var16, var12, var13, var17},
                        this.u + sizeZ + sizeX,
                        this.v + sizeZ,
                        this.u + sizeZ + sizeX + sizeZ,
                        this.v + sizeZ + sizeY);
        this.polygons[1] =
                new Polygon(
                        new Vertex[] {var26, var15, var18, var14},
                        this.u + 0,
                        this.v + sizeZ,
                        this.u + sizeZ,
                        this.v + sizeZ + sizeY);
        this.polygons[2] =
                new Polygon(
                        new Vertex[] {var16, var15, var26, var12},
                        this.u + sizeZ,
                        this.v + 0,
                        this.u + sizeZ + sizeX,
                        this.v + sizeZ);
        this.polygons[3] =
                new Polygon(
                        new Vertex[] {var13, var14, var18, var17},
                        this.u + sizeZ + sizeX,
                        this.v + 0,
                        this.u + sizeZ + sizeX + sizeX,
                        this.v + sizeZ);
        this.polygons[4] =
                new Polygon(
                        new Vertex[] {var12, var26, var14, var13},
                        this.u + sizeZ,
                        this.v + sizeZ,
                        this.u + sizeZ + sizeX,
                        this.v + sizeZ + sizeY);
        this.polygons[5] =
                new Polygon(
                        new Vertex[] {var15, var16, var17, var18},
                        this.u + sizeZ + sizeX + sizeZ,
                        this.v + sizeZ,
                        this.u + sizeZ + sizeX + sizeZ + sizeX,
                        this.v + sizeZ + sizeY);
        if (this.flipped) {
            for (int var19 = 0; var19 < this.polygons.length; var19++) {
                this.polygons[var19].flip();
            }
        }
    }

    public void setPos(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public void render(float scale) {
        if (!this.invisible) {
            if (this.visible) {
                if (!this.compiled) {
                    this.compile(scale);
                }

                if (this.rotationX != 0.0F || this.rotationY != 0.0F || this.rotationZ != 0.0F) {
                    GL11.glPushMatrix();
                    GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
                    if (this.rotationZ != 0.0F) {
                        GL11.glRotatef(
                                this.rotationZ * (180.0F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
                    }

                    if (this.rotationY != 0.0F) {
                        GL11.glRotatef(
                                this.rotationY * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
                    }

                    if (this.rotationX != 0.0F) {
                        GL11.glRotatef(
                                this.rotationX * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
                    }

                    GL11.glCallList(this.glList);
                    GL11.glPopMatrix();
                } else if (this.x == 0.0F && this.y == 0.0F && this.z == 0.0F) {
                    GL11.glCallList(this.glList);
                } else {
                    GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
                    GL11.glCallList(this.glList);
                    GL11.glTranslatef(-this.x * scale, -this.y * scale, -this.z * scale);
                }
            }
        }
    }

    public void transform(float scale) {
        if (!this.invisible) {
            if (this.visible) {
                if (!this.compiled) {
                    this.compile(scale);
                }

                if (this.rotationX != 0.0F || this.rotationY != 0.0F || this.rotationZ != 0.0F) {
                    GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
                    if (this.rotationZ != 0.0F) {
                        GL11.glRotatef(
                                this.rotationZ * (180.0F / (float) Math.PI), 0.0F, 0.0F, 1.0F);
                    }

                    if (this.rotationY != 0.0F) {
                        GL11.glRotatef(
                                this.rotationY * (180.0F / (float) Math.PI), 0.0F, 1.0F, 0.0F);
                    }

                    if (this.rotationX != 0.0F) {
                        GL11.glRotatef(
                                this.rotationX * (180.0F / (float) Math.PI), 1.0F, 0.0F, 0.0F);
                    }
                } else if (this.x != 0.0F || this.y != 0.0F || this.z != 0.0F) {
                    GL11.glTranslatef(this.x * scale, this.y * scale, this.z * scale);
                }
            }
        }
    }

    private void compile(float scale) {
        this.glList = MemoryTracker.getLists(1);
        GL11.glNewList(this.glList, 4864);
        Tesselator var2 = Tesselator.INSTANCE;

        for (int var3 = 0; var3 < this.polygons.length; var3++) {
            this.polygons[var3].compile(var2, scale);
        }

        GL11.glEndList();
        this.compiled = true;
    }
}
