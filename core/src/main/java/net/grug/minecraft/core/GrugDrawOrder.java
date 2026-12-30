package net.grug.minecraft.core;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The order a test run draws block entities in. The games before 1.8 append the block entities of a
 * rebuilt section to one global draw list in the order of a set keyed by identity hashes, so which
 * of two faces in one plane is drawn last, and therefore seen, differs from one game to the next
 * (#3321). A run orders the list by position instead.
 */
public final class GrugDrawOrder {
    private GrugDrawOrder() {}

    /** Sorts {@code entries} in place by x, then y, then z. */
    public static <T> void sortByPosition(
            List<T> entries,
            ToIntFunction<? super T> x,
            ToIntFunction<? super T> y,
            ToIntFunction<? super T> z) {
        Comparator<T> byX = Comparator.comparingInt(x);
        Collections.sort(entries, byX.thenComparingInt(y).thenComparingInt(z));
    }
}
