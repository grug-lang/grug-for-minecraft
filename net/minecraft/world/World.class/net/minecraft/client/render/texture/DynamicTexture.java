package net.minecraft.client.render.texture;

import org.lwjgl.opengl.GL11;

public class DynamicTexture {
    public byte[] pixels = new byte[1024];
    public int sprite;
    public boolean anaglyph = false;
    public int copyTo = 0;
    public int replicate = 1;
    public int atlas = 0;

    public DynamicTexture(int sprite) {
        this.sprite = sprite;
    }

    public void tick() {}

    public void bind(TextureManager textureManager) {
        if (this.atlas == 0) {
            GL11.glBindTexture(3553, textureManager.load("/terrain.png"));
        } else if (this.atlas == 1) {
            GL11.glBindTexture(3553, textureManager.load("/gui/items.png"));
        }
    }
}
