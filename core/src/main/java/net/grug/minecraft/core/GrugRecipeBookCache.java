package net.grug.minecraft.core;

import java.util.ArrayList;
import java.util.function.Supplier;

/**
 * One loader's built recipe book, built once for a key and rebuilt when that key changes (#867).
 *
 * <p>A loader's adapter builds its {@link GrugRecipeBook} lazily, because building it reads the
 * game's recipe tables, which a world load replaces. Passing the loader's current world as the key
 * makes a world load rebuild it, and a missing world answer an empty book rather than reading a
 * table that is not there. Every arm is a unit test's, so a loader's adapter keeps only the read of
 * its own key.
 */
public final class GrugRecipeBookCache {

    private Object key;
    private GrugRecipeBook book;

    /**
     * The book for {@code key}, built now when nothing is cached or the key changed, and empty when
     * the key is null.
     */
    public GrugRecipeBook get(Object key, Supplier<GrugRecipeBook> build) {
        if (key == null) {
            return GrugRecipeBook.of(new ArrayList<>());
        }
        if (book == null || key != this.key) {
            book = build.get();
            this.key = key;
        }
        return book;
    }
}
