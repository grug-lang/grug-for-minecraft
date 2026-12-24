package net.grug.minecraft.core;

import java.util.function.Function;

/**
 * Which skin chests are drawn with. From 24 to 26 December the game draws them as gifts, so a
 * capture with a chest in it would miss its golden on those days (#3190).
 *
 * <p>A test run draws them ordinary ({@link #christmas}). A CI process is told it is Christmas on
 * every day of the year ({@link #pretendsChristmas}), by a hook of the loader's that is separate
 * from the override, so a loader that loses the override fails its chest goldens at once.
 */
public final class GrugChestSkin {

    private GrugChestSkin() {}

    /**
     * Whether the loader sets the renderer's own date answer to Christmas.
     *
     * @param env the process environment, read for {@code GRUG_CI}
     */
    public static boolean pretendsChristmas(Function<String, String> env) {
        return "true".equals(env.apply("GRUG_CI"));
    }

    /**
     * Whether to draw chests as gifts.
     *
     * @param rendererSaysChristmas the renderer's own date answer
     * @param runActive whether a test run owns the client
     */
    public static boolean christmas(boolean rendererSaysChristmas, boolean runActive) {
        return rendererSaysChristmas && !runActive;
    }
}
