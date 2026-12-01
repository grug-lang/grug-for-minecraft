package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The decision a forwarded settle wait makes between asking the client again and answering from the
 * revision it already answered for (#1086). Pure, so every combination is covered here rather than
 * only the one a run's timing happens to reach.
 */
class GrugSettledRevisionTest {
    @Test
    void anAnswerHoldsOnlyForTheRevisionItWasGivenAt() {
        GrugSettledRevision settled = new GrugSettledRevision();
        assertFalse(settled.answeredSettled(1, 0), "nothing has been answered yet");

        settled.record(7, 0, true);
        assertTrue(settled.answeredSettled(7, 0));
        assertFalse(settled.answeredSettled(8, 0), "a later revision has not been answered");
        assertFalse(settled.answeredSettled(6, 0), "an earlier revision has been left behind");

        settled.record(8, 0, false);
        assertFalse(settled.answeredSettled(8, 0), "an unsettled answer is not a settled one");
        assertFalse(settled.answeredSettled(7, 0), "the revision moved with the answer");
    }

    @Test
    void anAnswerHoldsOnlyForTheScreenItWasGivenAt() {
        GrugSettledRevision settled = new GrugSettledRevision();
        settled.record(7, 2, true);

        assertTrue(settled.answeredSettled(7, 2));
        assertFalse(settled.answeredSettled(7, 3), "a screen that moved is a new question");
        assertFalse(settled.answeredSettled(7, 1), "an earlier screen's answer is left behind");

        settled.record(7, 3, true);
        assertTrue(settled.answeredSettled(7, 3));
        assertFalse(settled.answeredSettled(7, 2), "the screen moved with the answer");
    }

    @Test
    void forgettingAnAnswerAsksAgainAtTheSameRevision() {
        GrugSettledRevision settled = new GrugSettledRevision();
        settled.record(3, 0, true);
        assertTrue(settled.answeredSettled(3, 0));

        settled.forget();
        assertFalse(settled.answeredSettled(3, 0));
    }

    @Test
    void theQueuedChangesAreFlushedOncePerRevision() {
        GrugSettledRevision settled = new GrugSettledRevision();
        assertTrue(settled.needsFlush(4), "nothing has been flushed yet");

        settled.flushed(4);
        assertFalse(settled.needsFlush(4), "a repeat ask at the same revision sends nothing");
        assertTrue(settled.needsFlush(5), "a later revision's changes have not been sent");

        settled.flushed(5);
        settled.record(5, 0, false);
        assertFalse(settled.needsFlush(5), "an unsettled answer still had its changes sent");
        assertFalse(settled.answeredSettled(5, 0));
    }

    @Test
    void forgettingAnAnswerAlsoFlushesTheRevisionAgain() {
        GrugSettledRevision settled = new GrugSettledRevision();
        settled.flushed(3);
        assertFalse(settled.needsFlush(3));

        settled.forget();
        assertTrue(settled.needsFlush(3), "a new run sends the same revision's changes again");
    }
}
