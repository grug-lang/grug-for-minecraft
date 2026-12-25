package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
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
 * Covers the methods a block's {@code init()} reaches through the context it is handed, and the
 * refusal of a context kept past its call, which a grug test cannot make: the entity that ran
 * {@code init()} is destroyed with it, so nothing is left to keep the context in.
 */
class HostFunctionsBlockInitContextTest {

    private static final String BLOCK = "grug:declared";

    @BeforeEach
    @AfterEach
    void clearState() {
        GrugDeclarations.closeInitContext();
        GrugEntities.entityData.clear();
        GrugEntities.entityFileIdsByName.clear();
        drain();
    }

    private static List<String> drain() {
        synchronized (GrugErrors.runtimeErrorQueue) {
            List<String> reports = new ArrayList<>(GrugErrors.runtimeErrorQueue);
            GrugErrors.runtimeErrorQueue.clear();
            return reports;
        }
    }

    private static long contextId(GrugBlockData block) {
        return GrugEntities.addEntity(
                GrugEntityType.BlockInitContext, GrugDeclarations.openInitContext(block));
    }

    @Test
    void theOpenContextDeclaresIntoItsBlock() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);
        GrugEntities.entityFileIdsByName.put("declared_entity", 1L);

        HostFunctions.BlockInitContext_set_hardness(context, 2.5);
        HostFunctions.BlockInitContext_set_explosion_resistance(context, 6.0);
        HostFunctions.BlockInitContext_set_light(context, 0.5);
        HostFunctions.BlockInitContext_set_material(context, "stone");
        HostFunctions.BlockInitContext_set_inventory_size(context, 9);
        HostFunctions.BlockInitContext_set_block_entity(context, "grug:declared_entity");
        HostFunctions.BlockInitContext_set_custom_render(context);
        HostFunctions.BlockInitContext_set_flat_lighting(context);
        HostFunctions.BlockInitContext_set_shape(context);
        HostFunctions.BlockInitContext_set_display_tick(context);
        HostFunctions.BlockInitContext_set_drops_nothing(context);

        assertTrue(block.hasShape);
        assertTrue(block.hasDisplayTick);
        assertTrue(block.dropsNothing);
        assertEquals(2.5f, block.hardness);
        assertEquals(6.0f, block.explosionResistance.floatValue());
        assertEquals(
                0.5f,
                block.light,
                "Half of the 15 levels is the whole level 7 the older loaders store.");
        assertEquals("stone", block.material);
        assertEquals(9, block.inventorySize);
        assertEquals("grug:declared_entity", block.blockEntityString);
        assertTrue(block.customRender);
        assertTrue(block.flatLighting);
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    /**
     * A block that declared no renderer of its own answers false without looking at the frame
     * renderer, which is the first arm of {@link GrugBlockData#drawsChunkGeometry()}: the game's
     * own model draws it. Only 1.20.6 asks a plain block's answer, because its baked model asks
     * every block and the box renderer of the older loaders asks only the blocks with a shape, so
     * without this test the arm was reached by the 1.20.6 game run alone (#3090).
     */
    @Test
    void aLiquidBlockDeclaresItsLiquid() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_liquid(contextId(block), "grug:declared_liquid");

        assertEquals("grug:declared_liquid", block.liquid);
        assertTrue(block.seeThrough(), "A liquid is no opaque cube.");
        assertEquals("grug:declared_liquid", GrugLiquids.canonical("grug:declared_liquid"));
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    @Test
    void aLiquidNameThatIsNoResourceIdIsReported() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_liquid(contextId(block), "Not A Liquid");

        assertEquals(null, block.liquid);
        assertEquals(1, drain().size(), "The bad name is reported once.");
    }

    @Test
    void aLiquidDeclaredOnASavedContextIsReported() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);
        GrugDeclarations.closeInitContext();

        HostFunctions.BlockInitContext_set_liquid(context, "grug:declared_liquid");

        assertEquals(null, block.liquid);
        assertEquals(1, drain().size(), "The stale context is reported once.");
    }

    @Test
    void aPlainBlockDrawsItsGeometryFromTheGamesModel() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        assertFalse(block.customRender, "It names no renderer of its own.");
        assertFalse(block.frameRender);
        assertFalse(
                block.drawsChunkGeometry(), "The game's model draws it, so the chunk does not.");
    }

    @Test
    void aFrameRenderedBlockDrawsNoChunkGeometry() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);

        HostFunctions.BlockInitContext_set_frame_render(context);
        HostFunctions.BlockInitContext_set_flat_lighting(context);

        assertTrue(block.customRender, "It still draws its own geometry, so the model is skipped.");
        assertTrue(block.frameRender);
        assertFalse(block.drawsChunkGeometry(), "A frame renderer draws all of it, per frame.");
        assertTrue(block.flatLighting, "A per-frame model is drawn flat without further setup.");
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    @Test
    void aCustomRenderedBlockStillDrawsItsChunkGeometry() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_custom_render(contextId(block));

        assertTrue(block.customRender);
        assertFalse(block.frameRender);
        assertTrue(block.drawsChunkGeometry());
    }

    @Test
    void anOpaqueCubeIsDeclaredAfterCustomRender() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);

        HostFunctions.BlockInitContext_set_custom_render(context);
        HostFunctions.BlockInitContext_set_opaque_cube(context);

        assertTrue(block.customRender, "It still draws its own geometry.");
        assertTrue(block.opaqueCube, "The cube it draws also blocks light and hides faces.");
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    @Test
    void opaqueCubeBeforeCustomRenderIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_opaque_cube(contextId(block));

        assertFalse(block.opaqueCube, "Only a block that draws its own geometry can declare it.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("set_custom_render"),
                "It names the call that has to come first: " + reports.get(0));
    }

    @Test
    void flatLightingAfterOpaqueCubeIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);

        HostFunctions.BlockInitContext_set_custom_render(context);
        HostFunctions.BlockInitContext_set_opaque_cube(context);
        HostFunctions.BlockInitContext_set_flat_lighting(context);

        assertTrue(block.opaqueCube);
        assertFalse(block.flatLighting, "An opaque cube is shaded per side, so it is not flat.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("set_opaque_cube"),
                "It names the declaration it contradicts: " + reports.get(0));
    }

    @Test
    void opaqueCubeAfterFlatLightingIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);

        HostFunctions.BlockInitContext_set_custom_render(context);
        HostFunctions.BlockInitContext_set_flat_lighting(context);
        HostFunctions.BlockInitContext_set_opaque_cube(context);

        assertTrue(block.flatLighting);
        assertFalse(block.opaqueCube, "A flat block is lit as if it let light through.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("set_flat_lighting"),
                "It names the declaration it contradicts: " + reports.get(0));
    }

    @Test
    void flatLightingBeforeCustomRenderIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_flat_lighting(contextId(block));

        assertFalse(block.flatLighting, "Only custom geometry can be drawn flat.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("set_custom_render"),
                "It names the call that has to come first: " + reports.get(0));
    }

    @Test
    void aNegativeExplosionResistanceIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_explosion_resistance(contextId(block), -1.0);

        assertEquals(
                null,
                block.explosionResistance,
                "A negative resistance is not the same block on every loader, so it is not"
                        + " declared.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(reports.get(0).contains("from 0 up"), "It names the rule: " + reports.get(0));
    }

    @Test
    void aLightBelowZeroIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_light(contextId(block), -0.1);

        assertEquals(
                new GrugBlockData(BLOCK).light,
                block.light,
                "A negative fraction is a light level the game does not have, so it is not"
                        + " declared.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(reports.get(0).contains("from 0 to 1"), "It names the rule: " + reports.get(0));
    }

    @Test
    void aLightAboveOneIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_light(contextId(block), 1.5);

        assertEquals(
                new GrugBlockData(BLOCK).light,
                block.light,
                "More than the brightest level is a light the game does not have, so it is not"
                        + " declared.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(reports.get(0).contains("from 0 to 1"), "It names the rule: " + reports.get(0));
    }

    @Test
    void aNaNLightIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_light(contextId(block), Double.NaN);

        assertEquals(new GrugBlockData(BLOCK).light, block.light, "NaN is not a light level.");
        assertEquals(1, drain().size(), "One report, for the author to fix.");
    }

    @Test
    void aBlockEntityScriptThatDoesNotExistIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_block_entity(contextId(block), "grug:missing");

        assertEquals(null, block.blockEntityString);
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("grug:missing"), "It names the script: " + reports.get(0));
    }

    @Test
    void aContextKeptPastItsCallIsRefusedByEveryMethod() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);
        GrugDeclarations.closeInitContext();

        HostFunctions.BlockInitContext_set_hardness(context, 2.5);
        HostFunctions.BlockInitContext_set_explosion_resistance(context, 6.0);
        HostFunctions.BlockInitContext_set_light(context, 0.5);
        HostFunctions.BlockInitContext_set_material(context, "wood");
        HostFunctions.BlockInitContext_set_inventory_size(context, 9);
        HostFunctions.BlockInitContext_set_block_entity(context, "grug:declared_entity");
        HostFunctions.BlockInitContext_set_custom_render(context);
        HostFunctions.BlockInitContext_set_frame_render(context);
        HostFunctions.BlockInitContext_set_frame_render_bounds(context);
        HostFunctions.BlockInitContext_set_flat_lighting(context);
        HostFunctions.BlockInitContext_set_opaque_cube(context);
        HostFunctions.BlockInitContext_set_shape(context);
        HostFunctions.BlockInitContext_set_display_tick(context);
        HostFunctions.BlockInitContext_set_drops_nothing(context);

        assertEquals(14, drain().size(), "Each refused call is reported.");
        assertEquals(new GrugBlockData(BLOCK).hardness, block.hardness);
        assertEquals(null, block.explosionResistance);
        assertEquals(new GrugBlockData(BLOCK).light, block.light);
        assertEquals(new GrugBlockData(BLOCK).material, block.material);
        assertFalse(block.customRender);
        assertFalse(block.frameRenderBounds);
        assertFalse(block.opaqueCube);
        assertFalse(block.hasShape);
        assertFalse(block.hasDisplayTick);
        assertFalse(block.dropsNothing);
    }

    @Test
    void aContextFromAnEarlierCallIsRefusedWhileAnotherIsOpen() {
        GrugBlockData first = new GrugBlockData(BLOCK);
        long stale = contextId(first);
        GrugDeclarations.closeInitContext();
        GrugBlockData second = new GrugBlockData(BLOCK);
        contextId(second);

        HostFunctions.BlockInitContext_set_hardness(stale, 4);

        assertEquals(new GrugBlockData(BLOCK).hardness, first.hardness);
        assertEquals(new GrugBlockData(BLOCK).hardness, second.hardness);
        assertEquals(1, drain().size());
    }

    @Test
    void aCustomRenderedBlockDeclaresItsFrameRenderBounds() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);

        HostFunctions.BlockInitContext_set_frame_render(context);
        HostFunctions.BlockInitContext_set_frame_render_bounds(context);

        assertTrue(block.frameRenderBounds, "The frame pass is culled on what it declares.");
        assertTrue(drain().isEmpty(), "A legal call reports nothing.");
    }

    @Test
    void frameRenderBoundsBeforeCustomRenderIsReportedAndNotDeclared() {
        GrugBlockData block = new GrugBlockData(BLOCK);

        HostFunctions.BlockInitContext_set_frame_render_bounds(contextId(block));

        assertFalse(
                block.frameRenderBounds,
                "A block that draws none of its own geometry has no frame pass to decide about.");
        List<String> reports = drain();
        assertEquals(1, reports.size(), "One report, for the author to fix.");
        assertTrue(reports.get(0).contains(BLOCK), "It names the block: " + reports.get(0));
        assertTrue(
                reports.get(0).contains("set_custom_render"),
                "It names the call that would fix it: " + reports.get(0));
    }

    private static void useAdapter(ModLoaderAdapter adapter) throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, adapter);
    }

    private static ModLoaderAdapter appliesDeclarations(boolean applies) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) ->
                                applies && method.getName().equals("appliesBlockDeclaration")
                                        ? true
                                        : method.isDefault()
                                                ? InvocationHandler.invokeDefault(
                                                        proxy, method, args)
                                                : null);
    }

    @Test
    void theHarvestToolAndTheFaceMetadataAreDeclared() throws Exception {
        useAdapter(appliesDeclarations(true));
        try {
            for (String tool : new String[] {"pickaxe", "axe", "shovel"}) {
                GrugBlockData block = new GrugBlockData(BLOCK);
                long context = contextId(block);

                HostFunctions.BlockInitContext_set_harvest_tool(context, tool, 2);
                HostFunctions.BlockInitContext_set_face_metadata(context);
                HostFunctions.BlockInitContext_set_slab(context);
                HostFunctions.BlockInitContext_set_stairs(context);

                assertTrue(block.slab);
                assertTrue(block.stairs);
                assertEquals(tool, block.harvestTool);
                assertEquals(2, block.harvestLevel);
                assertTrue(block.faceMetadata);
                GrugDeclarations.closeInitContext();
            }
            assertTrue(drain().isEmpty());
        } finally {
            useAdapter(null);
        }
    }

    @Test
    void anUnknownToolClassIsReportedAndDeclaresNothing() throws Exception {
        useAdapter(appliesDeclarations(true));
        try {
            GrugBlockData block = new GrugBlockData(BLOCK);

            HostFunctions.BlockInitContext_set_harvest_tool(contextId(block), "hoe", 0);

            assertNull(block.harvestTool);
            assertEquals(1, drain().size());
        } finally {
            useAdapter(null);
        }
    }

    @Test
    void aLoaderThatDoesNotApplyADeclarationReportsIt() throws Exception {
        useAdapter(appliesDeclarations(false));
        try {
            GrugBlockData block = new GrugBlockData(BLOCK);
            long context = contextId(block);

            HostFunctions.BlockInitContext_set_harvest_tool(context, "pickaxe", 0);
            HostFunctions.BlockInitContext_set_face_metadata(context);
            HostFunctions.BlockInitContext_set_slab(context);
            HostFunctions.BlockInitContext_set_stairs(context);

            assertNull(block.harvestTool);
            assertFalse(block.faceMetadata);
            assertFalse(block.slab);
            assertFalse(block.stairs);
            assertEquals(4, drain().size());
        } finally {
            useAdapter(null);
        }
    }

    @Test
    void aClosedContextDeclaresNeither() {
        GrugBlockData block = new GrugBlockData(BLOCK);
        long context = contextId(block);
        GrugDeclarations.closeInitContext();

        HostFunctions.BlockInitContext_set_harvest_tool(context, "pickaxe", 0);
        HostFunctions.BlockInitContext_set_face_metadata(context);
        HostFunctions.BlockInitContext_set_slab(context);
        HostFunctions.BlockInitContext_set_stairs(context);

        assertNull(block.harvestTool);
        assertFalse(block.faceMetadata);
        assertFalse(block.slab);
        assertFalse(block.stairs);
        assertEquals(4, drain().size());
    }
}
