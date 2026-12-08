package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugControlWire;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The bounds a GUI's add calls put on what they add (#1223). A client's reader refuses a layout
 * with more than {@link GrugGuiLayoutCodec#MAX_ENTRIES} records of one kind, or a text longer than
 * {@link GrugGuiLayoutCodec#MAX_TEXT} bytes, and a client that refuses a layout loses the
 * connection the server sent it over. So the call that would add one is the thing that fails,
 * rather than the packet that carries the layout. A progress bar's saved-number name is also a key
 * into the block entity's store, so it is bounded by {@link GrugControlWire#MAX_NAME}, the length
 * that store's own call accepts, and never reaches the layout's larger text bound.
 *
 * <p>The codec refuses an oversized text or count when it writes one too, so no caller can send it
 * however it built the layout; {@link net.grug.minecraft.gui.GrugGuiLayoutCodecTest} pins that
 * half.
 */
class HostFunctionsGuiTextTest {

    /** Whether a run was active before this test, put back afterwards. */
    private boolean savedRunActive;

    @BeforeEach
    void aRunIsActiveSoTheReportIsTheRunsOwn() {
        savedRunActive = GrugTestState.testRunActive;
        GrugTestState.testRunActive = true;
        GrugErrors.takeHostFunctionException();
    }

    @AfterEach
    void restoreTheRunAndWhatWasReported() {
        GrugTestState.testRunActive = savedRunActive;
        GrugErrors.takeHostFunctionException();
    }

    @Test
    void theLongestTextTheReaderAcceptsIsAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String longest = "a".repeat(GrugGuiLayoutCodec.MAX_TEXT);

        HostFunctions.GUI_add_text(liveGui(layout), longest, 1, 2, liveColor());

        assertEquals(1, layout.texts.size());
        assertEquals(longest, layout.texts.get(0).text());
        assertNull(GrugErrors.takeHostFunctionException(), "a label that fits is not refused");
    }

    @Test
    void aTextLongerThanTheReaderAcceptsIsReportedAndNotAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String tooLong = "a".repeat(GrugGuiLayoutCodec.MAX_TEXT + 1);

        HostFunctions.GUI_add_text(liveGui(layout), tooLong, 1, 2, liveColor());

        assertTrue(layout.texts.isEmpty(), "a text no client would read must not be added");
        assertEquals(
                "GUI.add_text: A GUI's text is at most "
                        + GrugGuiLayoutCodec.MAX_TEXT
                        + " bytes long, so this one of "
                        + (GrugGuiLayoutCodec.MAX_TEXT + 1)
                        + " bytes is not added.",
                GrugErrors.takeHostFunctionException());
    }

    private static long liveGui(GrugGuiBuilder layout) {
        return GrugEntities.addEntity(GrugEntityType.GUI, layout);
    }

    @Test
    void theLongestSavedNumberNameTheStoreAcceptsIsAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String longest = "a".repeat(GrugControlWire.MAX_NAME);

        HostFunctions.GUI_add_progress_bar(liveGui(layout), longest, 80, 24, 14, 14, 176, 0);

        assertEquals(1, layout.progressBars.size());
        assertEquals(longest, layout.progressBars.get(0).savedNumber());
        assertNull(GrugErrors.takeHostFunctionException(), "a name that fits is not refused");
    }

    @Test
    void aProgressBarNameLongerThanTheStoreAcceptsIsReportedAndNotAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String tooLong = "a".repeat(GrugControlWire.MAX_NAME + 1);

        HostFunctions.GUI_add_progress_bar(liveGui(layout), tooLong, 80, 24, 14, 14, 176, 0);

        assertTrue(layout.progressBars.isEmpty(), "a name no store would answer must not be added");
        assertEquals(
                "GUI.add_progress_bar: A GUI's saved number name is at most "
                        + GrugControlWire.MAX_NAME
                        + " bytes long, so this one of "
                        + (GrugControlWire.MAX_NAME + 1)
                        + " bytes is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void theMostProgressBarsTheReaderAcceptsAreAddedAndTheNextIsRefused() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        long gui = liveGui(layout);
        for (int i = 0; i < GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            HostFunctions.GUI_add_progress_bar(gui, "burn", i, i, 1, 1, 0, 0);
        }
        assertNull(GrugErrors.takeHostFunctionException(), "a layout that fits is not refused");

        HostFunctions.GUI_add_progress_bar(gui, "burn", 0, 0, 1, 1, 0, 0);

        assertEquals(GrugGuiLayoutCodec.MAX_ENTRIES, layout.progressBars.size());
        assertEquals(
                "GUI.add_progress_bar: A GUI holds at most "
                        + GrugGuiLayoutCodec.MAX_ENTRIES
                        + " progress bars, so this one is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void theMostSlotsTheReaderAcceptsAreAddedAndTheNextIsRefused() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        long gui = liveGui(layout);
        for (int i = 0; i < GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            HostFunctions.GUI_add_slot(gui, i, i, i);
        }
        assertNull(GrugErrors.takeHostFunctionException(), "a layout that fits is not refused");

        HostFunctions.GUI_add_slot(gui, 0, 0, 0);

        assertEquals(GrugGuiLayoutCodec.MAX_ENTRIES, layout.slots.size());
        assertEquals(
                "GUI.add_slot: A GUI holds at most "
                        + GrugGuiLayoutCodec.MAX_ENTRIES
                        + " slots, so this one is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void aLiquidGaugeWithNamesThatFitIsAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");

        HostFunctions.GUI_add_liquid_gauge(liveGui(layout), "fuel", "fuel_liquid", 104, 19, 58);

        assertEquals(1, layout.liquidGauges.size());
        assertEquals("fuel", layout.liquidGauges.get(0).savedNumber());
        assertEquals("fuel_liquid", layout.liquidGauges.get(0).savedLiquid());
        assertNull(GrugErrors.takeHostFunctionException(), "a gauge that fits is not refused");
    }

    @Test
    void aLiquidGaugeSavedNumberNameLongerThanTheStoreAcceptsIsReportedAndNotAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String tooLong = "a".repeat(GrugControlWire.MAX_NAME + 1);

        HostFunctions.GUI_add_liquid_gauge(liveGui(layout), tooLong, "fuel_liquid", 104, 19, 58);

        assertTrue(layout.liquidGauges.isEmpty(), "a name no store would answer must not be added");
        assertEquals(
                "GUI.add_liquid_gauge: A GUI's saved number name is at most "
                        + GrugControlWire.MAX_NAME
                        + " bytes long, so this one of "
                        + (GrugControlWire.MAX_NAME + 1)
                        + " bytes is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void aLiquidGaugeSavedLiquidNameLongerThanTheStoreAcceptsIsReportedAndNotAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        String tooLong = "a".repeat(GrugControlWire.MAX_NAME + 1);

        HostFunctions.GUI_add_liquid_gauge(liveGui(layout), "fuel", tooLong, 104, 19, 58);

        assertTrue(layout.liquidGauges.isEmpty(), "a name no store would answer must not be added");
        assertEquals(
                "GUI.add_liquid_gauge: A GUI's saved liquid name is at most "
                        + GrugControlWire.MAX_NAME
                        + " bytes long, so this one of "
                        + (GrugControlWire.MAX_NAME + 1)
                        + " bytes is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void theMostLiquidGaugesTheReaderAcceptsAreAddedAndTheNextIsRefused() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        long gui = liveGui(layout);
        for (int i = 0; i < GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            HostFunctions.GUI_add_liquid_gauge(gui, "fuel", "fuel_liquid", i, i, 58);
        }
        assertNull(GrugErrors.takeHostFunctionException(), "a layout that fits is not refused");

        HostFunctions.GUI_add_liquid_gauge(gui, "fuel", "fuel_liquid", 0, 0, 58);

        assertEquals(GrugGuiLayoutCodec.MAX_ENTRIES, layout.liquidGauges.size());
        assertEquals(
                "GUI.add_liquid_gauge: A GUI holds at most "
                        + GrugGuiLayoutCodec.MAX_ENTRIES
                        + " liquid gauges, so this one is not added.",
                GrugErrors.takeHostFunctionException());
    }

    @Test
    void anImageIsAdded() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");

        HostFunctions.GUI_add_image(liveGui(layout), 104, 19, 176, 0, 16, 60);

        assertEquals(1, layout.images.size());
        assertEquals(104, layout.images.get(0).x());
        assertNull(GrugErrors.takeHostFunctionException(), "an image that fits is not refused");
    }

    @Test
    void theMostImagesTheReaderAcceptsAreAddedAndTheNextIsRefused() {
        GrugGuiBuilder layout = new GrugGuiBuilder("textures/gui/test.png");
        long gui = liveGui(layout);
        for (int i = 0; i < GrugGuiLayoutCodec.MAX_ENTRIES; i++) {
            HostFunctions.GUI_add_image(gui, i, i, 0, 0, 1, 1);
        }
        assertNull(GrugErrors.takeHostFunctionException(), "a layout that fits is not refused");

        HostFunctions.GUI_add_image(gui, 0, 0, 0, 0, 1, 1);

        assertEquals(GrugGuiLayoutCodec.MAX_ENTRIES, layout.images.size());
        assertEquals(
                "GUI.add_image: A GUI holds at most "
                        + GrugGuiLayoutCodec.MAX_ENTRIES
                        + " images, so this one is not added.",
                GrugErrors.takeHostFunctionException());
    }

    private static long liveColor() {
        return GrugEntities.addEntity(GrugEntityType.Color, new Color(1, 2, 3));
    }
}
