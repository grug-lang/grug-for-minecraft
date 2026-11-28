package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;

/**
 * Covers the mod the runner marks as running around each call into a test's script, which is what
 * {@code String.translate} reads to know whose language file answers a key.
 *
 * <p>The mark is process-global, so it has to be set and cleared inside the state lock: set before
 * the lock, another thread's dispatch could overwrite it while this one waits, and cleared after
 * it, the same overwrite would hit a dispatch that has already started. This pins both halves on
 * every one of the runner's three calls, through the {@link GrugTestRunner.TestEntityOps} seam,
 * because that is where a test can see the thread the call runs on.
 */
class GrugTestRunnerDispatchModTest {

    private static final String MOD = "mymod";

    private Object savedAdapter;

    @BeforeEach
    void installAdapter() throws Exception {
        // The runner restores the player through the adapter when a test ends, so there has to be
        // one; nothing here cares what it does.
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        savedAdapter = field.get(null);
        field.set(
                null,
                Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> null));
        GrugEntities.entityData.clear();
        GrugTestState.testNotDone = false;
        GrugTestState.testExpectedError = null;
        GrugTestState.currentTestMod = null;
        GrugScriptDispatch.begin(null);
    }

    @AfterEach
    void restoreState() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, savedAdapter);
        GrugEntities.entityData.clear();
        GrugTestState.testNotDone = false;
        GrugTestState.testExpectedError = null;
        GrugTestState.currentTestMod = null;
        GrugScriptDispatch.begin(null);
    }

    /** Checks the mark and the lock on every call the runner makes into the test's script. */
    private static final class ChecksTheMark implements GrugTestRunner.TestEntityOps {
        int calls = 0;

        private void check(String call) {
            assertEquals(
                    MOD,
                    GrugScriptDispatch.runningMod(),
                    "the " + call + " runs as the test's mod");
            assertTrue(
                    GrugStateLock.isHeldByCurrentThread(),
                    "the " + call + " and its mark share one locked section");
            calls++;
        }

        @Override
        public long createEntity(long fileId) {
            check("createEntity");
            return 100;
        }

        @Override
        public long getExportFnId(String entityType, String fnName) {
            return fnName.equals("init") ? 2 : 1;
        }

        @Override
        public boolean callExportFn(long entityHandle, long exportFnId) {
            check("callExportFn");
            return true;
        }

        @Override
        public boolean callInitFn(long entityHandle, long exportFnId) {
            check("callInitFn");
            return true;
        }

        @Override
        public void destroyEntity(long entityHandle) {}
    }

    @Test
    void everyCallRunsAsTheTestsModUnderTheLockAndRestoresTheMark() {
        ChecksTheMark ops = new ChecksTheMark();
        GrugTestRunner runner =
                new GrugTestRunner(Map.of(MOD + "/tests/a-Test.grug", 1L), List.of(), ops);

        for (int i = 0;
                i < GrugTestRunner.DEFAULT_MAX_TEST_TICKS + 5 && !runner.isFinished();
                i++) {
            runner.tick(null);
        }

        assertTrue(runner.isFinished(), "the only test is over");
        assertEquals(3, ops.calls, "the entity, its init and its first tick were all marked");
        assertNull(GrugScriptDispatch.runningMod(), "the runner puts the mark back when it ends");
    }
}
