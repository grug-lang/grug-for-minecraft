package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Collections;

/** The answers a loader that has not added an AE2 operation inherits (#2439). */
class GrugAdapterDefaultsTest {
    private static final Object ITEM = new Object();

    /**
     * An adapter with the default of every method but the item list, which holds one named item.
     */
    private final ModLoaderAdapter adapter =
            (ModLoaderAdapter)
                    Proxy.newProxyInstance(
                            ModLoaderAdapter.class.getClassLoader(),
                            new Class<?>[] {ModLoaderAdapter.class},
                            (proxy, method, args) -> {
                                switch (method.getName()) {
                                    case "listedItemCount":
                                        return 1;
                                    case "listedItemByIndex":
                                        return ITEM;
                                    case "itemName":
                                        return "mod:item";
                                    default:
                                        return InvocationHandler.invokeDefault(proxy, method, args);
                                }
                            });

    @BeforeEach
    void forgetWhatTheLastTestReported() {
        GrugTestState.testRunActive = false;
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @Test
    void anOperationALoaderHasNotAddedIsReportedByName() {
        assertFalse(adapter.placeItem(null, 0, 0, 0, 0, null));
        adapter.addBolt(null, new double[3], new double[3], 0);
        adapter.addGlowParticle(null, "", new double[3], new double[3], 0, 1.0f, 1.0f, 1);
        String reported;
        synchronized (GrugErrors.runtimeErrorQueue) {
            reported = String.join("\n", GrugErrors.runtimeErrorQueue);
        }
        assertTrue(reported.contains("Level.place_item"), reported);
        assertTrue(reported.contains("Level.add_bolt"), reported);
        assertTrue(reported.contains("Level.add_glow_particle"), reported);
    }

    @Test
    void theMissingOperationGroupsAnswerNull() {
        assertNull(adapter.primedBlocks());
        assertNull(adapter.entityAccess());
        assertNull(adapter.worldAccess());
        assertNull(adapter.stacks());
    }

    @Test
    void thePlayerHasNoRotationUntilALoaderAddsIt() {
        assertThrows(Throwable.class, () -> adapter.setPlayerRotationForTest(0, 0));
        assertThrows(Throwable.class, () -> adapter.playerYaw(null));
        assertThrows(Throwable.class, () -> adapter.playerPitch(null));
    }

    @Test
    void aLoaderWithNoFittedPanelOrItemViewsAnswersNothing() {
        assertEquals(0.0, adapter.screenHeightForTest());
        assertEquals(0.0, adapter.terminalRowsForTest());
        assertEquals(Collections.emptyList(), adapter.openItemViews());
    }

    @Test
    void anItemIsFoundByItsNameInTheList() {
        assertSame(ITEM, adapter.itemByName("mod:item"));
        assertNull(adapter.itemByName("mod:missing"));
    }
}
