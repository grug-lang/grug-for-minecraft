package net.grug.minecraft.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * The id each name a loader resolves last answered with, so a room check that asks about the same
 * two names in every cell resolves each of them once.
 *
 * <p>{@link GrugTestBox#build} asks a loader whether a room is whole once per tick of a capture
 * test, and the answer walks every cell of the room. A loader that resolved the name per cell did a
 * table scan per cell, seconds per tick on 1.2.5 (#1956). The room is built from a fixed, small set
 * of names and those blocks are registered before a world exists, so an answer stays valid for the
 * adapter's lifetime.
 */
public final class GrugBlockIdCache {
    private final Map<String, Integer> ids = new HashMap<>();

    /**
     * The id for the name, resolved the first time it is asked for and remembered after that. The
     * resolver answers -1 for a name that resolves nowhere, which is remembered like any other
     * answer so a broken name costs one lookup too.
     */
    public int idOf(String name, ToIntFunction<String> resolve) {
        Integer id = ids.get(name);
        if (id == null) {
            id = resolve.applyAsInt(name);
            ids.put(name, id);
        }
        return id;
    }
}
