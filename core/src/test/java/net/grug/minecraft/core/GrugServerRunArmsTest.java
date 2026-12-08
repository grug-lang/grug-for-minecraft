package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** The decisions of a dedicated server's run loop, as pure functions. */
class GrugServerRunArmsTest {
    @Test
    void finishedLineNamesTheVerdict() {
        assertEquals(
                "[GRUG CI] The server run finished: passed.", GrugServerRunArms.finishedLine(true));
        assertEquals(
                "[GRUG CI] The server run finished: failed.",
                GrugServerRunArms.finishedLine(false));
    }

    @Test
    void startWhenReadyTakesAllFourWorldAndRunnerCombinations() {
        // A runner that exists is kept whether the world is ready, and the world is not asked.
        AtomicBoolean asked = new AtomicBoolean();
        assertEquals(
                "running",
                GrugServerRunArms.startWhenReady(
                        "running",
                        () -> {
                            asked.set(true);
                            return true;
                        },
                        () -> "started"));
        assertEquals(
                "running",
                GrugServerRunArms.startWhenReady("running", () -> false, () -> "started"));
        assertFalse(asked.get(), "a started run asked the world");

        // No runner yet: a ready world starts one, and a world not ready waits for the next tick.
        assertEquals(
                "started", GrugServerRunArms.startWhenReady(null, () -> true, () -> "started"));
        assertNull(GrugServerRunArms.startWhenReady(null, () -> false, () -> "started"));
    }

    @Test
    void eitherHoldsWhenOneDoes() {
        assertTrue(GrugServerRunArms.either(true, false));
        assertTrue(GrugServerRunArms.either(false, true));
        assertFalse(GrugServerRunArms.either(false, false));
    }

    @Test
    void withPresentActsOnlyWhenBothAreThere() {
        List<String> acted = new ArrayList<>();

        GrugServerRunArms.withPresent("server", s -> s + "!", acted::add);
        GrugServerRunArms.withPresent((String) null, s -> "never", acted::add);
        GrugServerRunArms.withPresent("server", s -> (String) null, acted::add);

        assertEquals(List.of("server!"), acted);
    }

    @Test
    void whenPresentActsOnlyWhenTheValueIsThere() {
        List<String> acted = new ArrayList<>();

        GrugServerRunArms.whenPresent("value", acted::add);
        GrugServerRunArms.whenPresent((String) null, acted::add);

        assertEquals(List.of("value"), acted);
    }

    @Test
    void aHeightIsRoundedToAMillionth() {
        assertEquals(71.0, GrugServerRunArms.roundedHeight(70.9999999), 0.0);
    }

    @Test
    void holdPicksTheHeightThenTheFloorThenNothing() {
        List<String> held = new ArrayList<>();

        // Well under the held height: the height wins even though the floor is also above them.
        GrugServerRunArms.hold(
                "p",
                true,
                70.0,
                60.0,
                0.25,
                65.0,
                p -> held.add("height"),
                (p, f) -> held.add("floor"));
        // Within the tolerance of the held height, but under the floor, which the arm is handed.
        GrugServerRunArms.hold(
                "p",
                true,
                70.0,
                69.9,
                0.25,
                70.5,
                p -> held.add("height"),
                (p, f) -> held.add("floor " + f));
        // A held height of 0 is a real height, so the height arm runs when the feet fall under it.
        GrugServerRunArms.hold(
                "p",
                true,
                0.0,
                -0.5,
                0.25,
                -1.0,
                p -> held.add("height at 0"),
                (p, f) -> held.add("floor"));
        // No held height yet, under the floor.
        GrugServerRunArms.hold(
                "p",
                false,
                0.0,
                60.0,
                0.25,
                65.0,
                p -> held.add("height"),
                (p, f) -> held.add("floor"));
        // On the floor, at the held height.
        GrugServerRunArms.hold(
                "p",
                true,
                70.0,
                70.0,
                0.25,
                70.0,
                p -> held.add("height"),
                (p, f) -> held.add("floor"));

        assertEquals(List.of("height", "floor 70.5", "height at 0", "floor"), held);
    }

    @Test
    void guardHandsOverWhatATaskThrew() {
        List<String> failed = new ArrayList<>();

        GrugServerRunArms.guard(() -> {}, t -> failed.add("no"));
        GrugServerRunArms.guard(
                () -> {
                    throw new IllegalStateException("boom");
                },
                t -> failed.add(t.getMessage()));

        assertEquals(List.of("boom"), failed);
    }

    @Test
    void stepStartsThenTicksOnceTheWorldIsReady() {
        List<String> ticked = new ArrayList<>();

        // A world not ready yet ticks nothing and starts nothing.
        assertNull(
                GrugServerRunArms.step(
                        null, () -> false, () -> "started", ticked::add, t -> ticked.add("fail")));
        assertEquals(List.of(), ticked);

        // A ready world starts the run and ticks it in the same step.
        assertEquals(
                "started",
                GrugServerRunArms.step(
                        null, () -> true, () -> "started", ticked::add, t -> ticked.add("fail")));
        assertEquals(List.of("started"), ticked);

        // A run that already exists is ticked without asking the world again.
        assertEquals(
                "running",
                GrugServerRunArms.step(
                        "running",
                        () -> false,
                        () -> "started",
                        ticked::add,
                        t -> ticked.add("fail")));
        assertEquals(List.of("started", "running"), ticked);
    }

    @Test
    void stepHandsAThrowingStartToTheFailure() {
        List<String> failed = new ArrayList<>();
        List<String> ticked = new ArrayList<>();

        // This is the GRUG_CI_TESTS case: the runner's constructor throws, and without the guard
        // the throw would leave the step and crash the tick that started the run.
        assertNull(
                GrugServerRunArms.<String>step(
                        null,
                        () -> true,
                        () -> {
                            throw new IllegalStateException("no such test");
                        },
                        ticked::add,
                        t -> failed.add(t.getMessage())));

        assertEquals(List.of("no such test"), failed);
        assertEquals(List.of(), ticked);
    }

    @Test
    void stepHandsAThrowingTickToTheFailureAndKeepsTheRun() {
        List<String> failed = new ArrayList<>();

        assertEquals(
                "running",
                GrugServerRunArms.step(
                        null,
                        () -> true,
                        () -> "running",
                        run -> {
                            throw new IllegalStateException("room build failed");
                        },
                        t -> failed.add(t.getMessage())));

        assertEquals(List.of("room build failed"), failed);
    }
}
