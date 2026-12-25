package net.grug.minecraft.grug;

import java.util.HashMap;
import java.util.Map;

/**
 * What the running test has sent to the players, so a test can ask for it (#2439): the sounds
 * {@code Level.play_sound} played and the lines {@code Player.send_message} sent.
 */
public final class GrugHeard {
    private static final Map<String, Integer> SOUNDS = new HashMap<>();

    private static final Map<String, Integer> CHAT = new HashMap<>();

    private GrugHeard() {}

    static synchronized void sound(String name) {
        SOUNDS.merge(name, 1, Integer::sum);
    }

    static synchronized void chat(String line) {
        CHAT.merge(line, 1, Integer::sum);
    }

    static synchronized int sounds(String name) {
        return SOUNDS.getOrDefault(name, 0);
    }

    static synchronized int chats(String line) {
        return CHAT.getOrDefault(line, 0);
    }

    /** Forgets everything, as a test starts. */
    public static synchronized void clear() {
        SOUNDS.clear();
        CHAT.clear();
    }
}
