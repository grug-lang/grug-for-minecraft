package net.grug.minecraft.forge125.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Which cell a frame's box takes its lightmap from (#2080).
 *
 * <p>The reference's box is an {@code EntityBlock} drawn by the entity renderer, so its lightmap is
 * the one {@code Entity.getBrightnessForRender} asks for: the light of the box's own position
 * lifted by 0.66 of the box's height. The port draws the box from a tile entity renderer, whose
 * inherited lightmap is the block entity's own cell. The two agree for a box inside an open block
 * and differ once that block is opaque, which is what drew the pump's tube black.
 */
class GrugFrameRendererLightTest {

    @Test
    void aBoxHangingBelowAnOpaqueBlockTakesTheCellItHangsIn() {
        // The pump's tube: a 0.5-wide shaft from y 198.01 up to 199.99 under a pump at y 200.
        // 0.66 of its 1.98 height lands in the air cell at 199, not in the pump's own cell.
        assertEquals(199, GrugFrameRenderer.frameLightY(200, -1.99, 1.98));
    }

    @Test
    void aBoxInsideAnOpenBlockKeepsThatBlocksCell() {
        // A pipe arm at 0.25 to 0.75: 0.66 of its height still lands in the block's own cell.
        assertEquals(200, GrugFrameRenderer.frameLightY(200, 0.25, 0.5));
    }
}
