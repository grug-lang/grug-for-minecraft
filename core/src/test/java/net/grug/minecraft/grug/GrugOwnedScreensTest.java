package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The screen model's lifecycle and the calls it makes into a mod's script, which no game test can
 * observe from Java: a capture shows what a screen drew, not which export was asked or in what
 * order. The exports are counted through {@link GrugOwnedScreens#useCalls}, and the loader is a
 * proxy that records what it was told to show.
 */
class GrugOwnedScreensTest {

    /** What one export call was. */
    private static final class Asked {
        final long entityHandle;
        final long exportFnId;
        final Object context;
        final long argumentId;

        Asked(long entityHandle, long exportFnId, Object context, long argumentId) {
            this.entityHandle = entityHandle;
            this.exportFnId = exportFnId;
            this.context = context;
            this.argumentId = argumentId;
        }
    }

    /** Runs each export's work inside the call, the way the VM would run the script. */
    private static final class Recorder implements GrugOwnedScreens.Calls {
        final List<Asked> asked = new ArrayList<>();
        Runnable onInit;
        Runnable onClosed;
        Runnable onWidgetChanged;
        Runnable onListRow;
        Runnable onKey;
        boolean keyTaken;

        @Override
        public boolean callContext(
                long entityHandle, long exportFnId, GrugEntityType contextType, Object context) {
            asked.add(new Asked(entityHandle, exportFnId, context, 0));
            if (contextType == GrugEntityType.ScreenInitContext) {
                if (onInit != null) onInit.run();
            } else if (contextType == GrugEntityType.ScreenWidgetContext) {
                if (onWidgetChanged != null) onWidgetChanged.run();
            }
            return true;
        }

        @Override
        public boolean callWithId(long entityHandle, long exportFnId, long argumentId) {
            asked.add(new Asked(entityHandle, exportFnId, null, argumentId));
            if (onListRow != null) onListRow.run();
            return true;
        }

        @Override
        public boolean callNoArgs(long entityHandle, long exportFnId) {
            asked.add(new Asked(entityHandle, exportFnId, null, 0));
            if (onClosed != null) onClosed.run();
            return true;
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
            asked.add(new Asked(entityHandle, exportFnId, null, 0));
            if (onKey != null) onKey.run();
            return keyTaken;
        }

        /** The last call to {@code exportFnId}, or null when it was never asked. */
        Asked last(long exportFnId) {
            for (int at = asked.size() - 1; at >= 0; at--) {
                if (asked.get(at).exportFnId == exportFnId) return asked.get(at);
            }
            return null;
        }

        int count(long exportFnId) {
            int count = 0;
            for (Asked call : asked) {
                if (call.exportFnId == exportFnId) count++;
            }
            return count;
        }
    }

    /** The loader, with only the calls the model makes. */
    private static final class Loader {
        boolean supported = true;
        Object level = new Object();
        final List<GrugOwnedScreen> shown = new ArrayList<>();
        final List<GrugOwnedScreen> hidden = new ArrayList<>();

        ModLoaderAdapter adapter() {
            return (ModLoaderAdapter)
                    Proxy.newProxyInstance(
                            ModLoaderAdapter.class.getClassLoader(),
                            new Class<?>[] {ModLoaderAdapter.class},
                            (proxy, method, args) -> {
                                switch (method.getName()) {
                                    case "ownedScreensSupported":
                                        return supported;
                                    case "clientLevel":
                                        return level;
                                    case "showOwnedScreen":
                                        shown.add((GrugOwnedScreen) args[0]);
                                        return null;
                                    case "hideOwnedScreen":
                                        hidden.add((GrugOwnedScreen) args[0]);
                                        return null;
                                    case "logError":
                                        return null;
                                    default:
                                        throw new AssertionError(
                                                "unexpected adapter call " + method.getName());
                                }
                            });
        }
    }

    private Object savedAdapter;
    private final Loader loader = new Loader();
    private final Recorder recorder = new Recorder();
    private GrugOverlayScripts.Script script;

    @BeforeEach
    void installTheLoaderAndACreation() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        savedAdapter = field.get(null);
        field.set(null, loader.adapter());
        GrugTestState.testRunActive = false;
        GrugErrors.takeHostFunctionException();
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
        GrugOwnedScreens.useCalls(recorder);
        script = newScript(55);
    }

    @AfterEach
    void dropWhatTheTestMade() throws Exception {
        GrugOwnedScreens.resetForTest();
        GrugEntities.entityData.clear();
        GrugEntities.retainedFnEntities.clear();
        GrugEntities.fnEntities = GrugEntities.retainedFnEntities;
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, savedAdapter);
        GrugTestState.testRunActive = false;
        GrugTestState.currentTestMod = null;
        GrugErrors.takeHostFunctionException();
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    /**
     * A script with the eight screen exports numbered from 1, which the model only passes back to
     * the recorder. A name in {@code invalid} is exported as an invalid id, which is how a script
     * without one of the screen functions is made.
     */
    private static GrugOverlayScripts.Script newScript(long handle, String... invalid) {
        List<String> missing = java.util.Arrays.asList(invalid);
        GrugOverlayScripts.Entities entities =
                new GrugOverlayScripts.Entities() {
                    private long next = 1;

                    @Override
                    public long create(long fileId, List<GrugObject> owner) {
                        return handle;
                    }

                    @Override
                    public void destroy(long entityHandle) {}

                    @Override
                    public long exportFnId(String entityType, String fnName) {
                        if (missing.contains(fnName)) return Grug.INVALID_GRUG_EXPORT_FN_ID;
                        // Each script numbers its exports apart, so a test that asks whether one
                        // script's export ran can tell it from another script's.
                        return handle * 100 + next++;
                    }
                };
        GrugOverlayScripts.Script script =
                new GrugOverlayScripts.Script("cov_overlay", handle, new ArrayList<>(), "cov");
        script.lookUpExports(entities);
        return script;
    }

    private GrugOwnedScreen createScreen() {
        GrugOwnedScreens.beginScriptCreation(script);
        GrugOwnedScreens.Created created = GrugOwnedScreens.newScreen(loader.adapter());
        GrugOwnedScreens.endScriptCreation();
        assertNull(created.problem, "the test's own creation succeeds");
        return created.screen;
    }

    private GrugOwnedScreen openScreen() {
        GrugOwnedScreen screen = createScreen();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        return screen;
    }

    private void init(GrugOwnedScreen screen, double width, double height) {
        GrugOwnedScreens.initScreen(screen, width, height);
    }

    private GrugWidget declareButton(GrugOwnedScreen screen, String name) {
        GrugOwnedScreen.Declared declared = screen.declareButton(name, "label", 1, 2, 30, 10);
        assertNull(declared.problem);
        return declared.widget;
    }

    private GrugWidget declareList(GrugOwnedScreen screen, String name) {
        GrugOwnedScreen.Declared declared = screen.declareList(name, 0, 0, 100, 50, 10);
        assertNull(declared.problem);
        return declared.widget;
    }

    // --- Creation -----------------------------------------------------------------------------

    @Test
    void aScreenIsRefusedOnALoaderWithoutScreens() {
        loader.supported = false;
        GrugOwnedScreens.beginScriptCreation(script);
        GrugOwnedScreens.Created created = GrugOwnedScreens.newScreen(loader.adapter());
        GrugOwnedScreens.endScriptCreation();
        assertNull(created.screen);
        assertTrue(created.problem.contains("no mod-owned screens"));
    }

    @Test
    void aScreenIsRefusedOutsideAnOverlayScriptsCreation() {
        GrugOwnedScreens.Created created = GrugOwnedScreens.newScreen(loader.adapter());
        assertNull(created.screen);
        assertTrue(created.problem.contains("member scope of an overlay script"));
    }

    @Test
    void aCreatedScreenIsRootedInTheScriptThatMadeIt() {
        GrugOwnedScreen screen = createScreen();
        assertSame(script, screen.script());
        assertSame(screen, GrugEntities.entityData.get(screen.entityId()).object);
        assertTrue(script.owner.contains(GrugEntities.entityData.get(screen.entityId())));
    }

    // --- Opening and closing ------------------------------------------------------------------

    @Test
    void openingIsRefusedWithoutAWorld() {
        loader.level = null;
        GrugOwnedScreen screen = createScreen();
        String problem = GrugOwnedScreens.open(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("no world is loaded"));
        assertTrue(loader.shown.isEmpty());
        assertNull(GrugOwnedScreens.openScreen());
    }

    @Test
    void openingIsRefusedOnALoaderWithoutScreens() {
        GrugOwnedScreen screen = createScreen();
        loader.supported = false;
        String problem = GrugOwnedScreens.open(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("no mod-owned screens"));
    }

    @Test
    void openingShowsTheScreenAndAsksItsInit() {
        GrugOwnedScreen screen = openScreen();
        assertEquals(1, loader.shown.size());
        assertSame(screen, loader.shown.get(0));
        assertSame(screen, GrugOwnedScreens.openScreen());

        init(screen, 320, 240);
        Asked call = recorder.last(script.screenInitFnId);
        assertNotNull(call);
        assertEquals(55, call.entityHandle);
        GrugScreenInitContext context = (GrugScreenInitContext) call.context;
        assertEquals(320.0, context.width());
        assertEquals(240.0, context.height());
        assertSame(screen, context.screen());
    }

    @Test
    void openingAnotherScreenReplacesTheOpenOneWithoutAskingItClosed() {
        GrugOwnedScreen first = openScreen();
        recorder.onInit = () -> declareButton(first, "button");
        init(first, 320, 240);
        assertNotNull(first.widget("button"), "the test declared a widget to be dropped");
        GrugOwnedScreen second = createScreen();
        assertNull(GrugOwnedScreens.open(loader.adapter(), second));

        assertFalse(first.open());
        assertTrue(second.open());
        assertNull(first.widget("button"), "the replaced screen's widgets go with its open time");
        assertEquals(0, recorder.count(script.screenClosedFnId));
        assertSame(second, GrugOwnedScreens.openScreen());
        assertEquals(2, loader.shown.size());
        assertSame(second, loader.shown.get(1));
        assertTrue(loader.hidden.isEmpty(), "the new screen's host replaced the old one");
    }

    @Test
    void theOldestDroppedWidgetIsForgottenOnceTheMapHoldsItsLimit() {
        // A saved handle reports that its screen ended through this map, and the map keeps only the
        // most recent drops. Drops elsewhere in the suite happen to fill it, so this covers the
        // oldest entry going when the limit is passed rather than leaving it to how many tests
        // shared the JVM.
        GrugOwnedScreens.resetForTest();
        for (long id = 0; id <= 256; id++) {
            GrugOwnedScreens.widgetDropped(id, "widget" + id);
        }
        assertNull(GrugOwnedScreens.droppedWidgetName(0), "the 257th drop forgets the first");
        assertEquals("widget1", GrugOwnedScreens.droppedWidgetName(1));
        assertEquals("widget256", GrugOwnedScreens.droppedWidgetName(256));
    }

    @Test
    void openingTheOpenScreenAgainStartsANewOpenTimeWithoutAClose() {
        GrugOwnedScreen screen = openScreen();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        assertEquals(
                0, recorder.count(script.screenClosedFnId), "a close and reopen runs no close");
        assertTrue(screen.open());
        assertSame(screen, GrugOwnedScreens.openScreen());
    }

    @Test
    void anOpenTimeThatWasAlreadyOpenKeepsItsGeneration() {
        GrugOwnedScreen screen = openScreen();
        long generation = screen.generation();
        // The generation names one open time, and only a screen that was closed gets a new one, so
        // a host that reports an open time already open must not make the model's records stale.
        screen.setOpen(true);
        assertTrue(screen.open());
        assertEquals(generation, screen.generation());
    }

    @Test
    void closingTheTopPutsTheScreenBelowBackWithItsWidgetsKept() {
        GrugOwnedScreen below = openScreen();
        GrugWidget[] button = new GrugWidget[1];
        recorder.onInit = () -> button[0] = declareButton(below, "button");
        init(below, 320, 240);
        GrugOwnedScreen above = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), above));

        assertNull(GrugOwnedScreens.close(loader.adapter(), above));

        assertFalse(above.open());
        assertTrue(below.open());
        assertSame(below, GrugOwnedScreens.openScreen());
        // The screen below keeps the widget it declared, at the value it had, and the loader shows
        // a fresh host for it, whose own init asks screen_init again.
        assertSame(button[0], below.widget("button"));
        assertSame(below, loader.shown.get(loader.shown.size() - 1));
        assertEquals(0, recorder.count(script.screenClosedFnId), "a close swaps screens silently");
        assertTrue(loader.hidden.isEmpty(), "nothing was hidden: the screen below took its place");
    }

    @Test
    void restoringTheScreenBelowForgetsTheRemovedScreensRowDefect() {
        openScreen();
        GrugOwnedScreen above = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), above));
        new GrugListRowResponse(0, null).report("the screen above broke a row rule");
        assertEquals("the screen above broke a row rule", GrugListRowResponse.lastDefect());

        assertNull(GrugOwnedScreens.close(loader.adapter(), above));

        // A defect belongs to the open time whose frame asked the row, so the screen that comes
        // back starts clean and can report one of its own instead (#1760's review).
        assertEquals("", GrugListRowResponse.lastDefect());
    }

    @Test
    void openingOverAPushedScreenKeepsTheOneBelowOpenButCovered() {
        GrugOwnedScreen below = openScreen();
        init(below, 320, 240);
        recorder.asked.clear();
        GrugOwnedScreen above = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), above));

        assertSame(above, GrugOwnedScreens.openScreen());
        assertTrue(above.open());
        assertFalse(below.open(), "only the top of the stack is open");
        assertFalse(GrugOwnedScreens.clickScreen(below, 1, 1, 0, 0, 0, false));
        assertFalse(GrugOwnedScreens.keyScreen(below, 1, 0, false, false, false));
        assertEquals(0, recorder.count(script.screenInitFnId), "the covered screen is not asked");
    }

    @Test
    void openingOverAScreenThatIsAlreadyInTheStackIsAnErr() {
        GrugOwnedScreen screen = openScreen();
        String problem = GrugOwnedScreens.openOver(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("already in the player's screen stack"));
        assertEquals(1, loader.shown.size());
        assertSame(screen, GrugOwnedScreens.openScreen());
    }

    @Test
    void openingOverIsRefusedWithoutAWorldAndOnADedicatedServer() {
        GrugOwnedScreen screen = createScreen();
        loader.level = null;
        String problem = GrugOwnedScreens.openOver(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("no world is loaded"));

        loader.level = new Object();
        loader.supported = false;
        problem = GrugOwnedScreens.openOver(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("no mod-owned screens"));
        assertTrue(loader.shown.isEmpty());
    }

    @Test
    void openingOverIsRefusedWithoutALoader() {
        GrugOwnedScreen screen = createScreen();
        String problem = GrugOwnedScreens.openOver(null, screen);
        assertNotNull(problem);
        assertTrue(problem.contains("no mod-owned screens"));
        assertFalse(screen.open(), "the refused screen was not pushed");
    }

    @Test
    void openingOverAnEmptyStackOpensTheScreen() {
        GrugOwnedScreen screen = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), screen));
        assertTrue(screen.open());
        assertSame(screen, GrugOwnedScreens.openScreen());
    }

    @Test
    void escapeEndsTheWholeStackAndAsksClosedOnceOnTheTop() {
        GrugOwnedScreen bottom = openScreen();
        GrugOwnedScreen middle = createScreen();
        GrugOwnedScreen top = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), middle));
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        assertFalse(GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter()));

        assertFalse(top.open());
        assertFalse(middle.open());
        assertFalse(bottom.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertSame(top, loader.hidden.get(0), "the top screen's host is the one taken away");
        Asked key = recorder.last(script.screenKeyFnId);
        assertNotNull(key, "the screen that is open hears screen_key before the stack ends");
        assertEquals(55, key.entityHandle);
    }

    @Test
    void escapeAsksTheScreensOwnScriptAndClosesItWhateverAScriptBelowDoes() {
        GrugOwnedScreen bottom = openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        assertNotNull(recorder.last(other.screenKeyFnId), "the open screen's own script hears it");
        assertNull(recorder.last(script.screenKeyFnId), "the covered screen hears no press");
        assertEquals(1, recorder.count(other.screenClosedFnId));
        assertEquals(
                0, recorder.count(script.screenClosedFnId), "the covered script hears nothing");
        assertSame(top, loader.hidden.get(0));
    }

    @Test
    void aCoveredScreenOfAnotherScriptHearsItsCloseInTheNextWorldPass() {
        GrugOwnedScreen bottom = openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        assertEquals(1, recorder.count(other.screenClosedFnId), "the top hears its own close");
        assertEquals(
                0, recorder.count(script.screenClosedFnId), "the covered script hears nothing");
        assertTrue(
                GrugOwnedScreens.takeMissedClose(55),
                "the covered script's world pass hears the close the stack did not ask it");
        assertFalse(GrugOwnedScreens.takeMissedClose(55), "one end is reported once");
        assertFalse(GrugOwnedScreens.takeMissedClose(90), "the script that heard it stays quiet");
        assertFalse(GrugOwnedScreens.takeMissedClose(0), "no script has handle 0");
    }

    @Test
    void aCoveredScreenOfTheSameScriptIsNotReportedInTheWorldPass() {
        openScreen();
        GrugOwnedScreen top = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertFalse(
                GrugOwnedScreens.takeMissedClose(55),
                "the script that opened and closed both screens heard the end");
    }

    @Test
    void openingAScreenOverAnotherScriptsScreenReportsTheCoveredScript() {
        GrugOwnedScreen bottom = openScreen();
        init(bottom, 320, 240);
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();

        assertNull(GrugOwnedScreens.open(loader.adapter(), top));

        assertTrue(
                GrugOwnedScreens.takeMissedClose(55),
                "open dropped the covered screen without asking its script");
        assertFalse(GrugOwnedScreens.takeMissedClose(90), "the opener replaced only its own stack");
    }

    @Test
    void aCoveredScriptsMissedCloseIsClearedWhenItReopensAScreen() {
        openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen replacing = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), replacing), "B replaces A's screen");

        // A opens a screen of its own again, so the close it missed for the screen B replaced is
        // superseded: its world pass has nothing left to clear (#1939).
        GrugOwnedScreen again = createScreen();
        init(again, 320, 240);
        assertNull(GrugOwnedScreens.open(loader.adapter(), again));
        assertFalse(
                GrugOwnedScreens.takeMissedClose(55),
                "A has a screen of its own open again, so the old close is forgotten");

        // B's screen covers A's again and the game ends the stack on B, so A hears no close and
        // the new note is reported once.
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen cover = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), cover));
        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());
        assertTrue(GrugOwnedScreens.takeMissedClose(55), "the covered close is reported once");
        assertFalse(GrugOwnedScreens.takeMissedClose(55), "one end is reported once");
    }

    @Test
    void aCoveredScriptsMissedCloseIsClearedWhenItOpensOverAScreen() {
        openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen replacing = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), replacing), "B replaces A's screen");

        // A screen of A's own opens over B's, which is a screen of A's open again even though B's
        // stack was never ended.
        GrugOwnedScreen again = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), again));
        assertFalse(
                GrugOwnedScreens.takeMissedClose(55),
                "A has a screen of its own open again, so the old close is forgotten");
    }

    @Test
    void openingOverAScreenOfAnotherScriptKeepsBothScriptsQuiet() {
        openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();

        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        assertFalse(GrugOwnedScreens.takeMissedClose(55), "the covered screen is still open");
        assertFalse(GrugOwnedScreens.takeMissedClose(90), "the script still owns the top screen");
    }

    @Test
    void aDroppedScriptsMissedCloseIsForgottenWithIt() {
        openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));
        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());
        assertEquals(1, recorder.count(other.screenClosedFnId), "the top heard its own close");

        // The covered script's close is waiting to be taken, and the drop has to forget it rather
        // than leave an entry for a script that is never asked anything again.
        GrugOwnedScreens.scriptDropped(script);

        assertFalse(
                GrugOwnedScreens.takeMissedClose(55),
                "a dropped script never asks again, so its close is dropped too");
    }

    @Test
    void aPressTheScreenTookIsReportedWhileTheStackStillEnds() {
        GrugOwnedScreen screen = openScreen();
        recorder.keyTaken = true;
        GrugOverlay.beginTestPress();

        assertTrue(GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter()));

        assertTrue(GrugOverlay.testPressTaken(), "the test harness sees the export took Escape");
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
    }

    @Test
    void anEscapeQueuedForAClosedScreenReachesTheRestoredScreensKey() {
        GrugOwnedScreen bottom = openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));
        assertNull(GrugOwnedScreens.close(loader.adapter(), top));
        assertSame(bottom, GrugOwnedScreens.openScreen());
        recorder.asked.clear();

        // The press was queued for the child's host, which the mod has already closed. The model
        // asks the screen that is open now, so the restored parent hears the press and its close.
        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        Asked key = recorder.last(script.screenKeyFnId);
        assertNotNull(key, "the restored parent's screen_key is the one asked");
        assertEquals(55, key.entityHandle);
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertEquals(0, recorder.count(other.screenClosedFnId), "the closed child hears nothing");
        assertNull(GrugOwnedScreens.openScreen());
    }

    @Test
    void aScreensKeyThatClosesItStillLeavesTheStackEndedOnTheScreenThatHeardThePress() {
        GrugOwnedScreen bottom = openScreen();
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));
        recorder.onKey =
                () -> {
                    recorder.onKey = null;
                    GrugOwnedScreens.close(loader.adapter(), top);
                };

        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        // The child closed itself, so the parent came back and the stack end then dropped it. The
        // child heard the press, so it is the one screen_closed runs on.
        assertFalse(top.open());
        assertFalse(bottom.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(other.screenClosedFnId));
        assertEquals(0, recorder.count(script.screenClosedFnId));
        assertSame(bottom, loader.hidden.get(loader.hidden.size() - 1));
    }

    @Test
    void aKeyThatClosesTheLastScreenHidesItsHostOnceAndStillAsksItsClose() {
        GrugOwnedScreen screen = openScreen();
        recorder.onKey =
                () -> {
                    recorder.onKey = null;
                    GrugOwnedScreens.close(loader.adapter(), screen);
                };

        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        // The export closed the only screen, so that close hid the host and the stack end has
        // nothing left to hide; the screen still hears its close exactly once.
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(
                1, loader.hidden.size(), "the host is hidden once, by the close that ended it");
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void escapeOnAnEmptyStackAsksNothing() {
        assertFalse(GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter()));
        assertEquals(0, recorder.count(script.screenKeyFnId));
        assertEquals(0, recorder.count(script.screenClosedFnId));
        assertTrue(loader.hidden.isEmpty());
        assertFalse(GrugOwnedScreens.escape(0.0, false, false, false, null));
    }

    @Test
    void escapeOnALoaderWithoutModOwnedScreensDoesNothing() {
        GrugOwnedScreen screen = openScreen();
        loader.supported = false;
        assertFalse(GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter()));
        assertTrue(screen.open());
        assertSame(screen, GrugOwnedScreens.openScreen());
        assertEquals(0, recorder.count(script.screenKeyFnId));
        assertEquals(0, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aClosedHandlerThatOpensTheSameScreenAgainKeepsItThroughEscape() {
        GrugOwnedScreen screen = openScreen();
        recorder.onClosed =
                () -> {
                    recorder.onClosed = null;
                    GrugOwnedScreens.open(loader.adapter(), screen);
                };
        GrugOwnedScreens.escape(0.0, false, false, false, loader.adapter());

        // Escape asked the screen closed, which opened it again. Hiding the host afterwards would
        // take away a screen that is up and the mod still owns.
        assertTrue(screen.open());
        assertSame(screen, GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertTrue(loader.hidden.isEmpty());
    }

    @Test
    void closingAScreenThatIsNotOpenIsAnErr() {
        GrugOwnedScreen screen = createScreen();
        String problem = GrugOwnedScreens.close(loader.adapter(), screen);
        assertNotNull(problem);
        assertTrue(problem.contains("not the one that is open"));
        assertEquals(0, recorder.count(script.screenClosedFnId));
    }

    @Test
    void closingTheLastScreenHidesItWithoutAskingItClosed() {
        GrugOwnedScreen screen = openScreen();
        assertNull(GrugOwnedScreens.close(loader.adapter(), screen));
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(0, recorder.count(script.screenClosedFnId));
        assertSame(screen, loader.hidden.get(0));
    }

    @Test
    void theGameTakingAScreenAwayAsksClosedOnce() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreens.gameRemoved(screen);
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertTrue(loader.hidden.isEmpty(), "the game already hid it");

        GrugOwnedScreens.gameRemoved(screen);
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aRemovalTheGameNotedWaitsForTheLoadersNextTick() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreens.noteGameRemoved(screen);
        assertTrue(screen.open(), "the end waits for the loader's next tick");
        assertEquals(0, recorder.count(script.screenClosedFnId));

        GrugOwnedScreens.runGameRemovals();
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));

        GrugOwnedScreens.runGameRemovals();
        assertEquals(1, recorder.count(script.screenClosedFnId), "a drained removal runs once");
    }

    @Test
    void aRemovalNotedForAnOpenTimeThatEndedDoesNotEndTheReopenedOne() {
        GrugOwnedScreen screen = openScreen();
        long old = screen.generation();
        // The host the game replaced carries the open time it was made for, and the screen was
        // closed and opened again before the loader drained the removal.
        assertNull(GrugOwnedScreens.close(loader.adapter(), screen));
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        assertTrue(screen.open());
        assertEquals(old + 1, screen.generation());

        GrugOwnedScreens.noteGameRemoved(screen, old);
        GrugOwnedScreens.runGameRemovals();

        assertTrue(screen.open(), "the replaced host's removal is not the newer open time");
        assertSame(screen, GrugOwnedScreens.openScreen());
    }

    @Test
    void aDrainedRemovalLetsItsClosedHandlerOpenAnotherScreen() {
        GrugOwnedScreen first = openScreen();
        GrugOwnedScreen second = createScreen();
        recorder.onClosed =
                () -> {
                    recorder.onClosed = null;
                    GrugOwnedScreens.open(loader.adapter(), second);
                };

        GrugOwnedScreens.noteGameRemoved(first);
        GrugOwnedScreens.runGameRemovals();

        assertFalse(first.open());
        assertTrue(second.open());
        assertSame(second, GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void leavingTheWorldClosesTheOpenScreen() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreens.worldUnloaded();
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));

        GrugOwnedScreens.worldUnloaded();
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aClosedHandlerCannotOpenAScreenWhileTheWorldGoesAway() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreen replacement = createScreen();
        String[] opened = {null};
        String[] openedOver = {null};
        recorder.onClosed =
                () -> {
                    recorder.onClosed = null;
                    opened[0] = GrugOwnedScreens.open(loader.adapter(), replacement);
                    openedOver[0] = GrugOwnedScreens.openOver(loader.adapter(), replacement);
                };

        GrugOwnedScreens.worldUnloaded();

        // The world screen_closed runs over is going away, so a replacement screen would outlive
        // it and the loader would be left showing a screen with no world under it.
        assertNotNull(opened[0]);
        assertTrue(opened[0].contains("being unloaded"));
        assertNotNull(openedOver[0]);
        assertTrue(openedOver[0].contains("being unloaded"));
        assertFalse(screen.open());
        assertFalse(replacement.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aScreenCanBeOpenedOnceTheWorldsUnloadIsOver() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreens.worldUnloaded();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        assertTrue(screen.open());
    }

    @Test
    void droppingAScriptDropsItsScreensAndClosesTheOpenOne() {
        GrugOwnedScreen open = openScreen();
        GrugOwnedScreen other = createScreen();
        GrugOwnedScreens.scriptDropped(script);
        assertFalse(open.open());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertNull(GrugEntities.entityData.get(open.entityId()));
        assertNull(GrugEntities.entityData.get(other.entityId()));
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, loader.hidden.size(), "the loader is not left showing the dropped screen");
        assertSame(open, loader.hidden.get(0));
    }

    @Test
    void droppingAScriptEndsEveryScreenOfItsStackAndClosesTheTopOnce() {
        GrugOwnedScreen bottom = openScreen();
        GrugOwnedScreen top = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.scriptDropped(script);

        assertFalse(bottom.open());
        assertFalse(top.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertSame(top, loader.hidden.get(0), "the top screen's host is the one taken away");
    }

    @Test
    void droppingAScriptThatMadeNoScreenChangesNothing() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreens.scriptDropped(newScript(99));
        assertTrue(screen.open());
        assertSame(screen, GrugOwnedScreens.openScreen());
        assertTrue(loader.hidden.isEmpty());
    }

    @Test
    void aScreenOverAnotherScriptsScreenComesBackWhenTheTopScriptIsDropped() {
        GrugOverlayScripts.Script other = newScript(90);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen bottom = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), bottom));
        GrugOwnedScreen top = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.scriptDropped(script);

        assertFalse(top.open());
        assertTrue(bottom.open());
        assertSame(bottom, GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertEquals(55, recorder.last(script.screenClosedFnId).entityHandle);
        assertSame(bottom, loader.shown.get(loader.shown.size() - 1));
    }

    @Test
    void aCoveredScriptIsDroppedWithoutAskingItsCloseOrTakingTheTopAway() {
        GrugOwnedScreen bottom = openScreen();
        GrugOverlayScripts.Script other = newScript(92);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen top = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), top));

        GrugOwnedScreens.scriptDropped(script);

        // The dropped screen was covered, so it ends silently and the screen above it keeps the
        // host and the keyboard.
        assertFalse(bottom.open());
        assertTrue(top.open());
        assertSame(top, GrugOwnedScreens.openScreen());
        assertEquals(0, recorder.count(script.screenClosedFnId));
        assertNull(GrugEntities.entityData.get(bottom.entityId()));
        assertTrue(loader.hidden.isEmpty(), "the screen above is still the one shown");
    }

    @Test
    void aClosedHandlerThatOpensAnotherScriptsScreenKeepsItThroughADrop() {
        GrugOwnedScreen open = openScreen();
        GrugOverlayScripts.Script other = newScript(93);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen reopened = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        recorder.onClosed =
                () -> {
                    recorder.onClosed = null;
                    GrugOwnedScreens.open(loader.adapter(), reopened);
                };

        GrugOwnedScreens.scriptDropped(script);

        // The drop's screen_closed opened a screen of a script that is still loaded, so hiding the
        // dropped top's host afterwards would take away a screen that is up.
        assertFalse(open.open());
        assertTrue(reopened.open());
        assertSame(reopened, GrugOwnedScreens.openScreen());
        assertEquals(1, recorder.count(script.screenClosedFnId));
        assertTrue(loader.hidden.isEmpty());
    }

    @Test
    void aClosedHandlerThatReopensItsOwnScreenThroughADropIsRefused() {
        GrugOwnedScreen screen = openScreen();
        String[] reopened = {null};
        String[] reopenedOver = {null};
        recorder.onClosed =
                () -> {
                    recorder.onClosed = null;
                    reopened[0] = GrugOwnedScreens.open(loader.adapter(), screen);
                    reopenedOver[0] = GrugOwnedScreens.openOver(loader.adapter(), screen);
                };

        GrugOwnedScreens.scriptDropped(script);

        // The drop deletes the screen's entity before screen_closed runs, so a reopen that went
        // through would leave openScreen naming a screen whose exports can never be asked
        // (#1879's first case). No grug path reaches this refusal: Screen.open resolves the id
        // first and reports the collector's message once the entity is gone. The handler here
        // calls the class's own API, which is the only caller that can arrive before that lookup.
        // This pins that the refusal keeps openScreen consistent rather than relying on luck.
        assertNotNull(reopened[0]);
        assertTrue(reopened[0].contains("dropped"), reopened[0]);
        assertNotNull(reopenedOver[0]);
        assertTrue(reopenedOver[0].contains("dropped"), reopenedOver[0]);
        assertFalse(screen.open());
        assertNull(GrugOwnedScreens.openScreen());
        assertNull(GrugEntities.entityData.get(screen.entityId()));
        assertEquals(1, recorder.count(script.screenClosedFnId));
    }

    @Test
    void replacingAScreenWithOpenNeverAsksTheReplacedScreensCloseSoItCannotReopen() {
        GrugOwnedScreen first = openScreen();
        recorder.onInit = () -> declareButton(first, "button");
        init(first, 320, 240);
        GrugOwnedScreen second = createScreen();
        boolean[] asked = {false};
        recorder.onClosed =
                () -> {
                    asked[0] = true;
                    GrugOwnedScreens.open(loader.adapter(), first);
                };

        assertNull(GrugOwnedScreens.open(loader.adapter(), second));

        // open() replaces the whole stack in one pass and asks no screen_closed, so the replaced
        // screen never gets a chance to reopen itself and the new screen is the one that stays
        // (#1879's second case, which this code no longer has a path for).
        assertFalse(asked[0]);
        assertFalse(first.open());
        assertNull(first.widget("button"));
        assertTrue(second.open());
        assertSame(second, GrugOwnedScreens.openScreen());
        assertEquals(0, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aNestedInitKeepsTheWidgetsTheNestedCallDeclared() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] inner = new GrugWidget[1];
        boolean[] nested = {false};
        recorder.onInit =
                () -> {
                    if (nested[0]) {
                        inner[0] = declareButton(screen, "inner");
                        return;
                    }
                    nested[0] = true;
                    declareButton(screen, "outer");
                    // screen_init closes and reopens its own screen, and the loader asks it again
                    // before the outer call returns.
                    assertNull(GrugOwnedScreens.close(loader.adapter(), screen));
                    assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
                    init(screen, 320, 240);
                };
        init(screen, 320, 240);

        // The close dropped the outer declaration with its open time, and the nested call's widget
        // has to survive the outer endInit, which is the pass that knows the whole widget set
        // (#1879's third case).
        assertNull(screen.widget("outer"));
        assertSame(inner[0], screen.widget("inner"));
        assertEquals(1, screen.widgets().size());
        assertNotNull(GrugEntities.entityData.get(inner[0].entityId()));
        assertEquals(2, loader.shown.size());
    }

    // --- Declaring the widgets ----------------------------------------------------------------

    @Test
    void aWidgetIsDeclaredOnlyDuringInit() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreen.Declared refused = screen.declareButton("button", "label", 0, 0, 10, 10);
        assertNull(refused.widget);
        assertTrue(refused.problem.contains("screen_init"));
    }

    @Test
    void aDeclarationIsRefusedOnAScreenThatIsNotInitializing() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreen other = createScreen();
        recorder.onInit = () -> assertNotNull(screen.declareButton("x", "x", 0, 0, 1, 1).problem);
        GrugOwnedScreens.initScreen(other, 100, 100);
    }

    @Test
    void aLaterInitAnswersTheSameWidgetAndMovesIt() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] first = new GrugWidget[1];
        recorder.onInit = () -> first[0] = declareButton(screen, "button");
        init(screen, 320, 240);
        recorder.onInit = () -> assertSame(first[0], declareButton(screen, "button"));
        init(screen, 400, 300);
        assertSame(first[0], screen.widget("button"));
        assertEquals(30.0, first[0].width());
        assertEquals(1, first[0].x());
    }

    @Test
    void theSameNameTwiceInOneInitIsAnErrNamingItsKind() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () -> {
                    declareButton(screen, "button");
                    GrugOwnedScreen.Declared again =
                            screen.declareButton("button", "x", 0, 0, 1, 1);
                    assertNull(again.widget);
                    assertTrue(again.problem.contains("already declared as a button"));
                };
        init(screen, 320, 240);
    }

    @Test
    void anotherKindUnderTheSameNameIsAnErrNamingBothKinds() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit = () -> declareButton(screen, "widget");
        init(screen, 320, 240);
        recorder.onInit =
                () -> {
                    GrugOwnedScreen.Declared refused =
                            screen.declareList("widget", 0, 0, 10, 10, 10);
                    assertNull(refused.widget);
                    assertTrue(refused.problem.contains("button"));
                    assertTrue(refused.problem.contains("list"));
                };
        init(screen, 320, 240);
    }

    @Test
    void everyKindCarriesTheValueItsDeclarationGave() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () -> {
                    GrugWidget checkbox =
                            screen.declareCheckbox("box", "on", true, 1, 2, 3, 4).widget;
                    assertTrue(checkbox.checked());
                    assertEquals("on", checkbox.text());

                    GrugWidget slider =
                            screen.declareSlider("slider", "level", 0, 10, 3.5, 1, 2, 100, 20)
                                    .widget;
                    assertEquals(3.5, slider.value());
                    assertEquals("level", slider.sliderLabel());

                    GrugWidget field = screen.declareTextField("field", "abc", 1, 2, 30, 12).widget;
                    assertEquals("abc", field.text());
                    assertEquals(1, field.textRevision());

                    GrugWidget list = screen.declareList("list", 0, 0, 100, 50, 10).widget;
                    assertEquals(10.0, list.rowHeight());
                    assertEquals(0, list.rows());

                    GrugWidget moved = screen.declareButton("moved", "x", 1, 2, 3, 4).widget;
                    assertEquals("moved", moved.name());
                    assertEquals(1.0, moved.x());
                    assertEquals(2.0, moved.y());
                    assertEquals(3.0, moved.width());
                    assertEquals(4.0, moved.height());
                    assertEquals(0.0, slider.min());
                    assertEquals(10.0, slider.max());
                };
        init(screen, 320, 240);
    }

    @Test
    void anInfiniteRangeIsAnErr() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () ->
                        assertNotNull(
                                screen.declareSlider(
                                                "slider",
                                                "x",
                                                0,
                                                Double.POSITIVE_INFINITY,
                                                0,
                                                0,
                                                0,
                                                1,
                                                1)
                                        .problem);
        init(screen, 320, 240);
    }

    @Test
    void aMaxThatIsNotAboveTheMinIsAnErr() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () ->
                        assertNotNull(
                                screen.declareSlider("slider", "x", 5, 5, 0, 0, 0, 1, 1).problem);
        init(screen, 320, 240);
    }

    // --- The player using a widget ------------------------------------------------------------

    @Test
    void aButtonPressAsksWidgetChangedUnlessTheWidgetIsNotUsable() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] button = new GrugWidget[1];
        recorder.onInit = () -> button[0] = declareButton(screen, "button");
        init(screen, 320, 240);

        GrugOwnedScreens.buttonPressed(screen, button[0]);
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        Asked call = recorder.last(script.screenWidgetChangedFnId);
        GrugScreenWidgetContext context = (GrugScreenWidgetContext) call.context;
        assertSame(button[0], context.widget());
        assertSame(screen, context.screen());

        button[0].setActive(false);
        GrugOwnedScreens.buttonPressed(screen, button[0]);
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));

        button[0].setActive(true);
        button[0].setVisible(false);
        GrugOwnedScreens.buttonPressed(screen, button[0]);
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aPressOnANonOpenScreensWidgetAsksNothing() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] button = new GrugWidget[1];
        recorder.onInit = () -> button[0] = declareButton(screen, "button");
        init(screen, 320, 240);
        GrugOwnedScreens.gameRemoved(screen);
        GrugOwnedScreens.buttonPressed(screen, button[0]);
        assertEquals(0, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void tickingACheckboxAsksWidgetChangedOnlyWhenTheValueMoved() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] box = new GrugWidget[1];
        recorder.onInit =
                () -> box[0] = screen.declareCheckbox("box", "x", false, 0, 0, 1, 1).widget;
        init(screen, 320, 240);

        GrugOwnedScreens.checkboxChanged(screen, box[0], true);
        assertTrue(box[0].checked());
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        GrugOwnedScreens.checkboxChanged(screen, box[0], true);
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void draggingASliderRecordsTheValueAndAsksOnlyWhenItMoved() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] slider = new GrugWidget[1];
        recorder.onInit =
                () -> slider[0] = screen.declareSlider("s", "x", 0, 10, 0, 0, 0, 100, 20).widget;
        init(screen, 320, 240);

        GrugOwnedScreens.sliderMoved(screen, slider[0], 0.5);
        assertEquals(5.0, slider[0].value());
        assertEquals(0.5, slider[0].sliderFraction());
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        GrugOwnedScreens.sliderMoved(screen, slider[0], 0.5);
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aSlidersMessageIsItsTextUnchangedSoTheModFormatsTheValue() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] sliders = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    sliders[0] =
                            screen.declareSlider("colour_r", "R: 1.0", 0, 1, 1.0, 0, 0, 100, 20)
                                    .widget;
                    sliders[1] =
                            screen.declareSlider("level", "Level", 0, 10, 0, 0, 0, 100, 20).widget;
                };
        init(screen, 320, 240);

        assertEquals("R: 1.0", sliders[0].sliderLabel());
        assertEquals("Level", sliders[1].sliderLabel());

        GrugOwnedScreens.sliderMoved(screen, sliders[0], 0.25);
        assertEquals(0.25, sliders[0].value());
        assertEquals("R: 1.0", sliders[0].sliderLabel());
        GrugOwnedScreens.sliderMoved(screen, sliders[1], 1.0);
        assertEquals(10.0, sliders[1].value());
        assertEquals("Level", sliders[1].sliderLabel());
    }

    @Test
    void clickingARowSelectsItAndAsksOnEveryClickOfARow() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = declareList(screen, "list");
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);

        GrugOwnedScreens.listRowClicked(screen, list[0], 1);
        assertEquals(1, list[0].selected());
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        // A click on the row that is already selected is still a click the mod hears, because the
        // reference's row callback closes a dropdown and re-applies the row's value on every click.
        GrugOwnedScreens.listRowClicked(screen, list[0], 1);
        assertEquals(1, list[0].selected());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
        // An index that is not a row is not a click on the list at all.
        GrugOwnedScreens.listRowClicked(screen, list[0], 9);
        assertEquals(1, list[0].selected());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aSelectionKeyMovesTheSelectionAndAsksOncePerMove() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = declareList(screen, "list");
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);

        GrugOwnedScreens.listRowChanged(screen, list[0], 0);
        assertEquals(0, list[0].selected());
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        GrugOwnedScreens.listRowChanged(screen, list[0], 1);
        assertEquals(1, list[0].selected());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
        // A key on the row already selected moves nothing, so the mod is not asked again, which a
        // repeated Down at the list's end reaches (#1922).
        GrugOwnedScreens.listRowChanged(screen, list[0], 1);
        assertEquals(1, list[0].selected());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
        // An index that is not a row of the list changes nothing either.
        GrugOwnedScreens.listRowChanged(screen, list[0], 9);
        assertEquals(1, list[0].selected());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aSelectionKeyScrollsTheMovedRowIntoTheViewport() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    // Five ten-pixel rows fill the declared fifty-pixel height, so the tenth row
                    // is below the viewport and moves the scroll.
                    list[0] = declareList(screen, "list");
                    list[0].applyRows(10);
                };
        init(screen, 320, 240);

        GrugOwnedScreens.listRowChanged(screen, list[0], 9);
        assertEquals(9, list[0].selected());
        assertEquals(50.0, list[0].scroll());
        // A key back to the first row scrolls it into view again, and neither move asks twice.
        GrugOwnedScreens.listRowChanged(screen, list[0], 0);
        assertEquals(0, list[0].selected());
        assertEquals(0.0, list[0].scroll());
        assertEquals(2, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void editingATextFieldAsksWidgetChangedOnlyWhenTheTextMoved() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] field = new GrugWidget[1];
        recorder.onInit = () -> field[0] = screen.declareTextField("f", "a", 0, 0, 10, 10).widget;
        init(screen, 320, 240);

        GrugOwnedScreens.textEdited(screen, field[0], "ab");
        assertEquals("ab", field[0].text());
        assertEquals(2, field[0].textRevision());
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        GrugOwnedScreens.textEdited(screen, field[0], "ab");
        assertEquals(1, recorder.count(script.screenWidgetChangedFnId));
        GrugOwnedScreens.textEdited(screen, field[0], null);
        assertEquals("", field[0].text());
    }

    @Test
    void aModelsOwnWriteNeverAsksWidgetChanged() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] widgets = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    widgets[0] = screen.declareCheckbox("box", "x", false, 0, 0, 1, 1).widget;
                    widgets[1] = screen.declareList("list", 0, 0, 10, 10, 10).widget;
                };
        init(screen, 320, 240);

        widgets[0].setChecked(true);
        widgets[1].applyRows(2);
        widgets[1].select(1);
        widgets[0].setText("new");
        assertEquals(0, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void theListUnderThePointIsTheOneTheFrameDrawsLast() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] lists = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    screen.declareButton("before", "x", 0, 0, 10, 10);
                    lists[0] = screen.declareList("below", 0, 0, 100, 20, 10).widget;
                    lists[1] = screen.declareList("above", 0, 0, 100, 20, 10).widget;
                };
        init(screen, 320, 240);

        // The last declared list is the one drawn on top, so it is the one the wheel reaches.
        assertSame(lists[1], GrugOwnedScreens.listAt(screen, 5, 5));
        lists[1].setVisible(false);
        assertSame(lists[0], GrugOwnedScreens.listAt(screen, 5, 5));
        lists[0].setVisible(false);
        assertNull(GrugOwnedScreens.listAt(screen, 5, 5));
        assertNull(GrugOwnedScreens.listAt(screen, 500, 500));
    }

    @Test
    void aPointOutsideEveryListReachesNoListEvenOverAnotherWidget() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    declareButton(screen, "button");
                    list[0] = screen.declareList("far", 100, 100, 50, 20, 10).widget;
                };
        init(screen, 320, 240);

        // The button at 1,2 is drawn above the list in the widget order, so a point inside it walks
        // past it and the list, neither of which takes the wheel.
        assertNull(GrugOwnedScreens.listAt(screen, 5, 5));
        assertSame(list[0], GrugOwnedScreens.listAt(screen, 105, 105));
    }

    @Test
    void anInactiveListAnswersForTheWheelWithoutMoving() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] lists = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    lists[0] = screen.declareList("one", 0, 0, 100, 20, 10).widget;
                    lists[0].applyRows(10);
                };
        init(screen, 320, 240);

        GrugWidget list = GrugOwnedScreens.listAt(screen, 5, 5);
        assertSame(lists[0], list);
        list.setActive(false);
        // The inactive list still absorbs the wheel, so a list behind it is never asked, and its
        // own scroll stays where it was.
        assertSame(list, GrugOwnedScreens.listAt(screen, 5, 5));
        assertFalse(GrugOwnedScreens.scrollList(screen, list, -1.0));
        assertEquals(0.0, list.scroll());
        list.setActive(true);
        assertTrue(GrugOwnedScreens.scrollList(screen, list, -1.0));
        assertEquals(10.0, list.scroll());
    }

    @Test
    void theWheelScrollsOnlyTheUsableListUnderThePoint() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] lists = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    screen.declareButton("before", "x", 0, 0, 10, 10);
                    lists[0] = screen.declareList("one", 0, 0, 100, 20, 10).widget;
                    lists[1] = screen.declareList("two", 0, 0, 100, 20, 10).widget;
                    lists[0].applyRows(10);
                    lists[1].applyRows(10);
                };
        init(screen, 320, 240);

        GrugWidget list = GrugOwnedScreens.listAt(screen, 5, 5);
        assertTrue(GrugOwnedScreens.scrollList(screen, list, -1.0));
        assertEquals(10.0, list.scroll());
        GrugOwnedScreens.gameRemoved(screen);
        assertFalse(GrugOwnedScreens.scrollList(screen, list, -1.0));
    }

    // --- The list's rows ----------------------------------------------------------------------

    @Test
    void theFrameAsksOnlyTheRowsTheViewportShows() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(5);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    GrugListRowResponse response =
                            (GrugListRowResponse)
                                    GrugEntities.entityData.get(call.argumentId).object;
                    HostFunctions.ListRowResponse_set_text(
                            call.argumentId, "row " + response.index());
                };
        GrugOwnedScreens.prepareFrame(screen);

        assertEquals(3, recorder.asked.size(), "rows 0, 1 and 2 fit in 30 pixels");
        assertEquals(3, list[0].frameRows().size());
        for (int index = 0; index < 3; index++) {
            assertEquals(index, list[0].frameRows().get(index).index());
            assertEquals("row " + index, list[0].frameRows().get(index).text());
        }
    }

    @Test
    void aRowAnsweredBeforeTheListShrankIsNotDrawn() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                    // The last visible row's own export shrinks the list, so the answer for the row
                    // it just gave is for an index the list no longer has when the frame is drawn.
                    if (list[0].rows() == 3) list[0].applyRows(2);
                };
        GrugOwnedScreens.prepareFrame(screen);

        assertEquals(2, list[0].frameRows().size());
        assertEquals(0, list[0].frameRows().get(0).index());
        assertEquals(1, list[0].frameRows().get(1).index());
        // A row answered before the list shrank stays in the frame's answers, and the frame drops
        // it rather than drawing a row the mod says is gone.
        list[0].addFrameRow(7, "gone", 0);
        assertEquals(2, list[0].frameRows().size(), "a row the list no longer has is not drawn");
    }

    @Test
    void aRowThatClosesAndReopensTheScreenEndsThePass() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        recorder.onListRow =
                () -> {
                    recorder.onListRow = null;
                    assertNull(GrugOwnedScreens.close(loader.adapter(), screen));
                    assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
                };
        GrugOwnedScreens.prepareFrame(screen);

        int rows = 0;
        for (Asked call : recorder.asked) {
            if (call.argumentId != 0) rows++;
        }
        assertEquals(1, rows, "the rows after a reopen would answer for dropped widgets");
        assertEquals(0, recorder.count(script.screenClosedFnId), "swap screens silently");
        assertSame(screen, GrugOwnedScreens.openScreen());
    }

    @Test
    void aRowResponseAnswersItsIndexAndWidget() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(2);
                };
        init(screen, 320, 240);
        long[] seen = new long[2];
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    seen[0] = (long) HostFunctions.ListRowResponse_index(call.argumentId);
                    seen[1] = HostFunctions.ListRowResponse_widget(call.argumentId);
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                    HostFunctions.ListRowResponse_set_text_colour(
                            call.argumentId,
                            GrugEntities.addEntity(GrugEntityType.Color, new Color(255, 0, 0)));
                };
        GrugOwnedScreens.prepareFrame(screen);
        assertEquals(1, seen[0]);
        assertSame(list[0], GrugEntities.entityData.get(seen[1]).object);
        assertEquals(0xFF0000, list[0].frameRows().get(1).rgb());
    }

    @Test
    void aRowThatAsksForNoColourDrawsItsColouredDefault() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                };
        GrugOwnedScreens.prepareFrame(screen);
        assertEquals(-1, list[0].frameRows().get(0).rgb());
    }

    @Test
    void anUnansweredRowIsAnErr() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        GrugTestState.testRunActive = true;
        GrugOwnedScreens.prepareFrame(screen);
        String reported = GrugListRowResponse.lastDefect();
        assertNotNull(reported);
        assertTrue(reported.contains("returned without answering"));
        assertTrue(list[0].frameRows().isEmpty());
        assertNull(
                GrugErrors.takeHostFunctionException(),
                "the frame pass has no call of the test's own to fail");
    }

    @Test
    void aRowThatClosesTheScreenStopsTheFramesOtherRows() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(2);
                };
        init(screen, 320, 240);
        List<Integer> asked = new ArrayList<>();
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    GrugListRowResponse response =
                            (GrugListRowResponse)
                                    GrugEntities.entityData.get(call.argumentId).object;
                    asked.add(response.index());
                    if (response.index() == 0) HostFunctions.Screen_close(screen.entityId());
                };
        GrugOwnedScreens.prepareFrame(screen);

        assertEquals(1, asked.size(), "the frame stops at the row that closed the screen");
        assertEquals(0, asked.get(0));
        assertNull(GrugOwnedScreens.openScreen());
    }

    @Test
    void aRowThatClosesTheScreenItWasAskedForLeavesTheRestoredScreenNoRowDefect() {
        GrugOwnedScreen below = openScreen();
        recorder.onInit =
                () -> {
                    GrugWidget list = below.declareList("below", 0, 0, 100, 30, 10).widget;
                    list.applyRows(1);
                };
        init(below, 320, 240);
        GrugOwnedScreen above = createScreen();
        assertNull(GrugOwnedScreens.openOver(loader.adapter(), above));
        recorder.onInit =
                () -> {
                    GrugWidget list = above.declareList("above", 0, 0, 100, 30, 10).widget;
                    list.applyRows(1);
                };
        init(above, 320, 240);

        recorder.onListRow = () -> HostFunctions.Screen_close(above.entityId());
        GrugOwnedScreens.prepareFrame(above);

        // The row belonged to the open time the close ended, so the screen that came back must not
        // read its unanswered export as its own defect, which is what list_row_error answers
        // (#1973). The close itself is unchanged: the screen below keeps its widgets and is shown
        // again, and a mod's close asks screen_closed for nothing (mod_api.json's screen_closed,
        // and closingTheTopPutsTheScreenBelowBackWithItsWidgetsKept).
        assertEquals("", GrugListRowResponse.lastDefect());
        assertFalse(above.open());
        assertTrue(below.open());
        assertSame(below, GrugOwnedScreens.openScreen());
        assertNotNull(below.widget("below"), "the screen below keeps its widgets");
        assertSame(below, loader.shown.get(loader.shown.size() - 1));
        assertEquals(0, recorder.count(script.screenClosedFnId));
    }

    @Test
    void aRowThatReopensItsScreenLeavesTheNewOpenTimeNoRowDefect() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        long generation = screen.generation();

        recorder.onListRow = () -> HostFunctions.Screen_open(screen.entityId());
        GrugOwnedScreens.prepareFrame(screen);

        // Opening the screen again ends the open time that asked the row, so its unanswered export
        // belongs to that open time and not to the new one, which a test reads before the new
        // screen asks a row of its own (#1966).
        assertTrue(screen.open());
        assertTrue(screen.generation() > generation, "reopening began a new open time");
        assertEquals("", GrugListRowResponse.lastDefect());
        assertEquals(0, GrugListRowResponse.askedRows(), "the new open time has asked no row");
    }

    @Test
    void aHiddenListAsksForNoRows() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(3);
                    list[0].setVisible(false);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        GrugOwnedScreens.prepareFrame(screen);
        assertTrue(recorder.asked.isEmpty());
    }

    @Test
    void aFrameThatAsksNoRowKeepsTheDefectTheLastFrameThatDidReported() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        GrugTestState.testRunActive = true;
        GrugOwnedScreens.prepareFrame(screen);
        String reported = GrugListRowResponse.lastDefect();
        assertFalse(reported.isEmpty(), "the unanswered row is a defect");

        list[0].setVisible(false);
        GrugOwnedScreens.prepareFrame(screen);
        assertEquals(
                reported,
                GrugListRowResponse.lastDefect(),
                "a frame that asks for no row keeps the answer of the last frame that did");
    }

    @Test
    void aNewOpenTimeForgetsTheRowDefectThePreviousOneReported() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        GrugTestState.testRunActive = true;
        GrugOwnedScreens.prepareFrame(screen);
        assertFalse(GrugListRowResponse.lastDefect().isEmpty(), "the unanswered row is a defect");

        // A screen has one open time at a time, so reopening it starts a new one. The defect
        // belonged to the rows the last one asked, and a test that watches this open time must not
        // read the previous one's.
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        assertEquals(
                "", GrugListRowResponse.lastDefect(), "a new open time starts with no row defect");
    }

    @Test
    void aResizeDropsTheWidgetsTheNewInitDidNotDeclare() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () -> {
                    screen.declareButton("wide", "x", 0, 0, 10, 10);
                    screen.declareButton("narrow", "y", 0, 0, 10, 10);
                };
        init(screen, 320, 240);
        assertNotNull(screen.widget("narrow"));

        recorder.onInit = () -> screen.declareButton("wide", "x", 0, 0, 10, 10);
        init(screen, 200, 240);

        assertNotNull(screen.widget("wide"));
        assertNull(screen.widget("narrow"), "the narrower layout declared it no longer");
        assertEquals(1, screen.widgets().size());
    }

    @Test
    void aLaterInitOrdersTheFrameAndTheWheelByItsOwnDeclarations() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] widgets = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    widgets[0] = screen.declareList("a", 0, 0, 100, 20, 10).widget;
                    widgets[1] = screen.declareList("b", 0, 0, 100, 20, 10).widget;
                    widgets[0].applyRows(10);
                };
        init(screen, 320, 240);
        assertEquals(List.of(widgets[0], widgets[1]), screen.widgets());
        assertSame(widgets[1], GrugOwnedScreens.listAt(screen, 5, 5));

        // The second init declares the same two names the other way round, so the latest order is
        // the order the frame draws and the wheel searches.
        recorder.onInit =
                () -> {
                    screen.declareList("b", 0, 0, 100, 20, 10);
                    screen.declareList("a", 0, 0, 100, 20, 10);
                };
        init(screen, 320, 240);

        assertEquals(List.of(widgets[1], widgets[0]), screen.widgets());
        assertSame(widgets[1], screen.widget("b"), "the widget object is kept");
        assertSame(widgets[0], screen.widget("a"), "the widget object is kept");
        assertSame(widgets[0], GrugOwnedScreens.listAt(screen, 5, 5));
        assertEquals(10, widgets[0].rows(), "the reorder keeps the widget's state");
    }

    @Test
    void anUnansweredInitKeepsTheOrderTheLastOneDeclared() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] widgets = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    widgets[0] = screen.declareList("a", 0, 0, 100, 20, 10).widget;
                    widgets[1] = screen.declareList("b", 0, 0, 100, 20, 10).widget;
                };
        init(screen, 320, 240);
        assertEquals(List.of(widgets[0], widgets[1]), screen.widgets());

        script.screenInitFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
        init(screen, 320, 240);

        assertEquals(List.of(widgets[0], widgets[1]), screen.widgets());
        assertSame(widgets[1], GrugOwnedScreens.listAt(screen, 5, 5));
    }

    @Test
    void aFrameOnAScreenThatIsNotOpenAsksNothing() {
        GrugOwnedScreen screen = createScreen();
        recorder.asked.clear();
        GrugOwnedScreens.initScreen(screen, 320, 240);
        GrugOwnedScreens.prepareFrame(screen);
        assertTrue(recorder.asked.isEmpty());
        assertEquals(
                GrugOverlayGeometry.EMPTY, GrugOwnedScreens.renderScreen(screen, 0, 1, 1, 0, 0));
        assertFalse(GrugOwnedScreens.clickScreen(screen, 1, 1, 0, 0, 0, false));
        assertFalse(GrugOwnedScreens.keyScreen(screen, 1, 0, false, false, false));
        assertFalse(GrugOwnedScreens.scrollScreen(screen, 1, 1, 0, 0, 1));
    }

    @Test
    void anOpenScreensFrameReachesItsOwnExports() {
        GrugOverlayScripts.Script noEntity = newScript(0);
        GrugOwnedScreens.beginScriptCreation(noEntity);
        GrugOwnedScreen screen = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        recorder.asked.clear();
        // The script has no entity handle yet, so its pass reaches no export and answers the
        // empty result rather than failing.
        // A host whose open time has ended asks nothing: a widget's draw reopened the screen.
        long generation = screen.generation();
        assertEquals(
                GrugOverlayGeometry.EMPTY,
                GrugOwnedScreens.renderScreen(screen, generation - 1, 1, 1, 0, 0));
        GrugOverlayGeometry drawn = GrugOwnedScreens.renderScreen(screen, generation, 1, 1, 0, 0);
        assertTrue(drawn.items().isEmpty());
        assertFalse(GrugOwnedScreens.clickScreen(screen, 1, 1, 0, 0, 0, false));
        assertFalse(GrugOwnedScreens.keyScreen(screen, 1, 0, false, false, false));
        assertFalse(GrugOwnedScreens.scrollScreen(screen, 1, 1, 0, 0, 1));
        assertTrue(recorder.asked.isEmpty(), "the recorder is not how a pass calls an export");
    }

    @Test
    void aPlayerActionOnAScriptWithNoEntityIsNotAsked() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] button = new GrugWidget[1];
        recorder.onInit = () -> button[0] = declareButton(screen, "button");
        init(screen, 320, 240);
        recorder.asked.clear();
        // The guard is the window a script is in while its member scope runs, before its entity
        // is made: no widget can be declared then, so the test puts the script back in it.
        script.entityHandle = 0;
        GrugOwnedScreens.buttonPressed(screen, button[0]);
        assertTrue(recorder.asked.isEmpty(), "no export is asked on an entity that was not made");
    }

    @Test
    void aScriptWithoutTheExportsAsksNothing() {
        String[] exports = {
            "screen_init",
            "screen_render",
            "screen_click",
            "screen_key",
            "screen_scroll",
            "screen_widget_changed",
            "screen_list_row",
            "screen_closed"
        };
        GrugOverlayScripts.Script bare = newScript(66, exports);
        GrugOwnedScreens.beginScriptCreation(bare);
        GrugOwnedScreen screen = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        recorder.asked.clear();
        init(screen, 100, 100);
        GrugOwnedScreens.prepareFrame(screen);
        GrugOwnedScreens.gameRemoved(screen);
        assertTrue(recorder.asked.isEmpty());
    }

    @Test
    void aListRowScriptWithoutItsExportAsksNoRow() {
        GrugOverlayScripts.Script script = newScript(77, "screen_list_row");
        GrugOwnedScreens.beginScriptCreation(script);
        GrugOwnedScreen screen = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        recorder.onInit =
                () -> {
                    GrugWidget list = declareList(screen, "list");
                    list.applyRows(3);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        GrugOwnedScreens.prepareFrame(screen);
        assertTrue(recorder.asked.isEmpty(), "an export the script lacks is not asked");
    }

    @Test
    void aRowCallbackThatHidesItsListStopsThePass() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = declareList(screen, "list");
                    list[0].applyRows(5);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        // The frame must not ask a list for rows its own row export just hid, because a mod that
        // reads its data by the row can fail during rendering (#1912).
        recorder.onListRow = () -> list[0].setVisible(false);
        GrugOwnedScreens.prepareFrame(screen);
        assertEquals(
                1,
                recorder.count(script.screenListRowFnId),
                "the row that hid the list is the last one the frame asks");
    }

    /** Records the index of every row this frame asks, and answers its text. */
    private List<Integer> recordAskedRows() {
        List<Integer> asked = new ArrayList<>();
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    GrugListRowResponse response =
                            (GrugListRowResponse)
                                    GrugEntities.entityData.get(call.argumentId).object;
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                    asked.add(response.index());
                };
        return asked;
    }

    /**
     * Every row the viewport shows when the list asks for all of them, which is what `main` does.
     */
    private static List<Integer> everyVisibleRow(
            double scroll, int rows, double rowHeight, double height) {
        List<Integer> visible = new ArrayList<>();
        int last = GrugListMath.lastVisible(scroll, rows, rowHeight, height);
        for (int index = GrugListMath.firstVisible(scroll, rows, rowHeight);
                index <= last;
                index++) {
            visible.add(index);
        }
        return visible;
    }

    /** The pixel lines a set of answered rows paints, one entry per line of the list's height. */
    private static boolean[] paintedLines(
            List<Integer> rows, double scroll, double rowHeight, int lines) {
        boolean[] painted = new boolean[lines];
        int rowPixels = GrugListMath.paintedRowHeight(rowHeight);
        for (int row : rows) {
            int top = GrugListMath.paintedRowTop(row, scroll, rowHeight);
            for (int line = Math.max(0, top); line < Math.min(lines, top + rowPixels); line++) {
                painted[line] = true;
            }
        }
        return painted;
    }

    @Test
    void aRowThatShrinksTheListStillAsksEveryRowThatFits() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 100, 10).widget;
                    list[0].applyRows(5);
                };
        init(screen, 320, 240);
        List<Integer> asked = new ArrayList<>();
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    GrugListRowResponse response =
                            (GrugListRowResponse)
                                    GrugEntities.entityData.get(call.argumentId).object;
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                    asked.add(response.index());
                    if (response.index() == 0) list[0].applyRows(3);
                };
        GrugOwnedScreens.prepareFrame(screen);

        // The frame re-reads the count after every answer, so the rows the shorter list still has
        // are asked, and only the rows it dropped are skipped (#1871).
        assertEquals(List.of(0, 1, 2), asked);
        assertEquals(3, list[0].frameRows().size());
    }

    @Test
    void aRowThatGrowsTheListAsksTheRowsThatNowFit() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 100, 10).widget;
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);
        List<Integer> asked = new ArrayList<>();
        recorder.onListRow =
                () -> {
                    Asked call = recorder.asked.get(recorder.asked.size() - 1);
                    GrugListRowResponse response =
                            (GrugListRowResponse)
                                    GrugEntities.entityData.get(call.argumentId).object;
                    HostFunctions.ListRowResponse_set_text(call.argumentId, "x");
                    asked.add(response.index());
                    if (response.index() == 0) list[0].applyRows(6);
                };
        GrugOwnedScreens.prepareFrame(screen);

        assertEquals(List.of(0, 1, 2, 3, 4, 5), asked);
    }

    @Test
    void aSubPixelRowHeightPaintsEveryLineTheFullListPaints() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 0.5).widget;
                    list[0].applyRows(100);
                };
        init(screen, 320, 240);
        List<Integer> asked = recordAskedRows();
        GrugOwnedScreens.prepareFrame(screen);

        // `main` asks all 60 rows that touch the 30 pixel viewport. The bound asks only the 30 rows
        // the pixels show, one per line, and paints exactly the same lines.
        boolean[] full = paintedLines(everyVisibleRow(0.0, 100, 0.5, 30.0), 0.0, 0.5, 30);
        boolean[] painted = paintedLines(asked, 0.0, 0.5, 30);
        assertTrue(
                Arrays.equals(full, painted), "the bound paints every line the full pass paints");
        for (int line = 0; line < 30; line++) {
            assertTrue(painted[line], "line " + line + " is painted");
        }
        assertTrue(asked.size() <= 31, "a 30 pixel list asks about its height in rows");
        assertEquals(asked.size(), list[0].frameRows().size());
        for (int index : asked) {
            int top = GrugListMath.paintedRowTop(index, 0.0, 0.5);
            // The row on the bottom edge has its band outside the viewport but still draws its
            // text above the edge, so only the rows with a line inside the viewport can be clicked.
            if (top >= 30) continue;
            assertEquals(
                    index,
                    GrugListMath.rowAtPainted(top + 0.5, 30.0, 0.0, 100, 0.5),
                    "a click on the row's first line selects the row the frame asked");
        }
        for (int line = 0; line < 30; line++) {
            assertTrue(
                    asked.contains(GrugListMath.rowAtPainted(line + 0.5, 30.0, 0.0, 100, 0.5)),
                    "line " + line + " selects a row the frame asked");
        }
    }

    @Test
    void aFractionalScrollSubPixelRowHeightPaintsEveryLineTheFullListPaints() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 0.5).widget;
                    list[0].applyRows(100);
                    list[0].scroll = 0.3;
                };
        init(screen, 320, 240);
        List<Integer> asked = recordAskedRows();
        GrugOwnedScreens.prepareFrame(screen);

        boolean[] full = paintedLines(everyVisibleRow(0.3, 100, 0.5, 30.0), 0.3, 0.5, 30);
        boolean[] painted = paintedLines(asked, 0.3, 0.5, 30);
        assertTrue(
                Arrays.equals(full, painted), "the bound paints every line the full pass paints");
        for (int line = 0; line < 30; line++) {
            assertTrue(painted[line], "line " + line + " is painted");
        }
        assertEquals(1, asked.get(0), "the later of the two rows on line 0 is asked");
        for (int line = 0; line < 30; line++) {
            assertTrue(
                    asked.contains(GrugListMath.rowAtPainted(line + 0.5, 30.0, 0.3, 100, 0.5)),
                    "line " + line + " selects a row the frame asked");
        }
    }

    @Test
    void aTinyRowHeightAsksOnlyTheRowItsSingleLinePaints() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 1e-9).widget;
                    list[0].applyRows(10_000);
                };
        init(screen, 320, 240);
        List<Integer> asked = recordAskedRows();
        GrugOwnedScreens.prepareFrame(screen);

        // Every one of the 10,000 rows paints the same single line, so the last one is the row the
        // line shows, and it is the only row the frame asks.
        assertEquals(List.of(9_999), asked);
        assertEquals(1, list[0].frameRows().size());
        assertTrue(
                Arrays.equals(
                        paintedLines(everyVisibleRow(0.0, 10_000, 1e-9, 30.0), 0.0, 1e-9, 30),
                        paintedLines(asked, 0.0, 1e-9, 30)),
                "the one asked row paints the line the full pass paints");
        assertEquals(9_999, GrugListMath.rowAtPainted(0.5, 30.0, 0.0, 10_000, 1e-9));
    }

    @Test
    void aVeryLongListAsksOnlyItsVisibleRows() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(430_000_000);
                };
        init(screen, 320, 240);
        List<Integer> asked = recordAskedRows();
        GrugOwnedScreens.prepareFrame(screen);

        // Index times this row height passes 2^31 long before the list ends. The frame must ask
        // the three rows the 30 pixel viewport shows, not an index wrapped by that overflow.
        assertEquals(List.of(0, 1, 2), asked);
        assertEquals(3, list[0].frameRows().size());
    }

    @Test
    void aListThatPaintsNothingAsksNoRow() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[3];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("empty", 0, 0, 100, 30, 10).widget;
                    list[0].applyRows(0);
                    list[1] = screen.declareList("flat", 0, 40, 100, 0, 10).widget;
                    list[1].applyRows(5);
                    list[2] = screen.declareList("thin", 0, 80, 100, 30, 10).widget;
                    list[2].applyRows(5);
                    list[2].rowHeight = 0.0;
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        GrugOwnedScreens.prepareFrame(screen);

        assertEquals(0, recorder.count(script.screenListRowFnId), "no list paints a row");
    }

    @Test
    void aScriptWithoutTheRowExportKeepsTheDefectTheLastFrameThatDidReported() {
        GrugOverlayScripts.Script bare = newScript(78, "screen_list_row");
        GrugOwnedScreens.beginScriptCreation(bare);
        GrugOwnedScreen screen = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();
        assertNull(GrugOwnedScreens.open(loader.adapter(), screen));
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = declareList(screen, "list");
                    list[0].applyRows(3);
                };
        init(screen, 320, 240);
        // A previous frame's row broke a rule, and this screen's script has no row export, so
        // this frame runs no row callback and must not forget what the last one that did reported
        // (#1912, TestTickContext.list_row_error).
        assertFalse(new GrugListRowResponse(0, list[0]).finish());
        String defect = GrugListRowResponse.lastDefect();
        assertTrue(defect.contains("returned without answering"));
        recorder.asked.clear();
        GrugOwnedScreens.prepareFrame(screen);
        assertTrue(recorder.asked.isEmpty(), "the script has no row export to ask");
        assertEquals(defect, GrugListRowResponse.lastDefect(), "the frame asked no row");
        GrugListRowResponse.clearLastDefect();
    }

    // --- The model's own decisions, which no game run observes --------------------------------

    @Test
    void aScreenWithoutALoaderIsRefused() {
        GrugOwnedScreens.Created created = GrugOwnedScreens.newScreen(null);
        assertNull(created.screen);
        assertTrue(created.problem.contains("no mod-owned screens"));

        GrugOwnedScreen screen = createScreen();
        assertNotNull(GrugOwnedScreens.open(null, screen));
        assertNull(GrugOwnedScreens.openScreen());
    }

    @Test
    void onlyTheInitsOwnScreenCountsAsInitializing() {
        GrugOwnedScreen screen = openScreen();
        GrugOwnedScreen other = createScreen();
        assertFalse(GrugOwnedScreens.isInitializing(screen));

        boolean[] seen = new boolean[2];
        recorder.onInit =
                () -> {
                    seen[0] = GrugOwnedScreens.isInitializing(screen);
                    seen[1] = GrugOwnedScreens.isInitializing(other);
                };
        GrugOwnedScreens.initScreen(screen, 100, 100);
        assertTrue(seen[0]);
        assertFalse(seen[1]);
    }

    @Test
    void anExportIsAskedOnlyWithAnEntityAndTheFunction() {
        assertTrue(GrugOwnedScreens.canAsk(script, script.screenInitFnId));
        assertFalse(GrugOwnedScreens.canAsk(newScript(0), script.screenInitFnId));
        assertFalse(GrugOwnedScreens.canAsk(script, Grug.INVALID_GRUG_EXPORT_FN_ID));
    }

    @Test
    void aPointIsInsideOnlyAHalfOpenDrawnRectangle() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] button = new GrugWidget[2];
        recorder.onInit =
                () -> {
                    button[0] = declareButton(screen, "button");
                    GrugOwnedScreen.Declared fractional =
                            screen.declareButton("fractional", "label", 1.25, 2.25, 30, 10);
                    assertNull(fractional.problem);
                    button[1] = fractional.widget;
                };
        init(screen, 320, 240);

        assertTrue(button[0].drawnContains(1.0, 2.0), "the top left corner is inside");
        assertTrue(button[0].drawnContains(30.9, 11.9));
        assertFalse(button[0].drawnContains(31.0, 2.0), "the right edge is outside");
        assertFalse(button[0].drawnContains(1.0, 12.0), "the bottom edge is outside");
        assertFalse(button[0].drawnContains(0.9, 2.0));
        assertFalse(button[0].drawnContains(1.0, 1.9));
        // The frame draws a fractional position from the whole pixel it rounds to, so the press
        // has to land on that pixel rather than on the raw declaration (#1908).
        assertTrue(button[1].drawnContains(1.0, 2.0), "the first pixel the frame draws is inside");
        assertFalse(button[1].drawnContains(0.9, 2.0), "the pixel before the drawn one is outside");
        assertFalse(button[1].drawnContains(1.0, 1.9));
    }

    @Test
    void everyPlayerCallOnAnUnusableWidgetIsIgnored() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] widgets = new GrugWidget[4];
        recorder.onInit =
                () -> {
                    widgets[0] = screen.declareCheckbox("box", "x", false, 0, 0, 1, 1).widget;
                    widgets[1] = screen.declareSlider("slider", "x", 0, 10, 0, 0, 0, 10, 10).widget;
                    widgets[2] = screen.declareList("list", 0, 0, 10, 10, 10).widget;
                    widgets[3] = screen.declareTextField("field", "a", 0, 0, 10, 10).widget;
                    widgets[2].applyRows(3);
                };
        init(screen, 320, 240);

        for (GrugWidget widget : widgets) widget.setActive(false);
        GrugOwnedScreens.checkboxChanged(screen, widgets[0], true);
        GrugOwnedScreens.sliderMoved(screen, widgets[1], 1.0);
        GrugOwnedScreens.listRowClicked(screen, widgets[2], 1);
        GrugOwnedScreens.listRowChanged(screen, widgets[2], 1);
        GrugOwnedScreens.textEdited(screen, widgets[3], "b");
        assertFalse(GrugOwnedScreens.scrollList(screen, widgets[2], -1.0));

        assertFalse(widgets[0].checked());
        assertEquals(0.0, widgets[1].value());
        assertEquals(-1, widgets[2].selected());
        assertEquals("a", widgets[3].text());
        assertEquals(0, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aRowNumberOutsideTheListChangesNothing() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 10, 10, 10).widget;
                    list[0].applyRows(2);
                };
        init(screen, 320, 240);

        GrugOwnedScreens.listRowClicked(screen, list[0], -1);
        GrugOwnedScreens.listRowClicked(screen, list[0], 2);
        GrugOwnedScreens.listRowChanged(screen, list[0], -1);
        GrugOwnedScreens.listRowChanged(screen, list[0], 2);
        assertFalse(list[0].select(-1));
        assertFalse(list[0].select(2));
        assertEquals(-1, list[0].selected());
        assertEquals(0, recorder.count(script.screenWidgetChangedFnId));
    }

    @Test
    void aListAtItsEndDoesNotScroll() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] list = new GrugWidget[1];
        recorder.onInit =
                () -> {
                    list[0] = screen.declareList("list", 0, 0, 10, 50, 10).widget;
                    list[0].applyRows(1);
                };
        init(screen, 320, 240);
        assertFalse(GrugOwnedScreens.scrollList(screen, list[0], -1.0));
        assertFalse(GrugOwnedScreens.scrollList(screen, list[0], 1.0));
        assertEquals(0.0, list[0].scroll());
    }

    @Test
    void aModelThatWritesNoTextClearsTheField() {
        GrugOwnedScreen screen = openScreen();
        GrugWidget[] field = new GrugWidget[1];
        recorder.onInit =
                () -> field[0] = screen.declareTextField("field", "a", 0, 0, 10, 10).widget;
        init(screen, 320, 240);
        long revision = field[0].textRevision();
        field[0].setText(null);
        assertEquals("", field[0].text());
        assertEquals(revision + 1, field[0].textRevision());
        field[0].setText(null);
        assertEquals(revision + 1, field[0].textRevision(), "the same text leaves the revision");
    }

    @Test
    void theFrameSkipsAListWithNoRows() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () -> {
                    screen.declareButton("button", "x", 0, 0, 10, 10);
                    screen.declareList("empty", 0, 0, 100, 30, 10);
                };
        init(screen, 320, 240);
        recorder.asked.clear();
        GrugOwnedScreens.prepareFrame(screen);
        assertTrue(recorder.asked.isEmpty(), "no row is asked for an empty list");
    }

    @Test
    void everyKindRefusesASecondDeclarationOfTheNameInOneInit() {
        GrugOwnedScreen screen = openScreen();
        recorder.onInit =
                () -> {
                    declareButton(screen, "x");
                    assertNotNull(screen.declareCheckbox("x", "x", false, 0, 0, 1, 1).problem);
                    assertNotNull(screen.declareList("x", 0, 0, 1, 1, 10).problem);
                    assertNotNull(screen.declareSlider("x", "x", 0, 10, 0, 0, 0, 1, 1).problem);
                    assertNotNull(screen.declareTextField("x", "x", 0, 0, 1, 1).problem);
                };
        init(screen, 320, 240);
    }

    @Test
    void droppingAScriptHidesNothingOnALoaderThatCannotShowAScreen() {
        GrugOwnedScreen open = openScreen();
        loader.supported = false;
        GrugOwnedScreens.scriptDropped(script);
        assertFalse(open.open());
        assertTrue(loader.hidden.isEmpty(), "there is no host to hide when the loader has none");
    }

    @Test
    void droppingAScriptWithNoLoaderAtAllStillEndsItsOpenScreen() throws Exception {
        GrugOwnedScreen open = openScreen();
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, null);
        GrugOwnedScreens.scriptDropped(script);
        assertFalse(open.open());
        assertTrue(loader.hidden.isEmpty());
    }

    @Test
    void aFrameOfAnotherModsScreenIsNotTheRunningTestsFrame() {
        GrugOwnedScreen screen = openScreen();
        GrugOverlay.screenOpened();
        assertFalse(GrugOverlay.overlayDrawn());
        GrugTestState.currentTestMod = "another";
        GrugOwnedScreens.noteScreenFrame(screen);
        assertFalse(GrugOverlay.overlayDrawn(), "another mod's frame says nothing about this test");
        GrugTestState.currentTestMod = "cov";
        GrugOwnedScreens.noteScreenFrame(screen);
        assertTrue(GrugOverlay.overlayDrawn(), "the screen's own mod's frame is the one waited on");
    }

    @Test
    void stillOpenNamesOnlyTheOpenScreenAtItsOwnOpenTime() {
        GrugOwnedScreen screen = openScreen();
        long generation = screen.generation();
        assertTrue(GrugOwnedScreens.stillOpen(screen, generation));
        // A reopen bumps the generation, so the frame, press or wheel call that began before it
        // belongs to an open time that has ended (#1885).
        assertFalse(GrugOwnedScreens.stillOpen(screen, generation + 1));
        assertFalse(
                GrugOwnedScreens.stillOpen(createScreen(), generation),
                "another screen is not the one the host began its call for");
        assertNull(GrugOwnedScreens.close(loader.adapter(), screen));
        assertFalse(GrugOwnedScreens.stillOpen(screen, generation), "a closed screen is not open");
    }

    @Test
    void theOldestDroppedWidgetNamesAreForgottenOnceTooManyAreRemembered() {
        // The map remembers the last 256 dropped widgets, which is more handles than a script
        // keeps, so a handle saved for longer than that is reported as collected rather than as a
        // widget of a screen that closed.
        for (int i = 0; i < 257; i++) {
            GrugOwnedScreens.widgetDropped(9_000L + i, "widget-" + i);
        }
        assertNull(
                GrugOwnedScreens.droppedWidgetName(9_000L),
                "the oldest name is the one the limit forgets");
        assertEquals("widget-1", GrugOwnedScreens.droppedWidgetName(9_001L));
        assertEquals("widget-256", GrugOwnedScreens.droppedWidgetName(9_256L));
    }

    @Test
    void droppingAScriptLeavesTheScreensOfAnotherScript() {
        GrugOwnedScreen mine = openScreen();
        GrugOverlayScripts.Script other = newScript(88);
        GrugOwnedScreens.beginScriptCreation(other);
        GrugOwnedScreen theirs = GrugOwnedScreens.newScreen(loader.adapter()).screen;
        GrugOwnedScreens.endScriptCreation();

        GrugOwnedScreens.scriptDropped(script);
        assertNull(GrugEntities.entityData.get(mine.entityId()));
        assertSame(theirs, GrugEntities.entityData.get(theirs.entityId()).object);
    }
}
