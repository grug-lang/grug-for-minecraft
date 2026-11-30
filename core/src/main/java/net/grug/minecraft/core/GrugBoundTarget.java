package net.grug.minecraft.core;

/**
 * The render target and viewport a pass found bound, and the restore that puts both back.
 *
 * <p>A draw that goes through a render type can bind a target of its own. On 1.20.6 with the
 * Fabulous preset, {@code RenderType.lines()}'s output shard binds the item entity target while its
 * buffer is flushed and binds the main target once it is done, so a pass that draws lines over the
 * world leaves the main target bound, whatever it found. The game keeps drawing into the target it
 * bound itself after such a pass: with Fabulous, {@code LevelRenderer} binds the weather target
 * before the rain and snow, dispatches the {@code AFTER_WEATHER} stage the port's world overlay
 * draws at, draws the world border, and only then composites the weather target, so a pass that
 * leaves the main target bound puts the border in the main target and composites the weather target
 * without it (#1894).
 *
 * <p>The loader saves the target and the viewport around its draws and restores them after, which
 * are the two calls this class makes. The reference draws its own vertex buffer with {@code
 * RenderSystem} state and binds no target, so putting back the target the pass found is what makes
 * the port's draw equivalent to it. On the other presets the restore is a no-op in effect, because
 * those output shards do nothing while shader transparency is off, and a pass that never moved the
 * target puts back the target that is still bound.
 *
 * <p>{@link Gl} is the seam: a loader implements it against its own GL API, and a test implements
 * it with a recording fake, so the save and the restore are measured from core's JUnit tests rather
 * than left to a Fabulous frame that no CI run draws.
 */
public final class GrugBoundTarget {

    /**
     * The GL side the save and restore drive.
     *
     * <p>The target is read and written as GL's own framebuffer binding rather than as one of the
     * game's {@code RenderTarget} objects, because a render type binds through the game's state
     * manager without telling the pass which target it chose, and the target bound around the pass
     * can be any of them.
     */
    public interface Gl {
        /** The id of the framebuffer bound to {@code GL_FRAMEBUFFER} now. */
        int boundFramebuffer();

        /** The four {@code GL_VIEWPORT} values, x, y, width and height, as they are now. */
        int[] viewport();

        /** Binds the framebuffer with this id to {@code GL_FRAMEBUFFER}. */
        void bindFramebuffer(int framebuffer);

        /** Sets the viewport to these four values, x, y, width and height. */
        void setViewport(int x, int y, int width, int height);
    }

    private final Gl gl;
    private final int framebuffer;
    private final int[] viewport;

    private GrugBoundTarget(Gl gl) {
        this.gl = gl;
        this.framebuffer = gl.boundFramebuffer();
        this.viewport = gl.viewport();
    }

    /**
     * Saves the framebuffer bound now and the viewport as it is now.
     *
     * <p>The viewport is saved beside the binding because a {@code bindWrite(true)} sets it, and a
     * pass may reach one through a draw the loader did not place. The save happens before the first
     * draw, so the values are the ones the pass found rather than the ones a draw left.
     */
    public static GrugBoundTarget save(Gl gl) {
        return new GrugBoundTarget(gl);
    }

    /**
     * Puts back the framebuffer and viewport {@link #save} found, so whatever draws into the target
     * after the pass draws into the one that was bound before it.
     */
    public void restore() {
        gl.bindFramebuffer(framebuffer);
        gl.setViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }
}
