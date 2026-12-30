package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugScreenshots;

import org.junit.jupiter.api.Test;

/** Covers the frame rule in {@link GrugRenderSettle}. */
class GrugRenderSettleTest {

    @Test
    void aChangeMadeAfterTheLastFrameNeedsTwoFramesAfterIt() {
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);
        assertTrue(settle.settled());

        settle.noteBusy();

        assertFalse(settle.settled(), "The frames drawn before the change say nothing about it.");
        settle.onFrame(false, false, 0);
        assertFalse(settle.settled());
        settle.onFrame(false, false, 0);
        assertTrue(settle.settled());
    }

    @Test
    void aHandThatMovedAtTheMomentOfTheQuestionIsNotSettledAndCountsAsBusy() {
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);

        assertFalse(settle.settledNow(true, true, 0));
        assertFalse(settle.settledNow(false, true, 0), "No frame has been drawn since the rise.");
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);
        assertTrue(settle.settledNow(false, true, 0));
    }

    @Test
    void aPollWithTheHandAtRestSettlesHoweverOftenTheWorldDirtiedAChunk() {
        // #2203: the poll used to pass the renderer's dirty-chunk answer as its first argument, and
        // noteBusy() reset the count on it. The world's own simulation dirtied a visible chunk in
        // every frame interval, so the count never reached two and world_settled stayed false for
        // the whole bound while every frame was idle at its own end. The next frame drains that
        // work at its HEAD before drawing, so the poll asks only about the hand and this call is
        // the one a loader now makes: the issue's alternation with the renderer answer removed.
        // Run as it was written, with the renderer answer true every frame, it fails on the commit
        // before this fix and would fail here too, because that argument now means the hand moved.
        GrugRenderSettle settle = new GrugRenderSettle();
        for (int frame = 0; frame < 10; frame++) {
            boolean poll = settle.settledNow(false, true, 0);
            assertEquals(frame >= 2, poll, "frame=" + frame);
            settle.onFrame(false, false, 0);
        }
    }

    @Test
    void aRiseThatFinishesBeforeAFrameIsDrawnIsHeldBackByThePoll() {
        // Alpha's hand moves 0.4 of the equip height a tick, so a rise can start and finish inside
        // one frame's batch of ten ticks: no frame hook ever sees the pair differ. The poll is what
        // counts it, and without noteBusy the frames drawn before the item change would answer
        // settled and a capture in the same batch would read the hand from before the rise (#961).
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);
        assertTrue(settle.settledNow(false, true, 0));

        assertFalse(settle.settledNow(true, true, 0));
        assertFalse(settle.settledNow(false, true, 0), "No frame has been drawn since the rise.");
        settle.onFrame(false, false, 0);
        assertFalse(settle.settledNow(false, true, 0));
        settle.onFrame(false, false, 0);
        assertTrue(settle.settledNow(false, true, 0));
    }

    @Test
    void noFrameDrawnYetIsNotSettled() {
        GrugRenderSettle settle = new GrugRenderSettle();

        assertFalse(settle.settled());
    }

    @Test
    void oneIdleFrameIsNotEnough() {
        GrugRenderSettle settle = new GrugRenderSettle();

        settle.onFrame(false, false, 0);

        // The capture reads the frame before the last, so a single idle frame leaves nothing
        // settled for it to read.
        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertTrue(settle.settled());
    }

    @Test
    void aBusyFrameNeedsTwoIdleFramesAfterIt() {
        GrugRenderSettle settle = new GrugRenderSettle();

        settle.onFrame(true, false, 0);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertTrue(settle.settled());
    }

    @Test
    void everyBusyFrameMovesTheFrameThatIsWaitedFor() {
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);
        settle.onFrame(true, false, 0);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertTrue(settle.settled());
    }

    @Test
    void aFrameThatStillOwedATestEditCountsAsBusyInEveryCombination() {
        // The loader passes both answers instead of combining them, so this test is what reaches
        // every outcome: no frame in a run is guaranteed to land while an edit is owed. See #804.
        for (int combination = 0; combination < 4; combination++) {
            boolean frameHadPendingWork = (combination & 1) != 0;
            boolean blocksPending = (combination & 2) != 0;
            GrugRenderSettle settle = new GrugRenderSettle();
            settle.onFrame(false, false, 0);

            settle.onFrame(frameHadPendingWork, blocksPending, 0);

            // Two frames are drawn, so the second one is the frame a capture would read, and it is
            // settled only when that frame had nothing pending at all.
            assertEquals(
                    !frameHadPendingWork && !blocksPending,
                    settle.settled(),
                    "frameHadPendingWork="
                            + frameHadPendingWork
                            + " blocksPending="
                            + blocksPending);
        }
    }

    @Test
    void aHandOrABlockTheClientHasNotShownIsNotSettledInEveryCombination() {
        // As above: the loader passes the client's hand and block answers in, so both outcomes of
        // each have to be reached here rather than by a poll landing at the right moment. See #804
        // and #961.
        for (int combination = 0; combination < 4; combination++) {
            boolean handMovedNow = (combination & 1) != 0;
            boolean blocksIdle = (combination & 2) != 0;
            GrugRenderSettle settle = new GrugRenderSettle();
            settle.onFrame(false, false, 0);
            settle.onFrame(false, false, 0);

            assertEquals(
                    !handMovedNow && blocksIdle,
                    settle.settledNow(handMovedNow, blocksIdle, 0),
                    "handMovedNow=" + handMovedNow + " blocksIdle=" + blocksIdle);
        }
    }

    @Test
    void aHandThatDoesNotYetShowTheHeldItemIsBusy() {
        Object old = new Object();
        Object held = new Object();

        assertFalse(GrugRenderSettle.handBusy(false, held, held));
        assertTrue(GrugRenderSettle.handBusy(true, held, held));
        assertTrue(GrugRenderSettle.handBusy(false, old, held));
        assertTrue(GrugRenderSettle.handBusy(true, old, held));
    }

    @Test
    void serverSettledIsFalseWhileALightResendIsPending() {
        // The server is not settled until the client is and the region that marks the client's
        // sections has been sent. A poll that owes the region asks no client, so it passes false
        // for the client's answer (#1161).
        assertFalse(GrugRenderSettle.serverSettled(true, true));
        assertFalse(GrugRenderSettle.serverSettled(false, true));
        assertFalse(GrugRenderSettle.serverSettled(false, false));
        assertTrue(GrugRenderSettle.serverSettled(true, false));
    }

    @Test
    void clientSettledIsAnsweredByEveryCombinationOfWhatTheLoaderReads() {
        // The whole client answer, so that no loader carries a conjunction whose branch a run only
        // meets when a poll lands at the right moment. See #424 and #804.
        for (int combination = 0; combination < 16; combination++) {
            boolean engineHasLightWork = (combination & 1) != 0;
            boolean updateQueueEmpty = (combination & 2) != 0;
            boolean framesIdle = (combination & 4) != 0;
            boolean blocksIdle = (combination & 8) != 0;

            assertEquals(
                    !engineHasLightWork && updateQueueEmpty && framesIdle && blocksIdle,
                    GrugRenderSettle.clientSettled(
                            engineHasLightWork, updateQueueEmpty, framesIdle, blocksIdle),
                    "combination=" + combination);
        }
    }

    @Test
    void aResetForgetsEveryFrameBeforeIt() {
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 0);
        settle.onFrame(false, false, 0);

        assertTrue(settle.settled());

        settle.reset();

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 0);

        assertTrue(settle.settled());
    }

    @Test
    void aResetForgetsTheScreenTheLastFrameDrew() {
        // The room build resets the settle, and the screen a frame drew before it says nothing
        // about the one the next frame draws. Without this the first frame after a reset would
        // count as idle whatever screen it showed. See #2071.
        GrugRenderSettle settle = new GrugRenderSettle();
        settle.onFrame(false, false, 7);
        settle.onFrame(false, false, 7);
        settle.onFrame(false, false, 7);
        assertTrue(settle.settled());

        settle.reset();
        settle.onFrame(false, false, 7);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 7);

        assertFalse(settle.settled());

        settle.onFrame(false, false, 7);

        assertTrue(settle.settled());
    }

    @Test
    void theFrameThatClosedAScreenIsBusyAndTheTwoAfterItSettle() {
        // The measured flake (#2071): a test closes a screen on a tick that falls inside one
        // frame's batch of ticks, asks whether the world is settled before the next frame is drawn,
        // and captures the frame that still holds the screen's background. The close costs the
        // frame that draws the world without the screen, and the frame a capture then reads.
        GrugRenderSettle settle = new GrugRenderSettle();
        long open = 7;
        settle.onFrame(false, false, open);
        settle.onFrame(false, false, open);
        settle.onFrame(false, false, open);
        assertTrue(settle.settled());

        assertFalse(
                settle.settledNow(false, true, 0),
                "The frames counted so far all drew the screen the test just closed.");

        settle.onFrame(false, false, 0);
        assertFalse(settle.settled());
        settle.onFrame(false, false, 0);
        assertFalse(settle.settled());
        settle.onFrame(false, false, 0);
        assertTrue(settle.settled());
    }

    @Test
    void aSettleAskAnswersForTheScreenTheNewestFrameDrewInEveryCombination() {
        // The loader passes the screen it has now, and only the frame hook can say which one the
        // last frame drew, so both outcomes of the comparison are reached here. See #2071.
        for (long now : new long[] {0, 7}) {
            GrugRenderSettle settle = new GrugRenderSettle();
            settle.onFrame(false, false, 7);
            settle.onFrame(false, false, 7);
            settle.onFrame(false, false, 7);

            assertEquals(now == 7, settle.settledNow(false, true, now), "screenNow=" + now);
        }
    }

    @Test
    void aFrameDrawnWithAnotherScreenThanTheOneBeforeIsBusyInEveryCombination() {
        // A screen that opened or closed between two frames changes the picture with no renderer
        // work at all, so the frame it changed in is busy whichever pair of screens it is (#2071).
        for (long previous : new long[] {0, 7}) {
            for (long drawn : new long[] {0, 7}) {
                GrugRenderSettle settle = new GrugRenderSettle();
                settle.onFrame(false, false, previous);
                settle.onFrame(false, false, previous);
                settle.onFrame(false, false, previous);
                assertTrue(settle.settled());

                settle.onFrame(false, false, drawn);

                assertEquals(
                        previous == drawn,
                        settle.settled(),
                        "previous=" + previous + " drawn=" + drawn);
            }
        }
    }

    @Test
    void lightIsSettledOnlyWhenNeitherTheEngineNorTheUpdateQueueHoldsWork() {
        assertTrue(GrugRenderSettle.lightSettled(false, true));
        // Work in the engine's own queues.
        assertFalse(GrugRenderSettle.lightSettled(true, true));
        // Light packets received and not applied yet, which the engine cannot see (#424).
        assertFalse(GrugRenderSettle.lightSettled(false, false));
        assertFalse(GrugRenderSettle.lightSettled(true, false));
    }

    @Test
    void theServerHasLightLeftWhileAnyOfItsFourQueuesDoes() {
        // Every combination, because each one is a place 1.20.6's engine can hold a rebuild's light
        // and only the first is visible through its public answer (#686, #3061).
        for (boolean engineHasLightWork : new boolean[] {false, true}) {
            for (boolean tasksQueued : new boolean[] {false, true}) {
                for (boolean updateScheduled : new boolean[] {false, true}) {
                    for (boolean checksInbound : new boolean[] {false, true}) {
                        boolean expected =
                                !engineHasLightWork
                                        && !tasksQueued
                                        && !updateScheduled
                                        && !checksInbound;
                        assertEquals(
                                expected,
                                GrugRenderSettle.serverLightSettled(
                                        engineHasLightWork,
                                        tasksQueued,
                                        updateScheduled,
                                        checksInbound),
                                "engineHasLightWork="
                                        + engineHasLightWork
                                        + " tasksQueued="
                                        + tasksQueued
                                        + " updateScheduled="
                                        + updateScheduled
                                        + " checksInbound="
                                        + checksInbound);
                    }
                }
            }
        }
    }

    @Test
    void aLightCheckTheSorterHasNotDeliveredIsNotASettledServer() {
        // The state the far-wall capture answered settled on (#3061): the engine's propagation
        // queues are empty, its task list is empty and no batch is scheduled, and the check the
        // rebuild's last block write posted is still in the chunk sorter's queue. Every one of the
        // three older reads says idle, so a decision built on them alone calls the server settled
        // while the world's light is the previous room's and the client's copy is the same stale
        // light. The inbound check is the world's light work and the answer waits.
        assertFalse(
                GrugRenderSettle.serverLightSettled(false, false, false, true),
                "a check the sorter has not delivered is still the world's light work");
        // The empty sorter is what the three older reads could not tell apart from the state above.
        assertTrue(GrugRenderSettle.serverLightSettled(false, false, false, false));
    }

    @Test
    void aFrameHasPendingWorkUntilTheWindowTheWorldAndTheChunksAreReady() {
        Object renderer = new Object();
        Object player = new Object();
        for (int width : new int[] {GrugScreenshots.WIDTH, GrugScreenshots.WIDTH - 1}) {
            for (int height : new int[] {GrugScreenshots.HEIGHT, GrugScreenshots.HEIGHT - 1}) {
                for (Object renderGlobal : new Object[] {renderer, null}) {
                    for (Object thePlayer : new Object[] {player, null}) {
                        for (boolean chunkPending : new boolean[] {false, true}) {
                            boolean expected =
                                    width != GrugScreenshots.WIDTH
                                            || height != GrugScreenshots.HEIGHT
                                            || renderGlobal == null
                                            || thePlayer == null
                                            || chunkPending;
                            assertEquals(
                                    expected,
                                    GrugRenderSettle.frameHadPendingWork(
                                            width, height, renderGlobal, thePlayer, chunkPending),
                                    "width="
                                            + width
                                            + " height="
                                            + height
                                            + " renderer="
                                            + (renderGlobal != null)
                                            + " player="
                                            + (thePlayer != null)
                                            + " chunkPending="
                                            + chunkPending);
                        }
                    }
                }
            }
        }
    }

    @Test
    void aChunkTheFrameDrewCountsAsPendingHoweverFarItIs() {
        // #2087: the rule used to stop at the distance the engine's own pass compiles within, 16
        // blocks on 1.2.5 and b1.7.3 and 32 on Alpha, so a frame that drew a chunk 20 blocks away
        // from a mesh it had never rebuilt reported itself settled while a capture read that
        // frame. The frame's own cull is the whole answer now, and the far samples are the ones
        // each old limit dropped.
        double near = 4.0;
        double pastSixteenBlocks = 20.0 * 20.0;
        double pastThirtyTwoBlocks = 40.0 * 40.0;
        assertFalse(GrugRenderSettle.chunkPending(false, near));
        assertFalse(GrugRenderSettle.chunkPending(false, pastSixteenBlocks));
        assertFalse(GrugRenderSettle.chunkPending(false, pastThirtyTwoBlocks));
        assertTrue(GrugRenderSettle.chunkPending(true, near));
        assertTrue(GrugRenderSettle.chunkPending(true, pastSixteenBlocks));
        assertTrue(GrugRenderSettle.chunkPending(true, pastThirtyTwoBlocks));
    }

    @Test
    void theHandMovedWhileEitherEquipPairOrTheSwingPairDiffers() {
        // Every combination, because the three pairs come from different fields of the hand
        // renderer, and only the frame hook can say which of them last changed (#961).
        for (boolean mainMoved : new boolean[] {false, true}) {
            for (boolean offMoved : new boolean[] {false, true}) {
                for (boolean swingMoved : new boolean[] {false, true}) {
                    assertEquals(
                            mainMoved || offMoved || swingMoved,
                            GrugRenderSettle.handMoved(
                                    mainMoved ? 0.6F : 1.0F,
                                    1.0F,
                                    offMoved ? 0.6F : 1.0F,
                                    1.0F,
                                    swingMoved ? 0.2F : 0.0F,
                                    0.0F),
                            "mainMoved="
                                    + mainMoved
                                    + " offMoved="
                                    + offMoved
                                    + " swingMoved="
                                    + swingMoved);
                }
            }
        }
        // A hand that reached its target reports itself at rest even when the target is not 1,
        // which is the frame after the last tick of a rise.
        assertFalse(GrugRenderSettle.handMoved(0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F));
    }

    @Test
    void theSavingIndicatorIsShownOnlyWhileItsAlphaIsDrawn() {
        // The text is drawn while floor(255 * value) is above 8, so 8/255 is the last value that is
        // not drawn and the next whole step of alpha is.
        assertFalse(GrugRenderSettle.savingIndicatorShown(true, 8.0F / 255.0F, 8.0F / 255.0F));
        assertTrue(GrugRenderSettle.savingIndicatorShown(true, 9.0F / 255.0F, 9.0F / 255.0F));
        // Nothing was saved, so there is nothing to wait for.
        assertFalse(GrugRenderSettle.savingIndicatorShown(true, 0.0F, 0.0F));
        // A save in progress walks the value toward 1.
        assertTrue(GrugRenderSettle.savingIndicatorShown(true, 1.0F, 1.0F));
        // The renderer interpolates between the two ticks' values, so the tick before the text
        // stops being drawn still draws the previous tick's stronger value.
        assertTrue(GrugRenderSettle.savingIndicatorShown(true, 0.031F, 0.04F));
        assertFalse(GrugRenderSettle.savingIndicatorShown(true, 0.031F, 0.031F));
        // The player can turn the indicator off, and then no value draws it.
        assertFalse(GrugRenderSettle.savingIndicatorShown(false, 1.0F, 1.0F));
        assertFalse(GrugRenderSettle.savingIndicatorShown(false, 0.2F, 0.0F));
    }

    @Test
    void aSaveThatEndedIsStillInFramesForTheTicksItsValueFadesOver() {
        // The measured flake (#1132): one tick into a save the value is a fifth of the way up, and
        // each client tick afterwards walks it a fifth of the way back to zero. The frames drawn
        // over those ticks still have the text, which is why the capture waits for the value to
        // reach the floor rather than for the save to end.
        int shownTicks = 0;
        float value = 0.2F;
        while (GrugRenderSettle.savingIndicatorShown(true, value, value)) {
            shownTicks++;
            value *= 0.8F;
        }
        assertEquals(8, shownTicks);
    }

    @Test
    void aCaptureIsServedOnlyByAFrameDrawnAfterItAskedAndWithoutTheIndicator() {
        // Both answers come from the loader, and a run only meets the branch where a save starts
        // inside the wait when it is unlucky. So every combination is answered here. See #1132.
        for (int combination = 0; combination < 4; combination++) {
            boolean frameDrawnAfterTheAsk = (combination & 1) != 0;
            boolean indicatorShown = (combination & 2) != 0;
            GrugRenderSettle settle = new GrugRenderSettle();
            settle.onFrame(false, false, 0);
            long framesWhenAsked = settle.framesDrawn();
            if (frameDrawnAfterTheAsk) {
                settle.onFrame(false, false, 0);
            }

            assertEquals(
                    frameDrawnAfterTheAsk && !indicatorShown,
                    settle.captureable(framesWhenAsked, indicatorShown),
                    "frameDrawnAfterTheAsk="
                            + frameDrawnAfterTheAsk
                            + " indicatorShown="
                            + indicatorShown);
        }
    }

    @Test
    void aCaptureAskedBeforeAnyFrameWaitsForOne() {
        GrugRenderSettle settle = new GrugRenderSettle();
        long framesWhenAsked = settle.framesDrawn();

        // The buffer can still hold a frame from before the request, which may be a previous
        // test's,
        // so the answer before a frame is drawn has to be false.
        assertFalse(settle.captureable(framesWhenAsked, false));

        settle.onFrame(false, false, 0);

        assertTrue(settle.captureable(framesWhenAsked, false));
    }

    @Test
    void aPendingRelightWaitsForTheClientsBlocks() {
        assertTrue(GrugRenderSettle.relightDue(true, true));
        assertFalse(GrugRenderSettle.relightDue(true, false));
        assertFalse(GrugRenderSettle.relightDue(false, true));
        assertFalse(GrugRenderSettle.relightDue(false, false));
    }
}
