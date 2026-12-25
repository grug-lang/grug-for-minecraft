package net.grug.minecraft.grug;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Plays the animated sprites of one kind of grug sheet, which Alpha and Beta have no animation of
 * their own for (#3064). {@link GrugSpriteAnimation} says how a texture declares one.
 *
 * <p>A capture must not depend on the tick it lands on, so the first frame of the sequence is shown
 * while a CI or update-goldens run owns the client, and while any test run drives it: the R key
 * runs every test, captures included, in a normal build.
 */
public final class GrugSheetAnimator {

    /** One animated tile: where it is and what plays on it. */
    private static final class Tile {
        private final int sheet;
        private final GrugSpriteAnimation animation;
        private final BufferedImage target;
        private final int x;
        private final int y;

        private Tile(int sheet, GrugSpriteAnimation animation, BufferedImage target, int x, int y) {
            this.sheet = sheet;
            this.animation = animation;
            this.target = target;
            this.x = x;
            this.y = y;
        }

        private void draw() {
            GrugSheetTile.copy(animation.image(), target, x, y);
        }
    }

    private final Map<Long, Tile> tiles = new HashMap<>();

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
        GrugSpriteAnimation animation = GrugSpriteAnimation.of(sprite, mcmeta, name);
        Tile tile = new Tile(sheet, animation, target, x, y);
        tile.draw();
        if (animation.isAnimated()) tiles.put(key, tile);
    }

    /**
     * Advances one game tick and redraws the tiles whose frame changed.
     *
     * @param held whether the sprites stay on their first frame, which {@link #held} decides
     * @return the sheets that changed, which the caller uploads
     */
    public Set<Integer> tick(boolean held) {
        Set<Integer> changed = new TreeSet<>();
        for (Tile tile : tiles.values()) {
            if (!tile.animation.tick(held)) continue;
            tile.draw();
            changed.add(tile.sheet);
        }
        return changed;
    }
}
