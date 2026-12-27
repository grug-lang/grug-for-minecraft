package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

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
