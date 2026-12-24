package net.grug.minecraft.core;

import java.util.function.Function;

/**
 * Which skin chests are drawn with. From 24 to 26 December the game draws them as gifts, so a
 * capture with a chest in it would miss its golden on those days (#3190).
 *
 * <p>A test run draws them ordinary. A CI process acts as if it were Christmas on every day of the
 * year, so that a loader which loses the override fails its chest goldens at once, not in December.
 */
public final class GrugChestSkin {

    private GrugChestSkin() {}

    /**
     * Whether to draw chests as gifts.
     *
     * @param gameSaysChristmas the renderer's own answer from the date
     * @param env the process environment, read for {@code GRUG_CI}
     * @param runActive whether a test run owns the client
     */
    public static boolean christmas(
            boolean gameSaysChristmas, Function<String, String> env, boolean runActive) {
        boolean christmas = gameSaysChristmas || "true".equals(env.apply("GRUG_CI"));
        return christmas && !runActive;
    }
}
