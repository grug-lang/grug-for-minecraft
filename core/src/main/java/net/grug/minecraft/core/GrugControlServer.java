package net.grug.minecraft.core;

import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugModFileStates;
import net.grug.minecraft.grug.Vec3;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.Supplier;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/**
 * The server end of the test-control channel (#1040, option A): a client-only host function that a
 * server-run test calls is forwarded to the client of the player who started the run, and this
 * class waits for the answer.
 *
 * <p>The wait is the freeze. {@link #capture} blocks the thread that called it, which is the server
 * thread inside a test's tick, so no world ticks for any player until the client answers or the
 * timeout passes. The answer arrives on the network thread through {@link #onMessage}, which only
 * completes a future, so nothing needs the blocked server thread to be delivered, and the wait does
 * not run the server's queued tasks (a nested drain would run other players' packets in the middle
 * of a test's tick). A timeout is an error the host function reports, which fails the test with the
 * usual {@code [GRUG CI] FAIL} line.
 *
 * <p>A call whose effect is the server's, such as a container click, is applied by the game's own
 * packet handler rather than by the call: the packet is queued while the server thread is frozen,
 * and {@link #applyClientWork}, which a loader calls between ticks, reads it (#1094).
 *
 * <p>Only the player who sent {@link GrugControlWire#RUN_START} may answer a call or ask for a
 * give, and only a player the loader says has finished login ({@link Link#mayStartRun}) can become
 * the starter. That is the server's half of the consent rule; the client's half is in {@link
 * GrugControlClient}. What a message from someone else does is nothing (an expected race is
 * silent), and what a malformed or oversized message from the starter does is fail the calls
 * waiting on it with a {@link ControlException}, which the host function reports as the test's
 * error. An answer is what a call waits on; a give waits for nothing and only joins the queue the
 * server thread drains before its next tick (#1280).
 */
public final class GrugControlServer {
    /** The loader's half: how to reach the starting player, and how to make the world current. */
    public interface Link {
        /** Sends to the player who started the run; false when they are no longer connected. */
        boolean sendToStarter(Object starter, byte[] message);

        /**
         * Sends the world changes the server owes its clients. A server only does that at the end
         * of its own tick, which a frozen tick never reaches, so without this a test's block
         * placements would still be queued when the client captures.
         */
        void flushWorld();

        /**
         * Whether {@code sender} may start a run: any player who finished login. Asked before a
         * start is accepted.
         */
        boolean mayStartRun(Object sender);

        /**
         * Applies what the starter's client has already sent this server and the frozen server
         * thread has not read yet (#1094).
         *
         * <p>A forwarded call that makes the client send a packet, such as a container click, has
         * its effect applied by the game's own packet handler, which runs on the server thread.
         * That thread is the one frozen inside the call, so the client's click packet is only
         * queued when the call returns; the game's own next tick would read it too late for a test
         * that ticks before it. This is the loader's one way to read that queue from the test's own
         * tick loop, and the caller ({@link GrugControlServer#applyClientWork}) calls it after a
         * call that could have sent a packet, and after a give the client asked for, which marks
         * the same drain (#1280).
         */
        void applyClientWork();

        /**
         * Gives {@code count} of the item named {@code item} to this server's own copy of the test
         * player, which is the give the starter's client sent (#1099). The name is how the server
         * finds its own item, so a client's item list that differs from this server's cannot make
         * it give a different item. The default hands it to the game's adapter, which every
         * loader's link shares, and a unit test covers it while another overrides it to see what
         * was queued.
         */
        default void applyGive(String item, int count) {
            GrugGiveCalls.giveOnServer(GrugCore.getAdapter(), item, count);
        }

        /**
         * Clears the cursor of this server's own copy of the test player's menu, which is the clear
         * the starter's client sent from an overlay's delete (#1389). The default hands it to the
         * game's adapter, which on a server is the one that owns the menu.
         */
        default void applyDeleteCarried() {
            GrugCore.getAdapter().deleteCarriedItem();
        }

        /**
         * Drops the contents of this server's own copy of the block entity at the position, which
         * is the drop the starter's client sent (#1759). Answers the one-line error to show the
         * sender, or null when the drop happened, the way {@link #applyGive} and the give's own
         * refusal are separate arms. The default hands it to the game's adapter, which every
         * loader's link shares, and a unit test covers it while another overrides it to see what
         * was queued.
         */
        default String applyDropInventory(Object player, double x, double y, double z) {
            return GrugInventoryCalls.dropInventoryOnServer(GrugCore.getAdapter(), player, x, y, z);
        }

        /**
         * Writes the item named by the starter's client into a slot of this server's own copy of
         * the block entity at the position, which is the write {@code BlockEntity.set_item_in_slot}
         * performed on the client (#1759). Answers the same refusal {@link #applyDropInventory}
         * does.
         */
        default String applySetItemInSlot(
                Object player, double x, double y, double z, double slot, String item, int count) {
            return GrugInventoryCalls.setItemInSlotOnServer(
                    GrugCore.getAdapter(), player, x, y, z, slot, item, count);
        }

        /**
         * Moves the category's recipe into this server's own copy of the player's menu, which is
         * the move the starter's client asked for (#867). Both sides compute the plan from the menu
         * they hold, so the server applies it to the copy a test reads. Answers whether anything
         * moved, which the reference's server half does not tell the client: the button is the
         * client's and a refusal is silent.
         */
        default boolean applyTransfer(Object player, int category, int recipe, boolean max) {
            return GrugRecipeTransferCalls.performOnServer(
                    GrugCore.getAdapter(), player, category, recipe, max);
        }

        /**
         * Whether this loader gives to the player who asked, whoever they are, after an operator
         * check (#882), instead of only to the run's starter with the older {@link #applyGive}. A
         * loader that answers true implements {@link #playerOfSender}, {@link #tell} and {@link
         * #runOnServerThread}. The default is false, which is the older loaders' path until each
         * one has its own.
         */
        default boolean givesToSender() {
            return false;
        }

        /**
         * The server's player the sender is, or null when this loader has not learnt the player of
         * that sender or the player has left. {@link GrugControlServer#onRead} asks it on the
         * connection's own thread, to decide whether a message may be read there, and the drain
         * that applies a give asks it on the server thread, so a loader with its own onRead answers
         * it on both.
         */
        default Object playerOfSender(Object sender) {
            return null;
        }

        /**
         * Tells the sender's player a one-line error, shown the way the game shows a refused
         * command. Called on the server thread, only when {@link #givesToSender}.
         */
        default void tell(Object sender, String message) {}

        /**
         * Runs {@code task} on the server thread at its next opportunity, from any thread. A
         * player's give arrives on the network thread and changes the world, so it has to be
         * applied there, run or no run. Only when {@link #givesToSender}.
         */
        default void runOnServerThread(Runnable task) {
            task.run();
        }

        /**
         * Called once, on the server thread and before any give is applied, for a player whose
         * start is about to be judged, which happens only while no run has a starter. The harness's
         * CI servers make that player an operator here, so the start passes the operator check that
         * follows (#37) and the gives a run's tests make pass the same permission check a player's
         * would (#882). Core queues it with {@link GrugControlServer}'s own drain, ahead of the
         * start's judgement and of the gives in the same drain, so neither can be judged before the
         * grant. Only when {@link #givesToSender}; the default does nothing.
         */
        default void onRunStarted(Object starter) {}
    }

    /** A request that cannot be answered; its message is what the test's error says. */
    public static final class ControlException extends Exception {
        private static final long serialVersionUID = 1L;

        public ControlException(String message) {
            super(message);
        }
    }

    /** What kind of answer a request waits for, and the wire message that carries it. */
    private enum Answer {
        /** A PNG, cut into {@link GrugControlWire#ANSWER_CHUNK}s. */
        CHUNKS(GrugControlWire.ANSWER_CHUNK),
        /** One byte, from an {@link GrugControlWire#ANSWER_VALUE}. */
        VALUE(GrugControlWire.ANSWER_VALUE),
        /** One measurement, from an {@link GrugControlWire#ANSWER_NUMBER}. */
        NUMBER(GrugControlWire.ANSWER_NUMBER),
        /** A whole screen's measurements, from an {@link GrugControlWire#ANSWER_NUMBERS}. */
        NUMBERS(GrugControlWire.ANSWER_NUMBERS);

        /**
         * The wire type this kind of answer arrives as, declared by the constant itself, so a kind
         * added later cannot be mistaken for another one, which a {@code default:} arm that meant
         * the last of them would have let it be (#1289).
         */
        final byte wireType;

        Answer(byte wireType) {
            this.wireType = wireType;
        }
    }

    private static final class Pending {
        final CompletableFuture<byte[]> png = new CompletableFuture<>();
        final int width;
        final int height;

        /** A capture is answered by chunks, a call by a value or a number. */
        final Answer answer;

        byte[][] chunks = null;
        int received = 0;
        long bytes = 0;

        Pending(int width, int height, Answer answer) {
            this.width = width;
            this.height = height;
            this.answer = answer;
        }
    }

    private final Link link;
    private final long timeoutMillis;
    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, Pending> pending = new ConcurrentHashMap<>();
    private final AtomicReference<Object> starter = new AtomicReference<>();
    private final GrugSettledRevision settled = new GrugSettledRevision();

    /** Set from an accepted start until the run ends, also while its starter is gone. */
    private volatile boolean runStarted;

    /**
     * Whether the server thread owes itself a drain: a forwarded call can have left the server a
     * packet to read (#1094), or the starter's client asked for a give (#1280). It is set from two
     * threads and cleared on one. The server thread sets it in {@link #forward}, inside a test's
     * tick, because that call can have made the client send a packet. The connection's network
     * thread sets it in {@link #onMessage} when a give arrives, because a give changes the world
     * and only the server thread may apply it, so the give has to bring that thread here. The
     * server thread clears it in {@link #applyClientWork}, between ticks, which is the side that
     * pays the drain. It is volatile for the network thread's write.
     */
    private volatile boolean clientWorkPending;

    /**
     * How many of the loader's drains {@link #applyClientWork} pays before it gives up waiting for
     * the barrier behind a click packet (#1393). A drain is one bounded pass of the game's own
     * packet queue, so the cap is a number of passes rather than a time: 200 passes of 101 packets
     * on a1 is 20,200 packets, and 200 of 1001 on 1.2.5 is 200,200, far beyond anything a client
     * sends while one call waits. Reaching the cap is a broken ordering guarantee, not a slow
     * client, so it is reported rather than waited out. Visible for tests, which pin that bound.
     */
    static final int MAX_CLICK_DRAIN_PASSES = 200;

    /**
     * How many click packets the starter's client wrote have not been applied by this server yet
     * (#1393, #1774). The server thread adds one in {@link #forward}, before the call goes out, and
     * takes one back when the client's {@link GrugControlWire#CLICK_WRITTEN} barrier reaches {@link
     * #onMessage} after the loader had the click packet in front of it, or when the call fails
     * before the client could have written the packet. It counts rather than flags because a client
     * that clicks twice in one tick writes a click packet and then a barrier for each, and the flag
     * this replaces reasoned about one click per tick (#1750): its first barrier cleared it, so
     * {@link #applyClientWork} could stop with the second click's packet still in front of the game
     * thread. While any is owed, {@link #applyClientWork} keeps draining the connection: a barrier
     * was written behind its click packet on the same stream, so handling it proves that packet's
     * handler already ran, whatever the queue's length or the thread the loader handles the barrier
     * on. It is atomic because a loader that handles the barrier on the connection's network thread
     * (1.20.6) takes one back there while the server thread adds another.
     */
    private final AtomicInteger clickPacketsOwed = new AtomicInteger();

    /**
     * The changes the starter's client sent and this server has not applied yet, in the order they
     * arrived: a give (#1099), a clear of the cursor (#1389), a drop, or a slot write (#1759).
     * Written on the network thread, drained by {@link #applyClientWork} on the server thread,
     * because each changes the world and only that thread may.
     */
    private final Queue<ClientWork> gives;

    /**
     * The players whose start a loader with operator checks has still to judge (#37). A start is
     * judged by the same drain that applies gives, on the server thread where the operator list is
     * written, and ahead of the gives in every drain, so no give can be judged before its sender's
     * grant (#882) and no run has a starter who is not an operator.
     */
    private final Queue<Object> starts = new ConcurrentLinkedQueue<>();

    /** What a player who is not an operator is told when their start is refused (#37). */
    static final String START_REFUSAL = "You must be an operator to run tests.";

    /**
     * One change a joined client asked for, in the queue the server thread drains: a give's item
     * name and count, a clear of the server's cursor, a drop at a block, or a slot write. The
     * fields a kind does not use are zero or null.
     */
    private static final class ClientWork {
        /** One of the wire's {@code GIVE_REQUEST}, {@code DELETE_CARRIED_REQUEST}, ... types. */
        final byte type;

        /**
         * Who asked, or null for the older starter-only give path, whose give goes to the test
         * player.
         */
        final Object sender;

        /** The item a give names or a slot write writes. */
        final String item;

        /** How many a give gives or a slot write writes; 0 for a slot write clears the slot. */
        final int count;

        /** The block entity a drop or a slot write changes. */
        final double x;

        final double y;
        final double z;

        /** The slot a slot write writes. */
        final double slot;

        /** The category a recipe transfer moves, and the recipe within it. */
        final int category;

        final int recipe;

        /** Whether a recipe transfer is the reference's shift-click. */
        final boolean max;

        ClientWork(
                byte type,
                Object sender,
                String item,
                int count,
                double x,
                double y,
                double z,
                double slot) {
            this(type, sender, item, count, x, y, z, slot, 0, 0, false);
        }

        ClientWork(
                byte type,
                Object sender,
                String item,
                int count,
                double x,
                double y,
                double z,
                double slot,
                int category,
                int recipe,
                boolean max) {
            this.type = type;
            this.sender = sender;
            this.item = item;
            this.count = count;
            this.x = x;
            this.y = y;
            this.z = z;
            this.slot = slot;
            this.category = category;
            this.recipe = recipe;
            this.max = max;
        }

        static ClientWork give(Object sender, String item, int count) {
            return new ClientWork(GrugControlWire.GIVE_REQUEST, sender, item, count, 0, 0, 0, 0);
        }

        static ClientWork deleteCarried() {
            return new ClientWork(
                    GrugControlWire.DELETE_CARRIED_REQUEST, null, null, 0, 0, 0, 0, 0);
        }

        static ClientWork dropInventory(Object sender, double x, double y, double z) {
            return new ClientWork(
                    GrugControlWire.DROP_INVENTORY_REQUEST, sender, null, 0, x, y, z, 0);
        }

        static ClientWork setItemInSlot(
                Object sender, double x, double y, double z, double slot, String item, int count) {
            return new ClientWork(
                    GrugControlWire.SET_ITEM_IN_SLOT_REQUEST, sender, item, count, x, y, z, slot);
        }

        static ClientWork transfer(Object sender, int category, int recipe, boolean max) {
            return new ClientWork(
                    GrugControlWire.TRANSFER_REQUEST,
                    sender,
                    null,
                    0,
                    0,
                    0,
                    0,
                    0,
                    category,
                    recipe,
                    max);
        }
    }

    /**
     * The measurements the last {@link GrugControlWire#CALL_SCREEN_GEOMETRY} answered, and the two
     * revisions it was answered at, or null when nothing is known (#1277). A screen's geometry
     * moves only when the screen or the window changes, so one batch answers every read the test
     * makes until something can have moved it: see {@link #screenRead}.
     */
    private volatile double[] geometry;

    private long geometryWorldRevision = Long.MIN_VALUE;
    private long geometryScreenRevision = Long.MIN_VALUE;

    /**
     * The identity the last {@link #screenOpen} answer named, 0 when it said no screen was open, so
     * a screen that opened, closed or was replaced by another one is noticed (#1094, #1289).
     */
    private volatile long screenIdentity;

    /**
     * Counts the screen calls and disconnects since the last batch answer; the network thread's
     * {@link #onDisconnect} also bumps it, so it is atomic.
     */
    private final AtomicLong screenRevision = new AtomicLong();

    /** The screen can have moved or been replaced, so no batch answer may be trusted again. */
    private void forgetGeometry() {
        screenRevision.incrementAndGet();
    }

    public GrugControlServer(Link link, long timeoutMillis) {
        this(link, timeoutMillis, new ConcurrentLinkedQueue<ClientWork>());
    }

    /**
     * The constructor {@link #GrugControlServer(Link, long)} uses, with the give queue injected so
     * a test can hold the network thread inside the queue's {@code add} and run a drain in that
     * window. {@link #onMessage} queues a give before it marks the drain, and a test proves that
     * order is what keeps a drain that runs meanwhile from taking the mark and finding no give;
     * without the injection there is no way to stand between the two. Production passes a {@link
     * ConcurrentLinkedQueue}, and only this class ever adds to it or polls it.
     */
    @SuppressWarnings("unchecked")
    GrugControlServer(Link link, long timeoutMillis, Queue<?> gives) {
        this.link = link;
        this.timeoutMillis = timeoutMillis;
        this.gives = (Queue<ClientWork>) gives;
    }

    /**
     * Applies the packets the starter's client sent during the calls made since the last drain
     * (#1094). A loader calls this once before each runner tick, outside any grug call.
     *
     * <p>A test clicks, returns with {@code ctx.not_done()}, and asserts on a later tick, because
     * the click's effect is the server's: the client sends the game's own click packet before it
     * sends its control answer, TCP order puts it in the server's queue first, and the frozen
     * server thread cannot read it until the call returns. Draining here, before the next grug
     * call, is what applies the click, and it applies it to the server's own menu, so a slot change
     * reports an {@code item_inserted} error to the test's assertion rather than folding it into
     * the call that clicked (#583, #836).
     *
     * <p>A drain is paid by a forwarded call that can have sent a packet and by a give the client
     * asked for: a give marks the flag from the network thread, and the drain it pays is the
     * loader's own drain as well as this queue's, even though only the give is owed (#1280). A tick
     * that only reads a screen's geometry pays nothing, because a read cannot make the client send
     * anything; a call the wire says can send a packet still marks the flag when it happens to send
     * nothing, which costs one empty drain and keeps the rule simple.
     *
     * <p>A click is the one call whose packet must be applied before the next tick, so it is not
     * left to a single bounded pass: the client writes a {@link GrugControlWire#CLICK_WRITTEN}
     * barrier behind the click packet on the same connection, and this drains until every barrier
     * the client owes has been handled by the game thread's own queue. Handling a barrier proves
     * the click packet in front of it ran first, whatever the queue held behind the bound of one
     * pass (#1393). A tick that clicks twice owes two barriers, and the count is what keeps the
     * drain going between them (#1774). A barrier that never arrives is reported as the ordering
     * defect it is, rather than left for the test's assertion to blame the click.
     */
    public void applyClientWork() {
        if (!clientWorkPending) {
            return;
        }
        clientWorkPending = false;
        // One drain is one bounded pass of the game's own packet queue, and a click packet behind
        // that bound would be handled after the next tick had already asserted. The client sends a
        // barrier behind each click packet, so this keeps draining until every owed barrier is
        // handled (#1393, #1774).
        int passes = 0;
        do {
            link.applyClientWork();
            passes++;
        } while (clickPacketsOwed.get() > 0 && passes < MAX_CLICK_DRAIN_PASSES);
        if (clickPacketsOwed.get() > 0) {
            clickPacketsOwed.set(0);
            GrugErrors.recordHostFunctionException(
                    "The barrier behind a click packet that TestTickContext.click_screen wrote did"
                            + " not reach the server in "
                            + passes
                            + " drains of its connection, so the next tick cannot see the click."
                            + " This is the control channel's ordering, not the test's (#1393).");
        }
        // After the game's own packets, so a give sees the inventory a click of the same tick
        // already changed: the client sends both in that order, and this is the order it sees.
        drainGives();
    }

    /**
     * Applies the queued changes, on the server thread: the older starter-only give to the test
     * player, and a player's own give, drop or slot write to that player after the check that
     * decides whether they may (#882, #1759).
     */
    private void drainGives() {
        judgeStarts();
        ClientWork work;
        while ((work = gives.poll()) != null) {
            // Grants are read again after each change is taken, not only before the loop: the
            // network thread adds a start's grant before any give that follows it on the same
            // connection, so a change this poll returned was added after its sender's grant, and
            // this read, which is after the poll, sees that grant. A single read before the loop
            // could miss a grant added between it and the poll.
            judgeStarts();
            if (work.sender == null) {
                if (work.type == GrugControlWire.DELETE_CARRIED_REQUEST) {
                    link.applyDeleteCarried();
                } else {
                    link.applyGive(work.item, work.count);
                }
                continue;
            }
            Object player = link.playerOfSender(work.sender);
            if (player == null) {
                // The player left before the change was applied: nobody is left to tell.
                continue;
            }
            String refusal;
            if (work.type == GrugControlWire.DROP_INVENTORY_REQUEST) {
                refusal = link.applyDropInventory(player, work.x, work.y, work.z);
            } else if (work.type == GrugControlWire.SET_ITEM_IN_SLOT_REQUEST) {
                refusal =
                        link.applySetItemInSlot(
                                player, work.x, work.y, work.z, work.slot, work.item, work.count);
            } else if (work.type == GrugControlWire.TRANSFER_REQUEST) {
                // No refusal is sent back: the reference's server half is silent, and the client's
                // button state is what a test reads.
                link.applyTransfer(player, work.category, work.recipe, work.max);
                continue;
            } else {
                refusal =
                        GrugGiveCalls.giveToPlayer(
                                GrugCore.getAdapter(), player, work.item, work.count);
            }
            if (refusal != null) {
                link.tell(work.sender, refusal);
            }
        }
    }

    /**
     * Reports a start that does not get the run. When another player owns it, the sender is sent
     * the end of the run: its client began one before asking, and a client left holding it keeps
     * levelling its own player's view every frame, which turned the second player of the 1.20.6 leg
     * away from the camera or not depending on that client's frame rate (#3226).
     */
    private void ignoreStart(Object sender) {
        System.out.println("[GRUG CONTROL] " + sender + " sent a start, which was ignored");
        Object owner = starter.get();
        if (owner != null && !owner.equals(sender)) {
            link.sendToStarter(sender, GrugControlWire.runEnd());
        }
    }

    /**
     * Judges each start still queued, on the server thread (#37). The first start of a player who
     * is an operator owns the run, as a start always has; a later one is ignored and its run ended
     * (#1027, #3226), and a start of a player who is not an operator is refused: the player is told
     * so in chat, and the client is sent the end of the run so it puts back what its start changed,
     * rather than the start being a silent no-op. A refused start leaves the run free for the next
     * player's.
     */
    private void judgeStarts() {
        Object candidate;
        while ((candidate = starts.poll()) != null) {
            if (starter.get() != null) {
                // The first start owns the run, so a second player's start, or a reconnected
                // client's, is ignored rather than moving the run to it (#1027). The client says it
                // sent its start either way, so this line is what run-multiplayer.sh reads to know
                // that two real starts reached the server and only one was accepted.
                ignoreStart(candidate);
                continue;
            }
            Object player = link.playerOfSender(candidate);
            if (player == null) {
                // The player left before the start was judged: nobody is left to tell.
                continue;
            }
            link.onRunStarted(candidate);
            if (!GrugCore.getAdapter().isOperator(player)) {
                System.out.println(
                        "[GRUG CONTROL] "
                                + candidate
                                + " sent a start, which was refused: not an operator");
                link.tell(candidate, START_REFUSAL);
                link.sendToStarter(candidate, GrugControlWire.runEnd());
                continue;
            }
            starter.set(candidate);
            runStarted = true;
            System.out.println("[GRUG CONTROL] " + candidate + " started the run");
        }
    }

    /**
     * Drops the gives the starter's client sent that this server has not applied yet (#1144).
     *
     * <p>The runner calls this when it resets the state a test starts from, between two tests. A
     * give sent as one test ended is applied by the drain that follows it, which is the next test's
     * first drain: without this drop, the give lands after the reset and the new test starts with
     * an item it never asked for, which is the leak the promoted tests exist to catch.
     */
    public void forgetQueuedGives() {
        gives.clear();
    }

    /**
     * The player a dedicated server's run belongs to: the one who started it, and before any start
     * the first joined one. Once a run started there is no other answer until it ends, so a run
     * whose starter left has no player rather than one who never started it (#1027).
     *
     * @param playerOf the loader's player for the starter, or null when it has none
     * @param first the first joined player, or null when nobody has joined
     */
    public <T> T runPlayer(Function<Object, T> playerOf, Supplier<T> first) {
        Object owner = starter.get();
        if (owner != null) {
            return playerOf.apply(owner);
        }
        return runStarted ? null : first.get();
    }

    /** The player who started the run, or null when none has. */
    public Object starter() {
        return starter.get();
    }

    /** Whether a player has started a run. */
    public boolean hasStarter() {
        return starter.get() != null;
    }

    /**
     * Handles a message a connection's reader thread has just read, there, when it may be handled
     * there: as {@link GrugControlWire#handledOnRead} says, an answer always and a give once a
     * starter exists and the loader has learnt who sent it (#1280, #1418). Answers whether it was
     * handled, so the loader lets the game thread read the message when this answers false.
     *
     * <p>A give is taken there because the frozen server thread only reaches its connection's drain
     * between two calls, so a give left to the game thread can arrive many ticks late, or never.
     * But a give is applied to a player, and a loader learns a player only when the game thread
     * handles that connection's first control message. A give that arrives before the start of its
     * own connection has been handled has no starter to be attributed to yet and no player to be
     * given to, while that start is still queued for the game thread, so taking the give on the
     * reader thread would drop it (#1288, #1418). Left to the game thread, the give is read after
     * the start it followed, which is the stream order a server keeps on its own, and that thread
     * learns the player on the way.
     *
     * <p>{@code sender} is the connection the message was read from. Whether the loader has learnt
     * that connection's player is asked here, of {@link Link#playerOfSender}, which is the same
     * lookup the drain gives through: a loader that answered that question itself would be making a
     * second decision at each read site, and no unit test of the loader could reach it without a
     * game connection (#1418).
     */
    public boolean onRead(Object sender, byte[] bytes) {
        if (bytes.length == 0) {
            return false;
        }
        if (!handlesOnRead(bytes[0], sender)) {
            return false;
        }
        // A sender the loader could not name is passed on: the server fails an answer it cannot
        // attribute and drops anything else.
        onMessage(sender, bytes);
        return true;
    }

    /**
     * Whether a message of {@code type} from {@code sender} may be handled on the connection's
     * reader thread right now: an answer always, and a give once a starter exists and the loader
     * has learnt that connection's player. An answer is taken either way: it can only arrive while
     * a call waits, which needs a starter already, and one the server cannot attribute has to reach
     * core, which fails what waits on it, rather than wait for a game thread that the call itself
     * has frozen.
     */
    boolean handlesOnRead(byte type, Object sender) {
        if (!GrugControlWire.handledOnRead(type)) {
            return false;
        }
        if (GrugControlWire.isAnswer(type)) {
            return true;
        }
        if (!hasStarter()) {
            return false;
        }
        // The starter is known by construction: only a message the game thread handled can have set
        // it, and that message is where the loader learnt that connection's player.
        return sender != null
                && (sender.equals(starter.get()) || link.playerOfSender(sender) != null);
    }

    /**
     * Handles a message from {@code sender}, on the network thread. A start sets the starter when
     * there is none and the loader allows the sender; anything else counts only from the starter,
     * except a give on a loader that gives to its sender (#882), which any player may ask for.
     */
    public void onMessage(Object sender, byte[] bytes) {
        GrugControlWire.Message message;
        try {
            message = GrugControlWire.decode(bytes);
        } catch (IllegalArgumentException e) {
            if (sender == null || sender.equals(starter.get())) {
                failAll("The client sent a malformed control message: " + e.getMessage());
            }
            return;
        }
        if (sender == null) {
            // The loader could not say who sent this. Only an answer is worth failing for: it is
            // the only message something waits on, so an unattributable one fails what waits
            // instead of letting it time out. A give waits for nothing, so an unattributable one is
            // dropped: failing the calls in flight would blame them for a message they never sent
            // (#1288).
            if (GrugControlWire.isAnswer(message.type)) {
                failAll("An answer arrived from a sender the server could not identify.");
            }
            return;
        }
        boolean fromStarter = sender.equals(starter.get());
        if (message.type == GrugControlWire.RUN_START) {
            boolean may = link.mayStartRun(sender);
            if (may && link.givesToSender()) {
                // A loader with operator checks (#882, #37) judges the start where the operator
                // list is written, on the server thread, and only then makes the sender the
                // starter. The scheduled drain covers a server with no run, whose runner never
                // calls applyClientWork; the add comes before the mark for the reason given below.
                starts.add(sender);
                clientWorkPending = true;
                link.runOnServerThread(this::drainGives);
            } else if (may && starter.compareAndSet(null, sender)) {
                runStarted = true;
                System.out.println("[GRUG CONTROL] " + sender + " started the run");
            } else {
                ignoreStart(sender);
            }
            return;
        }
        if (message.type == GrugControlWire.GIVE_REQUEST && link.givesToSender()) {
            // A player's own give (#882): any player may ask, none of it is the run's business, and
            // the operator check happens where the give is applied, on the server thread, so the
            // operator list is read where it is written. The order of the add and the mark is the
            // one explained below, and the scheduled drain covers a server with no run, whose
            // runner never calls applyClientWork.
            gives.add(ClientWork.give(sender, message.text, message.x1));
            clientWorkPending = true;
            link.runOnServerThread(this::drainGives);
            return;
        }
        if (!fromStarter) {
            return;
        }
        if (message.type == GrugControlWire.CLICK_WRITTEN) {
            // Left to the game thread by {@link GrugControlWire#handledOnRead}, so on every loader
            // that reads its control messages there, reaching this line means the connection's own
            // queue handled the click packet in front of this barrier first. A loader that takes
            // its control messages on the network thread (1.20.6) has already given the game
            // thread the click packet's handler, and its applyClientWork empties that whole queue.
            // One barrier per click packet, so this takes one back rather than clearing the debt:
            // a second click of the same tick is still owed, and only its own barrier pays it
            // (#1774). The floor keeps a barrier whose call already failed from paying another
            // click's debt.
            clickPacketsOwed.updateAndGet(owed -> Math.max(0, owed - 1));
            return;
        }
        if (message.type == GrugControlWire.GIVE_REQUEST) {
            // The client's half of a give its overlay's click performed (#1099): the client has the
            // item list and this server has the player, so the client names the item and this
            // server gives its own item of that name to its own copy. Applied by the next
            // applyClientWork, on the server thread, because it changes the world.
            //
            // The give joins the queue before the flag is marked, and that order is load-bearing:
            // a drain that reads the flag then finds the give, so this thread cannot mark a drain
            // that has already polled, which would leave the give unapplied until an unrelated call
            // marked the flag again. The two-thread test that holds the network thread inside the
            // queue's add pins this.
            gives.add(ClientWork.give(null, message.text, message.x1));
            clientWorkPending = true;
            return;
        }
        if (message.type == GrugControlWire.DELETE_CARRIED_REQUEST) {
            // The client's half of a delete its overlay's click performed (#1389): the client
            // cleared its mirror of the cursor and this server clears its own, which is the one a
            // test reads. It joins the same queue as a give, in the same order of add and mark, so
            // it is applied by the next applyClientWork in the order the client sent it.
            gives.add(ClientWork.deleteCarried());
            clientWorkPending = true;
            return;
        }
        if (message.type == GrugControlWire.DROP_INVENTORY_REQUEST) {
            // The client's half of a drop its overlay's click performed (#1759): the block entity
            // the test reads is this server's, and a drop into the client's mirror is overwritten
            // by the next block entity packet, so the client names the position and this server
            // drops its own. It joins the same queue, in the same order of add and mark, so a drop
            // and the slot write before it apply in the order the client sent them.
            gives.add(
                    ClientWork.dropInventory(sender, message.volume, message.pitch, message.third));
            clientWorkPending = true;
            return;
        }
        if (message.type == GrugControlWire.SET_ITEM_IN_SLOT_REQUEST) {
            // The client's half of a slot write its overlay's click performed (#1759), queued for
            // the same reason and in the same shape as the drop above. The item arrives by name,
            // because the two processes can list the same items in different orders.
            gives.add(
                    ClientWork.setItemInSlot(
                            sender,
                            message.volume,
                            message.pitch,
                            message.third,
                            message.fourth,
                            message.text,
                            (int) message.fifth));
            clientWorkPending = true;
            return;
        }
        if (message.type == GrugControlWire.TRANSFER_REQUEST) {
            // The client's half of the recipe screen's transfer button (#867): the menu a test
            // reads is this server's, so the move is queued and computed again from that menu. The
            // category and recipe are the indices the client's book gave, and both processes build
            // the same book from the same game data, so no item or slot crosses the wire.
            gives.add(ClientWork.transfer(sender, message.x1, message.y1, message.x2 != 0));
            clientWorkPending = true;
            return;
        }
        if (!GrugControlWire.isAnswer(message.type)) {
            failAll("The client sent a control message of type " + message.type + ".");
            return;
        }
        Pending request = pending.get(message.id);
        if (request == null) {
            // Late or repeated: the request finished already, which is an expected race.
            return;
        }
        if (message.type == GrugControlWire.ANSWER_ERROR) {
            request.png.completeExceptionally(new ControlException(message.text));
        } else if (wrongKind(request.answer, message.type)) {
            request.png.completeExceptionally(
                    new ControlException(
                            "The client answered request "
                                    + message.id
                                    + " with the wrong kind of answer."));
        } else if (request.answer == Answer.VALUE) {
            request.png.complete(new byte[] {message.value});
        } else if (request.answer == Answer.NUMBER) {
            request.png.complete(java.nio.ByteBuffer.allocate(8).putDouble(message.number).array());
        } else if (request.answer == Answer.NUMBERS) {
            java.nio.ByteBuffer numbers = java.nio.ByteBuffer.allocate(8 * message.numbers.length);
            for (double number : message.numbers) {
                numbers.putDouble(number);
            }
            request.png.complete(numbers.array());
        } else {
            accept(request, message);
        }
    }

    /** Whether a message of type {@code type} is not the answer {@code answer} waits for. */
    private static boolean wrongKind(Answer answer, byte type) {
        // Each kind names its own wire type, so a kind added later cannot be answered as this one.
        return type != answer.wireType;
    }

    /** Fails every request that is waiting, as the starter's call error. */
    private void failAll(String reason) {
        for (Pending request : pending.values()) {
            request.png.completeExceptionally(new ControlException(reason));
        }
    }

    /** The run is over: tells the starter's client, forgets it, and fails what still waits. */
    public void endRun() {
        runStarted = false;
        Object to = starter.getAndSet(null);
        if (to != null) {
            link.sendToStarter(to, GrugControlWire.runEnd());
        }
        settled.forget();
        gives.clear();
        forgetGeometry();
        geometry = null;
        screenIdentity = 0;
        failAll("The run ended while the call was waiting.");
    }

    /** {@code sender} is gone: if it started the run, the run has no screen any more. */
    public void onDisconnect(Object sender) {
        if (sender != null && starter.compareAndSet(sender, null)) {
            // The client that answered is gone, so an answer remembered for its revision says
            // nothing about the client a later starter uses.
            settled.forget();
            gives.clear();
            // The revision before the cache: a batch answer from the call in flight may still be
            // stored after this returned, and the bumped revision is what says it is not this
            // client's (#1289).
            forgetGeometry();
            geometry = null;
            screenIdentity = 0;
            failAll("The player who started the run disconnected.");
        }
    }

    private static void accept(Pending request, GrugControlWire.Message chunk) {
        synchronized (request) {
            if (request.chunks == null) {
                request.chunks = new byte[chunk.total][];
            }
            // decode already guarantees 0 <= index < total.
            if (chunk.total != request.chunks.length || request.chunks[chunk.index] != null) {
                request.png.completeExceptionally(
                        new ControlException(
                                "The client's answer has an inconsistent chunk "
                                        + chunk.index
                                        + " of "
                                        + chunk.total
                                        + "."));
                return;
            }
            // Each chunk is at most MAX_CHUNK and the sum is checked against the cap on every
            // chunk, so this cannot overflow.
            request.bytes = Math.addExact(request.bytes, (long) chunk.data.length);
            if (request.bytes > GrugControlWire.MAX_PNG_BYTES) {
                request.png.completeExceptionally(
                        new ControlException(
                                "The client's answer is over "
                                        + GrugControlWire.MAX_PNG_BYTES
                                        + " bytes of PNG."));
                return;
            }
            request.chunks[chunk.index] = chunk.data;
            request.received++;
            if (request.received < request.chunks.length) {
                return;
            }
            byte[] whole = new byte[(int) request.bytes];
            int at = 0;
            for (byte[] piece : request.chunks) {
                System.arraycopy(piece, 0, whole, at, piece.length);
                at += piece.length;
            }
            request.png.complete(whole);
        }
    }

    /**
     * Asks the starter's client for the rectangle of its frame and waits for it, with the world
     * frozen. {@code eye} is the eye the test's room was built above, which the client waits for
     * its own camera to reach before it captures (#1161). Called from the server thread.
     */
    public BufferedImage capture(Vec3 eye, int x1, int y1, int x2, int y2) throws ControlException {
        Object to = starter.get();
        if (to == null) {
            throw new ControlException(
                    "No client has started a run, so there is no screen to capture. A client"
                            + " starts a run when its player starts one.");
        }
        if (eye == null) {
            throw new ControlException(
                    "There is no test camera to take a capture from, so the client would not know"
                            + " which view to draw.");
        }
        long id = nextId.getAndIncrement();
        Pending request = new Pending(x2 - x1, y2 - y1, Answer.CHUNKS);
        pending.put(id, request);
        long startNanos = System.nanoTime();
        try {
            link.flushWorld();
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + ": capture ("
                            + x1
                            + ","
                            + y1
                            + ","
                            + x2
                            + ","
                            + y2
                            + ") from the eye ("
                            + eye.x()
                            + ","
                            + eye.y()
                            + ","
                            + eye.z()
                            + ") sent to "
                            + to
                            + ", the world is frozen until the client answers");
            if (!link.sendToStarter(
                    to,
                    GrugControlWire.captureRequest(
                            id, x1, y1, x2, y2, eye.x(), eye.y(), eye.z()))) {
                throw new ControlException(
                        "The player who started the run is not connected any more.");
            }
            byte[] png = await(request, id);
            BufferedImage image = decodeChecked(png, request, id);
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + " answered: a "
                            + image.getWidth()
                            + "x"
                            + image.getHeight()
                            + " image, mean colour "
                            + meanColour(image));
            return image;
        } finally {
            pending.remove(id);
            long millis = (System.nanoTime() - startNanos) / 1_000_000L;
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + " finished after "
                            + millis
                            + " ms: the world was frozen for about "
                            + (millis / 50)
                            + " ticks and is running again");
        }
    }

    /** Waits for the answer to request {@code id}, or throws why there is none. */
    private byte[] await(Pending request, long id) throws ControlException {
        try {
            return request.png.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            GrugControlTrace.unanswered(id);
            throw new ControlException(
                    "The client did not answer request "
                            + id
                            + " within "
                            + timeoutMillis
                            + " ms, so the run gave up waiting and the world is running"
                            + " again.");
        } catch (ExecutionException e) {
            throw new ControlException(
                    "The client refused or failed request "
                            + id
                            + ": "
                            + e.getCause().getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ControlException("The wait for the client's answer was interrupted.");
        }
    }

    private static final AtomicBoolean FAILED = new AtomicBoolean();

    /** Forgets that a forwarded call failed; the server thread calls it before a sequence. */
    public static void clearFailure() {
        FAILED.set(false);
    }

    /**
     * Whether a forwarded call has failed since {@link #clearFailure}, so a host function that made
     * more than one call reports the first cause and not a second one it led to.
     */
    public static boolean failed() {
        return FAILED.get();
    }

    /** Asks the starter's client whether the game has the sound under {@code path}. */
    public boolean hasSound(String path) throws ControlException {
        byte result = call(GrugControlWire.CALL_HAS_SOUND, path, 0, 0, 0);
        return yesOrNo(result, "has_sound");
    }

    /** Asks the starter's client to play the sound under {@code path}, and waits for its ack. */
    public void playUiSound(String path, double volume, double pitch) throws ControlException {
        byte result = call(GrugControlWire.CALL_PLAY_UI_SOUND, path, volume, pitch, 0);
        if (result != 1) {
            throw failure("The client answered play_ui_sound with " + result + ", not the ack 1.");
        }
    }

    /**
     * Asks the starter's client which screen it has open (#1094), and answers whether it has one.
     * The answer is the screen's identity rather than a yes or no, so a screen replaced by another
     * one while the panel stayed open is not the screen the batch measured (#1289).
     */
    public boolean screenOpen() throws ControlException {
        double answer = number(GrugControlWire.CALL_SCREEN_OPEN, "", 0, 0, 0);
        if (!Double.isFinite(answer) || answer < 0 || answer != Math.floor(answer)) {
            throw failure(
                    "The client answered screen_open with "
                            + answer
                            + ", not the identity of a screen.");
        }
        // A screen that opened or closed since the last ask, or one that replaced another while
        // it stayed open, is not the screen the batch measured, so a read after an observed change
        // asks again even when nothing here announced it.
        if ((long) answer != screenIdentity) {
            screenIdentity = (long) answer;
            forgetGeometry();
        }
        return screenIdentity != 0;
    }

    /**
     * Asks the starter's client for one of its screen's measurements, named as {@link
     * GrugScreenCalls} names them (#1094). A client with no screen open answers 0.
     *
     * <p>The first read forwards one {@link GrugControlWire#CALL_SCREEN_GEOMETRY} for all {@link
     * GrugControlWire#GEOMETRY_COUNT} measurements and answers the rest from it (#1277), because a
     * test works a screen's geometry out through helpers that read several of them in one tick, and
     * on a client that reads its packets once per frame every round trip costs that frame. The name
     * is checked here, exactly as a single read checked it, so a name with no measurement is
     * refused with the same error, and a read after a screen that moved can never answer from the
     * old one: every call that can move or replace the screen drops the answer first, so does every
     * world change, because a block the test bends can open or close the screen the client shows,
     * and so does a screen {@link #screenOpen} saw opened, closed or replaced since the last
     * answer. The runner rebuilds the room before each test, which is a world change too, so no
     * test reads the screen a previous one left.
     */
    public double screenRead(String read) throws ControlException {
        String problem = callProblem(GrugControlWire.CALL_SCREEN_READ, read, 0, 0, 0);
        if (problem != null) {
            throw failure("The call was not sent: " + problem);
        }
        return GrugScreenCalls.fromGeometry(geometry(), read);
    }

    /**
     * The measurements of the starter's client's screen, from the answer the last batch got when
     * nothing can have moved it since, or from one forward now.
     */
    private double[] geometry() throws ControlException {
        long world = GrugWorldRevision.current();
        long screen = screenRevision.get();
        double[] known = geometry;
        if (known != null && geometryWorldRevision == world && geometryScreenRevision == screen) {
            return known;
        }
        Object asked = starter.get();
        double[] values = numbers(GrugControlWire.CALL_SCREEN_GEOMETRY, "", 0, 0, 0);
        rememberGeometry(asked, values, world, screen);
        return values;
    }

    /**
     * Remembers a batch answer for the revisions it was asked at, unless the client it was asked of
     * is no longer the starter. The network thread's {@link #onDisconnect} clears the cache and
     * bumps the revision while an answer can be in flight, so storing after it returned would put
     * the screen of a client that left back (#1289). An answer that arrives then is still this
     * read's, because the client did answer, and no later read's.
     *
     * <p>Package-private so a unit test can reach the store with a client that has gone, which is
     * the order the two threads cannot be made to take in a test otherwise, and can see that the
     * answer was refused and that one from the client that is still there was kept.
     */
    boolean rememberGeometry(Object asked, double[] values, long world, long screen) {
        if (asked == null || asked != starter.get()) {
            return false;
        }
        geometry = values;
        geometryWorldRevision = world;
        geometryScreenRevision = screen;
        return true;
    }

    /**
     * Asks the starter's client to press a key on its open screen, and answers whether an overlay
     * took it (#1094).
     */
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release)
            throws ControlException {
        forgetGeometry();
        // The shift flag rides in the fourth number, which an older client ignores, so a press
        // without shift is read the same by both.
        byte result =
                call(
                        GrugControlWire.CALL_PRESS_SCREEN_KEY,
                        "",
                        key,
                        ctrl ? 1 : 0,
                        release ? 1 : 0,
                        shift ? 1 : 0,
                        0,
                        0);
        return yesOrNo(result, "press_screen_key");
    }

    /**
     * Asks the starter's client to press one character with control and alt held, as Windows
     * reports an AltGr press, and answers whether the screen took it (#1906).
     */
    public boolean pressScreenKeyAltgr(int key) throws ControlException {
        forgetGeometry();
        // The AltGr flag rides in the fifth number, which an older client ignores.
        byte result = call(GrugControlWire.CALL_PRESS_SCREEN_KEY, "", key, 1, 0, 0, 1, 0);
        return yesOrNo(result, "press_screen_key_altgr");
    }

    /**
     * Asks the starter's client to turn its mouse wheel on its open screen, and answers whether an
     * overlay took the movement (#1094).
     */
    public boolean scrollScreen(double x, double y, double delta) throws ControlException {
        forgetGeometry();
        byte result = call(GrugControlWire.CALL_SCROLL_SCREEN, "", x, y, delta);
        return yesOrNo(result, "scroll_screen");
    }

    /** Asks the starter's client to close its screen, and waits for its ack (#1094). */
    public void closeScreen() throws ControlException {
        forgetGeometry();
        byte result = call(GrugControlWire.CALL_CLOSE_SCREEN, "", 0, 0, 0);
        if (result != 1) {
            throw failure("The client answered close_screen with " + result + ", not the ack 1.");
        }
    }

    /**
     * Asks the starter's client for one component of its own render camera (#1161), 0 for x, 1 for
     * y and 2 for z.
     */
    public double camera(int axis) throws ControlException {
        return number(GrugControlWire.CALL_CAMERA, "", axis, 0, 0);
    }

    /**
     * Asks the starter's client to press a mouse button on its open screen, and answers whether an
     * overlay took the press (#1094). The press is the client's half of a container click: the
     * click packet it sends is applied by {@link #applyClientWork} on a later tick.
     */
    public boolean clickScreen(double x, double y, int button) throws ControlException {
        forgetGeometry();
        byte result = call(GrugControlWire.CALL_CLICK_SCREEN, "", x, y, button);
        return yesOrNo(result, "click_screen");
    }

    /** Asks the starter's client to open its own inventory, and waits for its ack (#1094). */
    public void openInventory() throws ControlException {
        forgetGeometry();
        byte result = call(GrugControlWire.CALL_OPEN_INVENTORY, "", 0, 0, 0);
        if (result != 1) {
            throw failure("The client answered open_inventory with " + result + ", not the ack 1.");
        }
    }

    /**
     * Asks the starter's client for the number saved under {@code name} by its own copy of the
     * block entity at the position, which is the copy a frame pass reads (#1162). A server's copy
     * is the one it simulates, so a test that wants to know whether a change reached the client's
     * copy has to ask the client.
     */
    public double savedNumber(double x, double y, double z, String name) throws ControlException {
        return number(GrugControlWire.CALL_SAVED_NUMBER, name, x, y, z);
    }

    /**
     * Asks the starter's client for the fingerprint of the block light of the section a position
     * falls in, in its own copy of the world, which is the copy its mesher bakes a room from
     * (#1207). A server's copy is the world it simulates, so a test that wants to know whether a
     * light change reached the client's copy has to ask the client.
     */
    public double clientLightFingerprint(double x, double y, double z) throws ControlException {
        return number(GrugControlWire.CALL_CLIENT_LIGHT, "", x, y, z);
    }

    /**
     * Asks the starter's client whether its own chunk map holds a block entity at the position,
     * which is {@code TestTickContext.client_block_entity_present} (#2107). The map is asked rather
     * than the game's lookup, because the lookup makes a block entity for a block that has none, so
     * a tile the client kept would answer absent from the lookup the moment it was asked.
     *
     * <p>The world is flushed first, as {@link #blockSelectionContains} flushes it, because a
     * test's block placements are queued until the tick ends: without the flush the client would
     * read the chunk as it was before the test cleared the block.
     */
    public boolean clientBlockEntityPresent(double x, double y, double z) throws ControlException {
        if (starter.get() == null) {
            throw new ControlException(
                    "No client has started a run, so there is no client block entity to read. A"
                            + " client starts a run when its player starts one.");
        }
        link.flushWorld();
        byte result = call(GrugControlWire.CALL_CLIENT_BLOCK_ENTITY, "", x, y, z);
        return yesOrNo(result, "client_block_entity_present");
    }

    /**
     * Asks the starter's client how far it has applied the tagged saved-data packets of its own
     * copy of the world it is in now, which a dimension travel waits for before it reports arrival
     * (#2306). A loader that counts them answers the number of distinct positions it applied, and
     * one that tags them answers the highest tag, so the answer only rises as packets arrive. It is
     * 0 before any tagged packet, and 0 again for a world the client only just respawned into, so a
     * resent packet that the client applied cannot be confused with one it applied in the level it
     * left.
     */
    public double savedDataApplied() throws ControlException {
        if (starter.get() == null) {
            throw new ControlException(
                    "No client has started a run, so there is no client copy to read the applied"
                            + " saved data from. A client starts a run when its player starts"
                            + " one.");
        }
        return number(GrugControlWire.CALL_SAVED_DATA_APPLIED, "", 0, 0, 0);
    }

    /**
     * Asks the starter's client whether it draws overlays at all, which is what {@code
     * Test.overlay_supported} answers (#1099): a server's own answer is always false, because the
     * loader marks support when it registers the screen hooks it only has on a client.
     */
    public boolean overlaySupported() throws ControlException {
        byte result = call(GrugControlWire.CALL_OVERLAY_SUPPORTED, "", 0, 0, 0);
        return yesOrNo(result, "overlay_supported");
    }

    /**
     * Asks the starter's client whether a frame has drawn the overlay of the mod named {@code mod},
     * which is the mod that owns the running test, on the screen it has open now (#1099). The
     * client keeps the mark per mod, so a later test of another mod does not read this one's frame.
     */
    public boolean overlayDrawn(String mod) throws ControlException {
        byte result = call(GrugControlWire.CALL_OVERLAY_DRAWN, mod, 0, 0, 0);
        return yesOrNo(result, "overlay_drawn");
    }

    /**
     * Asks the starter's client whether its drawn mark was already clear when the first frame of
     * the screen it has open now began, which is {@code
     * TestTickContext.overlay_first_frame_cleared} (#1391). A server that read its own mark would
     * answer about a screen no frame of its own ever drew; a joined client's frames are between the
     * open and the read, so only its own record at the moment the frame began tells whether the
     * screen-open hook ran before it.
     */
    public boolean overlayFirstFrameCleared(String mod) throws ControlException {
        byte result = call(GrugControlWire.CALL_OVERLAY_FIRST_FRAME, mod, 0, 0, 0);
        return yesOrNo(result, "overlay_first_frame_cleared");
    }

    /**
     * Asks the starter's client whether its own copy of the block at the position shows the mining
     * crack over the block's own geometry (#1040).
     */
    public boolean miningCrack(double x, double y, double z) throws ControlException {
        // The test may have placed the block this tick, and the client can only crack what it has.
        link.flushWorld();
        byte result = call(GrugControlWire.CALL_MINING_CRACK, "", x, y, z);
        return yesOrNo(result, "mining_crack");
    }

    /**
     * Asks the starter's client whether the box its game targets and outlines for the block at the
     * position contains the block-local point, which is {@code TestTickContext.block_selection}
     * (#1441). The box is the client's outline, and a 1.2.5 dedicated server has no selection-box
     * method on its own block class at all, so the joined client is the only place the answer
     * exists.
     *
     * <p>The world is flushed first, as a capture flushes it, because a test's block placements are
     * queued until the tick ends: without the flush the client would read the world as it was
     * before the test built what it asks about.
     */
    public boolean blockSelectionContains(
            double x, double y, double z, double pointX, double pointY, double pointZ)
            throws ControlException {
        if (starter.get() == null) {
            throw new ControlException(
                    "No client has started a run, so there is no block selection to read. A client"
                            + " starts a run when its player starts one.");
        }
        link.flushWorld();
        byte result =
                call(GrugControlWire.CALL_BLOCK_SELECTION, "", x, y, z, pointX, pointY, pointZ);
        return yesOrNo(result, "block_selection");
    }

    /**
     * Asks the starter's client to put the mod file under {@code path} into the state at {@code
     * stateIndex} of {@code GrugModFileStates}, in its own mods directory (#1040), and waits for
     * its ack.
     */
    public void modFileState(String path, int stateIndex) throws ControlException {
        // The answer is only the ack: a client that could not set the state answers an error,
        // which the call reports.
        call(GrugControlWire.CALL_MOD_FILE_STATE, path, stateIndex, 0, 0);
    }

    /**
     * How many changes to {@code path} the starter's engine has reported, or, when {@code
     * loaderReloads} is set, how many reloads its loader has finished for it (#1040).
     */
    public double reloadCount(String path, boolean loaderReloads) throws ControlException {
        return number(GrugControlWire.CALL_RELOAD_COUNT, path, loaderReloads ? 1 : 0, 0, 0);
    }

    /** How many of the named item the joined client's own inventory holds (#3189). */
    public double inventoryCount(String itemName) throws ControlException {
        return number(GrugControlWire.CALL_INVENTORY_COUNT, itemName, 0, 0, 0);
    }

    /**
     * Asks the starter's client one of the normalization questions of {@code
     * GrugControlWire.NORMALIZATION_*} (#1040): the capabilities are the client's GL state, which a
     * server has none of.
     */
    public boolean normalization(int operation) throws ControlException {
        byte result = call(GrugControlWire.CALL_NORMALIZATION, "", operation, 0, 0);
        return yesOrNo(result, "normalization");
    }

    /**
     * Asks the starter's client whether it asks the overlays' world key, HUD and world exports at
     * all (#1040): a server's own answer is always false, because the loader marks support where it
     * registers the hooks it only has on a client.
     */
    public boolean worldOverlaySupported() throws ControlException {
        byte result =
                call(
                        GrugControlWire.CALL_WORLD_OVERLAY,
                        "",
                        GrugControlWire.WORLD_OVERLAY_SUPPORTED,
                        0,
                        0);
        return yesOrNo(result, "world_overlay_supported");
    }

    /**
     * Asks the starter's client whether a frame has drawn the world overlay of the mod named {@code
     * mod}, which owns the running test, since its last key press (#1040). The client keeps the
     * mark for the mod it was last told, so a test of another mod does not read this one's frame.
     */
    public boolean worldOverlayDrawn(String mod) throws ControlException {
        byte result =
                call(
                        GrugControlWire.CALL_WORLD_OVERLAY,
                        mod,
                        GrugControlWire.WORLD_OVERLAY_DRAWN,
                        0,
                        0);
        return yesOrNo(result, "world_overlay_drawn");
    }

    /**
     * Presses one letter or digit key in the world of the starter's client, which delivers it to
     * the world_key export of every overlay the way a real press does while no screen is open
     * (#1040). The mod is the one that owns the running test, so the frame the press causes is
     * counted for it.
     */
    public void pressWorldKey(String mod, int key, boolean ctrl) throws ControlException {
        byte result =
                call(
                        GrugControlWire.CALL_WORLD_OVERLAY,
                        mod,
                        GrugControlWire.WORLD_OVERLAY_PRESS_KEY,
                        key,
                        ctrl ? 1 : 0);
        yesOrNo(result, "press_world_key");
    }

    /** The 1 or 0 a yes-or-no call answers, or the error that fails the call. */
    private static boolean yesOrNo(byte result, String call) throws ControlException {
        if (result != 0 && result != 1) {
            throw failure("The client answered " + call + " with " + result + ", not 0 or 1.");
        }
        return result == 1;
    }

    /**
     * Asks the starter's client whether it has drawn the world the server has, and waits for the
     * answer with the world frozen as in {@link #capture} (#1086).
     *
     * <p>The server's own answer is about frames and block packets it owes nobody, so a server-run
     * test that places blocks and waits for the client to draw them has to ask the client. The
     * changes the test made are flushed first, as a capture's are, because the client would
     * otherwise answer about a world without them.
     *
     * <p>A settled answer is remembered for the revision it was given at, which is what {@link
     * GrugWorldRevision} bumps on every change, so a wait that asks once per tick freezes the world
     * only when a host function has changed it since the last settled answer. A client that has not
     * seen the revision yet answers unsettled, so a test that places a block and asks in the same
     * tick is told the client has not drawn it. The answer is remembered for the screen too, which
     * is what the screen revision counts: a frame that drew a screen says nothing about the world
     * behind it, so a screen that opened, closed or was replaced since the answer is a new question
     * even though the world has not moved (#2071).
     *
     * <p>The queued block changes are flushed once per revision, not once per ask: a wait that
     * polls while the client catches up would otherwise send every change again on every tick, and
     * an early send is what a later test's client saw (#1078).
     */
    public boolean worldSettled() throws ControlException {
        return worldSettled("");
    }

    /**
     * As {@link #worldSettled()}, asking the client to also hold the blocks {@code region}
     * describes ({@link GrugBlockRegion#ask}): a joined client's world is its own copy, which the
     * test's placements reach in packets (#1664).
     */
    public boolean worldSettled(String region) throws ControlException {
        return worldSettledState(region) == GrugSettleState.SETTLED;
    }

    /**
     * As {@link #worldSettled(String)}, answering which of the three states the client's copy is
     * in, so a loader can tell a client that is still draining from one whose blocks it has to
     * resend (#1664). Only {@link GrugSettleState#SETTLED} is remembered as settled; the other two
     * are asked again at the same revision, because the client may have finished drawing or the
     * loader may have resent the blocks by then.
     */
    public GrugSettleState worldSettledState(String region) throws ControlException {
        Object to = starter.get();
        if (to == null) {
            throw new ControlException(
                    "No client has started a run, so there is no client to ask whether the world is"
                            + " settled. A client starts a run when its player starts one.");
        }
        long revision = GrugWorldRevision.current();
        long screen = screenRevision.get();
        if (settled.answeredSettled(revision, screen)) {
            return GrugSettleState.SETTLED;
        }
        if (settled.needsFlush(revision)) {
            link.flushWorld();
            settled.flushed(revision);
        }
        byte result;
        try {
            result =
                    forward(
                            GrugControlWire.CALL_WORLD_SETTLED,
                            region,
                            revision,
                            0,
                            0,
                            Answer.VALUE)[0];
        } catch (ControlException e) {
            FAILED.set(true);
            throw e;
        }
        GrugSettleState state = GrugSettleState.fromWire(result);
        if (state == null) {
            throw failure("The client answered world_settled with " + result + ", not 0, 1 or 2.");
        }
        settled.record(revision, screen, state.settled());
        return state;
    }

    private static ControlException failure(String message) {
        FAILED.set(true);
        return new ControlException(message);
    }

    /** Why a call's arguments cannot be sent, or null: the same checks the client makes. */
    static String callProblem(byte call, String name, double volume, double pitch, double third) {
        return callProblem(call, name, volume, pitch, third, 0, 0, 0);
    }

    /**
     * As {@link #callProblem(byte, String, double, double, double)} for a call that carries two
     * positions: {@link GrugControlWire#CALL_BLOCK_SELECTION} names the block in the first three
     * numbers and the block-local point in the last three (#1441).
     */
    static String callProblem(
            byte call,
            String name,
            double volume,
            double pitch,
            double third,
            double fourth,
            double fifth,
            double sixth) {
        switch (call) {
            case GrugControlWire.CALL_SCREEN_READ:
                return GrugScreenCalls.readProblem(name);
            case GrugControlWire.CALL_PRESS_SCREEN_KEY:
                String key = screenKeyProblem(volume);
                if (key != null) return key;
                return flagProblem(pitch, third, fourth, fifth);
            case GrugControlWire.CALL_SCROLL_SCREEN:
                return scrollProblem(volume, pitch, third);
            case GrugControlWire.CALL_CLICK_SCREEN:
                return clickProblem(volume, pitch, third);
            case GrugControlWire.CALL_SCREEN_OPEN:
            case GrugControlWire.CALL_CLOSE_SCREEN:
            case GrugControlWire.CALL_OPEN_INVENTORY:
            case GrugControlWire.CALL_SCREEN_GEOMETRY:
                return null;
            case GrugControlWire.CALL_CAMERA:
                return cameraAxisProblem(volume);
            case GrugControlWire.CALL_SAVED_NUMBER:
                return savedNumberProblem(name, volume, pitch, third);
            case GrugControlWire.CALL_CLIENT_LIGHT:
            case GrugControlWire.CALL_CLIENT_BLOCK_ENTITY:
                return positionProblem(volume, pitch, third);
            case GrugControlWire.CALL_SAVED_DATA_APPLIED:
                return null;
            case GrugControlWire.CALL_OVERLAY_SUPPORTED:
                return null;
            case GrugControlWire.CALL_OVERLAY_DRAWN:
                return overlayModProblem(name);
            case GrugControlWire.CALL_OVERLAY_FIRST_FRAME:
                return overlayModProblem(name);
            case GrugControlWire.CALL_WORLD_OVERLAY:
                return worldOverlayProblem(name, volume, pitch, third);
            case GrugControlWire.CALL_MINING_CRACK:
                return positionProblem(volume, pitch, third);
            case GrugControlWire.CALL_MOD_FILE_STATE:
                String path = modPathProblem(name);
                if (path != null) return path;
                if (volume != Math.floor(volume)
                        || volume < 0
                        || volume >= GrugModFileStates.STATES.length) {
                    return "The mod file state has to be the index of a known state, and was "
                            + volume
                            + ".";
                }
                return null;
            case GrugControlWire.CALL_BLOCK_SELECTION:
                String block = positionProblem(volume, pitch, third);
                if (block != null) return block;
                return pointProblem(fourth, fifth, sixth);
            case GrugControlWire.CALL_NORMALIZATION:
                if (volume != Math.floor(volume)
                        || volume < GrugControlWire.NORMALIZATION_CAN_FORCE
                        || volume > GrugControlWire.NORMALIZATION_ENABLED) {
                    return "A normalization call asks for 0 to 3, and was " + volume + ".";
                }
                return null;
            case GrugControlWire.CALL_INVENTORY_COUNT:
                return name == null || name.isEmpty() ? "An inventory count names an item." : null;
            case GrugControlWire.CALL_RELOAD_COUNT:
                if (volume != 0 && volume != 1) {
                    return "A reload count read asks for 0 or 1, and was " + volume + ".";
                }
                return modPathProblem(name);
            default:
                String problem = GrugSoundArgs.pathProblem(name);
                if (problem == null && call == GrugControlWire.CALL_PLAY_UI_SOUND) {
                    problem = GrugSoundArgs.levelsProblem(volume, pitch);
                }
                return problem;
        }
    }

    /**
     * Why a forwarded mod file path cannot be sent, or null: the wire has to carry it whole, and it
     * has to name a file under a mod's assets directory without leaving it.
     */
    private static String modPathProblem(String path) {
        if (path == null || path.isEmpty()) return "The call names no mod file.";
        if (path.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                > GrugControlWire.MAX_NAME) {
            return "The mod file's path is over " + GrugControlWire.MAX_NAME + " bytes.";
        }
        return GrugModFileStates.clientPathProblem(path);
    }

    /** Why a forwarded key press carries what it cannot, or null. The key is the first number. */
    private static String screenKeyProblem(double key) {
        if (!Double.isFinite(key) || key != Math.floor(key) || key < 0) {
            return "The key has to be a whole number from 0 up, and was " + key + ".";
        }
        return null;
    }

    /**
     * Why a forwarded camera read carries what it cannot, or null. The axis is the first number.
     */
    private static String cameraAxisProblem(double axis) {
        if (axis != 0 && axis != 1 && axis != 2) {
            return "A camera read asks for the axis 0, 1 or 2, and was " + axis + ".";
        }
        return null;
    }

    /**
     * Why a forwarded saved-number read carries what it cannot, or null. The name is the number's,
     * which the wire has to carry whole, and the three numbers are the block entity's position.
     */
    private static String savedNumberProblem(String name, double x, double y, double z) {
        if (name.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                > GrugControlWire.MAX_NAME) {
            return "The saved number's name is over " + GrugControlWire.MAX_NAME + " bytes.";
        }
        return positionProblem(x, y, z);
    }

    /** Why the three numbers are not a block position, or null. */
    private static String positionProblem(double x, double y, double z) {
        for (double position : new double[] {x, y, z}) {
            if (!Double.isFinite(position)) {
                return "The call names a block position, and one of its numbers was not finite.";
            }
        }
        return null;
    }

    /**
     * Why the three numbers are not a block-local point, or null. They are offsets from the block's
     * minimum corner, so a value outside 0 to 1 is legal: a test may ask about a point beyond the
     * block, which a selection box of a shape that stops short of it does not contain (#1441).
     */
    private static String pointProblem(double x, double y, double z) {
        for (double point : new double[] {x, y, z}) {
            if (!Double.isFinite(point)) {
                return "The block-local point has to be finite, and one of its numbers was not.";
            }
        }
        return null;
    }

    /**
     * Why a forwarded drawn-overlay read carries what it cannot, or null. The name is the mod that
     * owns the running test, which the wire has to carry whole.
     */
    private static String overlayModProblem(String mod) {
        if (mod == null) return "The overlay read names no test mod.";
        if (mod.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                > GrugControlWire.MAX_NAME) {
            return "The test mod's name is over " + GrugControlWire.MAX_NAME + " bytes.";
        }
        return null;
    }

    /**
     * Why a forwarded world overlay call carries what it cannot, or null: the first number picks
     * the question, a read of the drawn mark and a press name the test's mod, and a press carries a
     * key and a control flag.
     */
    private static String worldOverlayProblem(
            String mod, double operation, double key, double ctrl) {
        if (operation != Math.floor(operation)
                || operation < GrugControlWire.WORLD_OVERLAY_SUPPORTED
                || operation > GrugControlWire.WORLD_OVERLAY_PRESS_KEY) {
            return "A world overlay call asks for 0 to 2, and was " + operation + ".";
        }
        if (operation == GrugControlWire.WORLD_OVERLAY_SUPPORTED) return null;
        String problem = overlayModProblem(mod);
        if (problem != null || operation == GrugControlWire.WORLD_OVERLAY_DRAWN) return problem;
        problem = screenKeyProblem(key);
        if (problem != null) return problem;
        return flagProblem(ctrl, 0);
    }

    /** Why the two flags of a forwarded key press are not booleans, or null. */
    private static String flagProblem(double... flags) {
        for (double flag : flags) {
            if (flag != 0 && flag != 1) {
                return "A key press flag has to be 0 or 1, and was " + flag + ".";
            }
        }
        return null;
    }

    /** Why a forwarded wheel movement cannot be sent, or null. */
    private static String scrollProblem(double x, double y, double delta) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return "The position has to be finite.";
        }
        if (!Double.isFinite(delta)) {
            return "The delta has to be finite.";
        }
        return null;
    }

    /** Why a forwarded screen press cannot be sent, or null. The button is the third number. */
    private static String clickProblem(double x, double y, double button) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return "The position has to be finite.";
        }
        return GrugScreenCalls.buttonProblem(button);
    }

    /**
     * Forwards one client-only call to the starter's client and waits for its one-byte result, with
     * the world frozen as in {@link #capture}. The arguments are checked here as well as by the
     * host function, so a caller that skipped it still cannot send what the client would refuse.
     */
    private byte call(byte call, String name, double volume, double pitch, double third)
            throws ControlException {
        return call(call, name, volume, pitch, third, 0, 0, 0);
    }

    /**
     * As {@link #call(byte, String, double, double, double)} for a call that carries two positions,
     * which is {@link GrugControlWire#CALL_BLOCK_SELECTION} (#1441).
     */
    private byte call(
            byte call,
            String name,
            double volume,
            double pitch,
            double third,
            double fourth,
            double fifth,
            double sixth)
            throws ControlException {
        String problem = callProblem(call, name, volume, pitch, third, fourth, fifth, sixth);
        if (problem != null) {
            throw failure("The call was not sent: " + problem);
        }
        try {
            return forward(call, name, volume, pitch, third, fourth, fifth, sixth, Answer.VALUE)[0];
        } catch (ControlException e) {
            FAILED.set(true);
            throw e;
        }
    }

    /** Forwards a call whose answer is a measurement, as {@link #call} forwards one with a byte. */
    private double number(byte call, String name, double volume, double pitch, double third)
            throws ControlException {
        String problem = callProblem(call, name, volume, pitch, third);
        if (problem != null) {
            throw failure("The call was not sent: " + problem);
        }
        try {
            return java.nio.ByteBuffer.wrap(
                            forward(call, name, volume, pitch, third, Answer.NUMBER))
                    .getDouble();
        } catch (ControlException e) {
            FAILED.set(true);
            throw e;
        }
    }

    /**
     * Forwards a call whose answer is a whole screen's measurements, as {@link #number} forwards
     * one that measures a single value. The call carries no argument a client could refuse, so it
     * has no problem to check here: {@link #screenRead} checked the read's name before it came.
     */
    private double[] numbers(byte call, String name, double volume, double pitch, double third)
            throws ControlException {
        try {
            java.nio.ByteBuffer answer =
                    java.nio.ByteBuffer.wrap(
                            forward(call, name, volume, pitch, third, Answer.NUMBERS));
            double[] values = new double[GrugControlWire.GEOMETRY_COUNT];
            for (int at = 0; at < values.length; at++) {
                values[at] = answer.getDouble();
            }
            return values;
        } catch (ControlException e) {
            FAILED.set(true);
            throw e;
        }
    }

    /**
     * Forwards one client-only call to the starter's client and waits for its answer, with the
     * world frozen as in {@link #capture}. The three numbers are the call's own: a settle ask puts
     * its world revision in the first, a sound call its volume and pitch in the first two, and a
     * screen call the arguments {@link GrugControlWire} documents for it.
     */
    private byte[] forward(
            byte call, String name, double volume, double pitch, double third, Answer answer)
            throws ControlException {
        return forward(call, name, volume, pitch, third, 0, 0, 0, answer);
    }

    /**
     * As {@link #forward(byte, String, double, double, double, Answer)} for a call that carries two
     * positions, whose block-local point travels in the last three numbers (#1441).
     */
    private byte[] forward(
            byte call,
            String name,
            double volume,
            double pitch,
            double third,
            double fourth,
            double fifth,
            double sixth,
            Answer answer)
            throws ControlException {
        Object to = starter.get();
        if (to == null) {
            throw new ControlException(
                    "No client has started a run, so there is no client to perform the call. A"
                            + " client starts a run when its player starts one.");
        }
        long id = nextId.getAndIncrement();
        Pending request = new Pending(0, 0, answer);
        pending.put(id, request);
        long startNanos = System.nanoTime();
        if (GrugControlWire.sendsPacket(call)) {
            // Marked before the message goes out, so the drain happens even when this call fails
            // or times out: the client may still have sent a packet the server has to apply.
            clientWorkPending = true;
        }
        if (call == GrugControlWire.CALL_CLICK_SCREEN) {
            // The client answers a click only after the press wrote the game's click packet and the
            // barrier behind it, so the barrier is in the game's queue by the time this returns
            // (#1393). Marked before the call goes out, so a call that fails still leaves any
            // packet it did send to the drain above. One per call: a second click in the same tick
            // has its own packet and its own barrier, and only a count keeps the drain going until
            // both barriers are handled (#1774).
            clickPacketsOwed.incrementAndGet();
        }
        try {
            // No flushWorld here: a sound or screen call depends on no world state, and flushing
            // sends the queued block changes to the client early, which changed what a later
            // test's client saw (a chest removed by an explosion before its block entity arrived,
            // on b1.7.3). A settle ask flushes before it reaches here, because its answer is about
            // those changes.
            byte[] message =
                    call == GrugControlWire.CALL_WORLD_SETTLED
                            ? GrugControlWire.worldSettledRequest(id, (long) volume, name)
                            : GrugControlWire.callRequest(
                                    id, call, name, volume, pitch, third, fourth, fifth, sixth);
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + ": "
                            + describe(call, name, volume)
                            + " sent to "
                            + to
                            + ", the world is frozen until the client answers");
            if (!link.sendToStarter(to, message)) {
                throw new ControlException(
                        "The player who started the run is not connected any more.");
            }
            byte[] result = await(request, id);
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + " answered: "
                            + describeAnswer(answer, result));
            return result;
        } catch (ControlException e) {
            if (call == GrugControlWire.CALL_CLICK_SCREEN) {
                // The client answered with an error or never answered: it wrote no barrier, so
                // nothing is owed. A click packet it did write is still applied by the next drain,
                // which the mark above pays for. The floor is for a barrier that did arrive before
                // an answer was lost: that one already took its click's debt back.
                clickPacketsOwed.updateAndGet(owed -> Math.max(0, owed - 1));
            }
            throw e;
        } finally {
            pending.remove(id);
            System.out.println(
                    "[GRUG CONTROL] request "
                            + id
                            + " finished after "
                            + (System.nanoTime() - startNanos) / 1_000_000L
                            + " ms and the world is running again");
        }
    }

    /** What a forwarded call answered, for the line that says the world is running again. */
    private static String describeAnswer(Answer answer, byte[] result) {
        if (answer == Answer.NUMBER) {
            return String.valueOf(java.nio.ByteBuffer.wrap(result).getDouble());
        }
        if (answer == Answer.NUMBERS) {
            java.nio.ByteBuffer numbers = java.nio.ByteBuffer.wrap(result);
            StringBuilder text = new StringBuilder();
            for (int at = 0; at < GrugControlWire.GEOMETRY_COUNT; at++) {
                if (at > 0) text.append(", ");
                text.append(numbers.getDouble());
            }
            return text.toString();
        }
        return String.valueOf(result[0]);
    }

    /** What a forwarded call is, for the line that says what the world was frozen for. */
    private static String describe(byte call, String name, double volume) {
        if (call == GrugControlWire.CALL_WORLD_SETTLED) {
            return "world_settled at revision " + (long) volume;
        }
        if (call == GrugControlWire.CALL_SCREEN_GEOMETRY) {
            return "screen geometry";
        }
        if (call == GrugControlWire.CALL_CAMERA) {
            return "camera axis " + (int) volume;
        }
        if (call == GrugControlWire.CALL_SAVED_NUMBER) {
            return "saved number \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_CLIENT_LIGHT) {
            return "client light section";
        }
        if (call == GrugControlWire.CALL_CLIENT_BLOCK_ENTITY) {
            return "client block entity present";
        }
        if (call == GrugControlWire.CALL_SAVED_DATA_APPLIED) {
            return "saved data applied";
        }
        if (call == GrugControlWire.CALL_OVERLAY_DRAWN) {
            return "overlay drawn of \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_OVERLAY_FIRST_FRAME) {
            return "overlay first frame of \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_MINING_CRACK) {
            return "mining crack";
        }
        if (call == GrugControlWire.CALL_BLOCK_SELECTION) {
            return "block selection";
        }
        if (call == GrugControlWire.CALL_MOD_FILE_STATE) {
            return "mod file state " + (int) volume + " of \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_WORLD_OVERLAY) {
            return "world overlay " + (int) volume + " of \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_NORMALIZATION) {
            return "normalization " + (int) volume;
        }
        if (call == GrugControlWire.CALL_RELOAD_COUNT) {
            return (volume == 1 ? "reload count" : "hot reload count") + " of \"" + name + "\"";
        }
        if (call == GrugControlWire.CALL_INVENTORY_COUNT) {
            return "inventory count of \"" + name + "\"";
        }
        return "call " + call + " \"" + name + "\"";
    }

    /**
     * Decodes the PNG after reading its size from the header, so a small file that claims a huge
     * image is refused before any pixel buffer exists, and after checking the size is the rectangle
     * that was asked for.
     */
    private static BufferedImage decodeChecked(byte[] png, Pending request, long id)
            throws ControlException {
        String notPng = "The client's answer to request " + id + " is not a PNG.";
        try (ImageInputStream stream =
                ImageIO.createImageInputStream(new ByteArrayInputStream(png))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new ControlException(notPng);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width != request.width || height != request.height) {
                    throw new ControlException(
                            "The client's answer to request "
                                    + id
                                    + " is "
                                    + width
                                    + "x"
                                    + height
                                    + ", but "
                                    + request.width
                                    + "x"
                                    + request.height
                                    + " was asked for.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            throw new ControlException(notPng);
        }
    }

    /** The average of the pixels as {@code #rrggbb}, so a log shows what the answer looked like. */
    static String meanColour(BufferedImage image) {
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgb = image.getRGB(x, y);
                red += (rgb >> 16) & 0xFF;
                green += (rgb >> 8) & 0xFF;
                blue += rgb & 0xFF;
            }
        }
        long count = (long) image.getWidth() * image.getHeight();
        return String.format("#%02x%02x%02x", red / count, green / count, blue / count);
    }
}
