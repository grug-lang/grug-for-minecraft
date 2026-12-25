package net.grug.minecraft.grug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * One sprite's playback, for the loaders whose game reads no animation for a grug texture: Alpha
 * and Beta on Ornithe (#3064) and 1.2.5 (#3224).
 *
 * <p>A texture is animated the way a resource pack declares it, in a {@code .png.mcmeta} beside it,
 * because the loaders that stitch a real atlas already read that file: {@code
 * {"animation":{"frametime":2,"frames":[0,1,{"index":2,"time":5}]}}}. The frames are squares as
 * wide as the image, stacked from the top, {@code frametime} is in ticks and defaults to 1, and
 * {@code frames} defaults to every frame in order. A texture without the file is not animated and
 * shows its top square. A declaration this class cannot play, {@code interpolate}, {@code width}
 * and {@code height} included, is a mod defect, and the texture then shows its top square.
 */
public final class GrugSpriteAnimation {

    private final BufferedImage sprite;

    /** The image frame each step shows, and the tick of the cycle at which the step ends. */
    private final int[] frames;

    private final long[] ends;
    private long ticks;
    private int shown;

    private GrugSpriteAnimation(BufferedImage sprite, int[] frames, long[] ends) {
        this.sprite = sprite;
        this.frames = frames;
        this.ends = ends;
        this.shown = frames[0];
    }

    /**
     * The playback of a sprite, which begins on its first shown frame.
     *
     * @param mcmeta the texture's {@code .png.mcmeta}, or null when it ships none; this reads it
     *     and leaves it open
     * @param name the texture, for a defect report
     */
    public static GrugSpriteAnimation of(BufferedImage sprite, InputStream mcmeta, String name) {
        GrugSpriteAnimation animation = mcmeta == null ? null : parse(sprite, mcmeta, name);
        if (animation != null) return animation;
        return new GrugSpriteAnimation(sprite, new int[] {0}, new long[] {1});
    }

    /** Whether a later tick can change the frame. */
    public boolean isAnimated() {
        return frames.length > 1;
    }

    /** The frame that shows now. */
    public BufferedImage image() {
        int side = sprite.getWidth();
        return sprite.getSubimage(0, shown * side, side, Math.min(side, sprite.getHeight()));
    }

    /**
     * Advances one game tick.
     *
     * @param held whether the sprite stays on its first frame, which {@link GrugSheetAnimator#held}
     *     decides
     * @return whether {@link #image} changed
     */
    public boolean tick(boolean held) {
        // Back to the start, not paused: a run that begins mid-cycle captures the first frame too.
        ticks = held ? 0 : ticks + 1;
        long inCycle = ticks % ends[ends.length - 1];
        int step = 0;
        while (inCycle >= ends[step]) step++;
        if (frames[step] == shown) return false;
        shown = frames[step];
        return true;
    }

    /** The declared animation, or null when the file declares none or declares a broken one. */
    private static GrugSpriteAnimation parse(
            BufferedImage sprite, InputStream mcmeta, String name) {
        try {
            Reader reader = new InputStreamReader(mcmeta, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonElement element = root.get("animation");
            if (element == null) return null;
            JsonObject animation = element.getAsJsonObject();
            for (String unsupported : new String[] {"width", "height"}) {
                if (animation.has(unsupported)) {
                    throw new IllegalArgumentException("'" + unsupported + "' is not supported");
                }
            }
            JsonElement interpolate = animation.get("interpolate");
            if (interpolate != null && flag(interpolate, "interpolate")) {
                throw new IllegalArgumentException("'interpolate' is not supported");
            }
            int side = sprite.getWidth();
            if (sprite.getHeight() % side != 0) {
                throw new IllegalArgumentException(
                        "the image's height is not a multiple of its width");
            }
            int count = sprite.getHeight() / side;
            int frametime = positive(animation.get("frametime"), 1);

            List<int[]> steps = new ArrayList<>();
            if (animation.has("frames")) {
                for (JsonElement step : animation.get("frames").getAsJsonArray()) {
                    if (step.isJsonObject()) {
                        JsonObject object = step.getAsJsonObject();
                        steps.add(
                                new int[] {
                                    whole(object.get("index")),
                                    positive(object.get("time"), frametime)
                                });
                    } else {
                        steps.add(new int[] {whole(step), frametime});
                    }
                }
            } else {
                for (int frame = 0; frame < count; frame++) {
                    steps.add(new int[] {frame, frametime});
                }
            }
            if (steps.isEmpty()) {
                throw new IllegalArgumentException("'frames' is empty");
            }

            int[] frames = new int[steps.size()];
            long[] ends = new long[steps.size()];
            long end = 0;
            for (int i = 0; i < frames.length; i++) {
                frames[i] = steps.get(i)[0];
                if (frames[i] < 0 || frames[i] >= count) {
                    throw new IllegalArgumentException(
                            "frame " + frames[i] + " is outside the image's " + count);
                }
                end += steps.get(i)[1];
                ends[i] = end;
            }
            return new GrugSpriteAnimation(sprite, frames, ends);
        } catch (RuntimeException e) {
            // Gson answers a value of the wrong kind with one of several runtime exceptions.
            GrugModTreeDefect.report(
                    "The animation of " + name + " cannot be played: " + e.getMessage());
            return null;
        }
    }

    /** Gson reads a number or most strings as false, so only a JSON boolean is taken. */
    private static boolean flag(JsonElement element, String key) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException("'" + key + "' is not a boolean");
        }
        return element.getAsBoolean();
    }

    private static int whole(JsonElement element) {
        if (element == null) {
            throw new IllegalArgumentException("a frame has no 'index'");
        }
        return element.getAsBigDecimal().intValueExact();
    }

    private static int positive(JsonElement element, int fallback) {
        if (element == null) return fallback;
        int value = element.getAsBigDecimal().intValueExact();
        if (value <= 0) {
            throw new IllegalArgumentException("a frame time must be above 0");
        }
        return value;
    }
}
