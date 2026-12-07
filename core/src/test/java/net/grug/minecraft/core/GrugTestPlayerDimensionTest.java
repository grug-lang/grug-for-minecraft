package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugTestState;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Covers the client's dimension at the snap and the travel back the restore owes it (#2302).
 *
 * <p>A test that ends outside the dimension it started in must put the client back through the
 * loader's own travel before the position is restored, or the next test's room is built in the
 * level the previous test left.
 */
class GrugTestPlayerDimensionTest {
    private boolean wasRunActive;

    @BeforeEach
    void resetGrugState() {
        wasRunActive = GrugTestState.testRunActive;
        // Makes a report land in the pending record this test reads rather than the log.
        GrugTestState.testRunActive = true;
        GrugErrors.takeHostFunctionException();
    }

    @AfterEach
    void restoreGrugState() {
        GrugTestState.testRunActive = wasRunActive;
        GrugErrors.takeHostFunctionException();
    }

    @Test
    void aDedicatedServerSavesAndTravelsNothing() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.DEDICATED_SERVER, "overworld", travels, true));
        dimension.restore(adapter(GrugSide.DEDICATED_SERVER, "the_nether", travels, true));

        assertEquals(List.of(), travels, "the server half has its own saved dimension");
    }

    @Test
    void aClientWithoutALevelYieldsTheTravelToTheRestoreThatFindsOne() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.CLIENT, null, travels, true));
        // A level the client has by the time the test ends, with no saved key to travel to.
        dimension.restore(adapter(GrugSide.CLIENT, "the_nether", travels, true));

        assertEquals(List.of(), travels);
    }

    @Test
    void aClientAlreadyInTheSnapsDimensionDoesNotTravel() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.CLIENT, "overworld", travels, true));
        dimension.restore(adapter(GrugSide.CLIENT, "overworld", travels, true));

        assertEquals(List.of(), travels, "an ordinary test must not pay for a needless respawn");
    }

    @Test
    void aClientThatLostItsLevelBeforeTheRestoreTravelsNowhere() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.CLIENT, "overworld", travels, true));
        // A level the client no longer has when the test ends, such as one leaving the world.
        dimension.restore(adapter(GrugSide.CLIENT, null, travels, true));

        assertEquals(List.of(), travels);
    }

    @Test
    void aSaveWithoutADimensionTravelsNowhere() {
        List<String> travels = new ArrayList<>();

        // A snap that ran on a dedicated server leaves the client record empty, so the server
        // half's own call must not ask a loader that cannot travel, such as Alpha, for one.
        GrugTestPlayerDimension.travelBack(
                adapter(GrugSide.DEDICATED_SERVER, null, travels, true), null);

        assertEquals(List.of(), travels);
    }

    @Test
    void theRestoresTravelNamesTheTestRunnerAsItsCaller() {
        List<String> calls = new ArrayList<>();
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    if (method.getName().equals("setDimensionForTest")
                                            && args != null
                                            && args.length == 2) {
                                        calls.add(args[0] + " as " + args[1]);
                                        return true;
                                    }
                                    return InvocationHandler.invokeDefault(proxy, method, args);
                                });

        GrugTestPlayerDimension.travelBack(adapter, "minecraft:overworld");

        assertEquals(
                List.of("minecraft:overworld as The test runner"),
                calls,
                "a restore's travel times out in the restore's name, not a test's");
    }

    @Test
    void aRestoreWaitsForItsClientOnlyWhenItsTravelTook() {
        assertTrue(
                GrugTestPlayerDimension.restoreWaitNeeded(true, true),
                "the test travelled away and the restore's travel took, so its client is owed");
        assertFalse(
                GrugTestPlayerDimension.restoreWaitNeeded(true, false),
                "a failed restore travel is reported already and has no destination to wait for");
        assertFalse(
                GrugTestPlayerDimension.restoreWaitNeeded(false, true),
                "a test that never travelled has no restore travel to wait for");
        assertFalse(GrugTestPlayerDimension.restoreWaitNeeded(false, false));
    }

    @Test
    void aClientInAnotherDimensionTravelsBackBeforeTheRestore() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.CLIENT, "overworld", travels, true));
        dimension.restore(adapter(GrugSide.CLIENT, "the_nether", travels, true));

        assertEquals(List.of("overworld"), travels);
    }

    @Test
    void aTravelThatDoesNotTakeFailsTheRun() {
        List<String> travels = new ArrayList<>();

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter(GrugSide.CLIENT, "overworld", travels, false));
        dimension.restore(adapter(GrugSide.CLIENT, "the_nether", travels, false));

        assertEquals(List.of("overworld"), travels);
        String failure = GrugErrors.takeHostFunctionException();
        assertTrue(
                failure != null && failure.contains("did not return to overworld"),
                "a restore that left the client behind must be named: " + failure);
    }

    @Test
    void aRestoreAfterTheFirstOneHasNothingLeftToDo() {
        List<String> travels = new ArrayList<>();
        ModLoaderAdapter adapter = adapter(GrugSide.CLIENT, "overworld", travels, true);

        GrugTestPlayerDimension dimension = new GrugTestPlayerDimension();
        dimension.snap(adapter);
        dimension.restore(adapter(GrugSide.CLIENT, "the_nether", travels, true));
        dimension.restore(adapter(GrugSide.CLIENT, "overworld", travels, true));

        assertEquals(
                List.of("overworld"), travels, "the record is the snap's, not every level since");
    }

    /**
     * An adapter whose client level is {@code key} and which records each travel it is asked for. A
     * key of null is a client whose level is not loaded.
     */
    private static ModLoaderAdapter adapter(
            GrugSide side, String key, List<String> travels, boolean travelTakes) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("getSide")) return side;
                            if (method.getName().equals("clientLevel"))
                                return key == null ? null : new Object();
                            if (method.getName().equals("levelDimension")) return key;
                            if (method.getName().equals("setDimensionForTest")
                                    && args != null
                                    && args.length == 1) {
                                travels.add((String) args[0]);
                                return travelTakes;
                            }
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }
}
