package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Covers the two answers {@code Screenshot.same_as} gives without a drawn frame (#2085): whether
 * two captures are the same rendering, which is the exact question a golden compare asks, and the
 * report for a capture that was never read.
 *
 * <p>It also covers the capture {@code Screenshot.equals} takes before it compares (#1086): a
 * capture the adapter refused is already reported by the adapter, which its contract makes every
 * null, so the host function must not go on to read a reference directory and compare a null image,
 * and must not report a second error. See #1154.
 *
 * <p>No grug test can produce a refused capture, or an alpha-only difference of a real frame, on a
 * healthy run, so these decisions are driven from Java, the way {@code HostFunctionsStaleIdTest}
 * drives its guard.
 */
class HostFunctionsScreenshotTest {
    /** What the host function reported, in the order it reported it. */
    private final List<String> reports = new ArrayList<>();

    private Consumer<String> savedReport;
    private Object savedAdapter;

    @BeforeEach
    void installRecorder() throws Exception {
        GrugEntities.entityData.clear();
        GrugEntities.retainedFnEntities.clear();
        GrugEntities.fnEntities = GrugEntities.retainedFnEntities;
        savedReport = HostFunctions.staleIdReport;
        HostFunctions.staleIdReport = reports::add;
        savedAdapter = adapterField().get(null);
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @AfterEach
    void restoreState() throws Exception {
        HostFunctions.staleIdReport = savedReport;
        adapterField().set(null, savedAdapter);
        GrugEntities.entityData.clear();
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @Test
    void aRefusedCaptureIsNotCompared() throws Exception {
        installRecordingAdapter();
        long screenshot = GrugEntities.addEntity(GrugEntityType.Screenshot, new GrugScreenshot(0));

        // The null has to return before the mods directory is read or a reference is compared.
        HostFunctions.Screenshot_equals(screenshot, "screenshots/anything", 0, 0, 1, 1);

        assertEquals(List.of(), reports, "the adapter's own report is the only one");
    }

    @Test
    void twoCapturesOfTheSamePixelsAreTheSameRendering() {
        long one = captured(solid(4, 3, 0x102030));
        long other = captured(solid(4, 3, 0x102030));

        assertTrue(
                HostFunctions.Screenshot_same_as(one, other), "the same pixels are one rendering");
        assertEquals(List.of(), reports);
    }

    @Test
    void oneChannelOffByOneIsNotTheSameRendering() {
        BufferedImage image = solid(4, 3, 0x102030);
        image.setRGB(2, 1, 0x112030);
        long one = captured(solid(4, 3, 0x102030));
        long other = captured(image);

        // One step is under the floor change_from counts, which is exactly why this answer exists.
        assertFalse(
                HostFunctions.Screenshot_same_as(one, other),
                "a one-step channel difference is a different rendering");
    }

    @Test
    void alphaAloneIsNotADifference() {
        BufferedImage transparent = solid(4, 3, 0x102030);
        transparent.setRGB(1, 2, 0x00102030);
        long one = captured(solid(4, 3, 0x102030));
        long other = captured(transparent);

        // A capture is judged on its RGB alone, as GrugScreenshots.verify judges a reference.
        assertTrue(
                HostFunctions.Screenshot_same_as(one, other),
                "alpha is ignored, as a golden comparison ignores it");
    }

    @Test
    void twoRectanglesOfDifferentHeightsAreNotTheSameRendering() {
        long small = captured(solid(4, 3, 0x102030));
        long tall = captured(solid(4, 5, 0x102030));

        // The question is whether the rectangles are one rendering, so a size mismatch answers no,
        // where change_from reports the two rectangles as a mistake.
        assertFalse(
                HostFunctions.Screenshot_same_as(small, tall),
                "different sizes are not one rectangle");
        assertEquals(List.of(), reports, "a size mismatch is an answer, not a report");
    }

    @Test
    void twoRectanglesOfDifferentWidthsAreNotTheSameRendering() {
        long narrow = captured(solid(4, 3, 0x102030));
        long wide = captured(solid(5, 3, 0x102030));

        // A width mismatch alone is enough, and it is the size check's other half: a rule that
        // only compared heights would call these two one rectangle.
        assertFalse(
                HostFunctions.Screenshot_same_as(narrow, wide),
                "different widths are not one rectangle");
        assertEquals(List.of(), reports, "a size mismatch is an answer, not a report");
    }

    @Test
    void anUncapturedScreenshotIsReported() throws Exception {
        installRecordingAdapter();
        long neverRead = GrugEntities.addEntity(GrugEntityType.Screenshot, new GrugScreenshot(0));
        long read = captured(solid(4, 3, 0x102030));
        String message =
                "Screenshot.same_as: both screenshots have to be captured first, with"
                        + " Screenshot.capture, before they can be compared.";

        // Either side may be the one that was never read, and both are reported the same way.
        assertFalse(
                HostFunctions.Screenshot_same_as(neverRead, read),
                "an unread capture cannot be the same rendering");
        assertEquals(List.of(message), errors());
        clearErrors();
        assertFalse(
                HostFunctions.Screenshot_same_as(read, neverRead),
                "an unread capture cannot be the same rendering");
        assertEquals(List.of(message), errors());
    }

    /** A screenshot entity holding {@code image} as the rectangle it read. */
    private static long captured(BufferedImage image) {
        return GrugEntities.addEntity(GrugEntityType.Screenshot, new GrugScreenshot(0, image));
    }

    private static BufferedImage solid(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    /**
     * The reports the host function error queue holds, which is where a report outside a call goes.
     */
    private static List<String> errors() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            return new ArrayList<>(GrugErrors.runtimeErrorQueue);
        }
    }

    /** Empties the host function error queue, so the next call's reports can be read alone. */
    private static void clearErrors() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    /** An adapter that answers every call with a default, so a report can reach logError. */
    private void installRecordingAdapter() throws Exception {
        adapterField()
                .set(
                        null,
                        proxy(
                                (proxy, method, args) -> {
                                    Class<?> answer = method.getReturnType();
                                    if (answer == long.class) return 0L;
                                    if (answer == int.class) return 0;
                                    if (answer == double.class) return 0.0;
                                    if (answer == boolean.class) return false;
                                    return null;
                                }));
    }

    private static Field adapterField() throws NoSuchFieldException {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        return field;
    }

    private ModLoaderAdapter proxy(InvocationHandler handler) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        handler);
    }
}
