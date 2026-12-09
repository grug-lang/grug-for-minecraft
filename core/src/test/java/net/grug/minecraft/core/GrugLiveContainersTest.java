package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

/** Covers the container a screen reads at draw time: the live one, or the one it opened on. */
class GrugLiveContainersTest {

    @Test
    void theLiveContainerIsReadWhenThePositionHoldsOne() {
        List<String> live = new ArrayList<>();
        List<String> opened = new ArrayList<>();

        assertSame(live, GrugLiveContainers.liveOr(new Object(), () -> live, List.class, opened));
    }

    @Test
    void theOpenedContainerIsReadWhenThePositionHoldsNothing() {
        List<String> opened = new ArrayList<>();

        assertSame(opened, GrugLiveContainers.liveOr(new Object(), () -> null, List.class, opened));
    }

    @Test
    void theOpenedContainerIsReadWhenThePositionHoldsAnotherKind() {
        List<String> opened = new ArrayList<>();

        assertSame(
                opened,
                GrugLiveContainers.liveOr(
                        new Object(), () -> "not a container", List.class, opened));
    }

    @Test
    void theOpenedContainerIsReadWithoutLookingAnythingUpWhenTheScreenHasNoWorld() {
        List<String> opened = new ArrayList<>();

        assertSame(
                opened,
                GrugLiveContainers.liveOr(
                        null,
                        () -> fail("a screen with no world must not look one up"),
                        List.class,
                        opened));
    }
}
