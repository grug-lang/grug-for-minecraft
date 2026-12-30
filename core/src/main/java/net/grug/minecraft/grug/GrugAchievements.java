package net.grug.minecraft.grug;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * The mod achievements (#2894), held in memory: what a server root registered, and what each player
 * holds. No loader saves them with the world or draws them on the game's achievement page yet
 * (#2439).
 */
public final class GrugAchievements {
    private static final Map<String, String> PARENTS = new HashMap<>();

    private static final Set<String> HELD = new HashSet<>();

    private GrugAchievements() {}

    /** Declares {@code id}, returning false when the non-empty parent is not declared. */
    static boolean register(String id, String parent) {
        if (!parent.isEmpty() && !PARENTS.containsKey(parent)) return false;
        PARENTS.put(id, parent);
        return true;
    }

    static boolean isRegistered(String id) {
        return PARENTS.containsKey(id);
    }

    /** Gives the player the achievement, unless its parent is not held yet. */
    static void award(String player, String id) {
        String parent = PARENTS.get(id);
        if (parent.isEmpty() || has(player, parent)) HELD.add(player + " " + id);
    }

    static boolean has(String player, String id) {
        return HELD.contains(player + " " + id);
    }

    /** Takes every achievement from every player, as a fresh save does. */
    public static void clearHeld() {
        HELD.clear();
    }
}
