package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

class GrugServerParkTest {
    private final AtomicLong now = new AtomicLong();

    /** Time passes by the whole wait, so a wait nobody answers ends at its deadline. */
    private GrugServerPark timingOut() {
        return new GrugServerPark(now::get, (monitor, nanos) -> now.addAndGet(nanos));
    }

    @Test
    void aStoppedParkNeitherParksNorIsTaken() {
        GrugServerPark park = timingOut();
        park.park();
        assertFalse(park.take());
        assertTrue(now.get() == 0);
    }

    @Test
    void aClientGivesUpOnAServerThatDoesNotPark() {
        GrugServerPark park = timingOut();
        park.start();
        assertFalse(park.take());
        assertTrue(now.get() == GrugServerPark.TAKE_TIMEOUT_NANOS);
    }

    @Test
    void aServerGoesOnWithoutAClient() {
        GrugServerPark park = timingOut();
        park.start();
        park.park();
        assertTrue(now.get() == GrugServerPark.PARK_TIMEOUT_NANOS);
    }

    @Test
    void aParkedServerIsTakenAndReleased() {
        GrugServerPark[] park = new GrugServerPark[1];
        boolean[] took = {false};
        park[0] =
                new GrugServerPark(
                        now::get,
                        (monitor, nanos) -> {
                            // Stands for the client thread arriving while the server waits, then
                            // taking longer than the park's own deadline before it releases.
                            if (!took[0]) {
                                took[0] = park[0].take();
                            } else {
                                now.addAndGet(2 * GrugServerPark.PARK_TIMEOUT_NANOS);
                                park[0].release();
                            }
                        });
        park[0].start();
        park[0].park();
        assertTrue(took[0]);
    }

    @Test
    void aParkWhoseDeadlinePassesBetweenReadingsNeverWaitsForLessThanANanosecond() {
        // The deadline is taken at 0, the first check is one nanosecond short of it, and every
        // later reading is half a millisecond past it: a second reading would ask for a negative
        // wait, which the monitor turns into one that never ends.
        long timeout = GrugServerPark.PARK_TIMEOUT_NANOS;
        long[] readings = {0, timeout - 1, timeout + 500_000};
        int[] read = {0};
        List<Long> waits = new ArrayList<Long>();
        GrugServerPark park =
                new GrugServerPark(
                        () -> readings[Math.min(read[0]++, readings.length - 1)],
                        (monitor, nanos) -> waits.add(nanos));
        park.start();
        park.park();
        assertEquals(Arrays.asList(1L), waits);
    }

    @Test
    void stoppingLetsAParkedServerGo() {
        GrugServerPark[] park = new GrugServerPark[1];
        park[0] = new GrugServerPark(now::get, (monitor, nanos) -> park[0].stop());
        park[0].start();
        park[0].park();
        assertFalse(park[0].take());
    }

    @Test
    void anInterruptEndsBothWaits() {
        GrugServerPark park =
                new GrugServerPark(
                        now::get,
                        (monitor, nanos) -> {
                            throw new InterruptedException();
                        });
        park.start();
        assertFalse(park.take());
        assertTrue(Thread.interrupted());
        park.park();
        assertTrue(Thread.interrupted());
    }

    @Test
    void theDefaultConstructorWaitsOnTheRealClock() {
        GrugServerPark park = new GrugServerPark();
        park.start();
        assertFalse(park.take());
        park.stop();
    }
}
