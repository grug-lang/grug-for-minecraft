package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Covers the save and the restore in {@link GrugBoundTarget}. */
class GrugBoundTargetTest {

    /**
     * A GL fake that hands out the target and viewport the test set and records every call, so a
     * restore is checked against what the save read and in the order it makes its own calls.
     */
    private static final class FakeGl implements GrugBoundTarget.Gl {
        private int framebuffer;
        private int[] viewport;
        private final List<String> calls = new ArrayList<>();

        private FakeGl(int framebuffer, int... viewport) {
            this.framebuffer = framebuffer;
            this.viewport = viewport;
        }

        @Override
        public int boundFramebuffer() {
            calls.add("boundFramebuffer:" + framebuffer);
            return framebuffer;
        }

        @Override
        public int[] viewport() {
            calls.add("viewport:" + Arrays.toString(viewport));
            return viewport.clone();
        }

        @Override
        public void bindFramebuffer(int framebuffer) {
            calls.add("bindFramebuffer:" + framebuffer);
            this.framebuffer = framebuffer;
        }

        @Override
        public void setViewport(int x, int y, int width, int height) {
            calls.add("setViewport:" + x + "," + y + "," + width + "," + height);
            this.viewport = new int[] {x, y, width, height};
        }
    }

    @Test
    void aRestorePutsBackTheTargetThePassFoundAfterTheLineFlushLeftTheMainOne() {
        // The weather target and its viewport, which is what the Fabulous path has bound when
        // AFTER_WEATHER fires.
        FakeGl gl = new FakeGl(7, 0, 0, 854, 480);
        GrugBoundTarget saved = GrugBoundTarget.save(gl);

        // What RenderType.lines()'s output shard does: binds the item entity target while the
        // buffer is flushed, then the main target, which is 2 here.
        gl.bindFramebuffer(3);
        gl.bindFramebuffer(2);

        saved.restore();

        assertEquals(7, gl.framebuffer, "The weather target has to be bound again.");
        assertArrayEquals(new int[] {0, 0, 854, 480}, gl.viewport);
    }

    @Test
    void aViewportABindWriteChangedDuringThePassComesBackToo() {
        FakeGl gl = new FakeGl(7, 4, 8, 800, 600);
        GrugBoundTarget saved = GrugBoundTarget.save(gl);

        // What a bindWrite(true) during the pass would leave behind.
        gl.setViewport(0, 0, 854, 480);

        saved.restore();

        assertArrayEquals(new int[] {4, 8, 800, 600}, gl.viewport);
    }

    @Test
    void theSaveOnlyReadsAndTheRestoreWritesTheValuesItRead() {
        FakeGl gl = new FakeGl(7, 0, 0, 854, 480);

        GrugBoundTarget saved = GrugBoundTarget.save(gl);

        assertEquals(
                List.of("boundFramebuffer:7", "viewport:[0, 0, 854, 480]"),
                gl.calls,
                "The save has to read the state before any draw can change it.");

        gl.calls.clear();
        saved.restore();

        assertEquals(
                List.of("bindFramebuffer:7", "setViewport:0,0,854,480"),
                gl.calls,
                "The restore has to bind the saved target before setting the saved viewport.");
    }
}
