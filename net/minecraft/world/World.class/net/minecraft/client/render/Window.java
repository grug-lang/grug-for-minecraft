package net.minecraft.client.render;

public class Window {
    private int width;
    private int height;
    public int scale;

    public Window(int width, int height) {
        this.width = width;
        this.height = height;
        this.scale = 1;

        while (this.width / (this.scale + 1) >= 320 && this.height / (this.scale + 1) >= 240) {
            this.scale++;
        }

        this.width = this.width / this.scale;
        this.height = this.height / this.scale;
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }
}
