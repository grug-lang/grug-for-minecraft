package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Measures the lazily built recipe book: an empty answer without a key, one build per key, and a
 * rebuild when the key changes (#867).
 */
class GrugRecipeBookCacheTest {

    private static GrugRecipeBook book() {
        return GrugRecipeBook.of(new ArrayList<>());
    }

    @Test
    void aNullKeyAnswersAnEmptyBookAndNeverBuilds() {
        GrugRecipeBookCache cache = new GrugRecipeBookCache();
        AtomicInteger builds = new AtomicInteger();

        GrugRecipeBook answer =
                cache.get(
                        null,
                        () -> {
                            builds.incrementAndGet();
                            return book();
                        });

        assertTrue(answer.categories().isEmpty());
        assertEquals(0, builds.get());
    }

    @Test
    void aBookIsBuiltOncePerKeyAndRebuiltWhenTheKeyChanges() {
        GrugRecipeBookCache cache = new GrugRecipeBookCache();
        AtomicInteger builds = new AtomicInteger();
        GrugRecipeBook built = book();
        GrugRecipeBook rebuilt = book();
        Object first = new Object();
        Object second = new Object();

        assertSame(
                built,
                cache.get(
                        first,
                        () -> {
                            builds.incrementAndGet();
                            return built;
                        }));
        assertSame(
                built,
                cache.get(
                        first,
                        () -> {
                            builds.incrementAndGet();
                            return rebuilt;
                        }));
        assertSame(
                rebuilt,
                cache.get(
                        second,
                        () -> {
                            builds.incrementAndGet();
                            return rebuilt;
                        }));

        assertEquals(2, builds.get());
    }
}
