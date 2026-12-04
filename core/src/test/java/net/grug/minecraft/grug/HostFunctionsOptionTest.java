package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.ref.Reference;

/**
 * Covers the Option host functions' lifetime behavior. A member Option must keep the entity it
 * points at alive across a collection, and overwriting it must release the old value, so a tick()
 * that keeps setting a fresh handle into a member Option does not accumulate them. See #67.
 */
class HostFunctionsOptionTest {

    private static final long INNER = GrugEntities.hostEntityId(GrugEntityType.Item, 1);
    private static final long OTHER = GrugEntities.hostEntityId(GrugEntityType.Item, 2);
    private static final long UNUSED_OPTION = GrugEntities.hostEntityId(GrugEntityType.Option, 1);
    private static final long UNKNOWN_ID = GrugEntities.hostEntityId(GrugEntityType.Item, 3);

    @AfterEach
    void clearState() {
        GrugEntities.entityData.clear();
        GrugEntities.fnEntities.clear();
    }

    @Test
    void anOptionKeepsTheEntityItPointsAtAlive() throws InterruptedException {
        long optionId = HostFunctions.Option_new();
        fabricateRootedByOption(optionId, INNER, "inner");

        assertFalse(collected(INNER), "the Option roots its value across a collection");
    }

    @Test
    void overwritingAnOptionReleasesTheOldEntity() throws InterruptedException {
        long optionId = HostFunctions.Option_new();
        fabricateRootedByOption(optionId, INNER, "old");
        fabricateRootedByOption(optionId, OTHER, "new");

        assertTrue(collected(INNER), "the overwritten value is released");
        assertFalse(collected(OTHER), "the new value is still rooted");
    }

    /**
     * Puts an entity the Option is meant to root and sets the Option to it, with a reachability
     * fence so the JVM cannot collect it before {@link HostFunctions#Option_set} has resolved it.
     *
     * <p>{@code entityData} holds its values weakly, so an entity fabricated by a bare {@code
     * entityData.put} has no strong reference at all: a collection between the put and the set
     * removes it, the Option roots null, and the assertion above fails. That race reddened {@code
     * main} (#2185). In a grug run the entity an id names is rooted by {@code fnEntities} or an
     * owner list for the call, which is the rule the test's own helper restores. After it returns,
     * the Option's root is the only strong reference, which is what the collection check is about.
     */
    private static void fabricateRootedByOption(long optionId, long entityId, String name) {
        GrugObject value = new GrugObject(GrugEntityType.Item, name);
        GrugEntities.entityData.put(entityId, value);
        HostFunctions.Option_set(optionId, entityId);
        Reference.reachabilityFence(value);
    }

    @Test
    void optionSetCreatesTheOptionWhenTheHandleIsNew() {
        HostFunctions.Option_set(UNUSED_OPTION, "value");
        assertEquals("value", HostFunctions.Option_unwrap(UNUSED_OPTION));
    }

    @Test
    void aPlainNumberThatIsNotAnEntityIsNotRooted() {
        long optionId = HostFunctions.Option_new();
        HostFunctions.Option_set(optionId, UNKNOWN_ID);

        assertTrue(GrugEntities.entityData.get(UNKNOWN_ID) == null);
    }

    private static boolean collected(long id) throws InterruptedException {
        for (int attempt = 0; attempt < 50 && GrugEntities.entityData.get(id) != null; attempt++) {
            System.gc();
            Thread.sleep(10);
        }
        return GrugEntities.entityData.get(id) == null;
    }
}
