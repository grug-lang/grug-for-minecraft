package net.grug.minecraft.grug;

import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Test only: the positions a test has made the world read as unloaded, which is the state a chunk
 * that is not loaded leaves behind.
 *
 * <p>No test can unload a chunk and then drive the calls that need one, so this switch stands in:
 * {@link net.grug.minecraft.grug.HostFunctions#Level_get_block_entity} answers none at a marked
 * position while the block and the entity's saved data stay exactly as they are, and the position
 * answers again once it is cleared. It exists for the marker group table, whose publish must
 * remember a place it cannot read and deliver the table when the place loads again (#2166).
 *
 * <p>Keyed by position rather than by the block entity object: a block broken and replaced at a
 * marked position is a new entity, and a switch left on would otherwise keep hiding the object of
 * an earlier one. The level is held by identity, because two levels that are equal are still
 * different dimensions. The test runner clears this at the end of each test, so a test that fails
 * halfway cannot pin a level or a position for the rest of the run.
 */
public final class GrugUnloadedBlockEntities {

    /** Every marked position, per level, held by identity. */
    private static final Map<Object, Set<List<Long>>> UNLOADED = new IdentityHashMap<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugUnloadedBlockEntities() {}

    /** Makes the position read as unloaded, or read normally again. */
    public static synchronized void set(
            Object level, double x, double y, double z, boolean unloaded) {
        List<Long> position = position(x, y, z);
        if (unloaded) {
            Set<List<Long>> positions = UNLOADED.get(level);
            if (positions == null) {
                positions = new HashSet<>();
                UNLOADED.put(level, positions);
            }
            positions.add(position);
        } else {
            Set<List<Long>> positions = UNLOADED.get(level);
            if (positions != null) {
                positions.remove(position);
                if (positions.isEmpty()) {
                    UNLOADED.remove(level);
                }
            }
        }
    }

    /** Whether the world reads this position as unloaded. */
    public static synchronized boolean isUnloaded(Object level, double x, double y, double z) {
        Set<List<Long>> positions = UNLOADED.get(level);
        return positions != null && positions.contains(position(x, y, z));
    }

    /** Forgets every marked position, which the runner does at the end of each test. */
    public static synchronized void clear() {
        UNLOADED.clear();
    }

    private static List<Long> position(double x, double y, double z) {
        return Arrays.asList((long) Math.floor(x), (long) Math.floor(y), (long) Math.floor(z));
    }
}
