package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/**
 * Covers the method an item's {@code init()} reaches through the context it is handed, its refusal
 * of a value the game has no stack of, and the refusal of a context kept past its call, which a
 * grug test cannot make.
 */
class HostFunctionsItemInitContextTest {

    @BeforeEach
    @AfterEach
    void clearState() {
        GrugDeclarations.closeItemInitContext();
        GrugEntities.entityData.clear();
        drain();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static long contextId(GrugItemData item) {
        return GrugEntities.addEntity(
                GrugEntityType.ItemInitContext, GrugDeclarations.openItemInitContext(item));
    }

    @Test
    void theOpenContextDeclaresTheStackSize() {
        GrugItemData item = new GrugItemData("grug:declared");
        assertEquals(64, item.maxStack);

        HostFunctions.ItemInitContext_set_max_stack(contextId(item), 1);

        assertEquals(1, item.maxStack);
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    @Test
    void aSizeThatIsNoStackIsReported() {
        GrugItemData item = new GrugItemData("grug:declared");
        long context = contextId(item);

        for (double size : new double[] {0, 65, 1.5, Double.NaN}) {
            HostFunctions.ItemInitContext_set_max_stack(context, size);
            assertEquals(64, item.maxStack);
            assertEquals(1, drain().size(), "The size " + size + " is reported once.");
        }
    }

    @Test
    void aSavedContextIsRefused() {
        GrugItemData item = new GrugItemData("grug:declared");
        long context = contextId(item);
        GrugDeclarations.closeItemInitContext();

        HostFunctions.ItemInitContext_set_max_stack(context, 1);

        assertEquals(64, item.maxStack);
        assertEquals(1, drain().size(), "The stale context is reported once.");
    }
}
