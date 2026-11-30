package net.minecraft.client.render.world;

import net.minecraft.client.render.platform.MemoryTracker;

import org.lwjgl.opengl.GL11;

import java.nio.Buffer;
import java.nio.IntBuffer;

public class ChunkRenderer {
    private int x;
    private int y;
    private int z;
    private float offsetX;
    private float offsetY;
    private float offsetZ;
    private IntBuffer glListBuffer = MemoryTracker.createIntBuffer(65536);
    private boolean initialized = false;
    private boolean rendered = false;

    public void init(int x, int y, int z, double offsetX, double offsetY, double offsetZ) {
        this.initialized = true;
        ((Buffer) this.glListBuffer).clear();
        this.x = x;
        this.y = y;
        this.z = z;
        this.offsetX = (float) offsetX;
        this.offsetY = (float) offsetY;
        this.offsetZ = (float) offsetZ;
    }

    public boolean isAt(int x, int y, int z) {
        return !this.initialized ? false : x == this.x && y == this.y && z == this.z;
    }

    public void addGlList(int glList) {
        this.glListBuffer.put(glList);
        if (this.glListBuffer.remaining() == 0) {
            this.render();
        }
    }

    public void render() {
        if (this.initialized) {
            if (!this.rendered) {
                ((Buffer) this.glListBuffer).flip();
                this.rendered = true;
            }

            if (this.glListBuffer.remaining() > 0) {
                GL11.glPushMatrix();
                GL11.glTranslatef(
                        this.x - this.offsetX, this.y - this.offsetY, this.z - this.offsetZ);
                GL11.glCallLists(this.glListBuffer);
                GL11.glPopMatrix();
            }
        }
    }

    public void clear() {
        this.initialized = false;
        this.rendered = false;
    }
}
