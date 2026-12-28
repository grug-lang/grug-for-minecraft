package net.grug.minecraft.grug;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The screens the overlay scripts created, which one of them is open, and the export calls that
 * make a screen's calls into its script.
 *
 * <p>A screen belongs to one overlay script: {@code Screen.new()} runs in that script's member
 * scope, so the widgets it declares are rooted in the script's owner list and its exports are the
 * script's own {@code screen_*} functions. The model and this lifecycle are the same on every
 * loader; what a loader supplies is its screen subclass, the widgets it mirrors this model into,
 * the input plumbing and the drawing.
 */
public final class GrugOwnedScreens {

    /** The way one export of the screen's own script is called. */
    interface Calls {
        boolean callContext(
                long entityHandle, long exportFnId, GrugEntityType contextType, Object context);

        boolean callWithId(long entityHandle, long exportFnId, long argumentId);

        boolean callNoArgs(long entityHandle, long exportFnId);

        boolean callKey(
                long entityHandle,
                long exportFnId,
                double key,
                double character,
                boolean ctrl,
                boolean shift,
                boolean repeat);
    }

    /** The live grug state, which is how a real game calls a screen's exports. */
    static final Calls NATIVE =
            new Calls() {
                @Override
                public boolean callContext(
                        long entityHandle,
                        long exportFnId,
                        GrugEntityType contextType,
                        Object context) {
                    return GrugOverlay.callExport(entityHandle, exportFnId, contextType, context);
                }

                @Override
                public boolean callWithId(long entityHandle, long exportFnId, long argumentId) {
                    boolean[] answered = {false};
                    GrugEntities.withFreshOwner(
                            () ->
                                    answered[0] =
                                            Grug.callExportFn(
                                                    entityHandle, exportFnId, argumentId));
                    return answered[0];
                }

                @Override
                public boolean callNoArgs(long entityHandle, long exportFnId) {
                    boolean[] answered = {false};
                    GrugEntities.withFreshOwner(
                            () -> answered[0] = Grug.callExportFn(entityHandle, exportFnId));
                    return answered[0];
                }

                @Override
                public boolean callKey(
                        long entityHandle,
                        long exportFnId,
                        double key,
                        double character,
                        boolean ctrl,
                        boolean shift,
                        boolean repeat) {
                    return GrugOverlay.key(
                            entityHandle, exportFnId, key, character, ctrl, shift, repeat);
                }
            };

    /**
     * What the exports are called through. A unit test replaces it to record the calls a lifecycle
     * makes, which no game test can observe from Java.
     */
    private static Calls calls = NATIVE;

    /** The script whose member scope is running, which is what {@code Screen.new()} binds to. */
    private static GrugOverlayScripts.Script creating = null;

    /** The screens every overlay script created, in creation order. */
    private static final List<GrugOwnedScreen> screens = new ArrayList<>();

    /**
     * The screens the player has open, bottom first. Only the last one draws, takes input and
     * answers a list row; a screen above it covers it without ending its open time, so its widget
     * values stay and its {@code screen_init} runs again when it comes back.
     */
    private static final List<GrugOwnedScreen> stack = new ArrayList<>();

    /** The top of {@link #stack}, which is the screen that is open, or null when none is. */
    private static volatile GrugOwnedScreen openScreen = null;

    /**
     * Whether the world's unload is asking {@code screen_closed}, during which a mod cannot open a
     * screen: the world it would draw over is going away, and the model would otherwise report a
     * screen as open that outlives the world it was drawn over.
     */
    private static boolean unloadingWorld = false;

    /** The {@code screen_init} call that is running, or null outside one. */
    private static volatile GrugScreenInitContext initContext = null;

    /** The {@code screen_widget_changed} call that is running, or null outside one. */
    private static volatile GrugScreenWidgetContext widgetContext = null;

    /**
     * The rows {@code screen_list_row} answered for the frame that was last prepared.
     *
     * <p>A response is rooted here until the next frame prepares, so a mod that saves the response
     * and uses it after its call is refused by {@link GrugResponse} with the rule it broke, rather
     * than with a collected id. The list is dropped at the start of the next frame, which bounds it
     * to the rows one frame showed.
     */
    private static final List<GrugObject> frameRowRoots = new ArrayList<>();

    /**
     * The names of the widgets an ended open time dropped, by id, so a call on a saved handle
     * reports that its screen closed rather than claiming the widget was collected. The ids are
     * never handed out twice, and the oldest are forgotten once the map holds {@value
     * #DROPPED_WIDGETS_REMEMBERED} of them, which is more handles than a script keeps.
     */
    private static final Map<Long, String> droppedWidgets =
            new LinkedHashMap<Long, String>() {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, String> eldest) {
                    return size() > DROPPED_WIDGETS_REMEMBERED;
                }
            };

    private static final int DROPPED_WIDGETS_REMEMBERED = 256;

    /**
     * The scripts whose screen the game ended without asking their {@code screen_closed}: a screen
     * another script opened over is covered, and Escape, the game's own removal and a world unload
     * ask the close once, on the screen that was on top (#1939). A covered script learns about it
     * in its own world pass, through {@link #takeMissedClose}, which is the only place left that
     * runs for a script with no screen open.
     *
     * <p>The entry is the script's entity handle, because a script's screens and its world pass are
     * the same script even when a mod has more than one overlay script. It is taken on the first
     * world pass that asks, so a mod that never asks leaves one handle behind; a handle is one per
     * overlay script, and a script that is dropped and reloaded has its entry removed there.
     */
    private static final Set<Long> missedCloses = new HashSet<>();

    @GrugGenerated("utility class: never instantiated")
    private GrugOwnedScreens() {}

    /**
     * Whether the script {@code scriptHandle} had a screen covered and then ended without hearing
     * {@code screen_closed}, taking the answer so one end is reported once.
     */
    static boolean takeMissedClose(long scriptHandle) {
        return scriptHandle != 0 && missedCloses.remove(scriptHandle);
    }

    /** Notes that {@code screen}'s script ends without hearing its own close. */
    private static void missClose(GrugOwnedScreen screen) {
        missedCloses.add(screen.script().entityHandle);
    }

    /** Notes a close for every screen of {@code ending} a different script than the one asked. */
    private static void missClosesAbove(
            GrugOverlayScripts.Script asked, List<GrugOwnedScreen> ending) {
        for (GrugOwnedScreen screen : ending) {
            if (screen.script() == asked) continue;
            missClose(screen);
        }
    }

    // --- Creation and the script it belongs to ------------------------------------------------

    /**
     * Marks the overlay script whose member scope is about to run, so a {@code Screen.new()} in it
     * knows which script it belongs to. The entity handle is filled in once the script's file has
     * run, which is why the binding is the script itself rather than a finished one.
     *
     * <p>This is the same binding {@code GrugEntities.currentlyInitializingBlockEntity} does for a
     * block entity's member scope, and the race is closed the same way: {@link
     * GrugOverlayScripts#ensureCreated} holds {@link GrugStateLock} across this swap, the entity's
     * creation and the restore, so no other thread's member scope can run between them and bind its
     * screen to this script.
     */
    static void beginScriptCreation(GrugOverlayScripts.Script script) {
        creating = script;
    }

    static void endScriptCreation() {
        creating = null;
    }

    /** What {@code Screen.new()} made, or why it could not. */
    static final class Created {
        final GrugOwnedScreen screen;
        final String problem;

        Created(GrugOwnedScreen screen, String problem) {
            this.screen = screen;
            this.problem = problem;
        }
    }

    /**
     * Creates a screen for the overlay script whose member scope is running.
     *
     * <p>The binding is the script being created and not "the last script", so a screen made by a
     * block entity's or a test's member scope has no script to belong to and is refused rather than
     * written into another file's owner list. See {@code
     * GrugEntities.currentlyInitializingBlockEntity} for the same binding-around-creation race on
     * the block entity side.
     */
    static Created newScreen(ModLoaderAdapter adapter) {
        if (adapter == null || !adapter.ownedScreensSupported()) {
            return new Created(
                    null,
                    "Screen.new: This loader has no mod-owned screens, so a mod cannot make one.");
        }
        GrugOverlayScripts.Script script = creating;
        if (script == null) {
            return new Created(
                    null,
                    "Screen.new: A screen is made at member scope of an overlay script, in the"
                            + " call that script makes when it loads, and this call is not inside"
                            + " one.");
        }
        GrugOwnedScreen screen = new GrugOwnedScreen(script);
        screens.add(screen);
        return new Created(screen, null);
    }

    /**
     * Drops every screen of an overlay script that is going away, whichever depth of the stack it
     * is at, and asks {@code screen_closed} once for the one that was on top, while its script
     * still runs.
     *
     * <p>The top screen's host is taken away here when no screen is left, because nothing else
     * will: unlike {@link #close}, this path has no call that hides it, so a hot reload of a mod
     * whose screen was open would run {@code screen_closed}, drop the widgets and leave an empty
     * game screen up until Escape. When a screen of another script was covered, it comes back
     * instead. A loader that cannot show a screen has nothing displayed to hide.
     */
    static void scriptDropped(GrugOverlayScripts.Script script) {
        GrugOwnedScreen top = openScreen;
        boolean topDropped = top != null && top.script() == script;
        // A dropped script is never asked anything again, so a close noted for it cannot be
        // reported and would only sit in the set (#1939).
        missedCloses.remove(script.entityHandle);
        List<GrugOwnedScreen> dropped = new ArrayList<>();
        for (Iterator<GrugOwnedScreen> iterator = screens.iterator(); iterator.hasNext(); ) {
            GrugOwnedScreen screen = iterator.next();
            if (screen.script() != script) continue;
            // The screen's entity goes with the script and is never re-created, so a screen_closed
            // that tries to open it again later in this drop is refused rather than made the open
            // screen (#1879).
            screen.markScriptDropped();
            dropped.add(screen);
            GrugEntities.removeEntity(screen.entityId(), script.owner);
            iterator.remove();
        }
        if (dropped.isEmpty()) return;
        stack.removeAll(dropped);
        openScreen = stack.isEmpty() ? null : stack.get(stack.size() - 1);
        GrugOwnedScreen below = openScreen;
        for (GrugOwnedScreen screen : dropped) {
            if (screen == top) {
                // The top screen's open time is the one the player could see, so it is the one the
                // reference's onScreenClosed belongs to. A covered screen of the same script ends
                // silently, as it does when the screen above it closes.
                endOpenTime(screen);
            } else {
                screen.setOpen(false);
                screen.dropWidgets();
            }
        }
        if (!topDropped) return;
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        if (adapter == null || !adapter.ownedScreensSupported()) return;
        if (openScreen == null) {
            // The hide only takes away the host this model is showing, so it is safe even when
            // screen_closed opened another screen: that screen's host is not this one.
            adapter.hideOwnedScreen(top);
            return;
        }
        // screen_closed may have opened a screen again, which already showed its own host; only the
        // screen that was covered before this drop needs bringing back.
        if (openScreen == below) {
            showTop(adapter, below);
        }
    }

    // --- Playing a screen ---------------------------------------------------------------------

    /** Why {@code screen} cannot be opened, or null when it was. */
    static String open(ModLoaderAdapter adapter, GrugOwnedScreen screen) {
        if (adapter == null || !adapter.ownedScreensSupported()) {
            return "Screen.open: This loader has no mod-owned screens, so a mod cannot open one.";
        }
        if (screen.scriptDropped()) {
            return "Screen.open: This screen's script was dropped or reloaded, so its entity is"
                    + " gone and the screen cannot be opened again; the script's new file makes a"
                    + " new one.";
        }
        if (unloadingWorld) {
            return "Screen.open: The world is being unloaded, so a screen cannot be opened; a"
                    + " screen_closed cannot keep a screen up over a world that is going away.";
        }
        if (adapter.clientLevel() == null) {
            return "Screen.open: Opening a screen while no world is loaded is an err, because a"
                    + " mod screen is drawn over the world and there is nothing to draw it over.";
        }
        // open replaces the whole stack, as the reference's showScreen replaces the one screen it
        // shows. Nothing hears screen_closed from here, because the reference's showScreen never
        // calls onScreenClosed; a covered screen's widget values go with its open time. A screen
        // of another script is told in its next world pass instead (#1939); the opener's own
        // script is not, because it is the script that is opening and knows what it replaced.
        missClosesAbove(screen.script(), stack);
        for (GrugOwnedScreen covering : stack) {
            covering.setOpen(false);
            covering.dropWidgets();
        }
        stack.clear();
        openScreen = null;
        // The opener now has a screen of its own open again, so a close another script's screen
        // covered before this one is superseded and its world pass has nothing to clear (#1939).
        missedCloses.remove(screen.script().entityHandle);
        push(screen);
        // A row defect and the count of asked rows belong to the open time whose frames asked the
        // rows: a test that reads either after opening a screen would otherwise see the previous
        // screen's, which may belong to another mod's export (#1760).
        GrugListRowResponse.beginOpenTime();
        adapter.showOwnedScreen(screen);
        return null;
    }

    /** Why {@code screen} cannot be opened over the open one, or null when it was. */
    static String openOver(ModLoaderAdapter adapter, GrugOwnedScreen screen) {
        if (adapter == null || !adapter.ownedScreensSupported()) {
            return "Screen.open_over: This loader has no mod-owned screens, so a mod cannot open"
                    + " one.";
        }
        if (screen.scriptDropped()) {
            return "Screen.open_over: This screen's script was dropped or reloaded, so its entity"
                    + " is gone and the screen cannot be opened again; the script's new file makes"
                    + " a new one.";
        }
        if (unloadingWorld) {
            return "Screen.open_over: The world is being unloaded, so a screen cannot be opened"
                    + " over one; a screen_closed cannot keep a screen up over a world that is"
                    + " going away.";
        }
        if (adapter.clientLevel() == null) {
            return "Screen.open_over: Opening a screen while no world is loaded is an err, because"
                    + " a mod screen is drawn over the world and there is nothing to draw it over.";
        }
        if (stack.contains(screen)) {
            return "Screen.open_over: This screen is already in the player's screen stack, so"
                    + " opening it over would put it there twice.";
        }
        if (openScreen != null) {
            // The screen below keeps its widgets and their values, and stops drawing and taking
            // input because it is no longer the top of the stack.
            openScreen.setOpen(false);
        }
        // The script now has a screen of its own open again, so a close noted before this one is
        // superseded and its world pass has nothing to clear (#1939).
        missedCloses.remove(screen.script().entityHandle);
        push(screen);
        GrugListRowResponse.clearLastDefect();
        adapter.showOwnedScreen(screen);
        return null;
    }

    /** Why {@code screen} cannot be closed, or null when it was. */
    static String close(ModLoaderAdapter adapter, GrugOwnedScreen screen) {
        if (screen != openScreen) {
            return "Screen.close: This screen is not the one that is open, so closing it would"
                    + " either do nothing or close the screen that is open instead.";
        }
        pop();
        // The closed screen's open time is over, so its handles stop resolving. It hears nothing:
        // the reference's showScreen never calls onScreenClosed, and neither does its close button.
        screen.dropWidgets();
        GrugOwnedScreen below = openScreen;
        if (below == null) {
            adapter.hideOwnedScreen(screen);
            return null;
        }
        showTop(adapter, below);
        return null;
    }

    /**
     * The game's own close of the whole stack, asked by a loader when Escape is pressed. The screen
     * that is open now hears {@code screen_key} first, then the whole stack ends and the screen
     * that received the press hears {@code screen_closed} once, whichever screen the export left
     * open or closed. A {@code screen_closed} that opens a screen again keeps that screen.
     *
     * <p>The recipient is captured before the export runs and the screen that is shown is captured
     * after it, because a {@code screen_key} that calls {@code close()} restores the screen below
     * and one that calls {@code open()} shows a new host. An export that changes the stack leaves
     * that screen showing, so its host is the one taken away when nothing is left.
     *
     * @param character the API's character code for the press, which Escape does not type
     * @return whether the screen's {@code screen_key} took the press
     */
    public static boolean escape(
            double character,
            boolean ctrl,
            boolean shift,
            boolean repeat,
            ModLoaderAdapter adapter) {
        if (adapter == null || !adapter.ownedScreensSupported()) return false;
        boolean[] taken = {false};
        GrugEntities.runLocked(
                () -> {
                    GrugOwnedScreen recipient = openScreen;
                    if (recipient == null) return;
                    GrugOverlayScripts.Script script = recipient.script();
                    taken[0] =
                            calls.callKey(
                                    script.entityHandle,
                                    script.screenKeyFnId,
                                    GrugOverlay.KEY_ESCAPE,
                                    character,
                                    ctrl,
                                    shift,
                                    repeat);
                    if (taken[0]) {
                        GrugOverlay.noteTestPressTaken();
                    }
                    GrugOwnedScreen shown = openScreen;
                    endStack(recipient);
                    // A screen_closed that opened a screen already showed its own host, so only
                    // an empty stack needs the screen it replaced taken away.
                    if (openScreen == null && shown != null) {
                        adapter.hideOwnedScreen(shown);
                    }
                });
        return taken[0];
    }

    /**
     * Ends every screen in the stack, asking {@code screen_closed} once on the screen that was on
     * top. This is the game's own close of the stack (Escape, the game removing the screen, the
     * world going away), never a mod's {@code close} or {@code open}, and every caller has already
     * checked that a screen is open.
     */
    private static void endStack() {
        endStack(openScreen);
    }

    /**
     * Ends every screen in the stack and asks {@code screen_closed} once on {@code recipient},
     * which Escape captured before its export ran and which may no longer be in the stack. A screen
     * the export opened is ended without hearing a close, as a screen that is covered and then
     * replaced does.
     */
    private static void endStack(GrugOwnedScreen recipient) {
        // A screen of another script that was covered ends here without hearing screen_closed,
        // because the once-per-stack rule asks only the screen the press reached. Its script is
        // told in its next world pass instead (#1939).
        missClosesAbove(recipient.script(), stack);
        for (int index = stack.size() - 1; index >= 0; index--) {
            GrugOwnedScreen screen = stack.get(index);
            screen.setOpen(false);
            screen.dropWidgets();
        }
        stack.clear();
        openScreen = null;
        askClosed(recipient.script());
    }

    /**
     * Ends one screen's open time: it is no longer open, its widgets are gone, and its script hears
     * {@code screen_closed} exactly once. The caller owns what the stack and the loader show.
     */
    private static void endOpenTime(GrugOwnedScreen screen) {
        screen.setOpen(false);
        screen.dropWidgets();
        askClosed(screen.script());
    }

    private static void push(GrugOwnedScreen screen) {
        stack.add(screen);
        screen.setOpen(true);
        openScreen = screen;
    }

    private static void pop() {
        GrugOwnedScreen screen = stack.remove(stack.size() - 1);
        screen.setOpen(false);
        openScreen = stack.isEmpty() ? null : stack.get(stack.size() - 1);
    }

    /**
     * Brings a screen that was covered back: its open time starts again and the loader shows a
     * fresh host for it, whose own init asks {@code screen_init} once more at the size the window
     * has now. Asking it here instead would ask a mod's {@code screen_init} twice, because every
     * loader's host already does it.
     */
    private static void showTop(ModLoaderAdapter adapter, GrugOwnedScreen screen) {
        screen.setOpen(true);
        // A row defect belongs to the open time whose frame asked the row, so the screen that is
        // restored starts clean, as the screen opened over another did when it opened.
        GrugListRowResponse.clearLastDefect();
        adapter.showOwnedScreen(screen);
    }

    /**
     * The game took a screen away on its own (Escape, the world being left, or another screen
     * replacing it), which is the same end as {@link #close} without the loader being told to hide
     * a screen the game already hid.
     *
     * <p>The game calls this from its own thread, so it takes the state lock: the server thread may
     * be inside a grug call, and dropping the screen's widgets touches the entity table the call
     * reads.
     */
    public static void gameRemoved(GrugOwnedScreen screen) {
        gameRemoved(screen, screen.generation());
    }

    /**
     * Ends a screen the game took away, unless that removal belongs to an open time that already
     * ended: a host the game removed because the mod's {@code screen_closed} reopened the same
     * screen is the old host, and ending the newer open time would leave the player with a screen
     * that answers nothing (#1871's review).
     */
    public static void gameRemoved(GrugOwnedScreen screen, long generation) {
        GrugEntities.runLocked(
                () -> {
                    if (screen != openScreen) return;
                    if (screen.generation() != generation) return;
                    // The game took the whole stack away with it: its own screen replaced every
                    // one of the mod's screens, so the top hears the close the reference's
                    // onScreenClosed would.
                    endStack();
                });
    }

    /** Screens the game took away, waiting for a loader's next client tick to end them. */
    private static final List<Removal> gameRemovals = new ArrayList<>();

    /** One noted removal and the open time it belongs to. */
    private static final class Removal {
        final GrugOwnedScreen screen;
        final long generation;

        Removal(GrugOwnedScreen screen, long generation) {
            this.screen = screen;
            this.generation = generation;
        }
    }

    /**
     * Notes that the game took {@code screen} away on its own, for {@link #runGameRemovals} to end
     * on the loader's next client tick. A loader notes the removal from the game's own call and
     * drains them at the start of its tick: running the end inside the game's call would ask {@code
     * screen_closed} before the game finished putting the replacement screen in place, so a handler
     * that opens a screen would have that screen dropped by the game's outer assignment.
     */
    public static void noteGameRemoved(GrugOwnedScreen screen, long generation) {
        synchronized (gameRemovals) {
            gameRemovals.add(new Removal(screen, generation));
        }
    }

    /** Notes a removal for the open time the screen is running now. */
    public static void noteGameRemoved(GrugOwnedScreen screen) {
        noteGameRemoved(screen, screen.generation());
    }

    /** Ends every screen the game took away since the last call; a loader calls this each tick. */
    public static void runGameRemovals() {
        List<Removal> ready;
        synchronized (gameRemovals) {
            if (gameRemovals.isEmpty()) return;
            ready = new ArrayList<>(gameRemovals);
            gameRemovals.clear();
        }
        for (Removal removal : ready) {
            gameRemoved(removal.screen, removal.generation);
        }
    }

    /**
     * The world went away while a screen was open, so the screen goes with it. A loader calls this
     * before the game tears the screen down, so the mod hears {@code screen_closed} while the world
     * it draws over still exists.
     */
    public static void worldUnloaded() {
        GrugEntities.runLocked(
                () -> {
                    if (openScreen == null) return;
                    // The world going away asks screen_closed even though the reference cannot
                    // reach a screen that outlives its world: the port needs the mod to reset the
                    // tab it thinks is open, and a save is not observable here because a mod saves
                    // only when Escape set its flag. A screen_closed that opens a replacement
                    // screen is refused while the world it would draw over is going away.
                    unloadingWorld = true;
                    try {
                        endStack();
                    } finally {
                        unloadingWorld = false;
                    }
                });
    }

    /** The screen that is open, or null when none is. */
    public static GrugOwnedScreen openScreen() {
        return openScreen;
    }

    // --- The screen's own calls ---------------------------------------------------------------

    /** Whether {@code screen}'s {@code screen_init} is the call that is running now. */
    static boolean isInitializing(GrugOwnedScreen screen) {
        GrugScreenInitContext context = initContext;
        return context != null && context.screen() == screen;
    }

    static GrugScreenInitContext initContext() {
        return initContext;
    }

    static GrugScreenWidgetContext widgetContext() {
        return widgetContext;
    }

    /**
     * Runs the screen's {@code screen_init} for the size the loader gave it, which is what lays its
     * widgets out when it opens and after every resize.
     */
    public static void initScreen(GrugOwnedScreen screen, double width, double height) {
        if (screen != openScreen) return;
        GrugStateLock.lock();
        try {
            screen.beginInit();
            GrugScreenInitContext enclosingContext = initContext;
            GrugScreenInitContext context = new GrugScreenInitContext(screen, width, height);
            initContext = context;
            boolean asked = false;
            try {
                long fnId = screen.script().screenInitFnId;
                if (canAsk(screen.script(), fnId)) {
                    asked = true;
                    String previousMod = GrugScriptDispatch.begin(screen.script().mod);
                    try {
                        calls.callContext(
                                screen.script().entityHandle,
                                fnId,
                                GrugEntityType.ScreenInitContext,
                                context);
                    } finally {
                        GrugScriptDispatch.end(previousMod);
                    }
                }
            } finally {
                initContext = enclosingContext;
                screen.endInit(asked);
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    /**
     * Asks the screen's {@code screen_render} for one frame, after its widgets were drawn. A host
     * whose open time has ended asks nothing: drawing a widget can report a change that closes or
     * reopens the screen, and the new open time's frame belongs to its own host.
     */
    public static GrugOverlayGeometry renderScreen(
            GrugOwnedScreen screen,
            long generation,
            double width,
            double height,
            double mouseX,
            double mouseY) {
        if (!stillOpen(screen, generation)) return GrugOverlayGeometry.EMPTY;
        GrugOverlayScripts.Script script = screen.script();
        return GrugOverlay.render(
                script.entityHandle,
                script.screenRenderFnId,
                width,
                height,
                0.0,
                0.0,
                width,
                height,
                mouseX,
                mouseY);
    }

    /**
     * Notes that a frame of {@code screen} drew, so a test of the mod that owns it can see the
     * screen it opened is up, as {@code TestTickContext.overlay_drawn} answers for a container
     * screen's overlay. A screen belongs to the mod whose script made it, and another mod's screen
     * drawing says nothing about the test running now, so only the owning mod's frame sets the
     * mark.
     */
    public static void noteScreenFrame(GrugOwnedScreen screen) {
        if (screen.script().mod.equals(GrugTestState.currentTestMod)) {
            GrugOverlay.noteDrawn();
        }
    }

    /** Asks the screen's {@code screen_click} for one press and answers whether it took it. */
    public static boolean clickScreen(
            GrugOwnedScreen screen,
            double width,
            double height,
            double mouseX,
            double mouseY,
            double button,
            boolean shift) {
        if (screen != openScreen) return false;
        GrugOverlayScripts.Script script = screen.script();
        return GrugOverlay.click(
                script.entityHandle,
                script.screenClickFnId,
                width,
                height,
                0.0,
                0.0,
                width,
                height,
                mouseX,
                mouseY,
                button,
                shift);
    }

    /** Asks the screen's {@code screen_key} for one key and answers whether it took it. */
    public static boolean keyScreen(
            GrugOwnedScreen screen,
            double key,
            double character,
            boolean ctrl,
            boolean shift,
            boolean repeat) {
        if (screen != openScreen) return false;
        GrugOverlayScripts.Script script = screen.script();
        return GrugOverlay.key(
                script.entityHandle, script.screenKeyFnId, key, character, ctrl, shift, repeat);
    }

    /** Asks the screen's {@code screen_scroll} for one movement and answers whether it took it. */
    public static boolean scrollScreen(
            GrugOwnedScreen screen,
            double width,
            double height,
            double mouseX,
            double mouseY,
            double delta) {
        if (screen != openScreen) return false;
        GrugOverlayScripts.Script script = screen.script();
        return GrugOverlay.scroll(
                script.entityHandle,
                script.screenScrollFnId,
                width,
                height,
                0.0,
                0.0,
                width,
                height,
                mouseX,
                mouseY,
                delta);
    }

    /**
     * Asks {@code screen_list_row} for every row of every visible list that this frame draws, so
     * the loader can draw them next. The answers replace the rows the previous frame got.
     *
     * <p>A row answer may change its list, so each row is planned from the widget as the answer
     * before it left it: a callback that hides the list, or shrinks it past the row being asked,
     * ends that list's rows for the frame rather than asking for rows the widget no longer shows or
     * has (#1912).
     *
     * <p>A frame asks one row for each painted line of the list's height. At a row height of one
     * pixel or more no two rows share a painted top, so it asks exactly the rows a full pass asks.
     * Below one pixel later rows can share a line, and the later one is drawn over the earlier one,
     * so the frame asks the later row and every painted line of the viewport stays covered. The
     * earlier row's text, which the host draws above its band, is the one difference; that is what
     * keeps a list of a million rows finite, because a full pass would ask every row (#2028).
     */
    public static void prepareFrame(GrugOwnedScreen screen) {
        if (screen != openScreen) return;
        long generation = screen.generation();
        GrugStateLock.lock();
        try {
            GrugEntities.clearRoots(frameRowRoots);
            for (GrugWidget widget : screen.widgets()) {
                widget.clearFrameRows();
            }
            GrugOverlayScripts.Script script = screen.script();
            // A frame that asks no row keeps the defect the last frame that did reported, as
            // TestTickContext.list_row_error documents, so the clear below waits for a row export
            // that can run. A script without the export asks no row in any frame (#1912).
            if (!canAsk(script, script.screenListRowFnId)) return;
            boolean askedFirst = false;
            for (GrugWidget widget : screen.widgets()) {
                if (!widget.is(GrugWidgetKind.LIST)) continue;
                int index =
                        GrugListMath.firstVisible(
                                widget.scroll(), widget.rows(), widget.rowHeight());
                while (widget.visible() && index < widget.rows()) {
                    int last =
                            GrugListMath.lastVisible(
                                    widget.scroll(),
                                    widget.rows(),
                                    widget.rowHeight(),
                                    widget.height());
                    if (index > last) break;
                    int top =
                            GrugListMath.paintedRowTop(index, widget.scroll(), widget.rowHeight());
                    // At a row height of one pixel or more no two rows share this painted top, so
                    // the pass asks exactly the rows a full pass asks. Below one pixel a later row
                    // can share it and is drawn over this one, so the pass asks that later row and
                    // the painted line stays covered; this earlier row's text, drawn above its
                    // band by the host, is left out. The small search range keeps index times a
                    // huge row height from wrapping the pixel it rounds to.
                    int row =
                            GrugListMath.lastPaintedRowAtOrAbove(
                                    top, widget.scroll(), last + 1, widget.rowHeight());
                    if (!askedFirst) {
                        GrugListRowResponse.clearLastDefect();
                        askedFirst = true;
                    }
                    askRow(screen, widget, row);
                    // screen_list_row may close or reopen the screen, which ends this pass: the
                    // rows after it would answer for widgets the new open time dropped.
                    if (openScreen != screen || screen.generation() != generation) return;
                    // The next unpainted line follows the row just asked, and row is at most rows
                    // - 1, so adding one cannot overflow even when the list has every int row.
                    index = row + 1;
                }
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    // --- The player using a widget ------------------------------------------------------------

    /** The player pressed a button that is active and visible. */
    public static void buttonPressed(GrugOwnedScreen screen, GrugWidget widget) {
        if (!usable(screen, widget)) return;
        askWidgetChanged(screen, widget);
    }

    /** The player ticked or unticked a checkbox. */
    public static void checkboxChanged(GrugOwnedScreen screen, GrugWidget widget, boolean checked) {
        if (!usable(screen, widget)) return;
        if (widget.applyChecked(checked)) {
            askWidgetChanged(screen, widget);
        }
    }

    /** The player dragged a slider or clicked its track, from the fraction of it they left. */
    public static void sliderMoved(GrugOwnedScreen screen, GrugWidget widget, double fraction) {
        if (!usable(screen, widget)) return;
        if (widget.applySliderFraction(fraction)) {
            askWidgetChanged(screen, widget);
        }
    }

    /** The player clicked a list row. */
    public static void listRowClicked(GrugOwnedScreen screen, GrugWidget widget, int index) {
        if (!usable(screen, widget)) return;
        if (widget.applyListClick(index)) {
            askWidgetChanged(screen, widget);
        }
    }

    /**
     * The player moved a list's selection with the keyboard to {@code index}, which asks {@code
     * screen_widget_changed} the way a click on a row does, and only when the selection changed.
     * The row is scrolled into the view silently, so a key that repeats on the row already selected
     * still shows it.
     */
    public static void listRowChanged(GrugOwnedScreen screen, GrugWidget widget, int index) {
        if (!usable(screen, widget)) return;
        if (widget.applyListSelection(index)) {
            askWidgetChanged(screen, widget);
        }
    }

    /** The player edited a text field. */
    public static void textEdited(GrugOwnedScreen screen, GrugWidget widget, String text) {
        if (!usable(screen, widget)) return;
        if (widget.applyText(text)) {
            askWidgetChanged(screen, widget);
        }
    }

    /** The wheel moved over a list, which scrolls it silently and answers whether it moved. */
    public static boolean scrollList(GrugOwnedScreen screen, GrugWidget widget, double delta) {
        if (!usable(screen, widget)) return false;
        return widget.applyScroll(delta);
    }

    /**
     * The visible list under the point that the frame draws last, which is the one on top, or null
     * when there is none. This is the list a wheel movement goes to and the one that answers for
     * it, and the loader's screen asks this rather than the game's own hit test, which skips a
     * widget that is not active.
     *
     * <p>A list that is visible answers even when it is not active: the wheel over it is absorbed
     * there and does not reach a list behind it, and {@link #scrollList} then refuses to move it,
     * which is what {@code Widget.set_active} means by a list that is not active not scrolling.
     */
    public static GrugWidget listAt(GrugOwnedScreen screen, double x, double y) {
        List<GrugWidget> widgets = screen.widgets();
        for (int index = widgets.size() - 1; index >= 0; index--) {
            GrugWidget widget = widgets.get(index);
            if (!widget.is(GrugWidgetKind.LIST) || !widget.visible()) continue;
            if (widget.drawnContains(x, y)) return widget;
        }
        return null;
    }

    private static boolean usable(GrugOwnedScreen screen, GrugWidget widget) {
        return screen == openScreen && widget.visible() && widget.active();
    }

    /**
     * Whether {@code screen} is still the open screen at the open time {@code generation} names.
     *
     * <p>A loader captures the generation before it hands a frame, a press or a wheel movement to
     * the mod, because the export may close and reopen its own screen. The work after that call
     * then belongs to the open time before it, and drawing or hit-testing the new open time's
     * widgets from the host the game is replacing would show or reach what the earlier open time
     * never laid out (#1885).
     */
    public static boolean stillOpen(GrugOwnedScreen screen, long generation) {
        return screen == openScreen && screen.generation() == generation;
    }

    // --- The export calls ---------------------------------------------------------------------

    /**
     * Whether a call on {@code exportFnId} can be made now: the script has its entity and the file
     * exports the function. A script whose member scope is still running has no entity yet, and a
     * screen it opens then is drawn but its calls cannot reach the file.
     */
    static boolean canAsk(GrugOverlayScripts.Script script, long exportFnId) {
        return script.entityHandle != 0 && exportFnId != Grug.INVALID_GRUG_EXPORT_FN_ID;
    }

    private static void askWidgetChanged(GrugOwnedScreen screen, GrugWidget widget) {
        GrugOverlayScripts.Script script = screen.script();
        if (!canAsk(script, script.screenWidgetChangedFnId)) return;
        GrugStateLock.lock();
        try {
            GrugScreenWidgetContext context = new GrugScreenWidgetContext(screen, widget);
            GrugScreenWidgetContext enclosingContext = widgetContext;
            widgetContext = context;
            String previousMod = GrugScriptDispatch.begin(script.mod);
            try {
                calls.callContext(
                        script.entityHandle,
                        script.screenWidgetChangedFnId,
                        GrugEntityType.ScreenWidgetContext,
                        context);
            } finally {
                GrugScriptDispatch.end(previousMod);
                widgetContext = enclosingContext;
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    private static void askClosed(GrugOverlayScripts.Script script) {
        if (!canAsk(script, script.screenClosedFnId)) return;
        GrugStateLock.lock();
        try {
            String previousMod = GrugScriptDispatch.begin(script.mod);
            try {
                calls.callNoArgs(script.entityHandle, script.screenClosedFnId);
            } finally {
                GrugScriptDispatch.end(previousMod);
            }
        } finally {
            GrugStateLock.unlock();
        }
    }

    private static void askRow(GrugOwnedScreen screen, GrugWidget widget, int index) {
        // prepareFrame asks only when canAsk holds, and nothing in the loop can change the
        // screen's script, so the row export is askable here (#1912).
        GrugOverlayScripts.Script script = screen.script();
        long generation = screen.generation();
        GrugListRowResponse.rowAsked();
        GrugListRowResponse response = new GrugListRowResponse(index, widget);
        long responseId =
                GrugEntities.addEntity(GrugEntityType.ListRowResponse, response, frameRowRoots);
        String previousMod = GrugScriptDispatch.begin(script.mod);
        try {
            calls.callWithId(script.entityHandle, script.screenListRowFnId, responseId);
        } finally {
            GrugScriptDispatch.end(previousMod);
        }
        // The export may have closed or reopened its screen, which ends the open time whose frame
        // asked this row: closing above another screen restores the one below and clears its row
        // defect, and reopening begins a new open time with none. The row's missing answer then
        // belongs to a frame that is no longer drawn, so it is dropped rather than written into
        // the restored screen's or the new open time's record (#1973, #1966). prepareFrame stops
        // its pass at the same check.
        if (!GrugOwnedScreens.stillOpen(screen, generation)) {
            response.close();
            return;
        }
        if (response.finish()) {
            widget.addFrameRow(index, response.answeredText(), response.answeredRgb());
        }
    }

    // --- The widgets an ended open time dropped -----------------------------------------------

    /**
     * Records that a widget was dropped because its open time ended or its init declared it no
     * more.
     */
    static void widgetDropped(long widgetId, String name) {
        droppedWidgets.put(widgetId, name);
    }

    /**
     * The name of a widget a screen no longer has and no screen declares now, or null when the id
     * names no such widget. It is what lets a call on a saved handle say its screen ended, or its
     * {@code screen_init} dropped it, rather than that the object was collected, which is not.
     */
    static String droppedWidgetName(long widgetId) {
        return droppedWidgets.get(widgetId);
    }

    // --- What a unit test drives the lifecycle through ----------------------------------------

    /** Replaces what the exports are called through, and answers the one in use. */
    static Calls useCalls(Calls replacement) {
        Calls previous = calls;
        calls = replacement;
        return previous;
    }

    /**
     * Forgets every screen and every script bound to one, and points the class back at the state.
     */
    static void resetForTest() {
        screens.clear();
        stack.clear();
        synchronized (gameRemovals) {
            gameRemovals.clear();
        }
        openScreen = null;
        initContext = null;
        widgetContext = null;
        creating = null;
        GrugEntities.clearRoots(frameRowRoots);
        droppedWidgets.clear();
        missedCloses.clear();
        calls = NATIVE;
    }
}
