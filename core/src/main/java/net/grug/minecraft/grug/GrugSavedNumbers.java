package net.grug.minecraft.grug;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;

/**
 * The named numbers a grug block entity keeps in its saved data, which is how a machine's state
 * outlives its chunk being unloaded and loaded again.
 *
 * <p>A grug entity's member variables live in the script and start over whenever the entity is
 * created again, which a chunk reload does. These do not: each loader's grug block entity writes
 * them into its NBT when the game saves it and reads them back when the game loads it, and on a
 * version whose client keeps its own copy of the block entity, its update packet carries them too.
 *
 * <p>Keyed by the block entity itself, the same way {@link GrugSlotAccess} is, so one copy serves
 * every loader. Only a {@link Holder} has numbers, because only a grug block entity saves them: a
 * number set on a vanilla chest would be gone the moment its chunk was, and a value that silently
 * fails to persist is worse than an error saying it cannot.
 *
 * <p>Entries are held weakly, so a block entity that is broken and collected takes its numbers with
 * it. Every method synchronises, because on 1.20.6 the chunk meshing threads read them from a
 * render pass while the main thread writes them from an update packet.
 */
public final class GrugSavedNumbers {

    private static final Map<Object, Map<String, Double>> NUMBERS = new WeakHashMap<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugSavedNumbers() {}

    /**
     * A block entity that saves its numbers, which every loader's grug block entity is.
     *
     * <p>An interface rather than a registry of callbacks, because a callback stored as a value of
     * the weak map would hold its block entity strongly and the entry would never be collected.
     */
    public interface Holder {
        /**
         * Marks the block entity changed, so the game saves its chunk. A chunk the game thinks is
         * unchanged is not written, and the number with it.
         */
        void markSavedNumbersChanged();
    }

    /** Whether the block entity saves numbers, which only a grug block entity does. */
    public static boolean isHolder(Object blockEntity) {
        return blockEntity instanceof Holder;
    }

    /**
     * The number saved under {@code name}, or 0 when none has been: the same default a fresh NBT
     * tag answers, so a machine that has never run reads the state it starts in.
     */
    public static synchronized double get(Object blockEntity, String name) {
        Map<String, Double> numbers = NUMBERS.get(blockEntity);
        double answer = 0.0;
        if (numbers != null) {
            Double value = numbers.get(name);
            answer = value != null ? value : 0.0;
        }
        if (name.equals("refused_box")) {
            System.out.println(
                    "[GRUG CI] saved-diag get \""
                            + name
                            + "\" on "
                            + (blockEntity == null
                                    ? "null"
                                    : Integer.toHexString(System.identityHashCode(blockEntity)))
                            + " keys="
                            + (numbers == null ? "null" : numbers.keySet())
                            + " -> "
                            + answer);
        }
        return answer;
    }

    /**
     * Saves {@code value} under {@code name}.
     *
     * <p>Nothing is marked when the number saved under that name is already {@code value}, because
     * a script may save the same value every tick, and a machine's tick is not a change to the
     * saved data. The comparison is {@link Double#equals}, which is the equality of the numbers the
     * canonical text in {@link net.grug.minecraft.core.GrugSavedDataSync} writes with {@code
     * Double.toString}: {@code 0.0} and {@code -0.0} differ and every NaN equals every other. A
     * name that was never written reads back as 0, so saving 0 into it marks nothing and reads back
     * the same.
     *
     * @return false when the block entity is not a {@link Holder}, which the caller reports;
     *     nothing is saved then
     */
    public static boolean set(Object blockEntity, String name, double value) {
        if (!isHolder(blockEntity)) {
            return false;
        }
        boolean changed;
        synchronized (GrugSavedNumbers.class) {
            Map<String, Double> numbers = NUMBERS.get(blockEntity);
            if (numbers == null) {
                numbers = new HashMap<>();
                NUMBERS.put(blockEntity, numbers);
            }
            Double stored = numbers.get(name);
            changed = !(stored != null ? stored : Double.valueOf(0.0)).equals(value);
            numbers.put(name, value);
        }
        // Outside this class's monitor: the block entity marks itself changed by calling back
        // through GrugSavedDataSync.changed, which snapshots these numbers, and taking that monitor
        // while holding this one is the other half of a lock order the sender can invert.
        if (changed) {
            ((Holder) blockEntity).markSavedNumbersChanged();
        }
        if (name.equals("refused_box")) {
            System.out.println(
                    "[GRUG CI] saved-diag set \""
                            + name
                            + "\" = "
                            + value
                            + " on "
                            + Integer.toHexString(System.identityHashCode(blockEntity))
                            + " thread="
                            + Thread.currentThread().getName());
        }
        return true;
    }

    /**
     * A copy of every number the block entity has saved, sorted by name so the NBT a loader writes
     * from it is the same from one save to the next.
     */
    public static synchronized Map<String, Double> snapshot(Object blockEntity) {
        Map<String, Double> numbers = NUMBERS.get(blockEntity);
        if (numbers == null) {
            return Collections.emptyMap();
        }
        return new TreeMap<>(numbers);
    }

    /**
     * Replaces every number the block entity has with {@code numbers}, which is what loading its
     * NBT means: a name the saved data does not have is not kept from before the load.
     */
    public static synchronized void replace(Object blockEntity, Map<String, Double> numbers) {
        System.out.println(
                "[GRUG CI] saved-diag replace on "
                        + Integer.toHexString(System.identityHashCode(blockEntity))
                        + " keys="
                        + numbers.keySet());
        NUMBERS.put(blockEntity, new HashMap<>(numbers));
    }
}
