package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;

import javax.imageio.ImageIO;

class GrugMissingTextureTest {
    @Test
    void isTheCheckerboardOfTheGamesOwnMissingTexture() {
        BufferedImage image = GrugMissingTexture.image();
        assertEquals(16, image.getWidth());
        assertEquals(16, image.getHeight());
        assertEquals(0xFF000000, image.getRGB(0, 0));
        assertEquals(0xFFF800F8, image.getRGB(15, 0));
        assertEquals(0xFFF800F8, image.getRGB(0, 15));
        assertEquals(0xFF000000, image.getRGB(15, 15));
    }

    @Test
    void readsBackFromItsPng() throws IOException {
        BufferedImage read = ImageIO.read(GrugMissingTexture.png());
        assertEquals(16, read.getWidth());
        assertEquals(0xFFF800F8, read.getRGB(15, 0));
    }
}
