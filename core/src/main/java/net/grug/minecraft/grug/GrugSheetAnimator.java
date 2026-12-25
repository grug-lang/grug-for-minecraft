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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Plays the animated sprites of one kind of grug sheet, which Alpha and Beta have no animation of
 * their own for (#3064).
 *
 * <p>A texture is animated the way a resource pack declares it, in a {@code .png.mcmeta} beside it,
 * because the loaders that stitch a real atlas already read that file: {@code
 * {"animation":{"frametime":2,"frames":[0,1,{"index":2,"time":5}]}}}. The frames are squares as
 * wide as the image, stacked from the top, {@code frametime} is in ticks and defaults to 1, and
 * {@code frames} defaults to every frame in order. A texture without the file is not animated and
 * shows its top left tile. A declaration this class cannot play, {@code interpolate}, {@code width}
 * and {@code height} included, is a mod defect, and the texture then shows its top left tile.
 *
 * <p>A capture must not depend on the tick it lands on, so the first frame of the sequence is shown
 * while a CI or update-goldens run owns the client, and while any test run drives it: the R key
 * runs every test, captures included, in a normal build.
 */
public final class GrugSheetAnimator {

    /** One animated tile: where it is, what it is cut from and which frame each step shows. */
    private static final class Tile {
        private final int sheet;
        private final BufferedImage sprite;
        private final BufferedImage target;
        private final int x;
        private final int y;

        /** The image frame each step shows, and the tick of the cycle at which the step ends. */
        private final int[] frames;

        private final long[] ends;
        private int shown;

        private Tile(
                int sheet,
                BufferedImage sprite,
                BufferedImage target,
                int x,
                int y,
                int[] frames,
                long[] ends) {
            this.sheet = sheet;
            this.sprite = sprite;
            this.target = target;
            this.x = x;
            this.y = y;
            this.frames = frames;
            this.ends = ends;
        }

        private int frameAt(long tick) {
            long inCycle = tick % ends[ends.length - 1];
            int step = 0;
            while (inCycle >= ends[step]) step++;
            return frames[step];
        }

        private void draw(int frame) {
            int side = sprite.getWidth();
            BufferedImage cut =
                    sprite.getSubimage(0, frame * side, side, Math.min(side, sprite.getHeight()));
            GrugSheetTile.copy(cut, target, x, y);
            shown = frame;
        }
    }

    private final Map<Long, Tile> tiles = new HashMap<>();
    private long ticks;

    /**
     * Whether grug's animated sprites are held on their first frame.
     *
     * @param captureRun whether a CI or update-goldens run owns this client
     * @param localRun whether a test run is driving in this JVM
     * @param joinedRun whether this client is taking a server's test run
     */
    public static boolean held(boolean captureRun, boolean localRun, boolean joinedRun) {
        return captureRun || localRun || joinedRun;
    }

    /** Forgets every animation, for a resource reload that puts every sprite again. */
    public void clear() {
        tiles.clear();
        ticks = 0;
    }

    /**
     * Copies a sprite's first shown frame into its tile of {@code target}, and remembers it when it
     * is animated.
     *
     * @param sheet the number {@link #tick} answers when this tile changes
     * @param mcmeta the texture's {@code .png.mcmeta}, or null when it ships none; this reads it
     *     and leaves it open
     * @param name the texture, for a defect report
     */
    public void put(
            int sheet,
            BufferedImage sprite,
            InputStream mcmeta,
            BufferedImage target,
            int x,
            int y,
            String name) {
        Long key = ((long) sheet << 32) | (y << 16) | x;
        tiles.remove(key);
        Tile tile = mcmeta == null ? null : parse(sheet, sprite, mcmeta, target, x, y, name);
        if (tile == null) {
            GrugSheetTile.copy(sprite, target, x, y);
            return;
        }
        tile.draw(tile.frames[0]);
        tiles.put(key, tile);
    }

    /**
     * Advances one game tick and redraws the tiles whose frame changed.
     *
     * @param held whether the sprites stay on their first frame, which {@link #held} decides
     * @return the sheets that changed, which the caller uploads
     */
    public Set<Integer> tick(boolean held) {
        // Back to the start, not paused: a run that begins mid-cycle captures the first frame too.
        ticks = held ? 0 : ticks + 1;
        Set<Integer> changed = new TreeSet<>();
        for (Tile tile : tiles.values()) {
            int frame = tile.frameAt(ticks);
            if (frame == tile.shown) continue;
            tile.draw(frame);
            changed.add(tile.sheet);
        }
        return changed;
    }

    /** The tile's animation, or null when the file declares none or declares a broken one. */
    private static Tile parse(
            int sheet,
            BufferedImage sprite,
            InputStream mcmeta,
            BufferedImage target,
            int x,
            int y,
            String name) {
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
            return new Tile(sheet, sprite, target, x, y, frames, ends);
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
