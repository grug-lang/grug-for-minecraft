package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

class GrugPendingListTest {

    private final Set<String> pending = new HashSet<>();
    private final GrugPendingList<String> list = new GrugPendingList<>(pending::contains);

    private List<String> iterated() {
        List<String> seen = new ArrayList<>();
        for (Iterator<String> it = list.iterator(); it.hasNext(); ) {
            seen.add(it.next());
        }
        return seen;
    }

    @Test
    void aPendingElementIsKeptAndReturnedOnceItIsReady() {
        pending.add("b");
        list.add("a");
        list.add("b");
        list.add("c");
        assertEquals(Arrays.asList("a", "c"), iterated());
        assertEquals(3, list.size());

        pending.clear();
        assertEquals(Arrays.asList("a", "b", "c"), iterated());
    }

    @Test
    void removingDuringIterationKeepsThePendingElements() {
        pending.add("a");
        list.add("a");
        list.add("b");
        list.add("c");
        Iterator<String> it = list.iterator();
        assertEquals("b", it.next());
        it.remove();
        assertEquals("c", it.next());
        it.remove();
        assertFalse(it.hasNext());
        assertEquals(1, list.size());
        assertEquals("a", list.get(0));
    }

    @Test
    void theIteratorRefusesWhatAnIteratorRefuses() {
        pending.add("a");
        list.add("a");
        Iterator<String> it = list.iterator();
        assertThrows(IllegalStateException.class, it::remove);
        assertThrows(NoSuchElementException.class, it::next);
    }
}
