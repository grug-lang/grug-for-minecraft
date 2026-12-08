package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Covers the methods an overlay pass reaches through the context its export is handed.
 *
 * <p>The two passes carry different state, so a method of one is refused during the other even with
 * the other pass's own context, and a context used after its pass closed is refused everywhere. The
 * refusal is a mod-tree defect, which a Java test can drive without a live grug state, so every
 * method's refusal is measured here and the game only has to cover the drawings themselves.
 */
class HostFunctionsOverlayContextTest {

    private static final Object ITEM = new Object();

    private Object savedAdapter;

    /**
     * The directory a texture the script names is looked up under, which holds the fixture PNGs.
     */
    @TempDir File modsDirectory;

    /** What the fake adapter answers for the item on the cursor, or null for an empty cursor. */
    private Object carriedItem = null;

    /**
     * The identity the fake adapter says the screen open now has, so a first-frame read names a
     * screen and a record from another one cannot answer for it.
     */
    private long testScreenIdentity;

    /** How many times the fake adapter's screen was closed, which a press may ask for. */
    private int closedScreens;

    /**
     * Installs a fake adapter for the two overlay reads, which go through it because a dedicated
     * server asks the joined client instead of answering for itself (#1099). Every default method
     * runs its own body here, so the marks a loader keeps locally are the ones a test reads, and
     * any other call fails rather than quietly answering null.
     */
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
                            if (method.getName().equals("screenIdentityForTest")) {
                                return testScreenIdentity;
                            }
                            if (method.getName().equals("carriedItem")) {
                                return carriedItem;
                            }
                            if (method.getName().equals("closeOpenScreenForTest")) {
                                closedScreens++;
                                return null;
                            }
                            if (method.getName().equals("getGrugModsDirectory")) {
                                return modsDirectory;
                            }
                            if (method.getName().equals("textWidth")) {
                                String text = (String) args[0];
                                return text.isEmpty() ? 0.0 : text.length() * 6.0;
                            }
                            if (method.isDefault()) {
                                return InvocationHandler.invokeDefault(proxy, method, args);
                            }
                            // A refused call is reported to the loader's log, which a Java test
                            // has nowhere to put; every other question fails the test.
                            if (method.getName().equals("logError")) {
                                return null;
                            }
                            throw new AssertionError(
                                    "an overlay context test does not ask "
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
        if (GrugOverlay.isRender()) {
            GrugOverlay.closeRender();
        } else if (GrugOverlay.isClick()) {
            GrugOverlay.closeClick();
        } else if (GrugOverlay.isKey()) {
            GrugOverlay.closeKey();
        } else if (GrugOverlay.isScroll()) {
            GrugOverlay.closeScroll();
        }
        GrugEntities.entityData.clear();
        drain();
        closedScreens = 0;
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static void openRender() {
        GrugOverlay.openRender(426, 240, 125, 37, 176, 166, 310, 12);
    }

    private static void openClick() {
        GrugOverlay.openClick(426, 240, 125, 37, 176, 166, 310, 12, 0, false);
    }

    private static long renderContext() {
        return GrugEntities.addEntity(GrugEntityType.OverlayRenderContext, GrugOverlay.context());
    }

    /** A colour entity holding the alpha and channels {@code argb} names. */
    private static long colour(int argb) {
        return GrugEntities.addEntity(
                GrugEntityType.Color,
                new Color(
                        (argb >> 16) & 0xFF,
                        (argb >> 8) & 0xFF,
                        argb & 0xFF,
                        (argb >>> 24) & 0xFF));
    }

    private static long clickContext() {
        return GrugEntities.addEntity(GrugEntityType.OverlayClickContext, GrugOverlay.context());
    }

    @Test
    void aRenderContextAnswersTheScreensNumbersAndRecordsItsDraws() {
        long item = GrugEntities.addEntity(GrugEntityType.Item, ITEM);
        openRender();
        long context = renderContext();

        assertEquals(426, HostFunctions.OverlayRenderContext_screen_width(context));
        assertEquals(240, HostFunctions.OverlayRenderContext_screen_height(context));
        assertEquals(125, HostFunctions.OverlayRenderContext_gui_left(context));
        assertEquals(37, HostFunctions.OverlayRenderContext_gui_top(context));
        assertEquals(176, HostFunctions.OverlayRenderContext_gui_width(context));
        assertEquals(166, HostFunctions.OverlayRenderContext_gui_height(context));
        assertEquals(310, HostFunctions.OverlayRenderContext_mouse_x(context));
        assertEquals(12, HostFunctions.OverlayRenderContext_mouse_y(context));

        HostFunctions.OverlayRenderContext_draw_item(context, item, 1, 319, 1);
        HostFunctions.OverlayRenderContext_draw_box(context, 318, 0, 336, 18);
        HostFunctions.OverlayRenderContext_draw_fill(context, 0, 0, 426, 240, colour(0xD0101010));
        HostFunctions.OverlayRenderContext_draw_tooltip(context, "Click to delete.", 310, 12);

        assertTrue(drain().isEmpty(), "A legal pass reports nothing.");
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(1, geometry.fills().size());
        assertEquals(0, geometry.fills().get(0).x1());
        assertEquals(426, geometry.fills().get(0).x2());
        assertEquals(240, geometry.fills().get(0).y2());
        assertEquals(0xD0101010, geometry.fills().get(0).argb());
        assertEquals(1, geometry.tooltips().size());
        assertEquals("Click to delete.", geometry.tooltips().get(0).text());
        assertEquals(310, geometry.tooltips().get(0).x());
        assertEquals(12, geometry.tooltips().get(0).y());
        assertEquals(1, geometry.items().size());
        assertEquals(ITEM, geometry.items().get(0).item());
        assertEquals(319, geometry.items().get(0).x());
        assertEquals(1, geometry.items().get(0).y());
        assertEquals(1, geometry.boxes().size());
        assertEquals(318, geometry.boxes().get(0).x1());
        assertEquals(18, geometry.boxes().get(0).y2());
    }

    @Test
    void aRenderContextMeasuresTextWithTheGameFontAndANullTextIsTheEmptyString() {
        openRender();
        long context = renderContext();

        assertEquals(18.0, HostFunctions.OverlayRenderContext_text_width(context, "abc"));
        assertEquals(
                0.0,
                HostFunctions.OverlayRenderContext_text_width(context, null),
                "a null text is measured as the empty string rather than crashing the font");
        assertTrue(drain().isEmpty(), "A legal measurement reports nothing.");
        GrugOverlay.closeRender();
    }

    @Test
    void aRenderPassRecordsItsTextsInOrderAndAClosedPassRecordsNone() {
        openRender();
        assertTrue(GrugOverlay.recordText("first", 4, 5, 0xFFFFFF));
        assertTrue(GrugOverlay.recordText("second", 6, 7, 0x123456));
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(2, geometry.texts().size());
        assertEquals("first", geometry.texts().get(0).text());
        assertEquals(4, geometry.texts().get(0).x());
        assertEquals(5, geometry.texts().get(0).y());
        assertEquals(0xFFFFFF, geometry.texts().get(0).rgb());
        assertEquals("second", geometry.texts().get(1).text());
        assertFalse(GrugOverlay.recordText("late", 0, 0, 0));

        openRender();
        assertTrue(GrugOverlay.closeRender().texts().isEmpty(), "The next pass starts empty.");
    }

    @Test
    void aRenderPassRecordsItsTooltipsInOrderAndAClosedPassRecordsNone() {
        openRender();
        assertTrue(GrugOverlay.recordTooltip("first", 4, 5));
        assertTrue(GrugOverlay.recordTooltip("second", 6, 7));
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(2, geometry.tooltips().size());
        assertEquals("first", geometry.tooltips().get(0).text());
        assertEquals(4, geometry.tooltips().get(0).x());
        assertEquals(5, geometry.tooltips().get(0).y());
        assertEquals("second", geometry.tooltips().get(1).text());
        assertFalse(GrugOverlay.recordTooltip("late", 0, 0));

        openRender();
        assertTrue(GrugOverlay.closeRender().tooltips().isEmpty(), "The next pass starts empty.");
    }

    @Test
    void aTooltipNeedsAFinitePosition() {
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_tooltip(context, "nan", Double.NaN, 0);
        HostFunctions.OverlayRenderContext_draw_tooltip(context, "inf", 0, Double.NaN);

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains("draw_tooltip"), reports.get(0));
        assertTrue(reports.get(0).contains("finite"), reports.get(0));
        assertTrue(GrugOverlay.closeRender().tooltips().isEmpty(), "Neither tooltip was drawn.");
    }

    @Test
    void aPlainTextureIsRecordedAsOneQuadOverTheWholeImage() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(context, texture, 7.5, 9, 40, 20);

        assertTrue(drain().isEmpty(), "A legal draw reports nothing.");
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(1, geometry.textures().size());
        GrugScreenTexture recorded = geometry.textures().get(0);
        assertEquals(texture, recorded.path());
        assertEquals(1, recorded.quads().size());
        assertEquals(7.5, recorded.quads().get(0).x());
        assertEquals(9, recorded.quads().get(0).y());
        assertEquals(40, recorded.quads().get(0).width());
        assertEquals(20, recorded.quads().get(0).height());
        assertEquals(1.0, recorded.quads().get(0).u1());
    }

    @Test
    void aNineSlicedTextureIsRecordedAsTheReferenceGeometry() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6, 6, 6, 6);

        assertTrue(drain().isEmpty(), "A legal draw reports nothing.");
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(1, geometry.textures().size());
        assertEquals(
                9,
                geometry.textures().get(0).quads().size(),
                "four corners, four bands and one middle tile");
    }

    @Test
    void aTextureNoModShipsIsRefused() {
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(
                context, "coverage/assets/grug/textures/gui/missing.png", 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, "coverage/assets/grug/textures/gui/missing.png", 0, 0, 20, 20, 6, 6, 6, 6);

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains("No mod ships"), reports.get(0));
        assertTrue(reports.get(1).contains("No mod ships"), reports.get(1));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty(), "Neither texture was drawn.");
    }

    @Test
    void aTextureThatIsNotAReadablePngIsRefused() throws IOException {
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(
                context, "coverage/assets/grug/textures/gui/garbage.txt", 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(
                context, "coverage/assets/grug/textures/gui/not-shipped.png", 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(
                context, writeBytes("broken.png", new byte[] {1, 2, 3}), 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(context, null, 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(context, "", 0, 0, 20, 20);

        List<String> reports = drain();
        assertEquals(5, reports.size());
        assertTrue(reports.get(0).contains("is not a PNG."), reports.get(0));
        assertTrue(reports.get(1).contains("No mod ships"), reports.get(1));
        assertTrue(reports.get(2).contains("not a PNG this game can read"), reports.get(2));
        assertTrue(reports.get(3).contains("No texture was named"), reports.get(3));
        assertTrue(reports.get(4).contains("No texture was named"), reports.get(4));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty());
    }

    @Test
    void aTextureNameWithACharacterAResourcePathRefusesIsAnErrNotAnException() throws IOException {
        // 1.20.6 builds a ResourceLocation from the part after /assets/, and an upper case letter
        // throws that construction on the render thread (#2097). The name is refused when the draw
        // is recorded, so the call is the err a test can read, and a lower case name still draws.
        String upper = writeTexture("Crafting.png", 20, 20);
        String accepted = writeTexture("crafting_lower.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(context, upper, 0, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, upper, 0, 0, 20, 20, 6, 6, 6, 6);
        HostFunctions.OverlayRenderContext_draw_texture(context, accepted, 0, 0, 20, 20);

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains(upper), reports.get(0));
        assertTrue(reports.get(0).contains("has the character 'C'"), reports.get(0));
        assertTrue(reports.get(1).contains(upper), reports.get(1));
        assertTrue(reports.get(1).contains("has the character 'C'"), reports.get(1));
        assertEquals(
                1,
                GrugOverlay.closeRender().textures().size(),
                "The lower case name is the only one that draws.");
    }

    @Test
    void aTexturePathOutsideAModsAssetsTreeIsRefused() throws IOException {
        // A resource name is rewritten into <mod>/assets/..., and every overlay texture is
        // resolved under a mod's assets tree, so a runtime-built path with no assets segment names
        // nothing even when a file sits at that name: it is refused rather than recorded, and no
        // ResourceLocation is built from it.
        String noAssets = writeTextureAt("coverage/textures/gui/plain.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(context, noAssets, 0, 0, 20, 20);

        List<String> reports = drain();
        assertEquals(1, reports.size(), reports.toString());
        assertTrue(reports.get(0).contains("not under a mod's assets directory"), reports.get(0));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty(), "nothing is drawn.");
    }

    @Test
    void aTextureNeedsAFinitePositionAndAPositiveSize() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_texture(context, texture, Double.NaN, 0, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(context, texture, 0, Double.NaN, 20, 20);
        HostFunctions.OverlayRenderContext_draw_texture(context, texture, 0, 0, 0, 20);
        HostFunctions.OverlayRenderContext_draw_texture(context, texture, 0, 0, 20, -1);

        List<String> reports = drain();
        assertEquals(4, reports.size());
        assertTrue(reports.get(0).contains("finite"), reports.get(0));
        assertTrue(reports.get(1).contains("finite"), reports.get(1));
        assertTrue(reports.get(2).contains("have to be positive"), reports.get(2));
        assertTrue(reports.get(3).contains("have to be positive"), reports.get(3));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty());
    }

    @Test
    void aNineSliceNeedsWholePixelBordersThatLeaveAMiddle() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6.5, 6, 6, 6);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6, 6.5, 6, 6);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6, 6, 6.5, 6);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, -1, 6, 6, 6);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6, 6, 6, Double.NaN);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 10, 10, 6, 6);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 20, 20, 6, 6, 12, 8);

        List<String> reports = drain();
        assertEquals(7, reports.size());
        assertTrue(reports.get(0).contains("whole pixels"), reports.get(0));
        assertTrue(reports.get(1).contains("whole pixels"), reports.get(1));
        assertTrue(reports.get(2).contains("whole pixels"), reports.get(2));
        assertTrue(reports.get(3).contains("whole pixels"), reports.get(3));
        assertTrue(reports.get(4).contains("whole pixels"), reports.get(4));
        assertTrue(reports.get(5).contains("no middle"), reports.get(5));
        assertTrue(reports.get(6).contains("no middle"), reports.get(6));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty());
    }

    @Test
    void anOverlayRectangleAndItsBordersAreBoundedBeforeAnythingIsRecorded() {
        assertTrue(
                HostFunctions.overlayRectangleProblem(0, 0, Double.POSITIVE_INFINITY, 20)
                        .contains("finite"),
                "an infinite width is refused");
        assertTrue(
                HostFunctions.overlayRectangleProblem(0, 0, 20, Double.POSITIVE_INFINITY)
                        .contains("finite"),
                "an infinite height is refused");
        // 32768 is well past an 8K display at scale 1, so a GUI's own box is never refused for
        // size.
        assertTrue(
                HostFunctions.overlayRectangleProblem(
                                0, 0, HostFunctions.MAX_OVERLAY_TEXTURE_SIZE + 1, 20)
                        .contains("at most 32768"),
                "a width past the cap is refused and the cap is named");
        assertTrue(
                HostFunctions.overlayRectangleProblem(
                                0, 0, 20, HostFunctions.MAX_OVERLAY_TEXTURE_SIZE + 1)
                        .contains("at most 32768"),
                "a height past the cap is refused and the cap is named");
        assertNull(
                HostFunctions.overlayRectangleProblem(
                        0,
                        0,
                        HostFunctions.MAX_OVERLAY_TEXTURE_SIZE,
                        HostFunctions.MAX_OVERLAY_TEXTURE_SIZE),
                "the cap itself is a size a mod may draw");

        // The sums are compared in long, so two borders of Integer.MAX_VALUE cannot wrap to a
        // negative int and pass, which would leave an 18 pixel middle of a 16 pixel image.
        assertTrue(
                HostFunctions.overlayMiddleProblem(10, 10, 0, 0, 20, 20)
                        .contains("no middle column"),
                "borders that fill the width");
        assertTrue(
                HostFunctions.overlayMiddleProblem(0, 0, 10, 10, 20, 20).contains("no middle row"),
                "borders that fill the height");
        assertTrue(
                HostFunctions.overlayMiddleProblem(
                                Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0, 16, 16)
                        .contains("no middle column"),
                "two borders whose int sum wraps");
        assertTrue(
                HostFunctions.overlayMiddleProblem(
                                0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, 16, 16)
                        .contains("no middle row"),
                "two borders whose int sum wraps, vertically");
        assertNull(
                HostFunctions.overlayMiddleProblem(6, 6, 6, 6, 20, 20),
                "borders that leave a middle are legal");

        // A 20 by 20 image with no border over 10000 by 10000 is 10000 by 10000 middle tiles,
        // about 10^8 quads, which the render thread would allocate until the heap was gone.
        long enormous = HostFunctions.overlayNineSliceQuadCount(10000, 10000, 1, 1, 0, 0, 0, 0);
        assertEquals(100040004L, enormous);
        String tooMany =
                HostFunctions.overlayNineSliceQuadsProblem(0L, enormous, 10000, 10000, 0, 0, 0, 0);
        assertTrue(tooMany.contains("at most 262144"), tooMany);
        assertTrue(tooMany.contains("10000.0 by 10000.0"), "the rectangle is named: " + tooMany);
        assertTrue(tooMany.contains("borders 0, 0, 0, 0"), "the borders are named: " + tooMany);
        assertTrue(
                HostFunctions.overlayNineSliceQuadsProblem(
                                0L,
                                HostFunctions.overlayNineSliceQuadCount(
                                        Double.POSITIVE_INFINITY, 20, 1, 1, 0, 0, 0, 0),
                                Double.POSITIVE_INFINITY,
                                20,
                                1,
                                1,
                                0,
                                0)
                        .contains("at most 262144 quads"),
                "a band past the cap saturates instead of wrapping the count");
        // The frame's budget is what is compared, not the call's own size: a full 4K window of a 20
        // by 20 bordered image is 130351 quads and fits, but the same slice after two of them does
        // not.
        long window = HostFunctions.overlayNineSliceQuadCount(3840, 2160, 20, 20, 6, 6, 6, 6);
        assertEquals(130351L, window);
        assertNull(
                HostFunctions.overlayNineSliceQuadsProblem(0L, window, 3840, 2160, 6, 6, 6, 6),
                "a full window of slicing fits one frame");
        String spent =
                HostFunctions.overlayNineSliceQuadsProblem(
                        2L * window, window, 3840, 2160, 6, 6, 6, 6);
        assertTrue(spent.contains("the pass has drawn 260702 texture quads"), spent);
        assertNull(
                HostFunctions.overlayNineSliceQuadsProblem(0L, 0L, 8, 8, 6, 6, 6, 6),
                "a rectangle smaller than its borders has no band to tile");
        assertNull(
                HostFunctions.overlayNineSliceQuadsProblem(0L, 0L, 20, 20, 10, 10, 6, 6),
                "no middle column has nothing to tile");
        assertNull(
                HostFunctions.overlayNineSliceQuadsProblem(0L, 0L, 20, 20, 6, 6, 10, 10),
                "no middle row has nothing to tile");
        assertEquals(
                0L,
                HostFunctions.overlayNineSliceQuadCount(20, 20, 20, 20, 10, 10, 6, 6),
                "a count with no middle column has nothing to tile");
        assertEquals(
                0L,
                HostFunctions.overlayNineSliceQuadCount(20, 20, 20, 20, 6, 6, 10, 10),
                "a count with no middle row has nothing to tile");
        assertNull(
                HostFunctions.overlayNineSliceQuadsProblem(
                        0L,
                        HostFunctions.overlayNineSliceQuadCount(26, 22, 20, 20, 6, 6, 6, 6),
                        26,
                        22,
                        6,
                        6,
                        6,
                        6),
                "a partial tile does not put the count over the cap");

        // A plain texture is one quad, so only a frame that has spent its whole budget refuses one.
        assertNull(HostFunctions.overlayTextureQuadsProblem(0L), "the first plain texture fits");
        assertTrue(
                HostFunctions.overlayTextureQuadsProblem(
                                HostFunctions.MAX_OVERLAY_FRAME_TEXTURE_QUADS)
                        .contains("may draw at most 262144"),
                "a plain texture past the frame's budget is refused");
    }

    @Test
    void aSliceThatFitsOneFrameIsDrawnAndTheNextIsRefused() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        // A 4K window at the game's scale 1 is a legal full-screen panel, 130351 quads, so two of
        // them fit one frame's budget and the third does not (#2096).
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 3840, 2160, 6, 6, 6, 6);
        assertEquals(130351L, GrugOverlay.textureQuads(), "the first window is counted");
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 3840, 2160, 6, 6, 6, 6);
        assertEquals(260702L, GrugOverlay.textureQuads(), "the second window is counted");
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 3840, 2160, 6, 6, 6, 6);

        List<String> reports = drain();
        assertEquals(1, reports.size(), "only the third call is refused");
        assertTrue(
                reports.get(0).contains("the pass has drawn 260702 texture quads"), reports.get(0));
        assertEquals(
                2,
                GrugOverlay.closeRender().textures().size(),
                "the refused call recorded nothing");
    }

    @Test
    void aNineSliceTooLargeForOneFrameIsRefusedAndRecordsNothing() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        // A 1 by 1 image with no border over 10000 by 10000 is one tile per pixel, about 10^8
        // quads, which the render thread would allocate until the heap was gone; 40000 is past the
        // size cap.
        String tiny = writeTexture("tiny.png", 1, 1);
        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, tiny, 0, 0, 10000, 10000, 0, 0, 0, 0);
        HostFunctions.OverlayRenderContext_draw_texture(context, texture, 0, 0, 40000, 20);

        List<String> reports = drain();
        assertEquals(2, reports.size());
        assertTrue(reports.get(0).contains("at most 262144 quads"), reports.get(0));
        assertTrue(reports.get(1).contains("at most 32768 pixels"), reports.get(1));
        assertTrue(GrugOverlay.closeRender().textures().isEmpty());
    }

    @Test
    void aTextureNameThatIsNoPathAtAllIsNotAFile() {
        assertNull(HostFunctions.overlayTextureFile(null), "nothing was named");
        assertNull(HostFunctions.overlayTextureFile(""), "an empty name is no path");
    }

    @Test
    void aTexturePathThatClimbsOutOfTheAssetsTreeIsRefused() {
        String climbing = "coverage/assets/../secret.png";
        assertNull(HostFunctions.overlayTextureFile(climbing), "a path that climbs out is no file");
        assertTrue(
                HostFunctions.overlayTextureProblem(climbing).contains("assets tree"),
                HostFunctions.overlayTextureProblem(climbing));
        assertTrue(
                HostFunctions.overlayTextureProblem("/coverage/assets/secret.png")
                        .contains("assets tree"),
                "an absolute path is no file under the mods directory");
        assertTrue(
                HostFunctions.overlayTextureProblem("C:/coverage/assets/secret.png")
                        .contains("assets tree"),
                "a drive letter is an absolute path on Windows");
        assertNull(
                HostFunctions.overlayTextureFile("/coverage/assets/secret.png"),
                "an absolute path is no file under the mods directory");
        assertNull(
                HostFunctions.overlayTextureFile("C:/coverage/assets/secret.png"),
                "a drive letter is an absolute path on Windows");
        assertNull(
                HostFunctions.overlayTextureFile("coverage/assets/\u0000.png"),
                "a path the filesystem cannot resolve is no file");
    }

    @Test
    void aPathThatOnlyLooksLikeADriveLetterIsLookedUpUnderTheModsDirectory() {
        // A colon at the second character is only a drive on a name that starts with a letter, and
        // a one-character name has no second character at all, so both fall through to the mods
        // directory rather than being refused as absolute.
        assertTrue(
                HostFunctions.overlayTextureProblem("1:/coverage/assets/secret.png")
                        .contains("not under a mod's assets directory"));
        assertTrue(
                HostFunctions.overlayTextureProblem("x")
                        .contains("not under a mod's assets directory"));
    }

    @Test
    void aRectangleSmallerThanItsBordersIsDrawnWithOverlappingCorners() throws IOException {
        String texture = writeTexture("search_background.png", 20, 20);
        openRender();
        long context = renderContext();

        HostFunctions.OverlayRenderContext_draw_nine_slice(
                context, texture, 0, 0, 8, 8, 6, 6, 6, 6);

        assertTrue(drain().isEmpty(), "A rectangle too small for the middle is not a refusal.");
        GrugOverlayGeometry geometry = GrugOverlay.closeRender();
        assertEquals(1, geometry.textures().size());
        assertEquals(4, geometry.textures().get(0).quads().size(), "the four corners only");
    }

    /**
     * Writes a PNG of the size given where a texture a script names is looked up, so the nine-slice
     * can read its header.
     */
    private String writeTexture(String name, int width, int height) throws IOException {
        return writeTextureAt("coverage/assets/grug/textures/gui/" + name, width, height);
    }

    /**
     * Writes a PNG at {@code relativePath} under the mods directory, which need not be an asset.
     */
    private String writeTextureAt(String relativePath, int width, int height) throws IOException {
        File file = new File(modsDirectory, relativePath);
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        if (!ImageIO.write(image, "png", file)) {
            throw new IOException("no PNG writer");
        }
        return relativePath;
    }

    /**
     * Writes a file of the bytes given, so a PNG extension can cover a file that is not an image.
     */
    private String writeBytes(String name, byte[] bytes) throws IOException {
        String path = "coverage/assets/grug/textures/gui/" + name;
        File file = new File(modsDirectory, path);
        File parent = file.getParentFile();
        if (!parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("could not create " + parent);
        }
        java.nio.file.Files.write(file.toPath(), bytes);
        return path;
    }

    @Test
    void aRenderContextReadsTheItemOnTheCursor() {
        openRender();
        long context = renderContext();
        GrugOption empty = optionOf(HostFunctions.OverlayRenderContext_carried_item(context));
        assertFalse(empty.has(), "an empty cursor has no item");

        carriedItem = ITEM;
        GrugOption option = optionOf(HostFunctions.OverlayRenderContext_carried_item(context));
        assertTrue(option.has());
        long item = (Long) option.value();
        assertEquals(ITEM, GrugEntities.entityData.get(item).object);
        assertTrue(drain().isEmpty(), "A legal read reports nothing.");
        GrugOverlay.closeRender();
    }

    private static GrugOption optionOf(long optionId) {
        return (GrugOption) GrugEntities.entityData.get(optionId).object;
    }

    @Test
    void theScreenSerialChangesWithTheScreenAFrameIsDrawnOn() {
        Object first = new Object();
        Object second = new Object();
        GrugOverlay.noteFrame(first);
        openRender();
        double serial = HostFunctions.OverlayRenderContext_screen_serial(renderContext());
        GrugOverlay.closeRender();

        GrugOverlay.noteFrame(first);
        openRender();
        assertEquals(serial, HostFunctions.OverlayRenderContext_screen_serial(renderContext()));
        GrugOverlay.closeRender();

        GrugOverlay.noteFrame(second);
        openRender();
        assertEquals(serial + 1, HostFunctions.OverlayRenderContext_screen_serial(renderContext()));
        GrugOverlay.closeRender();
    }

    @Test
    void aTestsKeyNumberNamesTheKeyTheGameLooksUp() {
        assertEquals("O", GrugOverlay.keyNameForCode('O'));
        assertEquals("7", GrugOverlay.keyNameForCode('7'));
        assertEquals("SPACE", GrugOverlay.keyNameForCode(32));
        assertEquals("BACK", GrugOverlay.keyNameForCode(8));
        assertEquals("LEFT", GrugOverlay.keyNameForCode(263));
        assertEquals("HOME", GrugOverlay.keyNameForCode(268));
        assertEquals("DELETE", GrugOverlay.keyNameForCode(261));
        assertEquals(263, GrugOverlay.keyCodeForName("LEFT"));
        assertEquals(268, GrugOverlay.keyCodeForName("HOME"));
        assertEquals(261, GrugOverlay.keyCodeForName("DELETE"));
        assertEquals(-1, GrugOverlay.keyCodeForName("LSHIFT"), "A modifier is not asked.");
    }

    @Test
    void aClickContextAnswersItsPressAndTakesIt() {
        openClick();
        long context = clickContext();

        assertEquals(426, HostFunctions.OverlayClickContext_screen_width(context));
        assertEquals(240, HostFunctions.OverlayClickContext_screen_height(context));
        assertEquals(125, HostFunctions.OverlayClickContext_gui_left(context));
        assertEquals(37, HostFunctions.OverlayClickContext_gui_top(context));
        assertEquals(176, HostFunctions.OverlayClickContext_gui_width(context));
        assertEquals(166, HostFunctions.OverlayClickContext_gui_height(context));
        assertEquals(310, HostFunctions.OverlayClickContext_mouse_x(context));
        assertEquals(12, HostFunctions.OverlayClickContext_mouse_y(context));
        assertEquals(0, HostFunctions.OverlayClickContext_button(context));
        assertFalse(HostFunctions.OverlayClickContext_shift(context));

        HostFunctions.OverlayClickContext_take(context);

        assertTrue(drain().isEmpty(), "A legal take reports nothing.");
        assertTrue(GrugOverlay.closeClick(), "The press was taken.");
    }

    /**
     * A press that closes its own screen without taking it, which is the fixture #1217 proves on
     * the client: a press whose screen is gone must not be released on the next one. Only 1.20.6
     * fires that synthetic release, so the game run reaches this arm on that loader alone (#3090).
     */
    @Test
    void aClickContextClosesTheScreenWithoutTakingThePress() {
        openClick();
        long context = clickContext();

        HostFunctions.OverlayClickContext_close_screen(context);

        assertTrue(drain().isEmpty(), "A legal close reports nothing.");
        assertEquals(1, closedScreens, "The adapter was asked to close the screen once.");
    }

    @Test
    void aDrawOutsideARenderPassIsRefusedByEveryMethod() {
        openClick();
        long context = clickContext();
        GrugOverlay.closeClick();

        HostFunctions.OverlayRenderContext_screen_width(context);
        HostFunctions.OverlayRenderContext_screen_height(context);
        HostFunctions.OverlayRenderContext_gui_left(context);
        HostFunctions.OverlayRenderContext_gui_top(context);
        HostFunctions.OverlayRenderContext_gui_width(context);
        HostFunctions.OverlayRenderContext_gui_height(context);
        HostFunctions.OverlayRenderContext_mouse_x(context);
        HostFunctions.OverlayRenderContext_mouse_y(context);
        HostFunctions.OverlayRenderContext_draw_item(context, 1, 1, 0, 0);
        HostFunctions.OverlayRenderContext_draw_box(context, 0, 0, 1, 1);
        HostFunctions.OverlayRenderContext_draw_fill(context, 0, 0, 1, 1, colour(0xFFFFFFFF));
        HostFunctions.OverlayRenderContext_draw_texture(context, "x", 0, 0, 1, 1);
        HostFunctions.OverlayRenderContext_draw_nine_slice(context, "x", 0, 0, 1, 1, 0, 0, 0, 0);
        HostFunctions.OverlayRenderContext_draw_tooltip(context, "late", 0, 0);
        HostFunctions.OverlayRenderContext_carried_item(context);
        HostFunctions.OverlayRenderContext_screen_serial(context);
        HostFunctions.OverlayRenderContext_text_width(context, "late");

        List<String> reports = drain();
        assertEquals(17, reports.size(), "Every method names its own refusal.");
        assertTrue(reports.get(0).contains("OverlayRenderContext.screen_width"), reports.get(0));
        assertTrue(reports.get(9).contains("OverlayRenderContext.draw_box"), reports.get(9));
        assertTrue(reports.get(10).contains("OverlayRenderContext.draw_fill"), reports.get(10));
        assertTrue(reports.get(11).contains("OverlayRenderContext.draw_texture"), reports.get(11));
        assertTrue(
                reports.get(12).contains("OverlayRenderContext.draw_nine_slice"), reports.get(12));
        assertTrue(reports.get(13).contains("OverlayRenderContext.draw_tooltip"), reports.get(13));
        assertTrue(reports.get(14).contains("OverlayRenderContext.carried_item"), reports.get(14));
        assertTrue(reports.get(15).contains("OverlayRenderContext.screen_serial"), reports.get(15));
        assertTrue(reports.get(16).contains("OverlayRenderContext.text_width"), reports.get(16));
        for (String report : reports) {
            assertTrue(report.contains("saved in a member variable"), report);
        }
    }

    @Test
    void aPressOutsideAClickPassIsRefusedByEveryMethod() {
        openRender();
        long context = renderContext();
        GrugOverlay.closeRender();

        HostFunctions.OverlayClickContext_screen_width(context);
        HostFunctions.OverlayClickContext_screen_height(context);
        HostFunctions.OverlayClickContext_gui_left(context);
        HostFunctions.OverlayClickContext_gui_top(context);
        HostFunctions.OverlayClickContext_gui_width(context);
        HostFunctions.OverlayClickContext_gui_height(context);
        HostFunctions.OverlayClickContext_mouse_x(context);
        HostFunctions.OverlayClickContext_mouse_y(context);
        HostFunctions.OverlayClickContext_button(context);
        HostFunctions.OverlayClickContext_shift(context);
        HostFunctions.OverlayClickContext_take(context);
        HostFunctions.OverlayClickContext_close_screen(context);

        List<String> reports = drain();
        assertEquals(12, reports.size(), "Every method names its own refusal.");
        assertTrue(reports.get(0).contains("OverlayClickContext.screen_width"), reports.get(0));
        assertTrue(reports.get(10).contains("OverlayClickContext.take"), reports.get(10));
        assertTrue(reports.get(11).contains("OverlayClickContext.close_screen"), reports.get(11));
        for (String report : reports) {
            assertTrue(report.contains("saved in a member variable"), report);
        }
    }

    @Test
    void aClickContextIsRefusedByARenderMethodEvenDuringItsOwnPass() {
        openClick();
        long context = clickContext();

        HostFunctions.OverlayRenderContext_screen_width(context);

        List<String> reports = drain();
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).contains("OverlayRenderContext.screen_width"), reports.get(0));
        assertTrue(GrugOverlay.isOpen(), "The refused call left the click pass open.");
        assertFalse(GrugOverlay.closeClick(), "It did not take the press.");
    }

    @Test
    void aRenderContextIsRefusedByAClickMethodEvenDuringItsOwnPass() {
        openRender();
        long context = renderContext();

        HostFunctions.OverlayClickContext_take(context);

        List<String> reports = drain();
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).contains("OverlayClickContext.take"), reports.get(0));
        assertTrue(GrugOverlay.closeRender().boxes().isEmpty());
    }

    @Test
    void overlaySupportedStartsFalseAndStaysTrueOnceNoted() {
        assertFalse(HostFunctions.Test_overlay_supported(0));
        GrugOverlay.noteSupported();
        assertTrue(HostFunctions.Test_overlay_supported(0));
    }

    @Test
    void overlayDrawnStartsFalseAndStaysTrueOnceNoted() {
        GrugOverlay.screenOpened();
        assertFalse(HostFunctions.TestTickContext_overlay_drawn(GrugTestContexts.tick()));
        GrugOverlay.noteDrawn();
        assertTrue(HostFunctions.TestTickContext_overlay_drawn(GrugTestContexts.tick()));
    }

    @Test
    void aDrawnMarkIsClearedWhenAnotherModsOverlayIsAskedFor() {
        // The client of a server-driven run is asked about one mod's overlay after another, and a
        // frame that drew the first mod's overlay says nothing about the second one's.
        GrugTestState.currentTestMod = "coverage";
        GrugOverlay.noteDrawn();
        assertTrue(GrugOverlay.drawnForTest("coverage"), "the same mod keeps its mark");
        assertFalse(GrugOverlay.drawnForTest("jei"), "another mod starts from a clean mark");
        assertEquals("jei", GrugTestState.currentTestMod);
        GrugTestState.currentTestMod = null;
    }

    @Test
    void aNewlyOpenedScreenHasNotBeenDrawnYet() {
        GrugOverlay.screenOpened();
        GrugOverlay.noteDrawn();
        assertTrue(GrugOverlay.overlayDrawn());

        // An earlier test's screen was drawn, but the one that just opened has not been, so a test
        // that opened its own screen has to wait for a frame instead of reading the old mark.
        GrugOverlay.screenOpened();
        assertFalse(GrugOverlay.overlayDrawn());
    }

    @Test
    void overlayFirstFrameClearedRecordsWhetherTheMarkWasSetWhenTheScreenFirstDrew() {
        GrugTestState.currentTestMod = null;
        long context = GrugTestContexts.tick();
        GrugOverlay.screenOpened();
        Object screen = new Object();
        testScreenIdentity = GrugTestScreens.identityOf(screen);

        // Before the screen's first frame the record says nothing, so this is not read as clean.
        assertFalse(
                HostFunctions.TestTickContext_overlay_first_frame_cleared(context),
                "no frame of the screen has begun yet");

        // A hook that ran before the first frame left the mark clear when the frame began.
        GrugOverlay.noteFrame(screen);
        assertTrue(HostFunctions.TestTickContext_overlay_first_frame_cleared(context));

        // A new screen whose hook never ran has drawn no frame yet, so the record
        // still describes the first screen, and a read that names the new one must not take it.
        Object reopened = new Object();
        testScreenIdentity = GrugTestScreens.identityOf(reopened);
        assertFalse(
                HostFunctions.TestTickContext_overlay_first_frame_cleared(context),
                "the first screen's record is not about the screen open now");

        // Once the reopened screen draws its first frame, that frame began with the previous
        // screen's mark, which is what a forwarded test asserts against.
        GrugOverlay.noteDrawn();
        GrugOverlay.noteFrame(reopened);
        assertFalse(HostFunctions.TestTickContext_overlay_first_frame_cleared(context));
        GrugTestState.currentTestMod = null;
    }

    private static long keyContext() {
        return GrugEntities.addEntity(GrugEntityType.OverlayKeyContext, GrugOverlay.context());
    }

    @Test
    void aKeyContextAnswersItsKeyAndTakesIt() {
        GrugOverlay.openKey(79, 0, true, false, false);
        long context = keyContext();

        assertTrue(GrugOverlay.isKey());
        assertFalse(GrugOverlay.isClick(), "A key pass is not a click pass.");
        assertEquals(79, HostFunctions.OverlayKeyContext_key(context));
        assertTrue(HostFunctions.OverlayKeyContext_ctrl(context));
        assertFalse(HostFunctions.OverlayKeyContext_shift(context));
        HostFunctions.OverlayKeyContext_take(context);

        assertTrue(drain().isEmpty(), "A legal key pass reports nothing.");
        assertTrue(GrugOverlay.closeKey(), "The key was taken.");
        assertFalse(GrugOverlay.isOpen());
    }

    @Test
    void aKeyContextSaysWhetherShiftWasHeld() {
        GrugOverlay.openKey(263, 0, false, true, false);
        long context = keyContext();

        assertTrue(HostFunctions.OverlayKeyContext_shift(context));
        assertFalse(HostFunctions.OverlayKeyContext_ctrl(context));
        assertFalse(GrugOverlay.closeKey());
    }

    @Test
    void aKeyThatIsNotTakenIsNotReportedTaken() {
        GrugOverlay.openKey(80, 0, false, false, false);
        assertFalse(HostFunctions.OverlayKeyContext_ctrl(keyContext()));
        assertFalse(GrugOverlay.closeKey());
    }

    @Test
    void aKeyContextAnswersTheCharacterItTypedAndWhetherItIsARepeat() {
        GrugOverlay.openKey(0, 59, false, false, true);
        long context = keyContext();

        assertEquals(0, HostFunctions.OverlayKeyContext_key(context), "A ; has no key number.");
        assertEquals(59, HostFunctions.OverlayKeyContext_character(context));
        assertTrue(HostFunctions.OverlayKeyContext_repeat(context));
        assertFalse(HostFunctions.OverlayKeyContext_ctrl(context));
        assertFalse(GrugOverlay.closeKey(), "Reading the context did not take it.");
    }

    @Test
    void onlyAPrintableCharacterIsTypedText() {
        assertEquals(59, GrugOverlay.characterCode(';'));
        assertEquals(64, GrugOverlay.characterCode('@'));
        assertEquals(32, GrugOverlay.characterCode(' '));
        assertEquals('a', GrugOverlay.characterCode('a'));
        assertEquals(0, GrugOverlay.characterCode(0));
        assertEquals(0, GrugOverlay.characterCode(8));
        assertEquals(0, GrugOverlay.characterCode(31));
        assertEquals(0, GrugOverlay.characterCode(127));
    }

    @Test
    void aSurrogateIsHalfACodePointAndIsNotTypedText() {
        // A character above the Basic Multilingual Plane arrives as two surrogate events on every
        // loader (1.20.6 splits the code point itself, LWJGL 2 delivers one), and the grug function
        // from_character refuses a surrogate, so neither half is delivered. The character either
        // side of the range is a whole character and stays (#1741).
        assertEquals(0xD7FF, GrugOverlay.characterCode(0xD7FF));
        assertEquals(0, GrugOverlay.characterCode(0xD800));
        assertEquals(0, GrugOverlay.characterCode(0xDBFF));
        assertEquals(0, GrugOverlay.characterCode(0xDC00));
        assertEquals(0, GrugOverlay.characterCode(0xDFFF));
        assertEquals(0xE000, GrugOverlay.characterCode(0xE000));
    }

    @Test
    void aCharacterThatAltGrProducesIsNotAChord() {
        // Windows reports an AltGr press as control and alt together (it sends a spurious left
        // control down beside the right alt, and GLFW keeps both bits on the character event), so a
        // German @ or a French ~ reaches an overlay with control held. It is the character of the
        // layout and is typed, not a chord (#1741).
        assertFalse(GrugOverlay.characterEventIsChord(false, false));
        assertFalse(GrugOverlay.characterEventIsChord(false, true));
        assertTrue(GrugOverlay.characterEventIsChord(true, false));
        assertFalse(GrugOverlay.characterEventIsChord(true, true));
    }

    @Test
    void aTestsPressTypesTheCharacterItsKeyProducesWithoutShift() {
        assertEquals('a', GrugOverlay.typedCharacterFor('A'));
        assertEquals('z', GrugOverlay.typedCharacterFor('Z'));
        assertEquals('7', GrugOverlay.typedCharacterFor('7'));
        assertEquals(32, GrugOverlay.typedCharacterFor(32));
        assertEquals(59, GrugOverlay.typedCharacterFor(59));
        assertEquals(64, GrugOverlay.typedCharacterFor(64));
        assertEquals(0, GrugOverlay.typedCharacterFor(8));
    }

    @Test
    void aShiftedTestsPressTypesTheCharacterShiftPutsOnTheKey() {
        // Shift changes the character as a real shift press does: a letter becomes its upper case
        // letter, and a digit or punctuation key becomes the symbol above it on a US keyboard. A
        // press of M with shift must not deliver the pair key 77 and character m, which no keyboard
        // produces (#1748).
        assertEquals('M', GrugOverlay.typedCharacterFor('M', true));
        assertEquals('m', GrugOverlay.typedCharacterFor('M', false));
        assertEquals('!', GrugOverlay.typedCharacterFor('1', true));
        assertEquals('@', GrugOverlay.typedCharacterFor('2', true));
        assertEquals(':', GrugOverlay.typedCharacterFor(';', true));
        assertEquals('~', GrugOverlay.typedCharacterFor('`', true));
        assertEquals('|', GrugOverlay.typedCharacterFor('\\', true));
        assertEquals('"', GrugOverlay.typedCharacterFor('\'', true));
        assertEquals(
                '!', GrugOverlay.typedCharacterFor('!', true), "A shifted character stays itself.");
        assertEquals(
                ' ',
                GrugOverlay.typedCharacterFor(' ', true),
                "Shift keeps the space bar's space.");
        assertEquals(0, GrugOverlay.typedCharacterFor(8, true));
        assertEquals(0, GrugOverlay.typedCharacterFor(259, true));
    }

    @Test
    void aKeyMethodOutsideAKeyPassIsRefused() {
        GrugOverlay.openKey(79, 0, true, false, false);
        long context = keyContext();
        GrugOverlay.closeKey();

        HostFunctions.OverlayKeyContext_key(context);
        HostFunctions.OverlayKeyContext_character(context);
        HostFunctions.OverlayKeyContext_ctrl(context);
        HostFunctions.OverlayKeyContext_shift(context);
        HostFunctions.OverlayKeyContext_repeat(context);
        HostFunctions.OverlayKeyContext_take(context);

        List<String> reports = drain();
        assertEquals(6, reports.size());
        assertTrue(reports.get(0).contains("OverlayKeyContext.key"), reports.get(0));
        assertTrue(reports.get(1).contains("OverlayKeyContext.character"), reports.get(1));
        assertTrue(reports.get(3).contains("OverlayKeyContext.shift"), reports.get(3));
        assertTrue(reports.get(4).contains("OverlayKeyContext.repeat"), reports.get(4));
        assertTrue(reports.get(5).contains("OverlayKeyContext.take"), reports.get(5));
    }

    @Test
    void aKeyContextIsRefusedByAClickMethodAndTheOtherWayRound() {
        GrugOverlay.openKey(79, 0, false, false, false);
        long context = keyContext();
        HostFunctions.OverlayClickContext_take(context);
        assertEquals(1, drain().size());
        assertFalse(GrugOverlay.closeKey(), "The click method did not take the key.");

        openClick();
        HostFunctions.OverlayKeyContext_take(clickContext());
        assertEquals(1, drain().size());
        assertFalse(GrugOverlay.closeClick());
    }

    @Test
    void passesCannotBeClosedAsAnotherKind() {
        GrugOverlay.openKey(79, 0, false, false, false);
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeClick);
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeRender);
        GrugOverlay.closeKey();
        openClick();
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeKey);
    }

    @Test
    void onlyALetterOrADigitKeyNameIsAKeyCode() {
        assertEquals('O', GrugOverlay.keyCodeForName("O"));
        assertEquals('O', GrugOverlay.keyCodeForName("o"));
        assertEquals('7', GrugOverlay.keyCodeForName("7"));
        assertEquals(32, GrugOverlay.keyCodeForName("SPACE"));
        assertEquals(8, GrugOverlay.keyCodeForName("BACK"));
        assertEquals(-1, GrugOverlay.keyCodeForName(null));
        assertEquals(-1, GrugOverlay.keyCodeForName("NUMPAD7"));
        assertEquals(-1, GrugOverlay.keyCodeForName(""));
        assertEquals(-1, GrugOverlay.keyCodeForName("-"));
        assertEquals(-1, GrugOverlay.keyCodeForName("@"));
        assertEquals(-1, GrugOverlay.keyCodeForName("["));
        assertEquals(-1, GrugOverlay.keyCodeForName("/"));
        assertEquals(-1, GrugOverlay.keyCodeForName(":"));

        assertEquals(256, GrugOverlay.keyCodeForName("ESCAPE"));
        assertEquals(257, GrugOverlay.keyCodeForName("RETURN"));
        assertEquals(260, GrugOverlay.keyCodeForName("INSERT"));
        assertEquals(261, GrugOverlay.keyCodeForName("DELETE"));
        assertEquals(262, GrugOverlay.keyCodeForName("RIGHT"));
        assertEquals(263, GrugOverlay.keyCodeForName("LEFT"));
        assertEquals(264, GrugOverlay.keyCodeForName("DOWN"));
        assertEquals(265, GrugOverlay.keyCodeForName("UP"));
        assertEquals(266, GrugOverlay.keyCodeForName("PRIOR"));
        assertEquals(267, GrugOverlay.keyCodeForName("NEXT"));
        assertEquals(268, GrugOverlay.keyCodeForName("HOME"));
        assertEquals(269, GrugOverlay.keyCodeForName("END"));

        // Every key the API names round-trips through the name a loader that numbers its keys looks
        // up, so the gate covers all twelve without a game run. 258 and 259 are the two GLFW codes
        // in that range that the API does not name (#1748).
        for (int code = 256; code <= 269; code++) {
            if (code == 258 || code == 259) {
                assertFalse(GrugOverlay.isNamedKey(code), "Key " + code + " is not named.");
                continue;
            }
            assertEquals(
                    code,
                    GrugOverlay.keyCodeForName(GrugOverlay.keyNameForCode(code)),
                    "Key " + code + ".");
        }
    }

    @Test
    void onlyAKeyWithNoCharacterOfItsOwnIsANamedKey() {
        for (int code = 256; code <= 269; code++) {
            // Tab and backspace are the two GLFW codes in that range that no overlay is given:
            // backspace is 8 in the API and tab is not a key a text field reads.
            boolean expected = code != 258 && code != 259;
            assertEquals(expected, GrugOverlay.isNamedKey(code), "Key " + code + ".");
        }
        assertFalse(GrugOverlay.isNamedKey(8));
        assertFalse(GrugOverlay.isNamedKey(76));
        assertFalse(GrugOverlay.isNamedKey(270));
    }

    @Test
    void aScreenKeyIsAWholeNumberFromZeroUp() {
        assertEquals(null, HostFunctions.screenKeyProblem(79));
        assertTrue(HostFunctions.screenKeyProblem(Double.NaN).contains("whole number"));
        assertTrue(HostFunctions.screenKeyProblem(-1).contains("whole number"));
        assertTrue(HostFunctions.screenKeyProblem(79.5).contains("whole number"));
    }

    @Test
    void anAltgrPressRefusesANumberThatTypesNoCharacter() {
        assertEquals(null, HostFunctions.screenAltGrProblem(64));
        assertEquals(null, HostFunctions.screenAltGrProblem('A'));
        assertEquals(null, HostFunctions.screenAltGrProblem(32));
        // A key with no character of its own is a key press for press_screen_key, and an AltGr
        // press of it types nothing, so the AltGr entry refuses it (#2026).
        assertTrue(HostFunctions.screenAltGrProblem(8).contains("types no character"));
        assertTrue(HostFunctions.screenAltGrProblem(256).contains("types no character"));
        assertTrue(HostFunctions.screenAltGrProblem(0).contains("types no character"));
        assertTrue(HostFunctions.screenAltGrProblem(Double.NaN).contains("whole number"));
    }

    private static void openScroll(double delta) {
        GrugOverlay.openScroll(426, 240, 125, 37, 176, 166, 310, 12, delta);
    }

    private static long scrollContext() {
        return GrugEntities.addEntity(GrugEntityType.OverlayScrollContext, GrugOverlay.context());
    }

    @Test
    void aScrollContextAnswersTheScreensNumbersAndTheWheelAndTakesIt() {
        openScroll(-1.5);
        long context = scrollContext();

        assertTrue(GrugOverlay.isScroll());
        assertFalse(GrugOverlay.isClick(), "A scroll pass is not a click pass.");
        assertFalse(GrugOverlay.isKey(), "A scroll pass is not a key pass.");
        assertEquals(426, HostFunctions.OverlayScrollContext_screen_width(context));
        assertEquals(240, HostFunctions.OverlayScrollContext_screen_height(context));
        assertEquals(125, HostFunctions.OverlayScrollContext_gui_left(context));
        assertEquals(37, HostFunctions.OverlayScrollContext_gui_top(context));
        assertEquals(176, HostFunctions.OverlayScrollContext_gui_width(context));
        assertEquals(166, HostFunctions.OverlayScrollContext_gui_height(context));
        assertEquals(310, HostFunctions.OverlayScrollContext_mouse_x(context));
        assertEquals(12, HostFunctions.OverlayScrollContext_mouse_y(context));
        assertEquals(-1.5, HostFunctions.OverlayScrollContext_delta(context));
        HostFunctions.OverlayScrollContext_take(context);

        assertTrue(drain().isEmpty(), "A legal scroll pass reports nothing.");
        assertTrue(GrugOverlay.closeScroll(), "The scroll was taken.");
        assertFalse(GrugOverlay.isOpen());
        assertEquals(0.0, GrugOverlay.scrollDelta(), "The wheel is forgotten with the pass.");
    }

    @Test
    void aScrollThatIsNotTakenIsNotReportedTaken() {
        openScroll(1);
        assertEquals(1, HostFunctions.OverlayScrollContext_delta(scrollContext()));
        assertFalse(GrugOverlay.closeScroll());
    }

    @Test
    void aScrollMethodOutsideAScrollPassIsRefused() {
        openScroll(1);
        long context = scrollContext();
        GrugOverlay.closeScroll();

        HostFunctions.OverlayScrollContext_screen_width(context);
        HostFunctions.OverlayScrollContext_screen_height(context);
        HostFunctions.OverlayScrollContext_gui_left(context);
        HostFunctions.OverlayScrollContext_gui_top(context);
        HostFunctions.OverlayScrollContext_gui_width(context);
        HostFunctions.OverlayScrollContext_gui_height(context);
        HostFunctions.OverlayScrollContext_mouse_x(context);
        HostFunctions.OverlayScrollContext_mouse_y(context);
        HostFunctions.OverlayScrollContext_delta(context);
        HostFunctions.OverlayScrollContext_take(context);

        List<String> reports = drain();
        assertEquals(10, reports.size());
        assertTrue(reports.get(0).contains("OverlayScrollContext.screen_width"), reports.get(0));
        assertTrue(reports.get(9).contains("OverlayScrollContext.take"), reports.get(9));
    }

    @Test
    void aScrollContextIsRefusedByOtherPassesMethodsAndTheOtherWayRound() {
        openScroll(1);
        long context = scrollContext();
        HostFunctions.OverlayClickContext_take(context);
        HostFunctions.OverlayKeyContext_take(context);
        assertEquals(2, drain().size());
        assertFalse(GrugOverlay.closeScroll(), "Another pass's take did not take the scroll.");

        openClick();
        HostFunctions.OverlayScrollContext_take(clickContext());
        assertEquals(1, drain().size());
        assertFalse(GrugOverlay.closeClick());

        openRender();
        HostFunctions.OverlayScrollContext_delta(renderContext());
        assertEquals(1, drain().size());
    }

    @Test
    void passesCannotBeClosedAsAScrollPassOrTheOtherWayRound() {
        openScroll(1);
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeClick);
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeKey);
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeRender);
        GrugOverlay.closeScroll();
        openClick();
        org.junit.jupiter.api.Assertions.assertThrows(
                RuntimeException.class, GrugOverlay::closeScroll);
    }

    @Test
    void aScreenScrollNeedsAFinitePositionAndDelta() {
        assertEquals(null, HostFunctions.screenScrollProblem(10, 20, -1));
        assertEquals(null, HostFunctions.screenScrollProblem(10, 20, 0.5));
        assertTrue(HostFunctions.screenScrollProblem(Double.NaN, 0, 1).contains("position"));
        assertTrue(
                HostFunctions.screenScrollProblem(0, Double.POSITIVE_INFINITY, 1)
                        .contains("position"));
        assertTrue(HostFunctions.screenScrollProblem(0, 0, Double.NaN).contains("delta"));
    }
}
