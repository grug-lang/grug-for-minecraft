package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Covers the methods a render pass reaches through the context its export is handed.
 *
 * <p>The point of the context is that it can only be used while the export it was passed to is
 * running. A script that saves it in a member variable and uses it later is refused, and that
 * refusal is a report rather than a silent no-op. The refusal is a mod-tree defect, which a Java
 * test can drive without a live grug state, so every method's refusal is measured here and a game
 * only has to cover the drawings themselves.
 */
class HostFunctionsRenderContextTest {

    private static final Object ITEM = new Object();

    /** The texture a draw_box call is accepted with. */
    private static final String BOX_TEXTURE = "coverage/assets/grug/textures/block/box.png";

    @TempDir Path mods;

    private Object savedAdapter;

    /**
     * A frame box's texture is resolved against the mods directory, which a live adapter answers,
     * so a proxy stands in for it here. Every other method is a mistake in this class's tests.
     */
    @BeforeEach
    void installMods() throws Exception {
        File texture = mods.resolve(BOX_TEXTURE).toFile();
        assertTrue(texture.getParentFile().mkdirs());
        Files.write(texture.toPath(), png());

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
                            if (method.getName().equals("getGrugModsDirectory")) {
                                return mods.toFile();
                            }
                            if (method.getName().equals("logError")) return null;
                            throw new AssertionError(
                                    "a render context test does not ask "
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
        if (GrugRenderPass.isFrame()) {
            GrugRenderPass.closeFrame();
        } else if (GrugRenderPass.isOpen()) {
            GrugRenderPass.close();
        }
        GrugEntities.entityData.clear();
        drain();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static long contextId() {
        return GrugEntities.addEntity(GrugEntityType.RenderContext, GrugRenderPass.context());
    }

    @Test
    void aChunkContextDrawsABox() {
        GrugRenderPass.open();
        long context = contextId();

        HostFunctions.RenderContext_draw_box(context, 0.25, 0.25, 0.25, 0.75, 0.75, 0.75);

        assertTrue(drain().isEmpty(), "A legal draw reports nothing.");
        assertEquals(1, GrugRenderPass.close().boxes().size());
    }

    @Test
    void aFrameContextDrawsAStackAndAnswersTheFramesNumbers() {
        long item = GrugEntities.addEntity(GrugEntityType.Item, ITEM);
        GrugRenderPass.openFrame(0.25, 270.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_item(context, item, 2, 7, 0.25, 0.5, 0.75);

        assertEquals(0.25, HostFunctions.RenderFrameContext_partial_tick(context));
        assertEquals(270.0, HostFunctions.RenderFrameContext_camera_yaw(context));
        assertTrue(drain().isEmpty());
        GrugItemDraw draw = (GrugItemDraw) GrugRenderPass.closeFrame().draws().get(0);
        assertEquals(ITEM, draw.item());
        assertEquals(2, draw.damage());
        assertEquals(7, draw.count());
    }

    @Test
    void aFrameLiquidIsRefusedWhenItsNameOrBoxIsWrong() {
        GrugRenderPass.openFrame(0.25, 270.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_liquid(context, "minecraft:stone", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_liquid(context, "minecraft:lava", 1, 0, 0, 0, 1, 1);

        List<String> reports = drain();
        assertEquals(2, reports.size(), "Both refusals are reported.");
        assertTrue(reports.get(0).contains("is not a liquid"), reports.get(0));
        assertTrue(reports.get(1).contains("right way round"), reports.get(1));
        assertTrue(
                GrugRenderPass.closeFrame().draws().isEmpty(), "A refused liquid draws nothing.");
    }

    @Test
    void aFrameContextDrawsABoxWithAModsTexture() {
        GrugRenderPass.openFrame(0.25, 270.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_box(
                context, BOX_TEXTURE, 0.25, -1.0, 0.25, 0.75, 0.0, 0.75);

        assertTrue(drain().isEmpty(), "A legal draw reports nothing.");
        GrugBoxDraw draw = (GrugBoxDraw) GrugRenderPass.closeFrame().draws().get(0);
        assertEquals(BOX_TEXTURE, draw.texture());
        assertEquals(-1.0, draw.y1());
        assertEquals(1, draw.cubesY(), "The one-block shaft is one cube tall.");
    }

    @Test
    void aFrameBoxIsRefusedWhenItsTextureOrCornersAreWrong() {
        GrugRenderPass.openFrame(0.25, 270.0);
        long context = contextId();

        // No mod name before assets/: the resource is not one the compiler rewrote.
        HostFunctions.RenderFrameContext_draw_box(
                context, "assets/grug/textures/block/box.png", 0, 0, 0, 1, 1, 1);
        // A file the mod does not ship.
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/missing.png", 0, 0, 0, 1, 1, 1);
        // One inverted pair on each axis.
        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 1, 0, 0, 0, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 0, 1, 0, 1, 0, 1);
        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 0, 0, 1, 1, 1, 0);

        List<String> reports = drain();
        assertEquals(5, reports.size(), "Every refusal is reported.");
        assertTrue(reports.get(0).contains("not a file under assets"), reports.get(0));
        assertTrue(reports.get(1).contains("not a file the mod ships"), reports.get(1));
        assertTrue(reports.get(2).contains("x1 has to be at most x2"), reports.get(2));
        assertTrue(reports.get(3).contains("y1 has to be at most y2"), reports.get(3));
        assertTrue(reports.get(4).contains("z1 has to be at most z2"), reports.get(4));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aFrameBoxTextureNeedsANamespaceAndABlockTexturesDirectory() {
        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        // No namespace after assets/, so there is no mod tree to look the file up in.
        HostFunctions.RenderFrameContext_draw_box(context, "grug/assets/box.png", 0, 0, 0, 1, 1, 1);
        // A namespace whose texture sits outside textures/block, which no block atlas stitches.
        HostFunctions.RenderFrameContext_draw_box(
                context, "grug/assets/textures/model/box.png", 0, 0, 0, 1, 1, 1);

        List<String> reports = drain();
        assertEquals(2, reports.size(), "Every refused texture is reported.");
        assertTrue(reports.get(0).contains("textures/block"), reports.get(0));
        assertTrue(reports.get(1).contains("textures/block"), reports.get(1));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aFrameBoxWithANonFiniteCornerIsRefusedAndNamesTheCorner() {
        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, Double.NaN, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, BOX_TEXTURE, 0, 0, 0, Double.POSITIVE_INFINITY, 1, 1);

        List<String> reports = drain();
        assertEquals(2, reports.size(), "Every refused box is reported.");
        assertTrue(reports.get(0).contains("finite"), reports.get(0));
        assertTrue(reports.get(1).contains("finite"), reports.get(1));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aBoundsContextDeclaresAUnionAndRefusesAnInvertedBox() {
        GrugRenderPass.openBounds();
        long context =
                GrugEntities.addEntity(
                        GrugEntityType.RenderBoundsContext, GrugRenderPass.boundsContext());

        HostFunctions.RenderBoundsContext_declare(context, 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderBoundsContext_declare(context, 0, 1, 0, 1, 0, 1);

        List<String> reports = drain();
        assertEquals(1, reports.size(), "The inverted box is the only refusal.");
        assertTrue(reports.get(0).contains("y1 has to be at most y2"), reports.get(0));
        GrugRenderBounds.Box union = GrugRenderPass.closeBounds();
        assertEquals(0.0, union.x1);
        assertEquals(
                1.0, union.y2, "The good box declared before the refused one is still the union.");
    }

    @Test
    void aFrameBoxAtTheCubeLimitIsAccepted() {
        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 0, 0, 0, 16, 16, 16);

        assertTrue(drain().isEmpty(), "A box of exactly the limit is accepted.");
        GrugBoxDraw draw = (GrugBoxDraw) GrugRenderPass.closeFrame().draws().get(0);
        assertEquals(4096, draw.cubeCount(), "16 blocks on each axis is the limit.");
    }

    @Test
    void aFrameBoxCoveringMoreCubesThanTheLimitIsRefusedAndNamesTheCount() {
        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 0, 0, 0, 17, 17, 17);

        List<String> reports = drain();
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).contains("4913"), reports.get(0));
        assertTrue(reports.get(0).contains("4096"), reports.get(0));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aFrameBoxWhoseTextureClimbsOutOfTheAssetsTreeIsRefused() {
        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/../secret.png", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, "/coverage/assets/secret.png", 0, 0, 0, 1, 1, 1);

        List<String> reports = drain();
        assertEquals(2, reports.size(), "Every refused path is reported.");
        assertTrue(reports.get(0).contains("assets tree"), reports.get(0));
        assertTrue(reports.get(1).contains("assets tree"), reports.get(1));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aFrameBoxTextureThatResolvesOutsideTheAssetsTreeIsRefused() throws IOException {
        Path secret = mods.resolve("secret.png");
        Files.write(secret, new byte[] {1});
        Path link = mods.resolve("coverage/assets/grug/textures/block/link.png");
        Files.createSymbolicLink(link, secret);

        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        // The path itself is inside the tree, and the file it names is not.
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/link.png", 0, 0, 0, 1, 1, 1);
        // A path the filesystem cannot resolve is no file either.
        HostFunctions.RenderFrameContext_draw_box(
                context, BOX_TEXTURE + "\u0000", 0, 0, 0, 1, 1, 1);

        List<String> reports = drain();
        assertEquals(2, reports.size(), "Every refused path is reported.");
        assertTrue(reports.get(0).contains("not a file the mod ships"), reports.get(0));
        assertTrue(reports.get(1).contains("not a file the mod ships"), reports.get(1));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aFrameBoxTextureHasToBeAReadablePngUnderItsModsTexturesBlock() throws IOException {
        Path item = mods.resolve("coverage/assets/grug/textures/item/tube.png");
        Files.createDirectories(item.getParent());
        Files.write(item, png());
        Path empty = mods.resolve("coverage/assets/grug/textures/block/empty.png");
        Files.write(empty, new byte[0]);
        Path text = mods.resolve("coverage/assets/grug/textures/block/text.png");
        Files.write(text, "not a png".getBytes(StandardCharsets.UTF_8));
        // A PNG whose header parses but whose image data was cut off, and a name a resource path
        // refuses before 1.20.6 could throw building its ResourceLocation.
        Path truncated = mods.resolve("coverage/assets/grug/textures/block/truncated.png");
        Files.write(truncated, Arrays.copyOf(png(), 24));
        Path upper = mods.resolve("coverage/assets/grug/textures/block/Bad.png");
        Files.write(upper, png());

        GrugRenderPass.openFrame(0.0, 0.0);
        long context = contextId();

        // A shipped PNG that is under textures/item, where no block atlas is stitched from.
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/item/tube.png", 0, 0, 0, 1, 1, 1);
        // Files under textures/block that are not a PNG this game can read.
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/empty.png", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/text.png", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/truncated.png", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/grug/textures/block/Bad.png", 0, 0, 0, 1, 1, 1);
        // The two spellings the compiler refuses, refused here before a file is opened.
        HostFunctions.RenderFrameContext_draw_box(
                context, "coverage/assets/../textures/block/box.png", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(
                context, mods.resolve(BOX_TEXTURE).toString(), 0, 0, 0, 1, 1, 1);

        List<String> reports = drain();
        assertEquals(7, reports.size(), "Every refused texture is reported.");
        assertTrue(reports.get(0).contains("textures/block"), reports.get(0));
        assertTrue(reports.get(1).contains("not a PNG this game can read"), reports.get(1));
        assertTrue(reports.get(2).contains("not a PNG this game can read"), reports.get(2));
        assertTrue(reports.get(3).contains("not a PNG this game can decode"), reports.get(3));
        assertTrue(reports.get(4).contains("has the character 'B'"), reports.get(4));
        assertTrue(reports.get(5).contains("assets tree"), reports.get(5));
        assertTrue(reports.get(6).contains("assets tree"), reports.get(6));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty(), "A refused box draws nothing.");
    }

    @Test
    void aContextSavedAfterItsPassIsRefusedByEveryMethod() {
        GrugRenderPass.openBounds();
        long bounds =
                GrugEntities.addEntity(
                        GrugEntityType.RenderBoundsContext, GrugRenderPass.boundsContext());
        GrugRenderPass.closeBounds();
        GrugRenderPass.open();
        long context = contextId();
        GrugRenderPass.close();

        HostFunctions.RenderContext_draw_box(context, 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderContext_draw_model(context, "ignored.json", 0, 0, 0, 0, 0, 0);
        HostFunctions.RenderFrameContext_draw_item(context, 1, 0, 1, 0, 0, 0);
        HostFunctions.RenderFrameContext_draw_model(context, "ignored.json", 0, 0, 0, 0, 0, 0);
        HostFunctions.RenderFrameContext_draw_liquid(context, "minecraft:water", 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_draw_box(context, BOX_TEXTURE, 0, 0, 0, 1, 1, 1);
        HostFunctions.RenderFrameContext_partial_tick(context);
        HostFunctions.RenderFrameContext_camera_yaw(context);
        HostFunctions.RenderBoundsContext_declare(bounds, 0, 0, 0, 1, 1, 1);

        List<String> reports = drain();
        assertEquals(9, reports.size(), "Every method names its own refusal.");
        assertTrue(reports.get(0).contains("RenderContext.draw_box"), reports.get(0));
        assertTrue(reports.get(1).contains("RenderContext.draw_model"), reports.get(1));
        assertTrue(reports.get(2).contains("RenderFrameContext.draw_item"), reports.get(2));
        assertTrue(reports.get(3).contains("RenderFrameContext.draw_model"), reports.get(3));
        assertTrue(reports.get(4).contains("RenderFrameContext.draw_liquid"), reports.get(4));
        assertTrue(reports.get(5).contains("RenderFrameContext.draw_box"), reports.get(5));
        assertTrue(reports.get(6).contains("RenderFrameContext.partial_tick"), reports.get(6));
        assertTrue(reports.get(7).contains("RenderFrameContext.camera_yaw"), reports.get(7));
        assertTrue(
                reports.get(8).contains("RenderBoundsContext.declare"),
                "The bounds method names its own refusal: " + reports.get(8));
        for (String report : reports) {
            assertTrue(report.contains("saved in a member variable"), report);
        }
        assertFalse(GrugRenderPass.isOpen(), "A refused call draws nothing.");
    }

    @Test
    void anIdThatIsNotAContextAtAllIsRefused() {
        GrugRenderPass.openFrame(0.0, 0.0);

        HostFunctions.RenderFrameContext_partial_tick(0);

        List<String> reports = drain();
        assertEquals(1, reports.size());
        assertTrue(reports.get(0).contains("RenderFrameContext.partial_tick"), reports.get(0));
        assertTrue(GrugRenderPass.closeFrame().draws().isEmpty());
    }

    @Test
    void expiringAContextIdMakesItUnresolvableAndAnUnknownIdIsHarmless() {
        GrugRenderPass.open();
        long context = contextId();

        GrugEntities.removeEntity(context);
        assertEquals(
                null, GrugEntities.entityData.get(context), "A spent context no longer resolves.");

        // The render pass' own cleanup can race a context the engine already removed, so removing
        // an
        // id that was never there is a no-op rather than an error.
        GrugEntities.removeEntity(0);
        assertTrue(GrugRenderPass.close().isEmpty());
    }

    /** A one-pixel PNG, which is what a draw_box texture has to be before anything is drawn. */
    private static byte[] png() throws IOException {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", bytes), "The JDK has a PNG writer.");
        return bytes.toByteArray();
    }
}
