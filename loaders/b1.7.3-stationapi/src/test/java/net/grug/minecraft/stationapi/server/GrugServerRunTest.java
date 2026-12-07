package net.grug.minecraft.stationapi.server;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

/**
 * The gate in front of the tick-head hold (#2395).
 *
 * <p>The mixin passes the run's own player, but {@code testPlayer} answers with the first player
 * who joined until a starter exists, so the hold itself has to ignore every player until a run has
 * started; otherwise an ordinary player on a server that never started one is teleported every game
 * tick. A unit test has no joined player to hand the hold, so the only value it can pass before a
 * run is none, and the hold must return before it touches that player.
 */
class GrugServerRunTest {

    @Test
    void theTickHeadHoldDoesNothingBeforeARunHasStarted() {
        assertDoesNotThrow(
                () -> GrugServerRun.holdBeforeGameTick(null),
                "before a run has started the hold must not reach for the player");
    }
}
