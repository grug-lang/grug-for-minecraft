package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Covers the root lists against the two threads that reach them at once: the server thread roots
 * and unroots the entities a call creates while the client's render thread unroots a context id,
 * and both can land on the same list because {@link GrugEntities#fnEntities} is process-global. See
 * #1108.
 */
class GrugEntitiesConcurrencyTest {

    private static final long ENTITY_ID = GrugEntities.hostEntityId(GrugEntityType.Item, 1);

    @AfterEach
    void clearState() {
        GrugEntities.entityData.clear();
        GrugEntities.retainedFnEntities.clear();
        GrugEntities.fnEntities = GrugEntities.retainedFnEntities;
    }

    @Test
    void addsToTheRetainedListWhileAnotherThreadHoldsATemporaryOne() throws Exception {
        long[] id = new long[1];
        List<GrugObject> temporary =
                runWhileAnotherListIsSwappedIn(
                        () ->
                                id[0] =
                                        GrugEntities.addEntity(
                                                GrugEntityType.BlockUseContext, new Object()));

        GrugObject added = GrugEntities.entityData.get(id[0]);
        assertFalse(temporary.stream().anyMatch(root -> root == added));
        assertTrue(GrugEntities.retainedFnEntities.stream().anyMatch(root -> root == added));
    }

    @Test
    void removesFromTheRetainedListWhileAnotherThreadHoldsATemporaryOne() throws Exception {
        long id = GrugEntities.addEntity(GrugEntityType.BlockUseContext, new Object());

        GrugObject added = GrugEntities.entityData.get(id);

        runWhileAnotherListIsSwappedIn(() -> GrugEntities.removeEntity(id));

        assertFalse(GrugEntities.retainedFnEntities.stream().anyMatch(root -> root == added));
    }

    @Test
    void releasesNothingIntoAnotherThreadsTemporaryList() throws Exception {
        List<GrugObject> roots = new ArrayList<>();
        GrugEntities.addEntity(GrugEntityType.BlockUseContext, new Object(), roots);

        List<GrugObject> temporary =
                runWhileAnotherListIsSwappedIn(() -> GrugEntities.clearRoots(roots));

        assertTrue(roots.isEmpty());
        assertTrue(temporary.isEmpty());
    }

    @Test
    void givesEveryThreadItsOwnIds() throws Exception {
        List<Long> ids = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Thread thread =
                    new Thread(
                            () -> {
                                List<GrugObject> roots = new ArrayList<>();
                                try {
                                    start.await();
                                } catch (InterruptedException e) {
                                    throw new AssertionError(e);
                                }
                                for (int j = 0; j < 20_000; j++) {
                                    ids.add(
                                            GrugEntities.addEntity(
                                                    GrugEntityType.Item, new Object(), roots));
                                }
                            });
            threads.add(thread);
            thread.start();
        }
        start.countDown();
        for (Thread thread : threads) {
            thread.join();
        }

        assertEquals(80_000, new HashSet<>(ids).size());
    }

    /**
     * Runs {@code task} on a second thread while this one is inside a call with a temporary root
     * list, leaving that call only once the task has finished or is waiting for the state lock, and
     * answers the temporary list.
     */
    private static List<GrugObject> runWhileAnotherListIsSwappedIn(Runnable task)
            throws InterruptedException {
        List<List<GrugObject>> temporary = new ArrayList<>();
        Thread other = new Thread(task, "predictor");
        GrugEntities.runLocked(
                () ->
                        GrugEntities.withFreshOwner(
                                () -> {
                                    temporary.add(GrugEntities.fnEntities);
                                    other.start();
                                    while (other.isAlive()
                                            && other.getState() != Thread.State.TIMED_WAITING) {
                                        Thread.yield();
                                    }
                                }));
        other.join();
        return temporary.get(0);
    }

    @Test
    void unrootsWhileAnotherThreadRootsTheSameList() throws Exception {
        // A long list widens the window in which a root lands in the middle of an unroot's
        // iteration, which is what the render thread hit.
        List<GrugObject> roots = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            roots.add(new GrugObject(GrugEntityType.Level, new Object()));
        }
        GrugEntities.fnEntities = roots;
        GrugObject absent = new GrugObject(GrugEntityType.Level, new Object());

        AtomicBoolean running = new AtomicBoolean(true);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch start = new CountDownLatch(1);

        Thread rooter =
                new Thread(
                        () -> {
                            try {
                                start.await();
                                while (running.get()) {
                                    GrugEntities.addEntityWithId(
                                            ENTITY_ID, GrugEntityType.Item, new Object());
                                    GrugEntities.removeEntity(ENTITY_ID);
                                }
                            } catch (Throwable failure) {
                                failures.add(failure);
                            }
                        },
                        "rooter");
        // removeEntity is not used here: it also removes from the weak table, and this test is
        // about the root list alone, which is the iteration that threw.
        Thread unrooter =
                new Thread(
                        () -> {
                            try {
                                start.await();
                                while (running.get()) {
                                    GrugEntities.unroot(roots, absent);
                                }
                            } catch (Throwable failure) {
                                failures.add(failure);
                            }
                        },
                        "unrooter");

        rooter.start();
        unrooter.start();
        start.countDown();
        Thread.sleep(500);
        running.set(false);
        rooter.join();
        unrooter.join();

        assertTrue(
                failures.isEmpty(),
                () -> "rooting and unrooting the same list concurrently threw " + failures.get(0));
    }
}
