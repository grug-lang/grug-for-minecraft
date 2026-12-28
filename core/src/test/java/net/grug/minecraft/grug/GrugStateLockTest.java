package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** Covers the lock that serializes entries into the native grug state. */
class GrugStateLockTest {

    /** A failed assertion must not leave the static lock held for the tests that follow. */
    @AfterEach
    void releaseTheLock() {
        GrugStateLock.gateTimeoutMillis = 60_000;
        while (GrugStateLock.isHeldByCurrentThread()) {
            GrugStateLock.unlock();
        }
    }

    @Test
    void lockIsReentrant() {
        GrugStateLock.lock();
        GrugStateLock.lock();
        assertEquals(2, GrugStateLock.holdCount());

        GrugStateLock.unlock();
        assertTrue(GrugStateLock.isHeldByCurrentThread());

        GrugStateLock.unlock();
        assertFalse(GrugStateLock.isHeldByCurrentThread());
    }

    @Test
    void anotherThreadWaitsForTheHolder() throws Exception {
        GrugStateLock.lock();
        CountDownLatch acquired = new CountDownLatch(1);
        Thread other =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            try {
                                acquired.countDown();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        });
        try {
            other.start();
            assertFalse(
                    acquired.await(200, TimeUnit.MILLISECONDS),
                    "another thread acquired a lock that was still held");
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(acquired.await(2, TimeUnit.SECONDS), "the other thread never acquired the lock");
        other.join(2000);
        assertFalse(other.isAlive());
    }

    @Test
    void runReleasedLetsAnotherThreadEnterAndRestoresTheHold() throws Exception {
        GrugStateLock.lock();
        CountDownLatch otherAcquired = new CountDownLatch(1);
        Thread other =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            try {
                                otherAcquired.countDown();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        });
        try {
            // The acquisition is awaited inside the release, so the wait cannot end and reacquire
            // the lock before the other thread has had its turn. Joining the thread instead would
            // time out into a failure that blamed the release for a thread that was merely slow to
            // start.
            GrugStateLock.runReleased(
                    () -> {
                        other.start();
                        try {
                            assertTrue(
                                    otherAcquired.await(2, TimeUnit.SECONDS),
                                    "the waiting thread could not enter the state");
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });
            assertTrue(
                    GrugStateLock.isHeldByCurrentThread(),
                    "the hold released for the wait was not restored");
        } finally {
            GrugStateLock.unlock();
        }
        other.join(2000);
        assertFalse(other.isAlive());
    }

    @Test
    void runReleasedRestoresEveryHold() {
        GrugStateLock.lock();
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () ->
                            assertFalse(
                                    GrugStateLock.isHeldByCurrentThread(),
                                    "the lock must be free while the wait runs"));
            assertEquals(2, GrugStateLock.holdCount());
        } finally {
            GrugStateLock.unlock();
            GrugStateLock.unlock();
        }
    }

    @Test
    void runReleasedRunsTheWaitWhenNoLockIsHeld() {
        AtomicBoolean ran = new AtomicBoolean();
        GrugStateLock.runReleased(() -> ran.set(true));
        assertTrue(ran.get());
        assertFalse(GrugStateLock.isHeldByCurrentThread());
    }

    @Test
    void grugRunWithStateLockReleasedDelegates() {
        AtomicBoolean ran = new AtomicBoolean();
        Grug.runWithStateLockReleased(() -> ran.set(true));
        assertTrue(ran.get());
    }

    /** A thread that takes the lock, says so, and gives it back. */
    private static Thread entrant(CountDownLatch entered) {
        Thread thread =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            try {
                                entered.countDown();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        });
        thread.setDaemon(true);
        return thread;
    }

    @Test
    void aGatedWaitLetsInOnlyTheThreadItIsFor() throws Exception {
        CountDownLatch admittedEntered = new CountDownLatch(1);
        CountDownLatch strangerEntered = new CountDownLatch(1);
        Thread admitted = entrant(admittedEntered);
        Thread stranger = entrant(strangerEntered);
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        stranger.start();
                        admitted.start();
                        try {
                            assertTrue(
                                    admittedEntered.await(2, TimeUnit.SECONDS),
                                    "the thread the wait is for could not enter the state");
                            assertFalse(
                                    strangerEntered.await(200, TimeUnit.MILLISECONDS),
                                    "another thread entered the state during the wait");
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    },
                    admitted);
            assertTrue(GrugStateLock.isHeldByCurrentThread(), "the hold was not restored");
            // The wait is over and this thread has its lock back, so the stranger still waits for
            // it
            // and not for the window.
            assertFalse(strangerEntered.await(200, TimeUnit.MILLISECONDS));
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(
                strangerEntered.await(2, TimeUnit.SECONDS),
                "the waiting thread never entered once the wait was over");
        stranger.join(2000);
        admitted.join(2000);
    }

    @Test
    void aThreadKeptOutHoldsNothingWhileItWaits() throws Exception {
        CountDownLatch strangerEntered = new CountDownLatch(1);
        Thread stranger = entrant(strangerEntered);
        AtomicBoolean ownerCouldTakeItBack = new AtomicBoolean();
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        stranger.start();
                        try {
                            assertFalse(strangerEntered.await(200, TimeUnit.MILLISECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        // The thread that released the lock may enter during its own wait too.
                        GrugStateLock.lock();
                        GrugStateLock.unlock();
                    },
                    new Thread());
            ownerCouldTakeItBack.set(GrugStateLock.isHeldByCurrentThread());
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(ownerCouldTakeItBack.get());
        assertTrue(strangerEntered.await(2, TimeUnit.SECONDS));
        stranger.join(2000);
    }

    @Test
    void aGatedWaitOpenedInsideAnotherOneLeavesTheOuterOneInCharge() throws Exception {
        CountDownLatch strangerEntered = new CountDownLatch(1);
        CountDownLatch innerDone = new CountDownLatch(1);
        Thread stranger = entrant(strangerEntered);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread admitted =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            GrugStateLock.lock();
                            try {
                                // The admitted thread holds the lock twice, and asks for a wait of
                                // its own that admits the stranger: the outer wait decides, so the
                                // stranger stays out.
                                GrugStateLock.runReleased(
                                        () -> {
                                            stranger.start();
                                            try {
                                                if (strangerEntered.await(
                                                        200, TimeUnit.MILLISECONDS)) {
                                                    failure.set(
                                                            new AssertionError(
                                                                    "the inner wait let in a"
                                                                            + " thread"));
                                                }
                                            } catch (InterruptedException e) {
                                                Thread.currentThread().interrupt();
                                            }
                                        },
                                        stranger);
                            } finally {
                                GrugStateLock.unlock();
                                GrugStateLock.unlock();
                                innerDone.countDown();
                            }
                        });
        admitted.setDaemon(true);
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        admitted.start();
                        try {
                            assertTrue(innerDone.await(3, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    },
                    admitted);
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(strangerEntered.await(2, TimeUnit.SECONDS));
        stranger.join(2000);
        admitted.join(2000);
        assertEquals(null, failure.get());
    }

    @Test
    void aGatedWaitWithoutALockRunsTheWait() {
        AtomicBoolean ran = new AtomicBoolean();
        GrugStateLock.runReleased(() -> ran.set(true), Thread.currentThread());
        assertTrue(ran.get());
        assertFalse(GrugStateLock.isHeldByCurrentThread());
    }

    @Test
    void aThreadThatWaitsTooLongForAGatedWaitIsToldSo() throws Exception {
        GrugStateLock.gateTimeoutMillis = 100;
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread stranger =
                new Thread(
                        () -> {
                            try {
                                GrugStateLock.lock();
                            } catch (RuntimeException e) {
                                thrown.set(e);
                            }
                        });
        stranger.setDaemon(true);
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        stranger.start();
                        try {
                            stranger.join(3000);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    },
                    Thread.currentThread());
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(thrown.get() instanceof IllegalStateException, String.valueOf(thrown.get()));
        assertTrue(thrown.get().getMessage().contains("outlasted 100 ms"));
    }

    @Test
    void anInterruptedThreadEntersAndKeepsItsInterrupt() throws Exception {
        AtomicBoolean interruptedOnEntry = new AtomicBoolean();
        CountDownLatch entered = new CountDownLatch(1);
        Thread stranger =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            try {
                                interruptedOnEntry.set(Thread.currentThread().isInterrupted());
                                entered.countDown();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        });
        stranger.setDaemon(true);
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        stranger.start();
                        try {
                            Thread.sleep(200);
                            stranger.interrupt();
                            assertTrue(entered.await(2, TimeUnit.SECONDS));
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    },
                    Thread.currentThread());
        } finally {
            GrugStateLock.unlock();
        }
        stranger.join(2000);
        assertTrue(interruptedOnEntry.get());
    }

    /**
     * The bounded wait for the lock itself is interruptible, unlike the unbounded acquisition it
     * replaced, so it enters once the holder lets go and keeps the interrupt, as an interrupted
     * released wait does.
     */
    @Test
    void anInterruptedWaitForTheLockEntersOnceTheHolderLetsGo() throws Exception {
        AtomicBoolean interruptedOnEntry = new AtomicBoolean();
        CountDownLatch entered = new CountDownLatch(1);
        Thread waiter =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            try {
                                interruptedOnEntry.set(Thread.currentThread().isInterrupted());
                                entered.countDown();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        });
        waiter.setDaemon(true);

        GrugStateLock.lock();
        try {
            waiter.start();
            Thread.sleep(200);
            waiter.interrupt();
            assertFalse(
                    entered.await(200, TimeUnit.MILLISECONDS),
                    "the waiter entered a lock that was still held");
        } finally {
            GrugStateLock.unlock();
        }
        assertTrue(entered.await(2, TimeUnit.SECONDS), "the interrupted waiter never entered");
        waiter.join(2000);
        assertTrue(interruptedOnEntry.get(), "entering must not clear the interrupt");
    }

    @Test
    void grugRunWithStateLockReleasedForAThreadDelegates() {
        AtomicBoolean ran = new AtomicBoolean();
        Grug.runWithStateLockReleased(() -> ran.set(true), Thread.currentThread());
        assertTrue(ran.get());
    }

    @Test
    void theOutermostHolderIsTheOwner() {
        assertNull(GrugStateLock.ownerName(), "an unheld lock must name no owner");
        String free = GrugStateLock.waitedOutMessage();
        assertTrue(
                free.contains("free at the report"),
                "a report with no holder must say the lock was free: " + free);
        assertFalse(free.contains("\n"), "the report must stay one line: " + free);

        GrugStateLock.lock();
        assertEquals(Thread.currentThread().getName(), GrugStateLock.ownerName());
        String live = GrugStateLock.waitedOutMessage();
        assertTrue(
                live.contains("was held by " + Thread.currentThread().getName() + " ("),
                "a report must name the holder: " + live);
        assertTrue(live.contains(") at "), "a live holder is named with its frame: " + live);
        assertFalse(live.contains("\n"), "the report must stay one line: " + live);
        GrugStateLock.lock();
        assertEquals(Thread.currentThread().getName(), GrugStateLock.ownerName());

        GrugStateLock.unlock();
        assertEquals(
                Thread.currentThread().getName(),
                GrugStateLock.ownerName(),
                "a reentrant hold must keep the owner");
        GrugStateLock.unlock();
        assertNull(
                GrugStateLock.ownerName(), "the owner must be forgotten with the outermost hold");
    }

    /**
     * A holder that terminated while holding the lock, which an error unwinding past the outermost
     * unlock does, has no stack for the report to read, so it must be named without a frame rather
     * than failing with an index.
     */
    @Test
    void aReportNamesATerminatedHolderWithoutAFrame() throws Exception {
        Thread holder = new Thread(() -> {}, "state-lock-terminated-holder");
        holder.start();
        holder.join(2_000);
        assertFalse(holder.isAlive(), "the holder thread did not terminate");

        setOwner(holder);
        try {
            String report = GrugStateLock.waitedOutMessage();
            assertTrue(report.contains("was held by state-lock-terminated-holder ("), report);
            assertTrue(report.contains("whose stack is gone"), report);
            assertFalse(report.contains("\n"), "the report must stay one line: " + report);
        } finally {
            setOwner(null);
        }
    }

    /** Sets the lock's owner field, which only a terminated holder needs a test to stand in for. */
    private static void setOwner(Thread thread) throws ReflectiveOperationException {
        Field owner = GrugStateLock.class.getDeclaredField("owner");
        owner.setAccessible(true);
        owner.set(null, thread);
    }

    /**
     * The dump that #2405 is about named only the two parked game threads, so the holder had to be
     * guessed at. A wait that runs out now fails with the holder named, instead of parking until
     * the job's run timeout.
     */
    @Test
    void aWaitPastTheGateFailsNamingTheHolder() throws Exception {
        GrugStateLock.gateTimeoutMillis = 100;
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            held.countDown();
                            try {
                                release.await();
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        },
                        "state-lock-holder");
        holder.setDaemon(true);
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread waiter =
                new Thread(
                        () -> {
                            try {
                                GrugStateLock.lock();
                                GrugStateLock.unlock();
                            } catch (RuntimeException e) {
                                thrown.set(e);
                            }
                        },
                        "state-lock-waiter");
        waiter.setDaemon(true);

        holder.start();
        assertTrue(held.await(2, TimeUnit.SECONDS), "the holder never took the lock");
        assertEquals("state-lock-holder", GrugStateLock.ownerName());
        try {
            waiter.start();
            waiter.join(5_000);
        } finally {
            release.countDown();
        }
        holder.join(2_000);

        assertFalse(
                waiter.isAlive(), "a wait past the gate has to fail instead of parking forever");
        Throwable error = thrown.get();
        assertTrue(error instanceof IllegalStateException, String.valueOf(error));
        assertTrue(error.getMessage().contains("state-lock-holder"), error.getMessage());
    }

    /**
     * A released wait whose reacquire runs out must surface the fatal that names the holder, not an
     * {@link IllegalMonitorStateException} from the caller's own unlock, and must close its window
     * so a later waiter is not parked on it. The admitted thread holds the lock past the gate, so
     * the wait cannot take its hold back.
     */
    @Test
    void aFailedReacquireKeepsTheFatalAndClosesTheWindow() throws Exception {
        GrugStateLock.gateTimeoutMillis = 200;
        CountDownLatch admittedHolds = new CountDownLatch(1);
        CountDownLatch releaseAdmitted = new CountDownLatch(1);
        CountDownLatch fatalCaught = new CountDownLatch(1);
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread admitted =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            admittedHolds.countDown();
                            try {
                                releaseAdmitted.await();
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        },
                        "state-lock-admitted");
        admitted.setDaemon(true);

        Thread caller =
                new Thread(
                        () -> {
                            try {
                                GrugStateLock.lock();
                                try {
                                    GrugStateLock.runReleased(
                                            () -> {
                                                admitted.start();
                                                try {
                                                    assertTrue(
                                                            admittedHolds.await(
                                                                    2, TimeUnit.SECONDS));
                                                } catch (InterruptedException e) {
                                                    Thread.currentThread().interrupt();
                                                }
                                            },
                                            admitted);
                                } finally {
                                    GrugStateLock.unlock();
                                }
                            } catch (RuntimeException e) {
                                thrown.set(e);
                            }
                            fatalCaught.countDown();
                            // The shortfall covered the finally above; a later hold on this thread
                            // is ordinary again.
                            GrugStateLock.lock();
                            GrugStateLock.unlock();
                        },
                        "state-lock-caller");
        caller.setDaemon(true);

        caller.start();
        assertTrue(fatalCaught.await(5, TimeUnit.SECONDS), "the reacquire never ran out");
        releaseAdmitted.countDown();
        caller.join(5_000);
        admitted.join(2_000);

        assertFalse(caller.isAlive(), "the caller never finished unwinding");
        Throwable error = thrown.get();
        assertTrue(error instanceof IllegalStateException, String.valueOf(error));
        assertTrue(
                error.getMessage().contains("was held by state-lock-admitted ("),
                String.valueOf(error.getMessage()));

        AtomicReference<Throwable> laterFailure = new AtomicReference<>();
        CountDownLatch entered = new CountDownLatch(1);
        Thread later =
                new Thread(
                        () -> {
                            try {
                                GrugStateLock.lock();
                                entered.countDown();
                                GrugStateLock.unlock();
                            } catch (RuntimeException e) {
                                laterFailure.set(e);
                            }
                        },
                        "state-lock-later");
        later.setDaemon(true);
        later.start();
        assertTrue(
                entered.await(2, TimeUnit.SECONDS),
                "a later waiter was parked on the window the failed reacquire left open");
        later.join(2_000);
        assertNull(laterFailure.get(), String.valueOf(laterFailure.get()));
    }

    /**
     * A first acquisition that runs out names the holder, and the unlock the caller still gives
     * back must not replace that report: only the hold the failed acquisition counts keeps the
     * finally's unlock from throwing.
     */
    @Test
    void theFirstWaiterThatRunsOutKeepsTheFatal() throws Exception {
        GrugStateLock.gateTimeoutMillis = 200;
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread holder =
                new Thread(
                        () -> {
                            GrugStateLock.lock();
                            held.countDown();
                            try {
                                release.await();
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            } finally {
                                GrugStateLock.unlock();
                            }
                        },
                        "state-lock-holder");
        holder.setDaemon(true);
        Thread waiter =
                new Thread(
                        () -> {
                            try {
                                try {
                                    GrugStateLock.lock();
                                } finally {
                                    GrugStateLock.unlock();
                                }
                            } catch (RuntimeException e) {
                                thrown.set(e);
                            }
                            finished.countDown();
                        },
                        "state-lock-waiter");
        waiter.setDaemon(true);

        holder.start();
        assertTrue(held.await(2, TimeUnit.SECONDS), "the holder never took the lock");
        waiter.start();
        try {
            assertTrue(
                    finished.await(5, TimeUnit.SECONDS), "the waiter never gave its unlock back");
        } finally {
            release.countDown();
        }
        waiter.join(2_000);
        holder.join(2_000);

        Throwable error = thrown.get();
        assertTrue(error instanceof IllegalStateException, String.valueOf(error));
        assertTrue(error.getMessage() != null, "the fatal was replaced by " + error);
        assertTrue(
                error.getMessage().contains("was held by state-lock-holder ("), error.getMessage());
    }

    /**
     * A thread parked outside a released wait takes its hold back after the window closes. When
     * another thread keeps the lock past the gate, that reacquisition names the holder, and the
     * caller's unlock must not replace the report.
     */
    @Test
    void aWaiterWhoseWindowReacquireRunsOutKeepsTheFatal() throws Exception {
        GrugStateLock.gateTimeoutMillis = 2_000;
        CountDownLatch ownerMayUnlock = new CountDownLatch(1);
        CountDownLatch waiterFinished = new CountDownLatch(1);
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        AtomicReference<Throwable> ownerFailure = new AtomicReference<>();
        Thread neverAdmitted = new Thread(() -> {}, "state-lock-never-admitted");
        Thread waiter =
                new Thread(
                        () -> {
                            try {
                                try {
                                    GrugStateLock.lock();
                                } finally {
                                    GrugStateLock.unlock();
                                }
                            } catch (RuntimeException e) {
                                thrown.set(e);
                            }
                            waiterFinished.countDown();
                        },
                        "state-lock-waiter");
        waiter.setDaemon(true);
        Thread owner =
                new Thread(
                        () -> {
                            try {
                                GrugStateLock.lock();
                                try {
                                    GrugStateLock.runReleased(
                                            () -> {
                                                waiter.start();
                                                try {
                                                    long deadline =
                                                            System.nanoTime()
                                                                    + TimeUnit.SECONDS.toNanos(5);
                                                    while (!isParkedOutsideWindow(waiter)) {
                                                        if (System.nanoTime() > deadline) {
                                                            throw new AssertionError(
                                                                    "the waiter never parked"
                                                                            + " outside the"
                                                                            + " window");
                                                        }
                                                        Thread.sleep(5);
                                                    }
                                                } catch (InterruptedException e) {
                                                    Thread.currentThread().interrupt();
                                                }
                                            },
                                            neverAdmitted);
                                    // Reacquired here, with the window closed, and held past the
                                    // waiter's gate.
                                    ownerMayUnlock.await();
                                } finally {
                                    GrugStateLock.unlock();
                                }
                            } catch (Throwable e) {
                                ownerFailure.set(e);
                            }
                        },
                        "state-lock-owner");
        owner.setDaemon(true);

        owner.start();
        assertTrue(
                waiterFinished.await(10, TimeUnit.SECONDS),
                "the waiter never gave its unlock back");
        ownerMayUnlock.countDown();
        owner.join(5_000);
        waiter.join(2_000);

        assertNull(ownerFailure.get(), String.valueOf(ownerFailure.get()));
        Throwable error = thrown.get();
        assertTrue(error instanceof IllegalStateException, String.valueOf(error));
        assertTrue(error.getMessage() != null, "the fatal was replaced by " + error);
        assertTrue(
                error.getMessage().contains("was held by state-lock-owner ("), error.getMessage());
    }

    /** Whether a thread is parked in the released wait rather than on the lock itself. */
    private static boolean isParkedOutsideWindow(Thread thread) {
        for (StackTraceElement frame : thread.getStackTrace()) {
            if (frame.getMethodName().equals("waitOutsideWindow")) return true;
        }
        return false;
    }

    /**
     * The repeated form of the hang #2405 reports: under constant contention every acquisition
     * finishes, and none stays parked past the gate. The run that failed parked its render and
     * server threads for 33 minutes, so this repeats a short hold and an acquisition many times and
     * checks that no waiter is left behind.
     */
    @Test
    void noAcquisitionStaysParkedPastTheGateUnderRepeatedContention() throws Exception {
        for (int round = 0; round < 100; round++) {
            CountDownLatch held = new CountDownLatch(1);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            Thread holder =
                    new Thread(
                            () -> {
                                GrugStateLock.lock();
                                held.countDown();
                                try {
                                    Thread.sleep(1);
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                } finally {
                                    GrugStateLock.unlock();
                                }
                            });
            Thread waiter =
                    new Thread(
                            () -> {
                                try {
                                    GrugStateLock.lock();
                                    GrugStateLock.unlock();
                                } catch (RuntimeException e) {
                                    failure.set(e);
                                }
                            });
            holder.start();
            assertTrue(held.await(2, TimeUnit.SECONDS), "round " + round + " never held the lock");
            waiter.start();
            waiter.join(10_000);
            holder.join(10_000);
            assertFalse(
                    waiter.isAlive(),
                    "round " + round + " left an acquisition parked past the gate");
            assertNull(failure.get(), "round " + round + ": " + failure.get());
        }
    }

    /**
     * A .grug file that changed while a call waited on another thread made the watcher's poll on
     * that thread panic in the engine, so the poll does nothing until the call has finished.
     */
    @Test
    void theWatcherDefersItsPollWhileACallIsSuspended() {
        long savedStatePtr = Grug.statePtr;
        // No poll may reach the engine with this, which is what the test is about.
        Grug.statePtr = 12345L;
        GrugStateLock.lock();
        try {
            GrugStateLock.runReleased(
                    () -> {
                        assertTrue(GrugStateLock.hasSuspendedCall());
                        assertArrayEquals(new String[0], GrugModsWatcher.update(null));
                    },
                    Thread.currentThread());
            assertFalse(GrugStateLock.hasSuspendedCall(), "the call resumed");
            GrugStateLock.runReleased(
                    () -> assertTrue(GrugStateLock.hasSuspendedCall(), "an ungated wait too"));
        } finally {
            GrugStateLock.unlock();
            Grug.statePtr = savedStatePtr;
        }
        GrugStateLock.runReleased(
                () -> assertFalse(GrugStateLock.hasSuspendedCall(), "no call to suspend"));
    }
}
