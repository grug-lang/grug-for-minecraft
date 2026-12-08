package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

/** Covers the light comparison and the debt a room rebuild leaves in {@link GrugLightSync}. */
class GrugLightSyncTest {

    /** A section that is all one light level, which is all a test needs to tell them apart. */
    private static byte[] layer(int level) {
        byte[] bytes = new byte[2048];
        java.util.Arrays.fill(bytes, (byte) (level << 4 | level));
        return bytes;
    }

    @Test
    void aBatchThatPublishesAroundTheSettledCheckIsNotTheRoomsLight() {
        // The section the room's light is read for: its light before the light thread's batch, its
        // light once the batch has published, and the copy the client holds while the packet has
        // not reached it. Only the batch changes the section, so the two fingerprints differ.
        long beforeBatch = GrugLightSync.lightFingerprint(layer(4));
        long afterBatch = GrugLightSync.lightFingerprint(layer(12));
        long clientCopy = beforeBatch;

        // The trigger: the batch publishes between the sample and the settled check that follows
        // it, so the check answers that the engine is done while the sample holds the light from
        // before the batch, and the client holds it too. A comparison built on that one sample
        // answered true for a room the next frame draws a light step brighter (#1248).
        long sampledBeforeTheCheck = beforeBatch;
        assertTrue(
                GrugLightSync.lightApplied(
                        true, sampledBeforeTheCheck, sampledBeforeTheCheck, clientCopy),
                "The pre-batch light on both sides is what the old order compared.");

        // The wait's order takes the sample after the check, and a second one after that, so a
        // batch that publishes anywhere around the check leaves the two samples different and the
        // answer stays false.
        assertFalse(
                GrugLightSync.lightApplied(true, beforeBatch, afterBatch, clientCopy),
                "A batch that published between the samples is not a settled room.");
        // The samples agree once the batch is in both of them, and the client has not been sent it.
        assertFalse(
                GrugLightSync.lightApplied(true, afterBatch, afterBatch, clientCopy),
                "A client that was not sent the batch's light does not hold the room's.");
        // Both samples and the client holding the batch's light is the room's settled light.
        assertTrue(GrugLightSync.lightApplied(true, afterBatch, afterBatch, afterBatch));
        // The engine taking on work after the samples leaves the answer false however they agree,
        // because a second batch can still change the section before a frame is drawn.
        assertFalse(GrugLightSync.lightApplied(false, afterBatch, afterBatch, afterBatch));
        // A client that cannot verify its copy answers -1, which is read as applied so a loader
        // whose client cannot reproduce the world's light does not wait until its deadline (#1240).
        assertTrue(GrugLightSync.lightApplied(true, afterBatch, afterBatch, -1));
        // A column the client was never sent answers -2, which is not applied even when both
        // samples agree: two empty sections are not a room the client can draw (#1242).
        assertFalse(
                GrugLightSync.lightApplied(
                        true, afterBatch, afterBatch, GrugClientLight.NOT_RECEIVED));
        assertFalse(
                GrugLightSync.lightApplied(true, 0, 0, GrugClientLight.NOT_RECEIVED),
                "An unlit world section the client was never sent still has no client copy.");
        // A world with no level to sample holds no section, so -1 there is still false.
        assertFalse(GrugLightSync.lightApplied(true, -1, -1, -1));
    }

    @Test
    void everyCombinationOfTwoSectionAnswersIsComparedByWhatItHolds() {
        byte[] lit = layer(13);
        byte[] dim = layer(4);
        byte[] dark = layer(0);
        byte[] other = new byte[2048];
        other[777] = 12;

        // Both sides missing a layer is no light on either side.
        assertTrue(GrugLightSync.lightsMatch(null, null));
        // A level that never stored a layer holds no light, which is what a zero layer holds too.
        assertTrue(GrugLightSync.lightsMatch(null, dark));
        assertTrue(GrugLightSync.lightsMatch(dark, null));
        // A missing layer is not a lit one.
        assertFalse(GrugLightSync.lightsMatch(null, lit));
        assertFalse(GrugLightSync.lightsMatch(lit, null));
        assertFalse(GrugLightSync.lightsMatch(dim, lit));
        assertFalse(GrugLightSync.lightsMatch(lit, dim));
        // The same light in two layers is the same light.
        assertTrue(GrugLightSync.lightsMatch(lit, lit));
        assertTrue(GrugLightSync.lightsMatch(dim, dim));
        assertTrue(GrugLightSync.lightsMatch(other, other.clone()));
        assertFalse(GrugLightSync.lightsMatch(other, dark));
    }

    @Test
    void aFingerprintIsTheSameForTheSameLightAndZeroForNoLight() {
        byte[] lit = layer(13);
        byte[] dim = layer(4);
        byte[] dark = layer(0);
        byte[] other = new byte[2048];
        other[777] = 12;
        other[2047] = 3;

        // No layer and a layer that holds no light are the same answer, as lightsMatch says.
        assertEquals(0, GrugLightSync.lightFingerprint(null));
        assertEquals(0, GrugLightSync.lightFingerprint(dark));
        // The same light gives the same fingerprint, including for two copies of one layer.
        assertEquals(
                GrugLightSync.lightFingerprint(lit), GrugLightSync.lightFingerprint(lit.clone()));
        assertEquals(
                GrugLightSync.lightFingerprint(other),
                GrugLightSync.lightFingerprint(other.clone()));
        // A different light gives a different one, so a stale copy does not match by accident.
        assertFalse(GrugLightSync.lightFingerprint(lit) == GrugLightSync.lightFingerprint(dim));
        assertFalse(GrugLightSync.lightFingerprint(other) == GrugLightSync.lightFingerprint(lit));
        assertFalse(GrugLightSync.lightFingerprint(other) == 0);
        // It fits a double exactly, which is how a control message carries it.
        assertTrue(GrugLightSync.lightFingerprint(other) >>> 53 == 0);
        assertEquals(
                GrugLightSync.lightFingerprint(other),
                (long) (double) GrugLightSync.lightFingerprint(other));
    }

    @Test
    void aLevelFingerprintIsTheSameForTheSameLightAndZeroForNoLight() {
        // One section read level by level, as the four older loaders answer it: a section whose
        // levels are all the same, one that is dark, and one with two lit cells.
        GrugLightSync.BlockLight lit = (x, y, z) -> 13;
        GrugLightSync.BlockLight dim = (x, y, z) -> 4;
        GrugLightSync.BlockLight dark = (x, y, z) -> 0;
        GrugLightSync.BlockLight other =
                (x, y, z) ->
                        x == 3 && y == 4 && z == 5 ? 12 : (x == 15 && y == 0 && z == 1 ? 3 : 0);

        // No light at all is 0, as the byte fingerprint says of a missing and of a zero layer.
        assertEquals(0, GrugLightSync.lightFingerprint(0, 0, 0, dark));
        // The same light gives the same fingerprint, whatever the section is.
        assertEquals(
                GrugLightSync.lightFingerprint(0, 0, 0, lit),
                GrugLightSync.lightFingerprint(7, -3, 11, lit));
        assertEquals(
                GrugLightSync.lightFingerprint(0, 0, 0, other),
                GrugLightSync.lightFingerprint(0, 0, 0, other));
        // A different light gives a different one.
        assertFalse(
                GrugLightSync.lightFingerprint(0, 0, 0, lit)
                        == GrugLightSync.lightFingerprint(0, 0, 0, dim));
        assertFalse(
                GrugLightSync.lightFingerprint(0, 0, 0, other)
                        == GrugLightSync.lightFingerprint(0, 0, 0, lit));
        assertFalse(GrugLightSync.lightFingerprint(0, 0, 0, other) == 0);
        // The same section read one block over is a different section, so its origin is used.
        assertFalse(
                GrugLightSync.lightFingerprint(0, 0, 0, other)
                        == GrugLightSync.lightFingerprint(0, 0, 1, other));
        // It fits a double exactly, which is how a control message carries it.
        assertTrue(GrugLightSync.lightFingerprint(0, 0, 0, other) >>> 53 == 0);
        assertEquals(
                GrugLightSync.lightFingerprint(0, 0, 0, other),
                (long) (double) GrugLightSync.lightFingerprint(0, 0, 0, other));
    }

    @Test
    void theHighestLevelIsLitInBothFormsAndALevelAboveItMasksToNothing() {
        GrugLightSync.BlockLight highest = (x, y, z) -> 15;
        long fifteen = GrugLightSync.lightFingerprint(0, 0, 0, highest);

        // 15 is the highest level a nibble holds, so the level form calls the section lit and keeps
        // it apart from the level below, as the byte form does for the layer that holds it. Both
        // forms answer the same question about the same section even though they hash different
        // numbers: 4096 levels here, 2048 packed bytes there.
        assertFalse(fifteen == 0);
        assertEquals(fifteen, GrugLightSync.lightFingerprint(0, 0, 0, highest));
        assertFalse(fifteen == GrugLightSync.lightFingerprint(0, 0, 0, (x, y, z) -> 14));
        assertFalse(GrugLightSync.lightFingerprint(layer(15)) == 0);
        assertFalse(
                GrugLightSync.lightFingerprint(layer(15))
                        == GrugLightSync.lightFingerprint(layer(14)));
        assertTrue(fifteen >>> 53 == 0);

        // 16 is one above what a nibble holds, and the fold keeps a level's low four bits, so a
        // section of it is dark rather than lit with a sixteenth light.
        assertEquals(0, GrugLightSync.lightFingerprint(0, 0, 0, (x, y, z) -> 16));
        // The same mask on a lit section drops the stray bit instead of adding a different light.
        assertEquals(
                GrugLightSync.lightFingerprint(
                        0, 0, 0, (x, y, z) -> x == 3 && y == 4 && z == 5 ? 19 : 0),
                GrugLightSync.lightFingerprint(
                        0, 0, 0, (x, y, z) -> x == 3 && y == 4 && z == 5 ? 3 : 0));
    }

    @Test
    void aBoxOwesEverySectionItCoversIncludingTheOnesBeforeZero() {
        GrugLightSync sync = new GrugLightSync();
        // A box from -3 to 3 in x and z and from 62 to 79 in y: one section each way in x and z
        // (the sections either side of zero) and two in y.
        sync.oweBox(-3, 62, -3, 3, 79, 3);

        assertEquals(2 * 2 * 2, sync.pendingSections());
    }

    @Test
    void aClosedBoxOwesOneSection() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(1, 1, 1, 2, 2, 2);

        assertEquals(1, sync.pendingSections());
    }

    @Test
    void theDebtIsForgottenOnceTheClientHoldsEverySectionAndTheLightHasHeldStill() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(4, 64, 4, 4, 64, 4);
        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();

        // The world has light for the section (0, 4, 0) the box is in, and the client has not been
        // told about it yet.
        simulated.put(key(0, 4, 0), layer(14));
        assertFalse(sync.settled(lookup(simulated), lookup(client)));
        assertEquals(1, sync.pendingSections());

        // The client's copy catches up. The answer is true, because the client holds the world's
        // light now, but the debt stays for the answers a later packet can land in.
        client.put(key(0, 4, 0), layer(14));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(1, sync.pendingSections());
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS - 1; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
            assertEquals(1, sync.pendingSections(), "answer " + answer);
        }

        // The run of unchanged answers completes and the debt is forgotten.
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(0, sync.pendingSections());

        // A later change is not owed by this rebuild: the next rebuild owes it.
        simulated.put(key(0, 4, 0), layer(3));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
    }

    @Test
    void everySectionHasToMatchBeforeTheDebtIsForgotten() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(0, 64, 0, 16, 64, 0);

        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();
        simulated.put(key(0, 4, 0), layer(14));
        simulated.put(key(1, 4, 0), layer(9));
        client.put(key(0, 4, 0), layer(14));

        assertFalse(sync.settled(lookup(simulated), lookup(client)));
        assertEquals(2, sync.pendingSections());

        client.put(key(1, 4, 0), layer(9));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(2, sync.pendingSections());
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
        }
        assertEquals(0, sync.pendingSections());
    }

    @Test
    void aClientLightThatChangesAfterAMatchIsComparedAgainAndRestartsTheRun() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(4, 64, 4, 4, 64, 4);
        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();
        simulated.put(key(0, 4, 0), layer(14));
        client.put(key(0, 4, 0), layer(14));

        // The first answer matches, and the debt is kept: the later packet the far-wall capture
        // met after a match is still compared instead of being invisible.
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(1, sync.pendingSections(), "the match alone does not forget the debt");

        // A packet that lands after the match moves the client's light one step off the world's.
        // On main the debt was already forgotten here, so this call answered true and the run
        // stayed settled; the far-wall capture then held that light step.
        client.put(key(0, 4, 0), layer(13));
        assertFalse(sync.settled(lookup(simulated), lookup(client)));
        assertEquals(1, sync.pendingSections());

        // The packet holding the world's light lands, and the run starts again from it rather than
        // from the answers before that packet.
        client.put(key(0, 4, 0), layer(14));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS - 1; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
            assertEquals(1, sync.pendingSections(), "answer " + answer);
        }
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(0, sync.pendingSections());
    }

    @Test
    void aSecondLightBatchInsideTheRunStartsItAgain() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(4, 64, 4, 4, 64, 4);
        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();
        simulated.put(key(0, 4, 0), layer(14));
        client.put(key(0, 4, 0), layer(14));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);

        // The light engine publishes a second batch: the world's section moves, so the client's
        // copy is off it until the packet lands, and that answer answers false.
        simulated.put(key(0, 4, 0), layer(12));
        assertFalse(sync.settled(lookup(simulated), lookup(client)));

        // The client follows the batch. It matches the world now, but its bytes changed, so the
        // run starts again and the debt is not forgotten on this answer.
        client.put(key(0, 4, 0), layer(12));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(1, sync.pendingSections());
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS - 1; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
            assertEquals(1, sync.pendingSections(), "answer " + answer);
        }
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(0, sync.pendingSections());
    }

    @Test
    void aLightThatHoldsStillWhileTheRestOfTheAnswerDoesNotIsNotCounted() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(4, 64, 4, 4, 64, 4);
        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();
        simulated.put(key(0, 4, 0), layer(14));
        client.put(key(0, 4, 0), layer(14));

        // The caller asks once per test tick while the rest of the answer (the server's queues, the
        // hand or the client's frames) is false. The runner runs up to ten test ticks for one frame
        // and a capture needs two idle frames, so twenty ticks can pass with the light already
        // matching and holding still. None of them may advance the run.
        for (int tick = 0; tick < 20; tick++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(false);
            assertEquals(1, sync.pendingSections(), "tick " + tick);
        }

        // The whole answer turns true for the five polls a capture waits through. The debt is still
        // owed, so all five compare light rather than the run having completed on the ticks above.
        for (int answer = 0; answer < 5; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
            assertEquals(1, sync.pendingSections(), "answer " + answer);
        }

        // A packet then lands and moves the client's light one step off the world's, so this answer
        // compares it and answers false. The previous class had forgotten the debt after the eighth
        // tick above, so neither this comparison nor the five before it happened.
        client.put(key(0, 4, 0), layer(13));
        assertFalse(sync.settled(lookup(simulated), lookup(client)));

        // The packet that holds the world's light lands. Its bytes moved, so this match starts the
        // run again rather than counting toward it.
        client.put(key(0, 4, 0), layer(14));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(1, sync.pendingSections());
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS - 1; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
            assertEquals(1, sync.pendingSections(), "answer " + answer);
        }
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        assertEquals(0, sync.pendingSections());
    }

    @Test
    void aChangeAfterTheDebtWasForgottenIsTheNextRebuildsToOwe() {
        GrugLightSync sync = new GrugLightSync();
        sync.oweBox(4, 64, 4, 4, 64, 4);
        Map<Long, byte[]> simulated = new HashMap<>();
        Map<Long, byte[]> client = new HashMap<>();
        simulated.put(key(0, 4, 0), layer(14));
        client.put(key(0, 4, 0), layer(14));

        // The run of unchanged answers completes, which is the one point at which the debt goes.
        assertTrue(sync.settled(lookup(simulated), lookup(client)));
        sync.settledAnswer(true);
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS; answer++) {
            assertTrue(sync.settled(lookup(simulated), lookup(client)));
            sync.settledAnswer(true);
        }
        assertEquals(0, sync.pendingSections());

        // A change after that is not watched, by design: this rebuild's light has settled, and the
        // next rebuild owes its own sections. The answer stays true for the same reason.
        client.put(key(0, 4, 0), layer(3));
        assertTrue(sync.settled(lookup(simulated), lookup(client)));

        // A rebuild that touches the section owes it again, so the next change is watched.
        sync.oweBox(4, 64, 4, 4, 64, 4);
        assertEquals(1, sync.pendingSections());
        assertFalse(sync.settled(lookup(simulated), lookup(client)));
    }

    @Test
    void nothingOwedIsSettled() {
        GrugLightSync sync = new GrugLightSync();

        assertTrue(sync.settled((x, y, z) -> null, (x, y, z) -> null));
        // Completing an empty answer does nothing, as the caller does after the debt cleared.
        sync.settledAnswer(true);
        assertEquals(0, sync.pendingSections());
    }

    /** A section position packed the way {@link GrugLightSync} packs one. */
    private static long key(int sectionX, int sectionY, int sectionZ) {
        return ((long) (sectionX & 0x3FFFFFF) << 38)
                | ((long) (sectionY & 0xFFF) << 26)
                | (sectionZ & 0x3FFFFFF);
    }

    /** A reader that answers from a map keyed by the packed section position. */
    private static GrugLightSync.SectionLight lookup(Map<Long, byte[]> sections) {
        return (x, y, z) -> sections.get(key(x, y, z));
    }

    @Test
    void aServerAsksItsClientOnlyWithASectionAndAStarter() {
        org.junit.jupiter.api.Assertions.assertTrue(GrugLightSync.mayAsk(0, true));
        org.junit.jupiter.api.Assertions.assertTrue(GrugLightSync.mayAsk(5, true));
        org.junit.jupiter.api.Assertions.assertFalse(GrugLightSync.mayAsk(-1, true), "no section");
        org.junit.jupiter.api.Assertions.assertFalse(GrugLightSync.mayAsk(5, false), "no starter");
        org.junit.jupiter.api.Assertions.assertFalse(GrugLightSync.mayAsk(-1, false));
    }

    @Test
    void aStaleSkyFieldChangesTheTwoFieldFingerprintThatTheBlockOnlyOneCannotSee() {
        GrugLightSync.BlockLight none = (x, y, z) -> 0;
        GrugLightSync.BlockLight open = (x, y, z) -> 15;
        // The stale copy of #1695: block light 0 everywhere, sky 15 on the client and 0 on the
        // server. The one-field fingerprint of both is 0, the two-field one tells them apart.
        long server = GrugLightSync.lightFingerprint(0, 0, 0, none, none);
        long client = GrugLightSync.lightFingerprint(0, 0, 0, none, open);
        assertEquals(0, server);
        assertEquals(0, GrugLightSync.lightFingerprint(0, 0, 0, none));
        assertFalse(client == 0);
        assertEquals(client, GrugLightSync.lightFingerprint(0, 0, 0, none, open));
        // The fields are kept apart: sky 15 is not block 15, and a sky level of 14 is another
        // light.
        assertFalse(client == GrugLightSync.lightFingerprint(0, 0, 0, open, none));
        assertFalse(client == GrugLightSync.lightFingerprint(0, 0, 0, none, (x, y, z) -> 14));
        // A level above a nibble is masked in the sky field as in the block one.
        assertEquals(0, GrugLightSync.lightFingerprint(0, 0, 0, none, (x, y, z) -> 16));
    }
}
