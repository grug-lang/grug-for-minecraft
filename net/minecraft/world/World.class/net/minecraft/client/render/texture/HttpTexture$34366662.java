package net.minecraft.client.render.texture;

import java.net.HttpURLConnection;
import java.net.URL;

import javax.imageio.ImageIO;

class HttpTexture$34366662 extends Thread {
    HttpTexture$34366662(
            HttpTexture httpTexture, String string, HttpImageProcessor httpImageProcessor) {
        this.f_67917914 = httpTexture;
        this.f_17044395 = string;
        this.f_54623519 = httpImageProcessor;
    }

    @Override
    public void run() {
        HttpURLConnection var1 = null;

        try {
            URL var2 = new URL(this.f_17044395);
            var1 = (HttpURLConnection) var2.openConnection();
            var1.setDoInput(true);
            var1.setDoOutput(false);
            var1.connect();
            if (var1.getResponseCode() != 404) {
                if (this.f_54623519 == null) {
                    this.f_67917914.image = ImageIO.read(var1.getInputStream());
                } else {
                    this.f_67917914.image =
                            this.f_54623519.process(ImageIO.read(var1.getInputStream()));
                }

                return;
            }
        } catch (Exception var6) {
            var6.printStackTrace();
            return;
        } finally {
            var1.disconnect();
        }
    }
}
