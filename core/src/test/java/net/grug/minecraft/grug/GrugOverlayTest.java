package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;

/**
 * Covers the bookkeeping around one overlay pass: what a render records, what a click takes, and
 * the invariants that keep the two kinds of pass from mixing.
 */
class GrugOverlayTest {

    @BeforeEach
    @AfterEach
    void closeAnyPassLeftOpen() {
        if (GrugOverlay.isRender()) {
            GrugOverlay.closeRender();
        } else if (GrugOverlay.isClick()) {
            GrugOverlay.closeClick();
        }
    }

    @Test
    void aPressStartsUntakenAndOnlyAnOverlayTakeRecordsIt() {
        GrugOverlay.beginTestPress();
        assertFalse(GrugOverlay.testPressTaken(), "A press no overlay takes is not taken.");

        GrugOverlay.noteTestPressTaken();
        assertTrue(GrugOverlay.testPressTaken());

        GrugOverlay.beginTestPress();
        assertFalse(GrugOverlay.testPressTaken(), "The next press starts untaken again.");
    }

    @Test
    void aTakenPressTakesItsReleaseAndNoOther() {
        GrugOverlay.notePress(0, true);
        assertFalse(GrugOverlay.takeRelease(1), "Another button's release is the screen's.");
        assertTrue(GrugOverlay.takeRelease(0));
        assertFalse(GrugOverlay.takeRelease(0), "One press has one release.");

        GrugOverlay.notePress(1, true);
        GrugOverlay.notePress(1, false);
        assertFalse(GrugOverlay.takeRelease(1), "A later untaken press ends the record.");

        // A mouse movement has no button.
        GrugOverlay.notePress(-1, true);
        assertFalse(GrugOverlay.takeRelease(-1));
    }

    @Test
    void aRenderPassAnswersItsGeometryAndTheDrawsItRecorded() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        assertEquals(426, GrugOverlay.screenWidth());
        assertEquals(240, GrugOverlay.screenHeight());
        assertEquals(125, GrugOverlay.guiLeft());
        assertEquals(37, GrugOverlay.guiTop());
        assertEquals(176, GrugOverlay.guiWidth());
        assertEquals(166, GrugOverlay.guiHeight());
        assertEquals(300, GrugOverlay.mouseX());
        assertEquals(20, GrugOverlay.mouseY());
        assertTrue(GrugOverlay.isRender());
        assertFalse(GrugOverlay.isClick());

        Object item = new Object();
        assertTrue(GrugOverlay.recordItem(item, 1, 319, 1));
        assertTrue(GrugOverlay.recordBox(318, 0, 336, 18));
        assertTrue(GrugOverlay.recordFill(0, 0, 426, 240, 0xD0101010));

        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(1, geometry.fills().size());
        assertEquals(0, geometry.fills().get(0).x1());
        assertEquals(0, geometry.fills().get(0).y1());
        assertEquals(426, geometry.fills().get(0).x2());
        assertEquals(240, geometry.fills().get(0).y2());
        assertEquals(0xD0101010, geometry.fills().get(0).argb());
        assertEquals(1, geometry.items().size());
        assertEquals(item, geometry.items().get(0).item());
        assertEquals(1, geometry.items().get(0).count());
        assertEquals(319, geometry.items().get(0).x());
        assertEquals(1, geometry.items().get(0).y());
        assertEquals(1, geometry.boxes().size());
        assertEquals(318, geometry.boxes().get(0).x1());
        assertEquals(0, geometry.boxes().get(0).y1());
        assertEquals(336, geometry.boxes().get(0).x2());
        assertEquals(18, geometry.boxes().get(0).y2());
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void anElementOfNoKnownKindIsRefused() {
        GrugOverlayElement unknown = new GrugOverlayElement() {};

        assertThrows(
                IllegalArgumentException.class,
                () -> new GrugOverlayGeometry(Collections.singletonList(unknown)));
    }

    @Test
    void aRenderPassRecordsTexturesInTheirOwnListWhateverWasDrawnBetween() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        GrugScreenTexture backdrop =
                GrugScreenTexture.plain("assets/grug/textures/gui/slot.png", 0, 0, 18, 18);
        GrugScreenTexture arrow =
                GrugScreenTexture.plain("assets/grug/textures/gui/next.png", 4, 6, 9, 9);
        assertTrue(GrugOverlay.recordTexture(backdrop));
        assertTrue(GrugOverlay.recordItem(new Object(), 1, 1, 2));
        assertTrue(GrugOverlay.recordTexture(arrow));

        GrugOverlayGeometry geometry = GrugOverlay.closeRender();

        // The typed accessor answers only the textures, in the order they were recorded, while the
        // element list keeps the item between them, which is the order the loader draws.
        assertEquals(2, geometry.textures().size());
        assertSame(backdrop, geometry.textures().get(0));
        assertSame(arrow, geometry.textures().get(1));
        assertEquals(1, geometry.items().size());
        assertEquals(3, geometry.elements().size());
        assertSame(backdrop, geometry.elements().get(0));
        assertTrue(geometry.elements().get(1) instanceof GrugScreenItemDraw);
        assertSame(arrow, geometry.elements().get(2));
    }

    @Test
    void aFillRecordedAfterATextureIsDrawnAfterIt() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        GrugScreenTexture panel =
                GrugScreenTexture.plain("assets/grug/textures/gui/panel.png", 10, 10, 80, 40);
        assertTrue(GrugOverlay.recordTexture(panel));
        assertTrue(GrugOverlay.recordFill(10, 10, 90, 20, 0x30000000));

        GrugOverlayGeometry geometry = GrugOverlay.closeRender();

        // The strip belongs over the panel, the way the reference's immediate drawing would leave
        // it, so the element list keeps the texture first and the fill after it.
        assertEquals(2, geometry.elements().size());
        assertSame(panel, geometry.elements().get(0));
        assertTrue(geometry.elements().get(1) instanceof GrugScreenFill);
        assertEquals(1, geometry.fills().size());
        assertEquals(1, geometry.textures().size());
    }

    @Test
    void theDimRecordedFirstLiesUnderEverything() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        assertTrue(GrugOverlay.recordFill(0, 0, 426, 240, 0xC8101010));
        assertTrue(
                GrugOverlay.recordTexture(
                        GrugScreenTexture.plain(
                                "assets/grug/textures/gui/panel.png", 10, 10, 80, 40)));
        assertTrue(GrugOverlay.recordItem(new Object(), 1, 12, 12));
        assertTrue(GrugOverlay.recordText("title", 20, 4, 0xFFFFFFFF));
        assertTrue(GrugOverlay.recordBox(10, 10, 28, 28));
        assertTrue(GrugOverlay.recordTooltip("an item", 300, 20));

        GrugOverlayGeometry geometry = GrugOverlay.closeRender();

        // A recipe screen records its dim before the panel, so the dim stays under every later
        // element however many kinds follow it.
        assertEquals(6, geometry.elements().size());
        assertTrue(geometry.elements().get(0) instanceof GrugScreenFill);
        assertTrue(geometry.elements().get(1) instanceof GrugScreenTexture);
        assertTrue(geometry.elements().get(2) instanceof GrugScreenItemDraw);
        assertTrue(geometry.elements().get(3) instanceof GrugScreenText);
        assertTrue(geometry.elements().get(4) instanceof GrugScreenBox);
        assertTrue(geometry.elements().get(5) instanceof GrugScreenTooltip);
        assertEquals(0xC8101010, geometry.fills().get(0).argb());
    }

    @Test
    void aTextureOutsideARenderPassIsRefusedAndRecordsNothing() {
        GrugScreenTexture texture =
                GrugScreenTexture.plain("assets/grug/textures/gui/next.png", 0, 0, 9, 9);
        assertFalse(GrugOverlay.recordTexture(texture));

        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 0, false);
        assertFalse(GrugOverlay.recordTexture(texture), "A click pass has nowhere to draw.");
        GrugOverlay.closeClick();

        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        assertTrue(GrugOverlay.closeRender().textures().isEmpty());
    }

    @Test
    void aClickPassAnswersItsButtonAndWhetherThePressWasTaken() {
        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 2, false);

        assertEquals(2, GrugOverlay.button());
        assertTrue(GrugOverlay.isClick());
        assertFalse(GrugOverlay.isRender());
        assertFalse(
                GrugOverlay.recordItem(new Object(), 1, 0, 0), "A click pass has nowhere to draw.");
        assertFalse(
                GrugOverlay.recordFill(0, 0, 9, 9, 0xFF000000),
                "A click pass has nowhere to draw.");

        GrugOverlay.take();

        assertTrue(GrugOverlay.closeClick(), "The press was taken.");
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aClickPassThatDidNotTakeThePressSaysSo() {
        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 0, false);

        assertFalse(GrugOverlay.closeClick());
    }

    @Test
    void aClickPassAnswersWhetherShiftWasHeld() {
        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 0, true);

        assertTrue(GrugOverlay.shift());

        GrugOverlay.closeClick();

        // The next pass starts with shift clear even when its script does not say.
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        assertFalse(GrugOverlay.shift());
        GrugOverlay.closeRender();
    }

    @Test
    void aDrawOutsideAPassIsRefusedAndRecordsNothing() {
        assertFalse(GrugOverlay.recordItem(new Object(), 1, 0, 0));
        assertFalse(GrugOverlay.recordBox(0, 0, 1, 1));
    }

    @Test
    void aBoxTheWrongWayRoundIsRefusedAndRecordsNothing() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        assertFalse(GrugOverlay.recordBox(10, 0, 5, 18));
        assertFalse(GrugOverlay.recordBox(0, 18, 18, 0));
        assertTrue(GrugOverlay.closeRender().boxes().isEmpty());
    }

    @Test
    void takeDuringARenderPassIsIgnored() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        GrugOverlay.take();

        // A render pass cannot be taken, so the render closes normally and the take went nowhere.
        assertTrue(GrugOverlay.closeRender().items().isEmpty());
    }

    @Test
    void openingWhileAPassIsOpenBreaksAnInvariant() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);

        RuntimeException error =
                assertThrows(
                        RuntimeException.class,
                        () ->
                                GrugOverlay.openClick(
                                        426, 240, 125, 37, 176, 166, 300, 20, 0, false));
        assertTrue(error.getMessage().contains("already open"), error.getMessage());
    }

    @Test
    void closingTheWrongKindBreaksAnInvariant() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        RuntimeException asClick = assertThrows(RuntimeException.class, GrugOverlay::closeClick);
        assertTrue(asClick.getMessage().contains("click pass"), asClick.getMessage());
        GrugOverlay.closeRender();

        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 0, false);
        RuntimeException asRender = assertThrows(RuntimeException.class, GrugOverlay::closeRender);
        assertTrue(asRender.getMessage().contains("render pass"), asRender.getMessage());
        GrugOverlay.closeClick();
    }

    @Test
    void everyPassGetsItsOwnContextAndClosingForgetsIt() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        GrugOverlay.Context first = GrugOverlay.context();
        GrugOverlay.closeRender();

        assertNotEquals(null, first);
        assertEquals(null, GrugOverlay.context(), "A closed pass answers no context.");

        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        assertNotEquals(first, GrugOverlay.context(), "Each pass is a new context.");
        GrugOverlay.closeRender();
    }

    @Test
    void aPassWithNoExportStillOpensAndCloses() {
        // A handle of zero means the mod has no overlay script, and an invalid export id means the
        // engine has no render to call. Neither reaches the native side, but the pass still closes.
        assertTrue(
                GrugOverlay.render(0, 0, 426, 240, 125, 37, 176, 166, 300, 20).items().isEmpty());
        assertFalse(GrugOverlay.isOpen());

        assertFalse(GrugOverlay.click(0, 0, 426, 240, 125, 37, 176, 166, 300, 20, 0, false));
        assertFalse(GrugOverlay.isOpen());

        assertFalse(GrugOverlay.key(0, 0, 79, 0, true, false, false));
        assertFalse(GrugOverlay.isOpen());

        assertFalse(GrugOverlay.scroll(0, 0, 426, 240, 125, 37, 176, 166, 300, 20, -1));
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aPassWithAnEntityButNoExportCallsNothing() {
        // The other half of the same guard: the script exists, so the handle is real, but the
        // engine has no such export. The native call has to be skipped either way.
        assertTrue(
                GrugOverlay.render(
                                123,
                                Grug.INVALID_GRUG_EXPORT_FN_ID,
                                426,
                                240,
                                125,
                                37,
                                176,
                                166,
                                300,
                                20)
                        .items()
                        .isEmpty());
        assertFalse(GrugOverlay.isOpen());

        assertFalse(
                GrugOverlay.click(
                        123,
                        Grug.INVALID_GRUG_EXPORT_FN_ID,
                        426,
                        240,
                        125,
                        37,
                        176,
                        166,
                        300,
                        20,
                        0,
                        false));
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aKeyPassWithAnEntityButNoExportCallsNothing() {
        assertFalse(
                GrugOverlay.key(123, Grug.INVALID_GRUG_EXPORT_FN_ID, 79, 0, true, false, false));
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aScrollPassWithAnEntityButNoExportCallsNothing() {
        assertFalse(
                GrugOverlay.scroll(
                        123,
                        Grug.INVALID_GRUG_EXPORT_FN_ID,
                        426,
                        240,
                        125,
                        37,
                        176,
                        166,
                        300,
                        20,
                        -1));
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aTakeOutsideAnyPassOrInARenderPassTakesNothing() {
        GrugOverlay.take();
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 300, 20);
        GrugOverlay.take();
        GrugOverlay.closeRender();
        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 300, 20, 0, false);
        assertFalse(GrugOverlay.closeClick(), "Neither take recorded anything.");
    }

    @Test
    void aKeyEventIsDeliveredForAPressAndForACharacterOnlyEvent() {
        // A press is forwarded, whether or not it types a character.
        assertTrue(GrugOverlay.keyEventDelivered(true, 'A', 'a'));
        assertTrue(GrugOverlay.keyEventDelivered(true, GrugOverlay.KEY_ESCAPE, 0));

        // An ordinary release has a key of its own and is not forwarded.
        assertFalse(GrugOverlay.keyEventDelivered(false, 'A', 'a'));
        assertFalse(GrugOverlay.keyEventDelivered(false, GrugOverlay.KEY_ESCAPE, 0));

        // The Windows character-only event has no key and types the punctuation; it is forwarded
        // so the character pass sees it (#1790).
        assertTrue(
                GrugOverlay.keyEventDelivered(
                        false, GrugOverlay.KEY_NONE, GrugOverlay.characterCode('!')));
        // An event with no key and nothing printable is not forwarded either.
        assertFalse(GrugOverlay.keyEventDelivered(false, GrugOverlay.KEY_NONE, 0));
        assertFalse(GrugOverlay.keyEventDelivered(false, GrugOverlay.KEY_NONE, '\n'));
        assertFalse(GrugOverlay.keyEventDelivered(false, GrugOverlay.KEY_NONE, 127));
    }
}
