package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Covers the methods the three world overlay passes reach through the context their export is
 * handed: what each answers inside its own pass, and that each is refused outside it.
 */
class HostFunctionsWorldOverlayContextTest {

    private Object savedAdapter;

    @BeforeEach
    void installAdapter() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        savedAdapter = field.get(null);
        field.set(
                null,
                Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.isDefault()) {
                                return InvocationHandler.invokeDefault(proxy, method, args);
                            }
                            // A refused call is reported to the loader's log, which a Java test
                            // has nowhere to put; every other question fails the test.
                            if (method.getName().equals("logError")) {
                                return null;
                            }
                            throw new AssertionError(
                                    "a world overlay context test does not ask "
                                            + method.getName()
                                            + " of the adapter");
                        }));
    }

    @AfterEach
    void restoreAdapter() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, savedAdapter);
    }

    @BeforeEach
    @AfterEach
    void clearState() {
        if (GrugWorldOverlay.isHud()) {
            GrugWorldOverlay.closeHud();
        } else if (GrugWorldOverlay.isWorld()) {
            GrugWorldOverlay.closeWorld();
        } else if (GrugWorldOverlay.isKey()) {
            GrugWorldOverlay.closeKey();
        }
        GrugEntities.entityData.clear();
        GrugReportedNumbers.clear();
        GrugTestState.currentTestMod = null;
        drain();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    /** Installs a stand-in loader that answers the client's own level, or null for none yet. */
    private void installAdapterThatAnswersTheClientLevel(Object level) {
        try {
            Field field = GrugCore.class.getDeclaredField("adapter");
            field.setAccessible(true);
            field.set(
                    null,
                    Proxy.newProxyInstance(
                            getClass().getClassLoader(),
                            new Class<?>[] {ModLoaderAdapter.class},
                            (proxy, method, args) -> {
                                if (method.isDefault()) {
                                    return InvocationHandler.invokeDefault(proxy, method, args);
                                }
                                switch (method.getName()) {
                                    case "clientLevel":
                                    case "getLevel":
                                        return level;
                                    case "getSide":
                                        return GrugSide.CLIENT;
                                    case "logError":
                                        return null;
                                    default:
                                        throw new AssertionError(
                                                "a level test does not ask "
                                                        + method.getName()
                                                        + " of the adapter");
                                }
                            }));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void aHudContextAnswersTheFramesSizeAndRecordsItsTexts() {
        long color = GrugEntities.addEntity(GrugEntityType.Color, new Color(255, 0, 0));
        GrugWorldOverlay.openHud(426, 240);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayHudContext, GrugWorldOverlay.context());

        assertEquals(426, HostFunctions.OverlayHudContext_screen_width(context));
        assertEquals(240, HostFunctions.OverlayHudContext_screen_height(context));
        HostFunctions.OverlayHudContext_add_text(context, "Hostile 41 / 70", 4, 5, color);

        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
        List<GrugWorldOverlay.Text> texts = GrugWorldOverlay.closeHud();
        assertEquals(1, texts.size());
        assertEquals("Hostile 41 / 70", texts.get(0).text());
        assertEquals(4, texts.get(0).x());
        assertEquals(5, texts.get(0).y());
        assertEquals(0xff0000, texts.get(0).rgb());
    }

    @Test
    void aHudContextAnswersTheFramesLevel() {
        Object level = new Object();
        installAdapterThatAnswersTheClientLevel(level);
        GrugWorldOverlay.openHud(426, 240);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayHudContext, GrugWorldOverlay.context());

        long levelId = HostFunctions.OverlayHudContext_get_level(context);

        assertTrue(levelId != 0, "A world in the frame is answered.");
        GrugObject held = GrugEntities.entityData.get(levelId);
        assertNotNull(held, "The answer is a host entity.");
        assertEquals(GrugEntityType.Level, held.type);
        assertTrue(held.object == level, "The answer is the client's own level.");
        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
    }

    @Test
    void aHudContextReportsThereIsNoLevelBeforeAWorldIsJoined() {
        installAdapterThatAnswersTheClientLevel(null);
        GrugWorldOverlay.openHud(426, 240);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayHudContext, GrugWorldOverlay.context());

        assertEquals(0L, HostFunctions.OverlayHudContext_get_level(context));

        assertEquals(
                List.of(
                        "OverlayHudContext.get_level: There is no level to test in on a client"
                                + " yet."),
                drain());
    }

    @Test
    void aWorldContextAnswersTheCameraAndRecordsItsLines() {
        long color = GrugEntities.addEntity(GrugEntityType.Color, new Color(0, 255, 0));
        GrugWorldOverlay.openWorld(0.25, 1.5, 64, -3, 1.5, 62, -3, "coverage");
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldContext, GrugWorldOverlay.context());

        assertEquals(0.25, HostFunctions.OverlayWorldContext_partial_tick(context));
        assertEquals(1.5, HostFunctions.OverlayWorldContext_camera_x(context));
        assertEquals(64, HostFunctions.OverlayWorldContext_camera_y(context));
        assertEquals(-3, HostFunctions.OverlayWorldContext_camera_z(context));
        assertEquals(1.5, HostFunctions.OverlayWorldContext_player_x(context));
        assertEquals(62, HostFunctions.OverlayWorldContext_player_y(context));
        assertEquals(-3, HostFunctions.OverlayWorldContext_player_z(context));
        assertTrue(GrugWorldOverlay.depthTest(), "A world pass starts depth-tested.");
        HostFunctions.OverlayWorldContext_set_depth_test(context, false);
        assertFalse(GrugWorldOverlay.depthTest());
        HostFunctions.OverlayWorldContext_draw_line(context, 0, 1, 2, 3, 4, 5, color);

        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
        List<GrugWorldOverlay.Line> lines = GrugWorldOverlay.closeWorld();
        assertEquals(1, lines.size());
        assertEquals(5, lines.get(0).z2());
        assertEquals(0x00ff00, lines.get(0).rgb());
    }

    @Test
    void aKeyContextAnswersTheKeyAndTheModifier() {
        GrugWorldOverlay.openKey('L', true);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldKeyContext, GrugWorldOverlay.context());

        assertEquals('L', HostFunctions.OverlayWorldKeyContext_key(context));
        assertTrue(HostFunctions.OverlayWorldKeyContext_ctrl(context));
        assertTrue(drain().isEmpty());
    }

    @Test
    void everyMethodIsRefusedOutsideItsOwnPass() {
        GrugWorldOverlay.openKey('L', false);
        long keyContext =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldKeyContext, GrugWorldOverlay.context());
        GrugWorldOverlay.closeKey();

        HostFunctions.OverlayHudContext_screen_width(keyContext);
        HostFunctions.OverlayHudContext_screen_height(keyContext);
        HostFunctions.OverlayHudContext_add_text(keyContext, "x", 0, 0, 0);
        HostFunctions.OverlayHudContext_get_level(keyContext);
        HostFunctions.OverlayWorldContext_partial_tick(keyContext);
        HostFunctions.OverlayWorldContext_camera_x(keyContext);
        HostFunctions.OverlayWorldContext_camera_y(keyContext);
        HostFunctions.OverlayWorldContext_camera_z(keyContext);
        HostFunctions.OverlayWorldContext_player_x(keyContext);
        HostFunctions.OverlayWorldContext_player_y(keyContext);
        HostFunctions.OverlayWorldContext_player_z(keyContext);
        HostFunctions.OverlayWorldContext_report_number(keyContext, "x", 1);
        HostFunctions.OverlayWorldContext_screen_closed_missed(keyContext);
        HostFunctions.OverlayWorldContext_set_depth_test(keyContext, false);
        HostFunctions.OverlayWorldContext_draw_line(keyContext, 0, 0, 0, 1, 1, 1, 0);
        HostFunctions.OverlayWorldContext_draw_triangle(keyContext, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0);
        HostFunctions.OverlayWorldContext_get_level(keyContext);
        HostFunctions.OverlayWorldKeyContext_key(keyContext);
        HostFunctions.OverlayWorldKeyContext_ctrl(keyContext);
        HostFunctions.OverlayHudContext_top_inset(keyContext);
        HostFunctions.OverlayWorldContext_get_config(keyContext);
        HostFunctions.OverlayWorldContext_get_spawn_squares(keyContext, 1);
        HostFunctions.OverlayWorldBindingContext_id(keyContext);
        HostFunctions.OverlayWorldBindingContext_get_config(keyContext);

        List<String> reports = drain();
        assertEquals(24, reports.size(), "Every method names its own refusal.");
        assertTrue(reports.get(0).contains("OverlayHudContext.screen_width"), reports.get(0));
        assertTrue(reports.get(3).contains("OverlayHudContext.get_level"), reports.get(3));
        assertTrue(reports.get(8).contains("OverlayWorldContext.player_x"), reports.get(8));
        assertTrue(reports.get(9).contains("OverlayWorldContext.player_y"), reports.get(9));
        assertTrue(reports.get(10).contains("OverlayWorldContext.player_z"), reports.get(10));
        assertTrue(reports.get(11).contains("OverlayWorldContext.report_number"), reports.get(11));
        assertTrue(
                reports.get(12).contains("OverlayWorldContext.screen_closed_missed"),
                reports.get(12));
        assertTrue(reports.get(13).contains("OverlayWorldContext.set_depth_test"), reports.get(13));
        assertTrue(reports.get(14).contains("OverlayWorldContext.draw_line"), reports.get(14));
        assertTrue(reports.get(15).contains("OverlayWorldContext.draw_triangle"), reports.get(15));
        assertTrue(reports.get(16).contains("OverlayWorldContext.get_level"), reports.get(16));
        assertTrue(reports.get(18).contains("OverlayWorldKeyContext.ctrl"), reports.get(18));
        assertTrue(reports.get(19).contains("OverlayHudContext.top_inset"), reports.get(19));
        assertTrue(reports.get(20).contains("OverlayWorldContext.get_config"), reports.get(20));
        assertTrue(
                reports.get(21).contains("OverlayWorldContext.get_spawn_squares"), reports.get(21));
        assertTrue(reports.get(22).contains("OverlayWorldBindingContext.id"), reports.get(22));
        assertTrue(
                reports.get(23).contains("OverlayWorldBindingContext.get_config"), reports.get(23));
        for (String report : reports) {
            assertTrue(report.contains("saved in a member variable"), report);
        }
    }

    @Test
    void aContextIsRefusedByAnotherKindsMethodEvenDuringItsOwnPass() {
        GrugWorldOverlay.openHud(10, 10);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayHudContext, GrugWorldOverlay.context());

        HostFunctions.OverlayWorldContext_camera_x(context);
        HostFunctions.OverlayWorldKeyContext_key(context);

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains("render_world"), reports.get(0));
        assertTrue(reports.get(1).contains("world_key"), reports.get(1));
        assertTrue(GrugWorldOverlay.isHud(), "The refused calls left the HUD pass open.");
    }

    @Test
    void aLineWithAnEndpointThatIsNotFiniteIsRefused() {
        assertNull(HostFunctions.worldLineProblem(0, 1, 2, 3, 4, 5));
        double[] bad = {Double.NaN, Double.POSITIVE_INFINITY};
        for (double value : bad) {
            assertNotNull(HostFunctions.worldLineProblem(value, 0, 0, 0, 0, 0));
            assertNotNull(HostFunctions.worldLineProblem(0, value, 0, 0, 0, 0));
            assertNotNull(HostFunctions.worldLineProblem(0, 0, value, 0, 0, 0));
            assertNotNull(HostFunctions.worldLineProblem(0, 0, 0, value, 0, 0));
            assertNotNull(HostFunctions.worldLineProblem(0, 0, 0, 0, value, 0));
            assertNotNull(HostFunctions.worldLineProblem(0, 0, 0, 0, 0, value));
        }
    }

    @Test
    void aWorldContextPublishesANumberForItsOwnModsTests() {
        GrugWorldOverlay.openWorld(0, 0, 64, 0, 0, 62, 0, "coverage");
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldContext, GrugWorldOverlay.context());
        GrugTestState.currentTestMod = "coverage";

        assertEquals(
                0.0,
                HostFunctions.TestTickContext_reported_number(GrugTestContexts.tick(), "passes"),
                "a name nothing reported reads as none");
        HostFunctions.OverlayWorldContext_report_number(context, "passes", 3);
        assertEquals(
                3.0,
                HostFunctions.TestTickContext_reported_number(GrugTestContexts.tick(), "passes"));
        HostFunctions.OverlayWorldContext_report_number(context, "passes", 4);
        assertEquals(
                4.0,
                HostFunctions.TestTickContext_reported_number(GrugTestContexts.tick(), "passes"),
                "a name keeps the last value reported under it");
        GrugTestState.currentTestMod = "other";
        assertEquals(
                0.0,
                HostFunctions.TestTickContext_reported_number(GrugTestContexts.tick(), "passes"),
                "one mod cannot read the number another published");
        GrugTestContexts.close();
        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
    }

    @Test
    void aReportedNumberNeedsANameAndAFiniteValue() {
        GrugWorldOverlay.openWorld(0, 0, 64, 0, 0, 62, 0, "coverage");
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldContext, GrugWorldOverlay.context());

        HostFunctions.OverlayWorldContext_report_number(context, "", 1);
        HostFunctions.OverlayWorldContext_report_number(context, "x", Double.NaN);
        HostFunctions.OverlayWorldContext_report_number(context, "x", Double.NEGATIVE_INFINITY);

        List<String> reports = drain();
        assertEquals(3, reports.size());
        assertTrue(reports.get(0).contains("The name has to be a name"), reports.get(0));
        assertTrue(reports.get(1).contains("has to be finite"), reports.get(1));
        assertTrue(reports.get(2).contains("has to be finite"), reports.get(2));
    }

    @Test
    void aReportedNumberNeedsAModAndATickContext() {
        GrugWorldOverlay.openWorld(0, 0, 64, 0, 0, 62, 0, null);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldContext, GrugWorldOverlay.context());
        HostFunctions.OverlayWorldContext_report_number(context, "x", 1);
        GrugTestContexts.close();

        assertEquals(0.0, HostFunctions.TestTickContext_reported_number(0, "x"));

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains("not one of a mod"), reports.get(0));
        assertTrue(reports.get(1).contains("TestTickContext.reported_number"), reports.get(1));
    }

    @Test
    void aWorldContextAnswersWhetherItsScriptMissedAClose() {
        GrugWorldOverlay.openWorld(0, 0, 64, 0, 0, 62, 0, "coverage", 55);
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.OverlayWorldContext, GrugWorldOverlay.context());

        assertEquals(55, GrugWorldOverlay.scriptHandle(), "the pass knows the script it asks");
        assertFalse(
                HostFunctions.OverlayWorldContext_screen_closed_missed(context),
                "nothing missed a close for this script");
        GrugWorldOverlay.closeWorld();
        assertEquals(0, GrugWorldOverlay.scriptHandle(), "a closed pass forgets its script");
        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
    }

    @Test
    void worldOverlaySupportIsTheAdaptersAnswer() {
        GrugWorldOverlay.noteSupported();
        assertTrue(HostFunctions.Test_world_overlay_supported(0));
    }

    @Test
    void theDrawnMarkIsReadThroughTheTestContext() {
        GrugWorldOverlay.clearDrawn();
        assertFalse(HostFunctions.TestTickContext_world_overlay_drawn(GrugTestContexts.tick()));
        GrugWorldOverlay.noteDrawn();
        assertTrue(HostFunctions.TestTickContext_world_overlay_drawn(GrugTestContexts.tick()));
        GrugWorldOverlay.clearDrawn();
    }
}
