package net.minecraft.client.render.model;

import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.util.math.Vec3d;

public class Polygon {
    public Vertex[] vertices;
    public int vertexCount = 0;
    private boolean flipNormal = false;

    public Polygon(Vertex[] vertices) {
        this.vertices = vertices;
        this.vertexCount = vertices.length;
    }

    public Polygon(Vertex[] vertices, int u1, int v1, int u2, int v2) {
        this(vertices);
        float var6 = 0.0015625F;
        float var7 = 0.003125F;
        vertices[0] = vertices[0].remap(u2 / 64.0F - var6, v1 / 32.0F + var7);
        vertices[1] = vertices[1].remap(u1 / 64.0F + var6, v1 / 32.0F + var7);
        vertices[2] = vertices[2].remap(u1 / 64.0F + var6, v2 / 32.0F - var7);
        vertices[3] = vertices[3].remap(u2 / 64.0F - var6, v2 / 32.0F - var7);
    }

    public void flip() {
        Vertex[] var1 = new Vertex[this.vertices.length];

        for (int var2 = 0; var2 < this.vertices.length; var2++) {
            var1[var2] = this.vertices[this.vertices.length - var2 - 1];
        }

        this.vertices = var1;
    }

    public void compile(Tesselator tesselator, float scale) {
        Vec3d var3 = this.vertices[1].pos.subtractFrom(this.vertices[0].pos);
        Vec3d var4 = this.vertices[1].pos.subtractFrom(this.vertices[2].pos);
        Vec3d var5 = var4.cross(var3).normalize();
        tesselator.begin();
        if (this.flipNormal) {
            tesselator.normal(-((float) var5.x), -((float) var5.y), -((float) var5.z));
        } else {
            tesselator.normal((float) var5.x, (float) var5.y, (float) var5.z);
        }

        for (int var6 = 0; var6 < 4; var6++) {
            Vertex var7 = this.vertices[var6];
            tesselator.vertex(
                    (float) var7.pos.x * scale,
                    (float) var7.pos.y * scale,
                    (float) var7.pos.z * scale,
                    var7.u,
                    var7.v);
        }

        tesselator.end();
    }
}
