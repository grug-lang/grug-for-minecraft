package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.junit.jupiter.api.Test;

import java.lang.ref.Reference;
import java.lang.reflect.Field;
import java.util.Map;

/** Covers {@link WeakGrugValueMap}'s storage and explicit clearing. */
class WeakGrugValueMapTest {

    @Test
    void getReturnsWhatWasPut() {
        WeakGrugValueMap map = new WeakGrugValueMap();
        GrugObject value = new GrugObject(GrugEntityType.Item, "diamond");
        map.put(1L, value);
        assertSame(value, map.get(1L));
    }

    @Test
    void getReturnsNullForAMissingId() {
        assertNull(new WeakGrugValueMap().get(1L));
    }

    @Test
    void sizeCountsStoredValues() {
        WeakGrugValueMap map = new WeakGrugValueMap();
        assertEquals(0, map.size());
        map.put(1L, new GrugObject(GrugEntityType.Item, "a"));
        map.put(2L, new GrugObject(GrugEntityType.Item, "b"));
        assertEquals(2, map.size());
    }

    @Test
    void putReplacesTheValueForAnExistingId() {
        WeakGrugValueMap map = new WeakGrugValueMap();
        map.put(1L, new GrugObject(GrugEntityType.Item, "a"));
        GrugObject replacement = new GrugObject(GrugEntityType.Item, "b");
        map.put(1L, replacement);
        assertEquals(1, map.size());
        assertSame(replacement, map.get(1L));
    }

    @Test
    void clearDropsEverything() {
        WeakGrugValueMap map = new WeakGrugValueMap();
        map.put(1L, new GrugObject(GrugEntityType.Item, "a"));
        map.clear();
        assertEquals(0, map.size());
        assertNull(map.get(1L));
    }

    @Test
    void cleanupDropsCollectedValues() throws InterruptedException {
        WeakGrugValueMap map = new WeakGrugValueMap();
        map.put(1L, new GrugObject(GrugEntityType.Item, "collect-me"));
        // The only strong reference is inside the map, so a collection makes the entry cleanable.
        for (int attempt = 0; attempt < 50 && map.size() != 0; attempt++) {
            System.gc();
            Thread.sleep(10);
            map.size();
        }
        assertEquals(0, map.size());
    }

    @Test
    void cleanupKeepsAValuePutAfterTheReferenceItReplacedWasQueued() throws Exception {
        WeakGrugValueMap map = new WeakGrugValueMap();
        map.put(1L, new GrugObject(GrugEntityType.Item, "replaced"));
        Reference<?> replaced = entryFor(map, 1L);

        GrugObject replacement = new GrugObject(GrugEntityType.Item, "replacement");
        map.put(1L, replacement);

        // A collection that discovered the old entry before the replacement clears and enqueues
        // it afterwards, so the queue holds a reference the map no longer maps to. A cleanup that
        // removed the id outright would drop the replacement while it is still alive and rooted,
        // and the id would stop resolving. A capture re-payloads its id on every call, which is
        // how that loss reaches a script. See #93.
        replaced.clear();
        replaced.enqueue();

        assertSame(replacement, map.get(1L));
    }

    private static Reference<?> entryFor(WeakGrugValueMap map, long id) throws Exception {
        Field field = WeakGrugValueMap.class.getDeclaredField("map");
        field.setAccessible(true);
        return (Reference<?>) ((Map<?, ?>) field.get(map)).get(id);
    }
}
