package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * The room check asks a loader about the same two names in every cell of the room, once per tick,
 * so a loader may resolve each name only once (#1956).
 *
 * <p>The cache is the part every loader shares; what a name resolves to is the game's answer and is
 * exercised in a game run. These tests pin that the shared part asks once, keeps the answer, and
 * keeps a name that resolves nowhere apart from one that does.
 */
class GrugBlockIdCacheTest {

    /** A resolver that counts how often it was asked, as the game's table scan is the cost. */
    private static final class Counter {
        final AtomicInteger calls = new AtomicInteger();

        int answer(String name, int id) {
            calls.incrementAndGet();
            return id;
        }
    }

    @Test
    void everyCellOfTheRoomAsksOncePerName() {
        GrugBlockIdCache cache = new GrugBlockIdCache();
        Counter stone = new Counter();
        int[] ids = new int[65_000];
        for (int cell = 0; cell < ids.length; cell++) {
            ids[cell] = cache.idOf("minecraft:stone", name -> stone.answer(name, 1));
        }

        assertEquals(
                1, stone.calls.get(), "a room of sixty-five thousand cells resolves stone once");
        for (int cell = 0; cell < ids.length; cell++) {
            assertEquals(1, ids[cell], "every cell answers the one id stone resolved to");
        }
    }

    @Test
    void eachNameKeepsItsOwnAnswer() {
        GrugBlockIdCache cache = new GrugBlockIdCache();
        Counter stone = new Counter();
        Counter torch = new Counter();

        assertEquals(1, cache.idOf("minecraft:stone", name -> stone.answer(name, 1)));
        assertEquals(50, cache.idOf("minecraft:torch", name -> torch.answer(name, 50)));
        assertEquals(1, cache.idOf("minecraft:stone", name -> stone.answer(name, 1)));
        assertEquals(50, cache.idOf("minecraft:torch", name -> torch.answer(name, 50)));

        assertEquals(1, stone.calls.get());
        assertEquals(1, torch.calls.get());
    }

    @Test
    void aNameThatResolvesNowhereIsRememberedToo() {
        GrugBlockIdCache cache = new GrugBlockIdCache();
        Counter missing = new Counter();

        assertEquals(-1, cache.idOf("minecraft:no_such_block", name -> missing.answer(name, -1)));
        assertEquals(-1, cache.idOf("minecraft:no_such_block", name -> missing.answer(name, -1)));

        assertEquals(1, missing.calls.get(), "a broken name costs one lookup, not one per cell");
    }
}
