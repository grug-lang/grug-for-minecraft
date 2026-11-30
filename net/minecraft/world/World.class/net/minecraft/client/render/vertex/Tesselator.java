package net.minecraft.client.render.vertex;

import net.minecraft.client.render.platform.MemoryTracker;

import org.lwjgl.opengl.ARBVertexBufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLContext;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

public class Tesselator {
    private static boolean TRIANGLE_MODE = true;
    private static boolean USE_VBO = false;
    private ByteBuffer byteBuffer;
    private IntBuffer intBuffer;
    private FloatBuffer floatBuffer;
    private int[] vertexBuffer;
    private int vertexCount = 0;
    private double u;
    private double v;
    private int color;
    private boolean colored = false;
    private boolean textured = false;
    private boolean hasNormals = false;
    private int index = 0;
    private int nextVertexCount = 0;
    private boolean uncolored = false;
    private int drawMode;
    private double offsetX;
    private double offsetY;
    private double offsetZ;
    private int normals;
    public static final Tesselator INSTANCE = new Tesselator(2097152);
    private boolean tesselating = false;
    private boolean useVbo = false;
    private IntBuffer vboBuffer;
    private int vbo = 0;
    private int vboCount = 10;
    private int size;

    private Tesselator(int size) {
        this.size = size;
        this.byteBuffer = MemoryTracker.createByteBuffer(size * 4);
        this.intBuffer = this.byteBuffer.asIntBuffer();
        this.floatBuffer = this.byteBuffer.asFloatBuffer();
        this.vertexBuffer = new int[size];
        this.useVbo = USE_VBO && GLContext.getCapabilities().GL_ARB_vertex_buffer_object;
        if (this.useVbo) {
            this.vboBuffer = MemoryTracker.createIntBuffer(this.vboCount);
            ARBVertexBufferObject.glGenBuffersARB(this.vboBuffer);
        }
    }

    public void end() {
        if (!this.tesselating) {
            throw new IllegalStateException("Not tesselating!");
        } else {
            this.tesselating = false;
            if (this.vertexCount > 0) {
                ((Buffer) this.intBuffer).clear();
                this.intBuffer.put(this.vertexBuffer, 0, this.index);
                ((Buffer) this.byteBuffer).position(0);
                ((Buffer) this.byteBuffer).limit(this.index * 4);
                if (this.useVbo) {
                    this.vbo = (this.vbo + 1) % this.vboCount;
                    ARBVertexBufferObject.glBindBufferARB(34962, this.vboBuffer.get(this.vbo));
                    ARBVertexBufferObject.glBufferDataARB(34962, this.byteBuffer, 35040);
                }

                if (this.textured) {
                    if (this.useVbo) {
                        GL11.glTexCoordPointer(2, 5126, 32, 12L);
                    } else {
                        ((Buffer) this.floatBuffer).position(3);
                        GL11.glTexCoordPointer(2, 32, this.floatBuffer);
                    }

                    GL11.glEnableClientState(32888);
                }

                if (this.colored) {
                    if (this.useVbo) {
                        GL11.glColorPointer(4, 5121, 32, 20L);
                    } else {
                        ((Buffer) this.byteBuffer).position(20);
                        GL11.glColorPointer(4, true, 32, this.byteBuffer);
                    }

                    GL11.glEnableClientState(32886);
                }

                if (this.hasNormals) {
                    if (this.useVbo) {
                        GL11.glNormalPointer(5120, 32, 24L);
                    } else {
                        ((Buffer) this.byteBuffer).position(24);
                        GL11.glNormalPointer(32, this.byteBuffer);
                    }

                    GL11.glEnableClientState(32885);
                }

                if (this.useVbo) {
                    GL11.glVertexPointer(3, 5126, 32, 0L);
                } else {
                    ((Buffer) this.floatBuffer).position(0);
                    GL11.glVertexPointer(3, 32, this.floatBuffer);
                }

                GL11.glEnableClientState(32884);
                if (this.drawMode == 7 && TRIANGLE_MODE) {
                    GL11.glDrawArrays(4, 0, this.vertexCount);
                } else {
                    GL11.glDrawArrays(this.drawMode, 0, this.vertexCount);
                }

                GL11.glDisableClientState(32884);
                if (this.textured) {
                    GL11.glDisableClientState(32888);
                }

                if (this.colored) {
                    GL11.glDisableClientState(32886);
                }

                if (this.hasNormals) {
                    GL11.glDisableClientState(32885);
                }
            }

            this.clear();
        }
    }

    private void clear() {
        this.vertexCount = 0;
        ((Buffer) this.byteBuffer).clear();
        this.index = 0;
        this.nextVertexCount = 0;
    }

    public void begin() {
        this.begin(7);
    }

    public void begin(int drawMode) {
        if (this.tesselating) {
            throw new IllegalStateException("Already tesselating!");
        } else {
            this.tesselating = true;
            this.clear();
            this.drawMode = drawMode;
            this.hasNormals = false;
            this.colored = false;
            this.textured = false;
            this.uncolored = false;
        }
    }

    public void texture(double u, double v) {
        this.textured = true;
        this.u = u;
        this.v = v;
    }

    public void color(float r, float g, float b) {
        this.color((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F));
    }

    public void color(float r, float g, float b, float a) {
        this.color((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
    }

    public void color(int r, int g, int b) {
        this.color(r, g, b, 255);
    }

    public void color(int r, int g, int b, int a) {
        if (!this.uncolored) {
            if (r > 255) {
                r = 255;
            }

            if (g > 255) {
                g = 255;
            }

            if (b > 255) {
                b = 255;
            }

            if (a > 255) {
                a = 255;
            }

            if (r < 0) {
                r = 0;
            }

            if (g < 0) {
                g = 0;
            }

            if (b < 0) {
                b = 0;
            }

            if (a < 0) {
                a = 0;
            }

            this.colored = true;
            this.color = a << 24 | b << 16 | g << 8 | r;
        }
    }

    public void vertex(double x, double y, double z, double u, double v) {
        this.texture(u, v);
        this.vertex(x, y, z);
    }

    public void vertex(double x, double y, double z) {
        this.nextVertexCount++;
        if (this.drawMode == 7 && TRIANGLE_MODE && this.nextVertexCount % 4 == 0) {
            for (int var7 = 0; var7 < 2; var7++) {
                int var8 = 8 * (3 - var7);
                if (this.textured) {
                    this.vertexBuffer[this.index + 3] = this.vertexBuffer[this.index - var8 + 3];
                    this.vertexBuffer[this.index + 4] = this.vertexBuffer[this.index - var8 + 4];
                }

                if (this.colored) {
                    this.vertexBuffer[this.index + 5] = this.vertexBuffer[this.index - var8 + 5];
                }

                this.vertexBuffer[this.index + 0] = this.vertexBuffer[this.index - var8 + 0];
                this.vertexBuffer[this.index + 1] = this.vertexBuffer[this.index - var8 + 1];
                this.vertexBuffer[this.index + 2] = this.vertexBuffer[this.index - var8 + 2];
                this.vertexCount++;
                this.index += 8;
            }
        }

        if (this.textured) {
            this.vertexBuffer[this.index + 3] = Float.floatToRawIntBits((float) this.u);
            this.vertexBuffer[this.index + 4] = Float.floatToRawIntBits((float) this.v);
        }

        if (this.colored) {
            this.vertexBuffer[this.index + 5] = this.color;
        }

        if (this.hasNormals) {
            this.vertexBuffer[this.index + 6] = this.normals;
        }

        this.vertexBuffer[this.index + 0] = Float.floatToRawIntBits((float) (x + this.offsetX));
        this.vertexBuffer[this.index + 1] = Float.floatToRawIntBits((float) (y + this.offsetY));
        this.vertexBuffer[this.index + 2] = Float.floatToRawIntBits((float) (z + this.offsetZ));
        this.index += 8;
        this.vertexCount++;
        if (this.vertexCount % 4 == 0 && this.index >= this.size - 32) {
            this.end();
            this.tesselating = true;
        }
    }

    public void color(int rgb) {
        int var2 = rgb >> 16 & 0xFF;
        int var3 = rgb >> 8 & 0xFF;
        int var4 = rgb & 0xFF;
        this.color(var2, var3, var4);
    }

    public void uncolored() {
        this.uncolored = true;
    }

    public void normal(float x, float y, float z) {
        if (!this.tesselating) {
            System.out.println("But..");
        }

        this.hasNormals = true;
        byte var4 = (byte) (x * 128.0F);
        byte var5 = (byte) (y * 127.0F);
        byte var6 = (byte) (z * 127.0F);
        this.normals = var4 | var5 << 8 | var6 << 16;
    }

    public void offset(double offsetX, double offsetY, double offsetZ) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
    }

    public void addOffset(float offsetX, float offsetY, float offsetZ) {
        this.offsetX += offsetX;
        this.offsetY += offsetY;
        this.offsetZ += offsetZ;
    }
}
