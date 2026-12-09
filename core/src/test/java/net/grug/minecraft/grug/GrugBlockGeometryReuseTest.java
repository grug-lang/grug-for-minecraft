package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Drives the sequence 1.20.6 runs for a block that declared {@code set_frame_render_bounds}: the
 * game's cull asks {@code render_bounds()} through {@link GrugBlockGeometry#renderBounds}, and the
 * frame pass the game runs right after that must reuse the answer instead of asking again (#3042).
 * The same frame pass asks the block entity which handle it still owns after the bounds pass,
 * because that pass can destroy its own entity (#3098).
 *
 * <p>The script makes its two answers disagree, which a real declaration can, because it reads
 * state: it declares a box on its first call and declares nothing on every later call. One ask
 * therefore draws the declared volume and two asks draw nothing, so the fix is observed through the
 * geometry the pass returns instead of a counter the test keeps itself. Each ask also prints, which
 * is how the test counts the asks.
 */
class GrugBlockGeometryReuseTest {

    /**
     * A block entity whose declaration changes between calls: the first call declares the volume
     * the frame pass draws, and every later call declares nothing.
     */
    private static final String CHANGING_DECLARATION =
            "asks: number = 0\n"
                + "\n"
                + "export render_frame(ctx: RenderFrameContext) {\n"
                + "    ctx.draw_box(r\"assets/grug/textures/block/reuse.png\", 0.0, 0.0, 0.0, 1.0,"
                + " 1.0, 1.0)\n"
                + "}\n"
                + "\n"
                + "export render_bounds(ctx: RenderBoundsContext) {\n"
                + "    asks = asks + 1\n"
                + "    print(\"declaration\")\n"
                + "    if asks == 1 {\n"
                + "        ctx.declare(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)\n"
                + "    }\n"
                + "}\n";

    /**
     * A block entity whose declaration always covers the block and whose frame export draws
     * nothing. Used as the handle the bounds pass runs on, so a pass that reached the frame export
     * with that handle would draw nothing even when the handle read after the pass would.
     */
    private static final String SILENT_FRAME =
            "export render_bounds(ctx: RenderBoundsContext) {\n"
                    + "    ctx.declare(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)\n"
                    + "}\n";

    /** The block this test drives, so a declared box can be checked in world space. */
    private static final double BLOCK_X = 10.0;

    private static final double BLOCK_Y = 64.0;

    private static final double BLOCK_Z = -3.0;

    /**
     * A one-pixel PNG, because the compiler refuses a {@code draw_box} whose texture is not in the
     * mod. The JVM never loads it: a frame pass records the path the loader would draw with.
     */
    private static final byte[] A_PNG = {
        (byte) 0x89,
        0x50,
        0x4E,
        0x47,
        0x0D,
        0x0A,
        0x1A,
        0x0A,
        0x00,
        0x00,
        0x00,
        0x0D,
        0x49,
        0x48,
        0x44,
        0x52,
        0x00,
        0x00,
        0x00,
        0x01,
        0x00,
        0x00,
        0x00,
        0x01,
        0x08,
        0x06,
        0x00,
        0x00,
        0x00,
        0x1F,
        0x15,
        (byte) 0xC4,
        (byte) 0x89,
        0x00,
        0x00,
        0x00,
        0x0A,
        0x49,
        0x44,
        0x41,
        0x54,
        0x78,
        (byte) 0x9C,
        0x63,
        0x00,
        0x01,
        0x00,
        0x00,
        0x05,
        0x00,
        0x01,
        0x0D,
        0x0A,
        0x2D,
        (byte) 0xB4,
        0x00,
        0x00,
        0x00,
        0x00,
        0x49,
        0x45,
        0x4E,
        0x44,
        (byte) 0xAE,
        0x42,
        0x60,
        (byte) 0x82
    };

    @TempDir static Path mods;

    private static long savedStatePtr;

    private static long fileId;

    private static long silentFileId;

    private static long boundsFnId;

    private static long frameFnId;

    private static Object savedAdapter;

    @BeforeAll
    static void bootAStateWithAChangingDeclaration()
            throws IOException, ReflectiveOperationException {
        savedStatePtr = Grug.statePtr;
        Path code = Files.createDirectories(mods.resolve("reuse").resolve("code"));
        Files.write(
                code.resolve("reuse-BlockEntity.grug"),
                CHANGING_DECLARATION.getBytes(StandardCharsets.UTF_8));
        Files.write(
                code.resolve("silent-BlockEntity.grug"),
                SILENT_FRAME.getBytes(StandardCharsets.UTF_8));
        Path texture =
                Files.createDirectories(
                        mods.resolve("reuse").resolve("assets/grug/textures/block"));
        Files.write(texture.resolve("reuse.png"), A_PNG);
        installModsAdapter();
        Grug.init(modApiJson(), mods.toFile());
        assertNotEquals(0, Grug.statePtr, "the grug state did not come up");

        fileId = compile("reuse-BlockEntity.grug");
        silentFileId = compile("silent-BlockEntity.grug");
        boundsFnId = Grug.getExportFnId("BlockEntity", "render_bounds");
        frameFnId = Grug.getExportFnId("BlockEntity", "render_frame");
        assertNotEquals(
                Grug.INVALID_GRUG_EXPORT_FN_ID, boundsFnId, "render_bounds did not resolve");
        assertNotEquals(Grug.INVALID_GRUG_EXPORT_FN_ID, frameFnId, "render_frame did not resolve");
    }

    @AfterAll
    static void restoreTheState() throws ReflectiveOperationException {
        GrugEntities.endTestEntities();
        Grug.statePtr = savedStatePtr;
        adapterField().set(null, savedAdapter);
    }

    @BeforeEach
    void forgetWhatTheLastTestPrintedAndCreated() {
        GrugEntities.endTestEntities();
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.clear();
        }
    }

    @Test
    void theCullAndThePassAfterItAskTheDeclarationOnce() {
        long entity = GrugEntities.createTestEntity(fileId);
        HandleOwner owner = new HandleOwner(entity);

        GrugRenderBounds.Box union =
                GrugBlockGeometry.renderBounds(
                        entity, owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z);

        assertNotNull(union, "the cull's answer is the box the declaration made");
        assertEquals(BLOCK_X, union.x1, "the union is moved to the block's place");
        assertEquals(BLOCK_X + 1.0, union.x2);
        assertEquals(1, declarations(), "the cull asked once");

        GrugFrameGeometry geometry = drawFrame(owner);

        // The pass ran because it took the cull's answer. A second ask would have declared nothing,
        // so the old code returns no geometry here: this is the assertion that fails without the
        // fix.
        assertEquals(1, geometry.draws().size(), "the frame pass drew the declared volume");
        GrugBoxDraw box = (GrugBoxDraw) geometry.draws().get(0);
        assertEquals(1.0, box.x2(), "and it drew the volume the cull declared");
        assertEquals(1, declarations(), "one frame asks render_bounds() once, not twice");
    }

    @Test
    void aFramePassWithNoCullBeforeItDeclaresForItself() {
        // Every loader but 1.20.6 culls the pass itself, so the pass is the only ask. The
        // declaration's first call declares the box, and the pass must draw it.
        long entity = GrugEntities.createTestEntity(fileId);

        GrugFrameGeometry geometry = drawFrame(new HandleOwner(entity));

        assertEquals(1, geometry.draws().size(), "the pass drew what it asked for itself");
        assertEquals(1, declarations(), "the pass asked the declaration exactly once");
    }

    @Test
    void aCullWhosePassNeverRanIsReplacedByTheNextFramesCull() {
        long entity = GrugEntities.createTestEntity(fileId);
        HandleOwner owner = new HandleOwner(entity);

        // Frame one: the cull declares the box, and the game culls the entity, so no pass runs.
        assertNotNull(
                GrugBlockGeometry.renderBounds(
                        entity, owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(1, declarations());

        // Frame two: the cull asks again and this call declares nothing.
        assertNull(
                GrugBlockGeometry.renderBounds(
                        entity, owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z),
                "the second call declares nothing");
        assertEquals(2, declarations());

        // The pass reads frame two's answer, not the culled frame's box. A kept answer that
        // survived the second cull would draw here, a frame late.
        GrugFrameGeometry geometry = drawFrame(owner);

        assertTrue(geometry.draws().isEmpty(), "the culled frame's box is not drawn a frame late");
        assertEquals(2, declarations(), "the pass reused the second cull's answer");
    }

    @Test
    void aReusedHandleDoesNotTakeTheDeadEntitysBox() {
        // A removed entity's handle can be reused by a new entity, and the new one may have no
        // bounds declaration at all. The box was kept for the object that declared it, so the new
        // object at the same handle must declare for itself and draw nothing, rather than drawing
        // inside the dead entity's volume.
        long entity = GrugEntities.createTestEntity(fileId);
        HandleOwner deadEntity = new HandleOwner(entity);
        HandleOwner reusedEntity = new HandleOwner(entity);

        assertNotNull(
                GrugBlockGeometry.renderBounds(
                        entity, deadEntity, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(1, declarations());

        GrugFrameGeometry geometry = drawFrame(reusedEntity);

        assertTrue(
                geometry.draws().isEmpty(),
                "the new entity at the dead one's handle drew inside its box");
        assertEquals(2, declarations(), "the pass declared for itself instead of taking the box");
    }

    @Test
    void aBoundsPassThatRemovesItsOwnBlockSkipsTheFramePass() {
        // A script's render_bounds() is free to place a block, and placing air at its own position
        // removes the block and destroys the entity on every loader. The frame export must not be
        // handed the handle read before the pass, which is now freed: the entity answers 0 and the
        // frame pass draws nothing.
        long entity = GrugEntities.createTestEntity(fileId);
        HandleOwner owner = new HandleOwner(entity, 0);

        GrugFrameGeometry geometry = drawFrame(owner);

        assertTrue(
                geometry.draws().isEmpty(),
                "the frame pass drew for an entity its bounds pass removed");
        assertEquals(
                1,
                owner.liveReads(),
                "the frame pass must ask which handle the entity owns after the bounds pass");
        assertEquals(
                1, declarations(), "the declaration ran, so only the removal can explain no draw");
        assertFalse(
                GrugRenderPass.isOpen(),
                "A frame pass left open would make the next block's pass fail its nesting"
                        + " invariant.");
    }

    @Test
    void theFramePassRunsOnTheHandleTheEntityHasAfterTheBoundsPass() {
        // The first answer is the entity whose declaration covers the block but whose frame export
        // draws nothing. The second is the entity that draws, so a pass that calls the first handle
        // returns no geometry and only the re-read makes it draw.
        long before = GrugEntities.createTestEntity(silentFileId);
        long after = GrugEntities.createTestEntity(fileId);
        HandleOwner owner = new HandleOwner(before, after);

        GrugFrameGeometry geometry = drawFrame(owner);

        assertEquals(
                1,
                geometry.draws().size(),
                "the frame pass ran on the handle the entity owned before the bounds pass");
        assertEquals(1, owner.liveReads(), "the frame pass asks for the live handle once");
    }

    /**
     * A frame box's texture is resolved against the adapter's mods directory, which a live game
     * answers, so a proxy stands in for it here. Every other method is a mistake in this class's
     * tests.
     */
    private static void installModsAdapter() throws ReflectiveOperationException {
        Field field = adapterField();
        savedAdapter = field.get(null);
        field.set(
                null,
                Proxy.newProxyInstance(
                        GrugBlockGeometryReuseTest.class.getClassLoader(),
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
                                    "a block geometry reuse test does not ask " + method.getName());
                        }));
    }

    private static Field adapterField() throws NoSuchFieldException {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        return field;
    }

    /**
     * A stand-in for a block entity, answering the handle the frame renderer asks for before and
     * after the bounds pass.
     *
     * <p>{@code initial} is what the pass runs on, which the render path asks for on a tile that
     * has not ticked yet. {@code live} is what the tile owns after the pass, which is 0 when the
     * pass removed it. The reads are counted so a test can prove the second question was asked
     * rather than the first answer reused.
     */
    private static final class HandleOwner implements GrugEntityHolder {
        private final long initial;
        private final long live;
        private int liveReads;

        HandleOwner(long handle) {
            this(handle, handle);
        }

        HandleOwner(long initial, long live) {
            this.initial = initial;
            this.live = live;
        }

        @Override
        public long grugEntityHandle() {
            return initial;
        }

        @Override
        public long liveGrugEntityHandle() {
            liveReads++;
            return live;
        }

        int liveReads() {
            return liveReads;
        }
    }

    /** Runs the frame pass for {@code owner} with no camera, as 1.20.6 does after its cull. */
    private static GrugFrameGeometry drawFrame(HandleOwner owner) {
        return GrugBlockGeometry.drawFrame(
                owner,
                boundsFnId,
                frameFnId,
                0.0,
                0.0,
                BLOCK_X,
                BLOCK_Y,
                BLOCK_Z,
                GrugRenderBounds.View.EVERYTHING);
    }

    private static int declarations() {
        int count = 0;
        synchronized (GrugErrors.printQueue) {
            for (String line : GrugErrors.printQueue) {
                if (line.equals("declaration")) count++;
            }
        }
        return count;
    }

    /** The file id of the script this test wrote, once every script has compiled. */
    private static long compile(String file) {
        for (FileInfo info : Grug.compileAllFiles()) {
            if (info.fileName().equals(file)) {
                assertNull(info.errorString(), info.fileName() + " did not compile");
                return info.fileId();
            }
        }
        throw new AssertionError(file + " was not compiled");
    }

    /** The API file the repository keeps at its root, one level above this module. */
    private static File modApiJson() {
        File atTheWorkingDirectory = new File("../mod_api.json");
        return atTheWorkingDirectory.isFile() ? atTheWorkingDirectory : new File("mod_api.json");
    }
}
