package net.grug.minecraft.bootstrap;

import net.grug.minecraft.grug.Grug;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * The error grug reports on a game the universal jar has no layer for (#493): the same kind of
 * error a mod installed on the wrong version reports, through its mod loader's own error path, so
 * the player learns at once that grug does not run there, what to do, and which games it runs on.
 *
 * <p>Its message puts what to do first, since some loaders show little of it: Forge 1.16.5 gives an
 * error one line of its screen, and Forge and NeoForge put this class's full name before the
 * message, which is why the name says what happened.
 */
public final class GrugUnsupportedGameException extends RuntimeException {
    /** The games the jar has a layer for, one per line, which universal_jar.py writes. */
    static final String LIST = "grug_supported_games.txt";

    GrugUnsupportedGameException(String message) {
        super(message);
    }

    /** The error for a game, as the loader that reports it can name it. */
    public static GrugUnsupportedGameException of(String game) {
        return of(game, GrugForgeLayers.JAR);
    }

    static GrugUnsupportedGameException of(String game, GrugForgeLayers.Resources jar) {
        return new GrugUnsupportedGameException(
                "grug does not run on "
                        + game
                        + ": remove it from the mods folder. It runs on: "
                        + String.join(", ", supported(jar))
                        + ".");
    }

    /**
     * Reports a game whose layer cannot be played yet as unsupported, so a player is not left with
     * a game that starts and holds nothing of grug. A boot-only CI run carries on, because loading
     * is what it proves (#3168).
     */
    public static void unlessBootOnly(String game, Function<String, String> env) {
        String bootOnly = env.apply("GRUG_CI_BOOT_ONLY");
        if (bootOnly == null || bootOnly.isEmpty()) {
            throw of(game);
        }
    }

    /**
     * {@link #unlessBootOnly}, but a CI run of a dedicated server carries on too, for a layer whose
     * server side runs tests while its client side cannot be played yet.
     */
    public static void unlessCiRun(String game, Function<String, String> env, boolean dedicated) {
        if (!dedicated || !"true".equals(env.apply("GRUG_CI"))) {
            unlessBootOnly(game, env);
        }
    }

    static List<String> supported(GrugForgeLayers.Resources jar) {
        try (InputStream in = jar.open(LIST)) {
            if (in == null) {
                throw Grug.fatal(LIST + " is missing from the grug jar");
            }
            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            List<String> games = new ArrayList<>();
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isEmpty()) {
                    games.add(line);
                }
            }
            return games;
        } catch (IOException e) {
            throw Grug.fatal("Failed to read " + LIST, e);
        }
    }
}
