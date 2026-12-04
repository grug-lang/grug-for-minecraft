package net.grug.minecraft.grug;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The numbers a mod's world pass published for its own tests, which is how a test reads a value the
 * mod computes where only the world pass runs (#1957).
 *
 * <p>A value belongs to the mod that reported it, so one mod's test cannot read another's. The map
 * is cleared when a test starts, so a test reads only what its own passes reported while it ran:
 * without that, a value a previous test left would be indistinguishable from one this test's first
 * frame would have written.
 */
public final class GrugReportedNumbers {
    /** The reported values, by mod and then by name. */
    private static final Map<String, Map<String, Double>> NUMBERS = new ConcurrentHashMap<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugReportedNumbers() {}

    /** Records {@code value} under {@code name} for {@code mod}, replacing an earlier one. */
    static void report(String mod, String name, double value) {
        NUMBERS.computeIfAbsent(mod, unused -> new ConcurrentHashMap<>()).put(name, value);
    }

    /** The last value {@code mod} reported under {@code name}, or 0 when it reported none. */
    static double number(String mod, String name) {
        if (mod == null) return 0.0;
        Map<String, Double> numbers = NUMBERS.get(mod);
        if (numbers == null) return 0.0;
        Double value = numbers.get(name);
        return value == null ? 0.0 : value;
    }

    /** Forgets every value, which the runner does before a test's first tick. */
    public static void clear() {
        NUMBERS.clear();
    }
}
