package net.minecraft.client.render.platform;

import org.lwjgl.opengl.GL11;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

public class MemoryTracker {
    private static List LIST_RANGES = new ArrayList();
    private static List LISTS = new ArrayList();

    public static synchronized int getLists(int s) {
        int var1 = GL11.glGenLists(s);
        LIST_RANGES.add(var1);
        LIST_RANGES.add(s);
        return var1;
    }

    public static synchronized void genTextures(IntBuffer lists) {
        GL11.glGenTextures(lists);

        for (int var1 = lists.position(); var1 < lists.limit(); var1++) {
            LISTS.add(lists.get(var1));
        }
    }

    public static synchronized void releaseLists() {
        for (byte var0 = 0; var0 < LIST_RANGES.size(); var0 += 2) {
            GL11.glDeleteLists(
                    (Integer) LIST_RANGES.get(var0), (Integer) LIST_RANGES.get(var0 + 1));
        }

        IntBuffer var2 = createIntBuffer(LISTS.size());
        ((Buffer) var2).flip();
        GL11.glDeleteTextures(var2);

        for (int var1 = 0; var1 < LISTS.size(); var1++) {
            var2.put((Integer) LISTS.get(var1));
        }

        ((Buffer) var2).flip();
        GL11.glDeleteTextures(var2);
        LIST_RANGES.clear();
        LISTS.clear();
    }

    public static synchronized ByteBuffer createByteBuffer(int capacity) {
        return ByteBuffer.allocateDirect(capacity).order(ByteOrder.nativeOrder());
    }

    public static IntBuffer createIntBuffer(int capacity) {
        return createByteBuffer(capacity << 2).asIntBuffer();
    }

    public static FloatBuffer createFloatBuffer(int capacity) {
        return createByteBuffer(capacity << 2).asFloatBuffer();
    }
}
