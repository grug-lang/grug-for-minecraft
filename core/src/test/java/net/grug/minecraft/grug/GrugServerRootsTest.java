package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

class GrugServerRootsTest {

    private final List<String> calls = new ArrayList<>();

    /** What the instance with handle 20 answers {@code craft_result} with. */
    private Object answer = null;

    private ModLoaderAdapter previous;

    private static void set(ModLoaderAdapter adapter) throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        field.set(null, adapter);
    }

    @BeforeEach
    void setUp() throws Exception {
        GrugServerRoots.forgetFiles();
        GrugModRecipes.clear();
        previous = GrugCore.getAdapter();
        set(
                (ModLoaderAdapter)
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> 0));
        GrugServerRoots.useEntities(
                new GrugServerRoots.Entities() {
                    @Override
                    public long create(long fileId, List<GrugObject> owner) {
                        calls.add("create " + fileId);
                        return fileId * 10;
                    }

                    @Override
                    public void call(long handle, String function, List<GrugObject> owner) {
                        calls.add(function + " " + handle);
                        if (function.equals("init")) {
                            int category = GrugModRecipes.addCategory("crafting", "Grind");
                            GrugModRecipes.addRecipe(category);
                        }
                    }

                    @Override
                    public void call(long handle, String function, long first, long second) {
                        calls.add(function + " " + handle + " " + first + " " + second);
                    }

                    @Override
                    public void call(long handle, String function, long argument) {
                        calls.add(function + " " + handle);
                        if (answer != null && handle == 20) {
                            ((GrugCraftingContext) GrugEntities.entityData.get(argument).object)
                                            .result =
                                    answer;
                        }
                    }

                    @Override
                    public void generateChunk(long handle, Object level, int x, int z) {
                        calls.add("generate_chunk " + handle + " " + x + " " + z);
                        if (x == 1 && handle == 10) {
                            GrugServerRoots.generateChunk(level, 2, z);
                        }
                    }

                    @Override
                    public void destroy(long handle) {
                        calls.add("destroy " + handle);
                    }
                });
    }

    @AfterEach
    void tearDown() throws Exception {
        GrugServerRoots.stop();
        GrugServerRoots.forgetFiles();
        GrugServerRoots.useEntities(null);
        GrugModRecipes.clear();
        set(previous);
    }

    private static FileInfo file(String path, long fileId) {
        String[] parts = path.split("/");
        String[] name = parts[2].replace(".grug", "").split("-");
        return new FileInfo(path, parts[2], parts[0], name[1], name[0], fileId, "");
    }

    @Test
    void generatesChunksInOrderAndBeforeTheFirstTick() {
        GrugServerRoots.register(
                file("a/code/main-Server.grug", 1), file("b/code/main-Server.grug", 2));

        GrugServerRoots.generateChunk("level", 1, 5);
        GrugServerRoots.tick("world");

        assertEquals(
                List.of(
                        "create 1",
                        "init 10",
                        "create 2",
                        "init 20",
                        "generate_chunk 10 1 5",
                        "generate_chunk 20 1 5",
                        "generate_chunk 10 2 5",
                        "generate_chunk 20 2 5",
                        "tick 10",
                        "tick 20"),
                calls);
    }

    @Test
    void aTestRunLeavesNaturalGenerationAlone() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        boolean before = GrugTestState.testRunActive;
        try {
            GrugTestState.testRunActive = true;
            GrugServerRoots.naturalChunkGenerated("level", 3, 5);
            assertEquals(List.of(), calls);

            GrugTestState.testRunActive = false;
            GrugServerRoots.naturalChunkGenerated("level", 3, 5);
            assertEquals(List.of("create 1", "init 10", "generate_chunk 10 3 5"), calls);
        } finally {
            GrugTestState.testRunActive = before;
        }
    }

    @Test
    void leavesAnOpenLightBatchToItsOwner() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        GrugLightBatch.begin();
        try {
            GrugServerRoots.generateChunk("level", 3, 5);

            assertTrue(GrugLightBatch.isOpen());
        } finally {
            GrugLightBatch.end();
        }
    }

    @Test
    void makesEachModsRootOnceAndTicksIt() {
        GrugServerRoots.register(
                file("b/code/main-Server.grug", 2),
                file("a/code/main-Server.grug", 1),
                file("a/code/other-Server.grug", 3),
                file("a/code/main-Block.grug", 4));
        assertEquals(List.of(), calls);

        GrugServerRoots.tick("world");
        GrugServerRoots.tick("world");
        assertEquals(
                List.of(
                        "create 1",
                        "init 10",
                        "create 2",
                        "init 20",
                        "tick 10",
                        "tick 20",
                        "tick 10",
                        "tick 20"),
                calls);
    }

    @Test
    void aNewServerAndARestartMakeNewRootsWithoutRepeatingRecipes() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        GrugServerRoots.tick("first");
        GrugServerRoots.tick("second");
        GrugServerRoots.restart();
        int category = GrugModRecipes.categoryCount() - 1;
        assertEquals(1, GrugModRecipes.count(category));
        assertEquals(
                List.of(
                        "create 1",
                        "init 10",
                        "tick 10",
                        "destroy 10",
                        "create 1",
                        "init 10",
                        "tick 10",
                        "destroy 10",
                        "create 1",
                        "init 10"),
                calls);
    }

    @Test
    void aRestartBeforeTheFirstTickMakesRootsThatTheTickKeeps() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        GrugServerRoots.restart();
        GrugServerRoots.tick("world");
        assertEquals(List.of("create 1", "init 10", "tick 10"), calls);
    }

    @Test
    void tellsOnlyTheNamedModsInstance() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        GrugServerRoots.tick("world");
        calls.clear();
        GrugServerRoots.tell("a", "item_crafted", 5, 6);
        GrugServerRoots.tell("b", "item_crafted", 5, 6);
        assertEquals(List.of("item_crafted 10 5 6"), calls);
    }

    @Test
    void theFirstModThatSetsAResultAnswersTheGrid() {
        GrugServerRoots.register(
                file("a/code/main-Server.grug", 1),
                file("b/code/main-Server.grug", 2),
                file("c/code/main-Server.grug", 3));
        GrugServerRoots.tick("world");
        calls.clear();
        assertNull(GrugServerRoots.craftResult(new Object[9]));
        assertEquals(List.of("craft_result 10", "craft_result 20", "craft_result 30"), calls);
        calls.clear();
        answer = "stack";
        assertEquals("stack", GrugServerRoots.craftResult(new Object[9]));
        assertEquals(List.of("craft_result 10", "craft_result 20"), calls);
    }

    @Test
    void aClientTicksOnlyItsOwnRunningWorld() {
        GrugServerRoots.register(file("a/code/main-Server.grug", 1));
        GrugServerRoots.clientTick("world", true, false);
        GrugServerRoots.clientTick("world", false, true);
        assertEquals(List.of(), calls);
        GrugServerRoots.clientTick("world", false, false);
        GrugServerRoots.clientTick(null, false, false);
        assertEquals(List.of("create 1", "init 10", "tick 10", "destroy 10"), calls);
    }
}
