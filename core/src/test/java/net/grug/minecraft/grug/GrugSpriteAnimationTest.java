package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

/** What a loader that scales a sprite into its own tile gets, at the sprite's own size (#3224). */
class GrugSpriteAnimationTest {

    @Test
    void aFrameOfALargeSpriteKeepsItsSize() {
        BufferedImage sprite = new BufferedImage(32, 64, BufferedImage.TYPE_INT_ARGB);
        sprite.setRGB(31, 63, 0xFF00FF00);
        GrugSpriteAnimation animation =
                GrugSpriteAnimation.of(
                        sprite,
                        new ByteArrayInputStream(
                                "{\"animation\":{}}".getBytes(StandardCharsets.UTF_8)),
                        "test");
        assertTrue(animation.isAnimated());
        assertTrue(animation.tick(false));
        assertEquals(32, animation.image().getHeight());
        assertEquals(0xFF00FF00, animation.image().getRGB(31, 31));
    }

    @Test
    void aTallSpriteWithoutADeclarationIsItsTopSquare() {
        GrugSpriteAnimation animation =
                GrugSpriteAnimation.of(
                        new BufferedImage(16, 32, BufferedImage.TYPE_INT_ARGB), null, "test");
        assertFalse(animation.isAnimated());
        assertFalse(animation.tick(false));
        assertEquals(16, animation.image().getHeight());
    }

    @Test
    void aWideSpriteIsShownWhole() {
        GrugSpriteAnimation animation =
                GrugSpriteAnimation.of(
                        new BufferedImage(32, 16, BufferedImage.TYPE_INT_ARGB), null, "test");
        assertEquals(32, animation.image().getWidth());
        assertEquals(16, animation.image().getHeight());
    }
}
