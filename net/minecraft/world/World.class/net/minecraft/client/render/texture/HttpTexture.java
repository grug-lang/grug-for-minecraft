package net.minecraft.client.render.texture;

import java.awt.image.BufferedImage;

public class HttpTexture {
    public BufferedImage image;
    public int count = 1;
    public int id = -1;
    public boolean uploaded = false;

    public HttpTexture(String url, HttpImageProcessor processor) {
        new HttpTexture$34366662(this, url, processor).start();
    }
}
