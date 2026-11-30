package net.minecraft.client;

import net.minecraft.client.render.platform.MemoryTracker;

import org.lwjgl.LWJGLException;
import org.lwjgl.input.Cursor;

import java.awt.Component;
import java.nio.Buffer;
import java.nio.IntBuffer;

public class Mouse {
    private Component component;
    private Cursor cursor;
    public int x;
    public int y;
    private int f_87086150 = 10;

    public Mouse(Component component) {
        this.component = component;
        IntBuffer var2 = MemoryTracker.createIntBuffer(1);
        var2.put(0);
        ((Buffer) var2).flip();
        IntBuffer var3 = MemoryTracker.createIntBuffer(1024);

        try {
            this.cursor = new Cursor(32, 32, 16, 16, 1, var3, var2);
        } catch (LWJGLException var5) {
            var5.printStackTrace();
        }
    }

    public void lock() {
        org.lwjgl.input.Mouse.setGrabbed(true);
        this.x = 0;
        this.y = 0;
    }

    public void unlock() {
        org.lwjgl.input.Mouse.setCursorPosition(
                this.component.getWidth() / 2, this.component.getHeight() / 2);
        org.lwjgl.input.Mouse.setGrabbed(false);
    }

    public void tick() {
        this.x = org.lwjgl.input.Mouse.getDX();
        this.y = org.lwjgl.input.Mouse.getDY();
    }
}
