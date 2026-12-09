package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 *
 * <p>The script makes its two answers disagree, which a real declaration can, because it reads
 * state: it declares a box on its first call and declares nothing on every later call. One ask
 * therefore draws the declared volume and two asks draw nothing, so the fix is observed through the
 * geometry the pass returns instead of a counter the test keeps itself. Each ask also prints, which
 * is how the test counts the asks.
 *
 * <p>It also pins what the pass does when its entity is gone by the time the bounds pass has run:
 * the handle is read again from the block entity rather than reused, the pass is skipped when it
 * answers zero, and a kept answer does not run a pass for a removed or replaced entity (#3098).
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
                + "    print(\"frame\")\n"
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
        Path texture =
                Files.createDirectories(
                        mods.resolve("reuse").resolve("assets/grug/textures/block"));
        Files.write(texture.resolve("reuse.png"), A_PNG);
        installModsAdapter();
        Grug.init(modApiJson(), mods.toFile());
        assertNotEquals(0, Grug.statePtr, "the grug state did not come up");

        fileId = compile("reuse-BlockEntity.grug");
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
        GrugRenderEntity owner = new TestEntity(entity);

        GrugRenderBounds.Box union =
                GrugBlockGeometry.renderBounds(owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z);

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

        GrugFrameGeometry geometry = drawFrame(new TestEntity(entity));

        assertEquals(1, geometry.draws().size(), "the pass drew what it asked for itself");
        assertEquals(1, declarations(), "the pass asked the declaration exactly once");
    }

    @Test
    void aCullWhosePassNeverRanIsReplacedByTheNextFramesCull() {
        long entity = GrugEntities.createTestEntity(fileId);
        GrugRenderEntity owner = new TestEntity(entity);

        // Frame one: the cull declares the box, and the game culls the entity, so no pass runs.
        assertNotNull(GrugBlockGeometry.renderBounds(owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(1, declarations());

        // Frame two: the cull asks again and this call declares nothing.
        assertNull(
                GrugBlockGeometry.renderBounds(owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z),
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
        GrugRenderEntity deadEntity = new TestEntity(entity);
        GrugRenderEntity reusedEntity = new TestEntity(entity);

        assertNotNull(
                GrugBlockGeometry.renderBounds(deadEntity, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(1, declarations());

        GrugFrameGeometry geometry = drawFrame(reusedEntity);

        assertTrue(
                geometry.draws().isEmpty(),
                "the new entity at the dead one's handle drew inside its box");
        assertEquals(2, declarations(), "the pass declared for itself instead of taking the box");
        assertEquals(0, frames(), "and its entity, which declared nothing, drew nothing");
    }

    @Test
    void aFramePassWhoseEntityWasRemovedByItsBoundsPassDrawsNothing() {
        // The bug (#3098): render_bounds() replaces the block with air, the game tears the tile
        // down synchronously and destroys its grug entity, and the frame pass that follows drew
        // with the handle the pass started with. That handle is a pointer into memory the arena no
        // longer holds an entity in. The declaration still declares a visible box, so a pass that
        // trusted its entry handle would run render_frame() and draw here; the re-read sees the
        // entity gone and skips it.
        long entity = GrugEntities.createTestEntity(fileId);
        GrugRenderEntity owner = new TestEntity(entity, 0);

        GrugFrameGeometry geometry = drawFrame(owner);

        assertTrue(geometry.draws().isEmpty(), "a pass whose entity was removed draws nothing");
        assertEquals(0, frames(), "the removed entity's render_frame() was never called");
        assertEquals(
                1,
                declarations(),
                "the declaration still ran, so the skip is the entity and not the declaration");
    }

    @Test
    void aKeptBoundsAnswerDoesNotRunAFramePassWhoseEntityIsGone() {
        // 1.20.6 keeps the cull's declaration for the frame pass that follows it. When the cull's
        // bounds pass removed the block, that kept answer must not make the pass run with the
        // handle the removed entity had: the re-read sees it gone and the pass draws nothing.
        long entity = GrugEntities.createTestEntity(fileId);
        TestEntity owner = new TestEntity(entity);

        assertNotNull(GrugBlockGeometry.renderBounds(owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(1, declarations(), "the cull declared the box");
        owner.current = 0;

        GrugFrameGeometry geometry = drawFrame(owner);

        assertTrue(geometry.draws().isEmpty(), "the kept box did not run a pass for a gone entity");
        assertEquals(0, frames(), "the removed entity's render_frame() was never called");
        assertEquals(1, declarations(), "the pass took the kept answer instead of asking again");
    }

    @Test
    void aKeptBoundsAnswerDoesNotSurviveItsEntityBeingReplaced() {
        // The same block entity can destroy its grug entity and make a new one. The box kept for
        // the old handle belongs to the old entity, so the new one must declare for itself rather
        // than draw inside the old volume. hasKeptBounds compares the handle as well as the object
        // for exactly this.
        long oldEntity = GrugEntities.createTestEntity(fileId);
        long newEntity = GrugEntities.createTestEntity(fileId);
        // The script declares only on its entity's first ask. Move the new entity past that ask, so
        // its own declaration is empty and the pass has nothing to draw either way.
        GrugBlockGeometry.renderBounds(
                new TestEntity(newEntity), boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z);
        TestEntity owner = new TestEntity(oldEntity);

        assertNotNull(GrugBlockGeometry.renderBounds(owner, boundsFnId, BLOCK_X, BLOCK_Y, BLOCK_Z));
        assertEquals(2, declarations());

        owner.entry = newEntity;
        owner.current = newEntity;
        GrugFrameGeometry geometry = drawFrame(owner);

        assertTrue(geometry.draws().isEmpty(), "the new entity drew inside the replaced one's box");
        assertEquals(3, declarations(), "the pass declared for itself instead of taking the box");
        assertEquals(0, frames(), "the new entity's script declared nothing, so it drew nothing");
    }

    /**
     * A block entity stand-in for the render path, so a test can say what its two reads answer. The
     * entry handle is what it has before its bounds pass; the current one is what it has after,
     * which differs when the pass removed the block or the grug entity was replaced.
     */
    private static final class TestEntity implements GrugRenderEntity {
        private long entry;
        private long current;

        TestEntity(long handle) {
            this(handle, handle);
        }

        TestEntity(long entry, long current) {
            this.entry = entry;
            this.current = current;
        }

        @Override
        public long getGrugEntityHandle() {
            return entry;
        }

        @Override
        public long getCurrentGrugEntityHandle() {
            return current;
        }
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

    /** Runs the frame pass for {@code entity} with no camera, as 1.20.6 does after its cull. */
    private static GrugFrameGeometry drawFrame(GrugRenderEntity entity) {
        return GrugBlockGeometry.drawFrame(
                entity,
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
        return prints("declaration");
    }

    private static int frames() {
        return prints("frame");
    }

    /** How many lines the script printed with {@code text}, which is how a test counts a call. */
    private static int prints(String text) {
        int count = 0;
        synchronized (GrugErrors.printQueue) {
            for (String line : GrugErrors.printQueue) {
                if (line.equals(text)) count++;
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
