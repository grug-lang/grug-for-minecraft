package net.grug.minecraft.grug;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Test only: the block entities a test has made the world read as unloaded, which is the state a
 * chunk that is not loaded leaves behind.
 *
 * <p>No test can unload a chunk and then drive the calls that need one, so this switch stands in:
 * {@link net.grug.minecraft.grug.HostFunctions#Level_get_block_entity} answers none for a block
 * entity in the set while the block and the entity's saved data stay exactly as they are, and the
 * same entity answers again once it is removed. It exists for the marker group table, whose publish
 * must remember a place it cannot read and deliver the table when the place loads again (#2166).
 *
 * <p>Keyed by identity, because two block entities are the same place only when they are the same
 * object: a chunk load creates a new one from the saved data.
 */
public final class GrugUnloadedBlockEntities {

    private static final Set<Object> UNLOADED = Collections.newSetFromMap(new IdentityHashMap<>());

    @GrugGenerated("utility class: never instantiated")
    private GrugUnloadedBlockEntities() {}

    /** Makes the block entity read as unloaded, or read normally again. */
    public static synchronized void set(Object blockEntity, boolean unloaded) {
        if (unloaded) {
            UNLOADED.add(blockEntity);
        } else {
            UNLOADED.remove(blockEntity);
        }
    }

    /** Whether the world reads this block entity as unloaded. */
    public static synchronized boolean isUnloaded(Object blockEntity) {
        return UNLOADED.contains(blockEntity);
    }
}
