package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugScreenshots;

/**
 * Whether the frame a capture would read is one the client had no work left in.
 *
 * <p>A capture reads the last frame the client drew, or on the loaders that read the back buffer
 * the frame before it, so "the renderer has no pending rebuilds" is not on its own enough: the
 * renderer can go idle between two frames (on 1.20.6 a compile finishing on a worker thread empties
 * its queues; on the older loaders a window resize or the world load leaves the frame before it at
 * the wrong size or with the fixture missing), and a check made on a later game tick would then
 * pass while the frame the capture reads is still the older one. The game draws fewer frames than
 * it runs ticks, so a tick-based answer cannot see that difference.
 *
 * <p>The loader therefore calls {@link #onFrame} from its own frame hook, with whether the frame
 * that just finished still had work in it, whether the client still owed a test's block edit, and
 * which screen it drew, and a screenshot test waits for {@link #settled}. Sampling at the end of
 * the frame is what makes the answer describe the frame a capture would read: a frame that drained
 * the work it had is one the capture may read, and a frame that did not is one it may not. The
 * screen is the third part: a screen draws its own background over the world and the HUD, so a
 * frame drawn with one is not a picture of the world a test that just closed it is capturing.
 *
 * <p>What that covers is the frames sampled up to the moment the answer is given, not the frame a
 * capture asks for next. A capture is served by the first frame drawn after its ask (see {@link
 * #captureable}), and the server's world keeps simulating in between: a block or light update that
 * reaches the client after the answer is applied on its next tick and uploaded by the frame the
 * capture reads, so it can be in the capture although no frame counted here had it. A block a test
 * places is not that case: it calls {@link #noteBusy} and is owed by the client, so the answer
 * waits for it (#804). Closing the rest would need a client-side version of the world that the
 * frame hook could compare with the one the settle answer saw, which no loader keeps today; the
 * docs of {@link #settled} and of {@code TestTickContext.world_settled} say what the answer covers
 * instead. See #1154.
 *
 * <p>The two calls can arrive on different threads: a capture's wait runs on the render thread
 * while a test's own wait can run on the game-tick thread. Both methods are synchronized because a
 * torn read of the two counters could let a capture through one frame early.
 *
 * <p>The class also decides what a frame may contain rather than what work it had left: the
 * integrated server's world-save indicator is drawn into the frames after a save ended, and {@link
 * #captureable} is what keeps a capture from reading a frame that has it (#1132).
 */
public final class GrugRenderSettle {
    /** Frames drawn so far. */
    private long frames;

    /** The value {@link #frames} had when the frame that finished last had work in it. */
    private long lastBusyFrame;

    /**
     * The screen the frame that finished last was drawn with, as {@link
     * ModLoaderAdapter#screenIdentityForTest()} names it, and 0 for a frame drawn with no screen a
     * test can see.
     */
    private long frameScreen;

    /**
     * One completed frame, called from the loader's own frame hook.
     *
     * <p>Every fact is passed in rather than combined by the loader, and their disjunction is here,
     * so no loader carries a branch that only a frame drawn while a test edit was owed meets. A
     * frame drawn before a test's block edit reached the client is one a capture must not read, so
     * it counts as busy like a frame that still had work in it. See #804.
     *
     * <p>A frame drawn with a different screen than the frame before it is busy for the same
     * reason: a screen whose own background is drawn over the world and the HUD changes what the
     * frame holds without any renderer work, so the frames that ended before it opened, and the
     * ones that ended before it closed, describe a picture the client no longer shows. A test that
     * closes a screen waits for it to be gone, but the frames counted so far were drawn with it
     * still up, so a settle answer built on them let a capture read the screen's dark background
     * over the world: the room captures that came out dim in one run and clear in the next (#2071).
     * The identity is the one the screen calls use, so a loader's own empty screen counts as no
     * screen and does not break a wait.
     *
     * @param frameHadPendingWork whether that frame still had work in it: rebuilds it did not get
     *     to, light it had not propagated, a window that was not at the size a capture reads, or a
     *     first-person hand that was still moving (see {@link #handMoved}).
     * @param blocksPending whether the client was still owed a block a test had placed.
     * @param screen the screen the frame drew, as {@link ModLoaderAdapter#screenIdentityForTest()}
     *     names it, or 0 when a test can see none.
     */
    public synchronized void onFrame(
            boolean frameHadPendingWork, boolean blocksPending, long screen) {
        frames++;
        if (frameHadPendingWork || blocksPending || screen != frameScreen) {
            lastBusyFrame = frames;
        }
        frameScreen = screen;
    }

    /**
     * Whether the frame a capture would read had nothing pending, so the capture would read the
     * settled scene.
     *
     * <p>The frame it describes is the one the answer is about, not necessarily the one a later
     * capture is served by: see the class doc for the update that can still land in that one.
     *
     * <p>On the loaders that read the back buffer, the frame a capture reads is one behind the last
     * one drawn: the back buffer holds what the previous swap left there. On 1.20.6 the capture is
     * served at the end of the frame just drawn, where one idle frame would do, but the same
     * two-frame wait is kept so one rule covers both paths. False before two frames have been
     * drawn, when there is nothing settled to read yet.
     */
    public synchronized boolean settled() {
        return frames - lastBusyFrame >= 2;
    }

    /**
     * Notes that work for the renderer has just been made, which the next frames have not seen yet,
     * so the frame a capture would read is not settled until two frames after it have ended idle.
     *
     * <p>A frame's own sample describes the work that frame found, and a change made after it is
     * invisible to it. The game runs up to 10 ticks for one frame and the runner runs every test at
     * that speed, so a test can make a change and ask whether the world is settled before any frame
     * has been drawn since, and the answer from the frames before the change would let a capture
     * through that reads the scene without it.
     */
    public synchronized void noteBusy() {
        lastBusyFrame = frames;
    }

    /**
     * {@link #settled}, also asking about the hand, the client's copy of a test's blocks and the
     * screen it has now. A hand that moved after the last drawn frame is not settled however idle
     * the last frames were, and the frames after it are the ones that count. An edit the client has
     * not shown yet is the same: every frame counted so far describes a world without it.
     *
     * <p>The hand is the only renderer work asked for here, because a capture reads the frame drawn
     * most recently and a hand that started its rise on a tick since that frame is in no frame the
     * count has seen (#961). A visible dirty chunk a poll can see in the renderer's list is
     * deliberately not asked for: the next frame compiles every visible one at its HEAD before it
     * draws, and the frame hook already counts the frame that still had one. Asking for it reset
     * the two-idle-frame count between every two frames whenever the world's own simulation dirtied
     * a chunk in each interval, which is a wait that can never end: #2203's redstone engine test
     * polled a visible dirty chunk on every frame, all 36 frames in the failing second were idle at
     * their own end, and the answer stayed false for the whole bound. A test's own block edit is
     * asked through {@code blocksIdle}, which {@link GrugBlockSync} answers, so no test edit needs
     * the dirty list here either.
     *
     * <p>The block answer and the screen are passed in rather than combined by the loader, so no
     * loader carries a branch that only a poll landing while an edit is owed, or on the tick a
     * screen closed, meets. It does not call {@link #noteBusy} for the screen: the frame hook
     * already counts the first frame drawn with a different screen, and only a frame can say what
     * the client drew. See #804 and #2071.
     *
     * @param handMovedNow whether the hand moved after the last drawn frame, which is work no frame
     *     has seen yet, or whether the client has no world or player to read a hand from.
     * @param blocksIdle whether the client holds every block a test has placed.
     * @param screenNow the screen the client has now, as {@link
     *     ModLoaderAdapter#screenIdentityForTest()} names it, or 0 when a test can see none.
     */
    public synchronized boolean settledNow(
            boolean handMovedNow, boolean blocksIdle, long screenNow) {
        if (handMovedNow) {
            noteBusy();
            return false;
        }
        return blocksIdle && settledForScreen(screenNow);
    }

    /**
     * Whether the frames the last answer counted were idle and the newest of them drew the screen
     * the client has now.
     *
     * <p>A screen paints its own background over the world and the HUD, and closing one changes
     * what the frame holds without any renderer work, so the frames that ended before the close
     * describe a picture the client no longer draws. A test that closes a screen and then waits for
     * {@code world_settled} would otherwise be answered from those frames and capture the screen's
     * dark background over the world, which is how the Build Guide captures came out dim in one run
     * and clear in the next (#2071). The screen is compared to the one the last frame drew rather
     * than counted as busy here, because the frame hook already counts the first frame drawn with a
     * different screen: a poll between the close and that frame only has to say no.
     *
     * @param screenNow the screen the client has now, as {@link
     *     ModLoaderAdapter#screenIdentityForTest()} names it, or 0 when a test can see none.
     */
    public synchronized boolean settledForScreen(long screenNow) {
        return screenNow == frameScreen && settled();
    }

    /**
     * Whether the dedicated server has nothing left to send the joined client before a capture
     * reads its frame. A region packet still owed to the client marks the client's sections dirty,
     * so a capture taken before it reads a mesh baked from the light before it. The server is
     * settled only when the client is and no region is still owed. See #1161.
     *
     * <p>Pure, so its unit test covers the one combination a server run could miss. A poll that
     * owes a region may ask the client, but only to learn whether the client has drained the light
     * of the block changes it was sent: the poll itself is not settled, and the next one asks the
     * client at the revision the send made (#1161, #1956).
     *
     * @param clientSettled whether the joined client answered settled
     * @param lightResendPending whether {@link GrugLightResend#pending} says a region is still owed
     */
    public static boolean serverSettled(boolean clientSettled, boolean lightResendPending) {
        return clientSettled && !lightResendPending;
    }

    /**
     * Whether the client has nothing left for the frame a capture would read, given what the loader
     * reads at the moment of the question: the light engine's queues, the client's queue of
     * received light packets, the frames drawn, and the client's copy of the blocks a test placed.
     *
     * <p>Pure, so that its unit test covers every combination of the four answers, instead of each
     * loader carrying a conjunction whose branch a run only meets when a poll lands at the right
     * moment. A capture taken while any of them is busy reads a frame from before a change. See
     * #424, #804 and #2071.
     *
     * @param framesIdleForScreen whether the frames the last settle answer counted were idle and
     *     the newest of them drew the screen the client has now, which is {@link #settledForScreen}
     *     on the client.
     */
    public static boolean clientSettled(
            boolean engineHasLightWork,
            boolean updateQueueEmpty,
            boolean framesIdleForScreen,
            boolean blocksIdle) {
        return lightSettled(engineHasLightWork, updateQueueEmpty)
                && framesIdleForScreen
                && blocksIdle;
    }

    /**
     * Whether a client that computes its own light should relight a room now. A relight reads the
     * blocks the client holds and is not repeated, so one that runs before the client has the
     * room's blocks leaves the old light on screen. See #3335.
     */
    public static boolean relightDue(boolean pending, boolean blocksArrived) {
        return pending && blocksArrived;
    }

    /**
     * Whether the client has no light work left, given the two places it can be waiting: the light
     * engine's own queues, and the separate queue of light packets the client has received and not
     * applied yet (1.20.6's {@code ClientLevel.isLightUpdateQueueEmpty}, which drains at a capped
     * rate). Both are read by the loader and passed in, so that the rule is a pure function that a
     * unit test covers in every combination, instead of a branch that only a poll landing at the
     * right moment meets. A capture taken while either holds work would read a frame lit with light
     * that is still queued. See #424.
     */
    public static boolean lightSettled(boolean engineHasLightWork, boolean updateQueueEmpty) {
        return !engineHasLightWork && updateQueueEmpty;
    }

    /**
     * Whether the integrated server has finished the light a rebuild asked for, given the four
     * places it can be waiting: the light engine's own propagation queues, the engine's list of
     * block and section checks it has taken but not run yet (1.20.6's {@code
     * ThreadedLevelLightEngine.lightTasks}, drained in batches of a thousand, with its own
     * propagation run only between batches), that engine's flag saying a batch is already scheduled
     * on the light thread, and a check the engine has not been handed yet.
     *
     * <p>The engine's public {@code hasLightWork} counts only the first, so it answers idle while
     * the checks a batch has not reached yet, or the batch itself, are still queued. A client is
     * idle while the server has not computed the light at all, so a settle answer built on that
     * alone describes a world whose room has not been relit yet. See #686.
     *
     * <p>The fourth input is the window #1207 named and #3061 is about: 1.20.6's {@code
     * ThreadedLevelLightEngine.checkBlock} does not take the check itself. It posts it through
     * {@code ChunkTaskPriorityQueueSorter}, and only when the sorter hands the message to the
     * engine's own mailbox does {@code lightTasks} hold it. Between the block write and that
     * hand-off the check is in the sorter's queue, which neither {@code hasLightWork} nor the task
     * list nor the scheduled flag reads, so the world's stored light and the client's copy can both
     * still hold the previous room's light while the rebuild's light is entirely uncomputed. The
     * caller reads that queue and passes it here. See #3061.
     *
     * <p>The values are passed in rather than combined by the loader, so the conjunction is a pure
     * function its unit test covers in every combination, instead of a loader carrying a
     * conjunction whose arms a run only meets when the light thread happens to be between batches.
     *
     * @param engineHasLightWork whether the light engine's propagation queues hold work
     * @param tasksQueued whether the engine has taken checks or batch runs it has not run yet
     * @param updateScheduled whether a batch is already scheduled on the light thread
     * @param checksInbound whether the chunk sorter or the engine's mailbox still holds a light
     *     check the engine has not taken
     */
    public static boolean serverLightSettled(
            boolean engineHasLightWork,
            boolean tasksQueued,
            boolean updateScheduled,
            boolean checksInbound) {
        return !engineHasLightWork && !tasksQueued && !updateScheduled && !checksInbound;
    }

    /**
     * The alpha at or below which 1.20.6's {@code Gui.renderSavingIndicator} stops drawing the save
     * text: it draws only while the alpha it computes, a whole number from 0 to 255, is above 8.
     */
    private static final int SAVING_INDICATOR_ALPHA_FLOOR = 8;

    /**
     * Whether a frame drawn now would have the integrated server's "Saving world" text in it, from
     * the two values 1.20.6 fades that text with and whether the player has the option on.
     *
     * <p>{@code Gui.tickAutosaveIndicator} walks {@code autosaveIndicatorValue} a fifth of the way
     * toward 1 while {@code MinecraftServer.isCurrentlySaving()} is true and a fifth of the way
     * back afterward, and {@code renderSavingIndicator} draws the text in the bottom right of the
     * frame at that value's alpha. A save is over in a moment, but the value it raised is not: the
     * text stays in the frames for about ten client ticks after the save ended, which is long after
     * the server thread a test captures on has moved on. A capture of a still scene can therefore
     * read the text while the same scene without it is the golden, which is how {@code
     * coverage_flat_hand} flaked on 1.20.6-forge (#1132).
     *
     * <p>The alpha the renderer uses is interpolated between the two values with the frame's
     * partial time, so the strongest it can be is the larger of them. The answer is deliberately
     * conservative: it can be true for the tick before the text stops being drawn, which costs a
     * wait, and is never false while the text could still be drawn.
     *
     * <p>Pure, so its unit test covers every combination instead of the loader carrying a
     * comparison whose true arm a run only meets when an autosave happens to fall in a capture. The
     * same shape as {@link #lightSettled} and {@link #clientSettled}. See #424, #804 and #1132.
     *
     * @param indicatorEnabled whether the player's "show autosave indicator" option is on
     * @param value the indicator value the client last ticked to, 0 to 1
     * @param lastValue the value the tick before it left, 0 to 1
     */
    public static boolean savingIndicatorShown(
            boolean indicatorEnabled, float value, float lastValue) {
        if (!indicatorEnabled) {
            return false;
        }
        float strongest = Math.min(Math.max(value, lastValue), 1.0F);
        return (int) (255.0F * strongest) > SAVING_INDICATOR_ALPHA_FLOOR;
    }

    /**
     * Frames drawn so far, which a capture records when it asks for one.
     *
     * <p>{@link #captureable} needs the frame a capture reads to be one drawn after it asked: the
     * main render target holds the last completed frame, and a capture that asked between two
     * frames would otherwise read the one before its ask. The count is what tells the two apart.
     */
    public synchronized long framesDrawn() {
        return frames;
    }

    /**
     * Whether the frame that has just finished is one a capture may read: a frame was drawn after
     * the capture asked for one, and {@link #savingIndicatorShown} says that frame is without the
     * integrated server's save indicator.
     *
     * <p>Both halves check a condition the earlier wait could slip past (#1132). The wait for the
     * indicator used to run on the test's own thread and be followed, a frame later, by a read of
     * whichever frame was on the buffer: a frame drawn in between was never checked, and a tick
     * that raised the indicator could put the text into exactly that frame. The loader now asks
     * this at the end of the frame it is about to read, so the check and the read describe one
     * frame. The frames-drawn half is what keeps that frame from being one drawn before the ask.
     *
     * <p>It deliberately does not consult {@link #settled}. A capture asked after a settle answer
     * can read a frame that includes an update the server sent in between (see the class doc), so
     * requiring the settle here would not make the frame one that no later update had dirtied: the
     * client applies such an update within this frame, and by the time the frame ends it is already
     * in the pixels. It would only delay every capture until two idle frames had passed, and the
     * promise would still be false. What the capture can wait on is the one condition a frame's end
     * answers, that this frame was drawn after the ask, so it waits on that and the docs say what
     * the settle covers. See #1154.
     *
     * <p>Pure in the two values, so its unit test covers every combination instead of the loader
     * carrying a conjunction whose arms a run only meets while saving.
     *
     * @param framesWhenAsked the value of {@link #framesDrawn()} when the capture asked
     * @param indicatorShown whether {@link #savingIndicatorShown} says this frame has the text
     */
    public synchronized boolean captureable(long framesWhenAsked, boolean indicatorShown) {
        return frames > framesWhenAsked && !indicatorShown;
    }

    /**
     * Whether a chunk rebuild the renderer still owes is one the frame just drawn shows, so the
     * frame is not one a capture may read.
     *
     * <p>The frame's own cull answers it: the renderer keeps a dirty chunk it clipped away in its
     * list, and that chunk is in no frame, so waiting for it would wait for a camera move a test
     * never makes. A chunk the cull kept is drawn from the mesh it had, which is the state the
     * rebuild would replace, so it counts however far away it is.
     *
     * <p>The distance is passed and deliberately not consulted. The rule used to stop at the
     * distance the engine's own pass compiles within, 16 blocks on 1.2.5 and b1.7.3 and 32 on
     * Alpha, because a farther chunk stayed in the dirty list forever while the camera stood still.
     * The force pass #2079 added compiles every chunk the cull kept before the next frame draws, so
     * a farther chunk is one busy frame rather than a permanent one, and the old distance let a
     * frame that drew a chunk 20 blocks away report itself settled after never having rebuilt it
     * (#2087). The value stays an input so the unit test can pin that it changes nothing: the
     * combinations with a chunk past each old limit are the ones the old rule got wrong.
     *
     * <p>Pure, so its unit test covers every combination instead of a loader carrying a condition
     * whose far arm only a room built past the engine's distance meets.
     *
     * @param drawn whether the frame's cull kept the chunk, which is the renderer's own visible
     *     flag
     * @param squaredDistance the chunk's squared distance from the player, which the rule no longer
     *     reads
     */
    public static boolean chunkPending(boolean drawn, double squaredDistance) {
        return drawn;
    }

    /**
     * Whether the frame that just finished still had work in it: it was drawn before the window
     * reached the size a capture reads, before the renderer or the player existed, or with a chunk
     * rebuild still owed.
     *
     * <p>The values are passed in rather than compared by the loader, so the conjunction is a pure
     * function its unit test covers in every combination, instead of a loader carrying guards whose
     * wrong-window or missing-player arm no run reaches. See #257 and #804.
     *
     * @param displayWidth the window width the frame was drawn at
     * @param displayHeight the window height the frame was drawn at
     * @param renderGlobal the client's renderer, or null before its world exists
     * @param player the client's player, or null before its world exists
     * @param chunkPending whether a chunk the frame drew still owed a rebuild, {@link
     *     #chunkPending} over the renderer's list
     */
    public static boolean frameHadPendingWork(
            int displayWidth,
            int displayHeight,
            Object renderGlobal,
            Object player,
            boolean chunkPending) {
        return displayWidth != GrugScreenshots.WIDTH
                || displayHeight != GrugScreenshots.HEIGHT
                || renderGlobal == null
                || player == null
                || chunkPending;
    }

    /**
     * Whether the first-person hand moved since the previous tick: the equip height it eases toward
     * 1 when the held item changes, or the swing progress it interpolates with.
     *
     * <p>The hand is drawn in the world pass, before the screen is drawn over it, so it is part of
     * the frame every capture of an open screen shows behind the screen (#961). The renderer draws
     * it at a pose interpolated between the value the last tick left and the one this tick set, so
     * a tick that eases the height or advances the swing leaves a frame whose hand differs from the
     * frame before it. How many frames pass between the item change and a test's capture depends on
     * how the run's ticks and frames fall, so two runs of one test can capture the hand at
     * different points of its rise, which is the difference between their frames. A frame whose two
     * pairs are equal draws the hand at rest, the pose every golden was accepted with.
     *
     * <p>A version with one hand passes zeros for the off hand's pair. The values are passed in
     * rather than compared by the loader, so the disjunction is a pure function its unit test
     * covers in every combination, instead of five loaders carrying the same comparison and a run
     * only meeting one of its arms. See #961.
     *
     * @param mainHeight the main hand's equip height the renderer interpolates from
     * @param lastMainHeight the height the tick before left
     * @param offHeight the off hand's equip height, or 0 where the version draws one hand
     * @param lastOffHeight the off hand's height the tick before, or 0 where it draws one hand
     * @param swing the swing progress the hand renderer interpolates with
     * @param lastSwing the progress the tick before left
     */
    public static boolean handMoved(
            float mainHeight,
            float lastMainHeight,
            float offHeight,
            float lastOffHeight,
            float swing,
            float lastSwing) {
        return mainHeight != lastMainHeight || offHeight != lastOffHeight || swing != lastSwing;
    }

    /**
     * Whether a client that keeps its own copy of the inventory has a hand a capture must wait for:
     * one that is moving, or one that does not yet show the item the player holds.
     *
     * <p>1.20.6's singleplayer client learns of a held item change from a packet, so for as long as
     * the packet is on its way the hand is at rest with the old item and {@link #handMoved} says
     * nothing. The runner can tick the server many times in that window, which answered settled for
     * a scene the client had not been told about (#3208). The loaders that share one inventory
     * between the two sides have no such window.
     *
     * @param moved what {@link #handMoved} said of the client's last tick
     * @param shown the item the hand renderer drew at that tick
     * @param held the item the simulated world says the player holds
     */
    public static boolean handBusy(boolean moved, Object shown, Object held) {
        return moved || shown != held;
    }

    /**
     * Forgets every frame counted so far, and the screen the last of them drew, so that the next
     * answer can only be about frames drawn after this call.
     *
     * <p>The runner builds a test's room in the same tick as that test's first call, and a repeat
     * runs the whole suite again in one client. Without this, a test that follows an idle one would
     * read a settled answer left over from before its own setup, and capture the frame before its
     * fixture was drawn.
     */
    public synchronized void reset() {
        frames = 0;
        lastBusyFrame = 0;
        frameScreen = 0;
    }
}
