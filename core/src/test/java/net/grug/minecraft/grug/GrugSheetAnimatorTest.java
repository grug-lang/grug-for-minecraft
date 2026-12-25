package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

class GrugSheetAnimatorTest {

    private static final int[] COLORS = {0xFFFF0000, 0xFF00FF00, 0xFF0000FF};

    private final GrugSheetAnimator animator = new GrugSheetAnimator();
    private final BufferedImage sheet = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);

    @BeforeEach
    void forgetDefects() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    /** Three 16 by 16 frames, red, green and blue from the top. */
    private static BufferedImage stack(int height) {
        BufferedImage image = new BufferedImage(16, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < 16; x++) image.setRGB(x, y, COLORS[y / 16]);
        }
        return image;
    }

    private static InputStream json(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private void put(BufferedImage sprite, String mcmeta) {
        animator.put(2, sprite, mcmeta == null ? null : json(mcmeta), sheet, 16, 32, "test");
    }

    private int shown() {
        return sheet.getRGB(16, 32);
    }

    private int defects() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            return GrugErrors.runtimeErrorQueue.size();
        }
    }

    @Test
    void playsEveryFrameInOrderAndLoops() {
        put(stack(48), "{\"animation\":{}}");
        assertEquals(COLORS[0], shown());
        for (int expected : new int[] {1, 2, 0, 1}) {
            assertEquals(Collections.singleton(2), animator.tick(false));
            assertEquals(COLORS[expected], shown());
        }
    }

    @Test
    void followsTheDeclaredSequenceAndTimes() {
        put(
                stack(48),
                "{\"animation\":{\"frametime\":2,\"frames\":[2,{\"index\":0,\"time\":3},"
                        + "{\"index\":1}]}}");
        int[] expected = {2, 2, 0, 0, 0, 1, 1, 2};
        assertEquals(COLORS[expected[0]], shown());
        for (int tick = 1; tick < expected.length; tick++) {
            boolean changed = expected[tick] != expected[tick - 1];
            assertEquals(changed, !animator.tick(false).isEmpty(), "tick " + tick);
            assertEquals(COLORS[expected[tick]], shown(), "tick " + tick);
        }
    }

    @Test
    void aFrozenRunHoldsTheFirstDeclaredFrame() {
        put(stack(32), "{\"animation\":{\"frames\":[1,0],\"interpolate\":false}}");
        for (int tick = 0; tick < 5; tick++) assertTrue(animator.tick(true).isEmpty());
        assertEquals(COLORS[1], shown());
    }

    @Test
    void aRunThatBeginsMidCycleReturnsToTheFirstFrame() {
        put(stack(48), "{\"animation\":{}}");
        animator.tick(false);
        assertEquals(Collections.singleton(2), animator.tick(true));
        assertEquals(COLORS[0], shown());
        animator.tick(false);
        assertEquals(COLORS[1], shown());
    }

    @Test
    void anyKindOfRunHoldsTheSprites() {
        assertFalse(GrugSheetAnimator.held(false, false, false));
        assertTrue(GrugSheetAnimator.held(true, false, false));
        assertTrue(GrugSheetAnimator.held(false, true, false));
        assertTrue(GrugSheetAnimator.held(false, false, true));
    }

    @Test
    void aTextureWithoutAnAnimationShowsItsTopTile() {
        put(stack(32), null);
        put(stack(32), "{\"texture\":{}}");
        assertTrue(animator.tick(false).isEmpty());
        assertEquals(COLORS[0], shown());
        assertEquals(0, defects());
    }

    @Test
    void aLaterPutOrAClearForgetsTheAnimation() {
        put(stack(32), "{\"animation\":{}}");
        put(stack(32), null);
        assertTrue(animator.tick(false).isEmpty());
        put(stack(32), "{\"animation\":{}}");
        animator.clear();
        assertTrue(animator.tick(false).isEmpty());
    }

    @Test
    void reportsADeclarationItCannotPlayAndShowsTheTopTile() {
        String[] broken = {
            "",
            "[]",
            "{\"animation\":1}",
            "{\"animation\":{\"width\":16}}",
            "{\"animation\":{\"height\":16}}",
            "{\"animation\":{\"interpolate\":true}}",
            "{\"animation\":{\"interpolate\":1}}",
            "{\"animation\":{\"interpolate\":\"no\"}}",
            "{\"animation\":{\"interpolate\":\"false\"}}",
            "{\"animation\":{\"interpolate\":null}}",
            "{\"animation\":{\"interpolate\":[false]}}",
            "{\"animation\":{\"frametime\":0}}",
            "{\"animation\":{\"frametime\":1.5}}",
            "{\"animation\":{\"frames\":[]}}",
            "{\"animation\":{\"frames\":[3]}}",
            "{\"animation\":{\"frames\":[-1]}}",
            "{\"animation\":{\"frames\":[{\"time\":2}]}}",
        };
        for (String mcmeta : broken) {
            forgetDefects();
            put(stack(48), mcmeta);
            assertEquals(1, defects(), mcmeta);
            assertEquals(COLORS[0], shown(), mcmeta);
            assertTrue(animator.tick(false).isEmpty(), mcmeta);
        }
        forgetDefects();
        put(stack(40), "{\"animation\":{}}");
        assertEquals(1, defects());
        forgetDefects();
    }
}
