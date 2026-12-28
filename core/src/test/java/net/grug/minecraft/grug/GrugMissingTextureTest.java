package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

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
}
