package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Covers {@link GrugTestBox#sweepItems}, which the runner calls in the tick a test ends. */
class GrugTestBoxTest {
    @Test
    void sweepsTheWholeTestAreaWithoutTouchingABlock() {
        List<String> calls = new ArrayList<>();
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    calls.add(method.getName() + java.util.Arrays.asList(args));
                                    return null;
                                });

        GrugTestBox.sweepItems(adapter, "level", 10.5, 64.0, -20.5);

        // The area is 16 blocks around the feet block (10, 64, -21), down to one below the lowest
        // the walls reach and up to 57 above, with every upper bound one past the last block. The
        // mobs go first, as the build does, so a mob that dies on a later tick cannot drop onto
        // ground the item sweep has already passed (#1752).
        assertEquals(
                List.of(
                        "clearMobEntities[level, -6.0, 47.0, -37.0, 27.0, 122.0, -4.0]",
                        "clearItemEntities[level, -6.0, 47.0, -37.0, 27.0, 122.0, -4.0]"),
                calls);
    }

    @Test
    void theClearedAreaIsSixteenBlocksAroundTheFeetFromJustBelowTheWallsUpToFiftySevenAbove() {
        // The feet block is (10, 64, -21), as in the sweep above.
        assertEquals(16, GrugTestBox.areaRadius());
        assertTrue(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 10, 64, -21));
        assertTrue(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, -6, 47, -37));
        assertTrue(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 26, 121, -5));

        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, -7, 64, -21));
        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 27, 64, -21));
        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 10, 64, -38));
        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 10, 64, -4));
        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 10, 46, -21));
        assertFalse(GrugTestBox.inClearedArea(10.5, 64.0, -20.5, 10, 122, -21));
    }

    /**
     * A world of named blocks that counts what the room build does to it. {@code canTell} is
     * whether the loader answers {@link ModLoaderAdapter#isBlock}, as every loader that can read a
     * block does.
     */
    private static final class FakeWorld {
        final Map<String, String> blocks = new HashMap<>();
        int placements = 0;
        int batchBegins = 0;
        int batchEnds = 0;
        final List<String> relights = new ArrayList<>();
        final List<String> sweeps = new ArrayList<>();
        int placementsOutsideBatch = 0;
        int forgottenFrames = 0;
        boolean batchOpen = false;
        final boolean canTell;
        final boolean separatesLight;
        final ModLoaderAdapter adapter;

        FakeWorld(boolean canTell) {
            this(canTell, false);
        }

        FakeWorld(boolean canTell, boolean separatesLight) {
            this.canTell = canTell;
            this.separatesLight = separatesLight;
            this.adapter =
                    (ModLoaderAdapter)
                            Proxy.newProxyInstance(
                                    ModLoaderAdapter.class.getClassLoader(),
                                    new Class<?>[] {ModLoaderAdapter.class},
                                    (proxy, method, args) -> {
                                        switch (method.getName()) {
                                            case "isAir":
                                                return !blocks.containsKey(key(args, 1));
                                            case "separatesClientLight":
                                                return FakeWorld.this.separatesLight;
                                            case "isBlock":
                                                return FakeWorld.this.canTell
                                                        && args[4].equals(blocks.get(key(args, 1)));
                                            case "beginBatch":
                                                batchBegins++;
                                                batchOpen = true;
                                                return null;
                                            case "endBatch":
                                                batchEnds++;
                                                batchOpen = false;
                                                return null;
                                            case "relightRoom":
                                                relights.add(java.util.Arrays.toString(args));
                                                return null;
                                            case "clearMobEntities":
                                            case "clearItemEntities":
                                                sweeps.add(
                                                        method.getName()
                                                                + java.util.Arrays.asList(args));
                                                return null;
                                            case "forgetSettledFrames":
                                                forgottenFrames++;
                                                return null;
                                            case "placeBlock":
                                                if (!batchOpen) {
                                                    placementsOutsideBatch++;
                                                }
                                                placements++;
                                                if (args[4].equals("minecraft:air")) {
                                                    blocks.remove(key(args, 1));
                                                } else {
                                                    blocks.put(key(args, 1), (String) args[4]);
                                                }
                                                return null;
                                            default:
                                                return null;
                                        }
                                    });
        }

        private static String key(Object[] args, int first) {
            return (int) Math.floor((double) args[first])
                    + " "
                    + (int) Math.floor((double) args[first + 1])
                    + " "
                    + (int) Math.floor((double) args[first + 2]);
        }

        void build(int radius) {
            build(radius, false);
        }

        void build(int radius, boolean keepFeetBlock) {
            placements = 0;
            sweeps.clear();
            GrugTestBox.build(adapter, "level", 10.5, 64.0, -20.5, radius, keepFeetBlock);
        }

        void put(int x, int y, int z, String block) {
            blocks.put(x + " " + y + " " + z, block);
        }
    }

    @Test
    void theBuildSweepsTheAreasMobsBeforeItsItems() {
        FakeWorld world = new FakeWorld(true);

        world.build(3);

        // The same area as the item sweep, whose last cleared block is the max corner (#1752): a
        // mob standing in that block sits past its own coordinate, as an item does. The mobs go
        // first, so a mob the clearing drops cannot leave a drop for the item sweep to miss.
        assertEquals(
                List.of(
                        "clearMobEntities[level, -6.0, 59.0, -37.0, 27.0, 122.0, -4.0]",
                        "clearItemEntities[level, -6.0, 59.0, -37.0, 27.0, 122.0, -4.0]"),
                world.sweeps);

        world.build(20);

        // A room wider than the test area reaches past it, and both sweeps get the same box: the
        // clearing takes the ground in the ring a big room adds, so a mob standing there goes with
        // it instead of dying on a later tick and dropping its loot (#1752). Identical arguments
        // are the invariant: whatever the item sweep is told to empty, the mob sweep was told to
        // clear.
        assertEquals(
                List.of(
                        "clearMobEntities[level, -11.0, 42.0, -42.0, 32.0, 122.0, 1.0]",
                        "clearItemEntities[level, -11.0, 42.0, -42.0, 32.0, 122.0, 1.0]"),
                world.sweeps);
    }

    @Test
    void aRoomThatIsWholeIsLeftInPlaceWhenTheLoaderCanTell() {
        FakeWorld world = new FakeWorld(true);
        world.build(3);
        Map<String, String> room = new HashMap<>(world.blocks);
        assertFalse(room.isEmpty());

        world.build(3);

        assertEquals(0, world.placements);
        assertEquals(room, world.blocks);
    }

    @Test
    void aBiggerRoomClearsTheInteriorTheTestAreaDoesNotReach() {
        FakeWorld world = new FakeWorld(true);
        world.build(20);

        // A tree 18 blocks out stands inside a radius-20 room but past the 16 the test area
        // reaches, so the room's own box is what has to clear it. See #2078.
        world.put(28, 65, -21, "minecraft:log");
        world.put(28, 66, -21, "minecraft:leaves");
        world.build(20);

        assertFalse(world.blocks.containsKey("28 65 -21"));
        assertFalse(world.blocks.containsKey("28 66 -21"));

        // One block past the wall's ring is outside the room and is left alone.
        world.put(32, 65, -21, "minecraft:log");
        world.build(20);

        assertTrue(world.blocks.containsKey("32 65 -21"));
    }

    @Test
    void aRoomTallerThanTheTestAreaClearsUpToItsCeiling() {
        FakeWorld world = new FakeWorld(true);
        world.build(30);

        // The feet block is (10, 64, -21), so the tallest room allowed has its top interior layer
        // at 124 and its ceiling layer at 125, four layers above the 121 the test area reaches. A
        // fixture left in one of them is inside the room and has to go, and the block above the
        // ceiling is outside it and stays. See #2078.
        world.put(10, 124, -21, "minecraft:dirt");
        world.put(10, 126, -21, "minecraft:dirt");

        world.build(30);

        assertFalse(world.blocks.containsKey("10 124 -21"));
        assertEquals("minecraft:stone", world.blocks.get("10 125 -21"));
        assertTrue(world.blocks.containsKey("10 126 -21"));
    }

    @Test
    void aRebuiltRoomIsRelitOverItsWholeBoxAndAWholeRoomIsNot() {
        FakeWorld world = new FakeWorld(true);

        world.build(3);

        // The room's box: the walls one block outside the radius, from the lowest wall (the torch
        // floor four below the feet, or lower when the room is wider, and one below the cube a
        // radius + 1 scan around the feet reaches) to the ceiling. The feet block is (10, 64, -21),
        // so the walls reach x 6 to 14 and z -25 to -17.
        assertEquals(List.of("[level, 6, 59, -25, 14, 71, -17]"), world.relights);

        world.build(3);

        // Left in place and not relit: nothing about it changed.
        assertEquals(1, world.relights.size());

        world.build(5);

        assertEquals(2, world.relights.size());
        assertEquals("[level, 4, 57, -27, 16, 75, -15]", world.relights.get(1));
    }

    @Test
    void whatIsNotTheRoomIsClearedFromAWholeRoom() {
        FakeWorld world = new FakeWorld(true);
        world.build(3);
        Map<String, String> room = new HashMap<>(world.blocks);
        // The feet block is (10, 64, -21): one block inside the room, one far outside it but
        // inside the test area, and one at the top of the area.
        world.put(10, 65, -21, "minecraft:dirt");
        world.put(20, 70, -21, "minecraft:dirt");
        world.put(10, 121, -21, "minecraft:dirt");

        world.build(3);

        assertEquals(3, world.placements);
        assertEquals(room, world.blocks);
    }

    /**
     * The block at the player's feet is cleared unless the caller keeps it, which only the
     * b1.7.3-ornithe server does and only for a collision shape the hold reads. The 1.2.5 test
     * save's feet block is tall grass, so a build there must still clear it (#1102).
     */
    @Test
    void theFeetBlockIsClearedUnlessTheCallerKeepsIt() {
        FakeWorld cleared = new FakeWorld(true);
        cleared.put(10, 64, -21, "minecraft:tallgrass");
        cleared.build(3, false);
        assertFalse(cleared.blocks.containsKey("10 64 -21"));

        FakeWorld kept = new FakeWorld(true);
        kept.put(10, 64, -21, "minecraft:stone_slab");
        kept.build(3, true);
        assertEquals("minecraft:stone_slab", kept.blocks.get("10 64 -21"));
        // The stand block under it is still placed, so the kept surface has its support.
        assertEquals("minecraft:stone", kept.blocks.get("10 63 -21"));
    }

    @Test
    void aRoomMissingABlockIsRebuiltInFull() {
        FakeWorld world = new FakeWorld(true);
        world.build(3);
        Map<String, String> room = new HashMap<>(world.blocks);
        // A torch on the floor, as an explosion would take it.
        assertEquals("minecraft:torch", world.blocks.remove("11 61 -21"));

        world.build(3);

        assertEquals(room, world.blocks);
        // Every block of the room was cleared and put back, not only the missing one.
        assertTrue(world.placements >= 2 * room.size() - 1);
    }

    @Test
    void aRoomOfTheWrongBlockIsRebuilt() {
        FakeWorld world = new FakeWorld(true);
        world.build(3);
        Map<String, String> room = new HashMap<>(world.blocks);
        world.put(10, 63, -21, "minecraft:dirt");

        world.build(3);

        assertEquals(room, world.blocks);
    }

    @Test
    void aLoaderThatCannotTellBuildsTheRoomFromScratchEveryTime() {
        FakeWorld world = new FakeWorld(false);
        world.build(3);
        Map<String, String> room = new HashMap<>(world.blocks);
        int placedFirst = world.placements;

        world.build(3);

        assertEquals(room, world.blocks);
        // The room cleared, then placed again.
        assertEquals(placedFirst + room.size(), world.placements);
    }

    @Test
    void everyBlockABuildChangesIsPlacedInsideABatch() {
        FakeWorld world = new FakeWorld(true);
        world.build(3);

        // A room from nothing: the clear, then the placements, each in its own batch.
        assertEquals(2, world.batchBegins);
        assertEquals(2, world.batchEnds);
        assertEquals(0, world.placementsOutsideBatch);

        // A whole room changes nothing of its own, so only the clear runs, in one batch.
        int begins = world.batchBegins;
        world.build(3);

        assertEquals(0, world.placements);
        assertEquals(begins + 1, world.batchBegins);
        assertEquals(world.batchBegins, world.batchEnds);
        assertEquals(0, world.placementsOutsideBatch);
    }

    @Test
    void aBuildThatWritesNothingDoesNotForgetTheSettleFrames() {
        FakeWorld world = new FakeWorld(true);

        world.build(3);
        // The room built from nothing is work for the renderer, so the answer may only count frames
        // drawn after it.
        assertEquals(1, world.forgottenFrames);

        // The same whole room again writes nothing, which is what a test that calls set_box_radius
        // on every tick of a settle wait asks for (#1956).
        world.build(3);
        assertEquals(1, world.forgottenFrames);

        // A stray block outside the room is still cleared, so that build is work.
        world.put(20, 70, -21, "minecraft:dirt");
        world.build(3);
        assertEquals(2, world.forgottenFrames);
    }

    @Test
    void aLoaderThatCannotTellForgetsTheSettleFramesOnEveryBuild() {
        FakeWorld world = new FakeWorld(false);

        world.build(3);
        world.build(3);

        // Every build clears and places the room again, so every one is work for the renderer.
        assertEquals(2, world.forgottenFrames);
    }

    @Test
    void aLoaderWhoseClientHasItsOwnLightOwesTheRebuildEverySectionOfTheRoom() {
        GrugLightSync.forgetRoom();
        // A loader whose client and world are one copy cannot disagree with itself, so its rebuild
        // owes no light.
        FakeWorld shared = new FakeWorld(true);
        shared.build(3);
        assertEquals(0, GrugLightSync.pendingRoomSections());

        // A loader whose client keeps its own copy of the server's light owes every section the
        // rebuilt room's light can change, and stops owing them once the client has held them for
        // the run of fully settled answers a later packet can land in.
        FakeWorld separate = new FakeWorld(true, true);
        separate.build(3);
        assertTrue(GrugLightSync.pendingRoomSections() > 0);
        assertTrue(GrugLightSync.roomSettled((x, y, z) -> null, (x, y, z) -> null));
        // A matching light whose rest of the answer is not settled yet does not count toward the
        // run, so the debt stays.
        GrugLightSync.roomSettledAnswer(false);
        assertTrue(GrugLightSync.pendingRoomSections() > 0);
        for (int answer = 0; answer < GrugLightSync.STABLE_ANSWERS; answer++) {
            assertTrue(GrugLightSync.roomSettled((x, y, z) -> null, (x, y, z) -> null));
            GrugLightSync.roomSettledAnswer(true);
        }
        assertEquals(0, GrugLightSync.pendingRoomSections());
    }

    @Test
    void aTravelForgetsTheLightOfTheWorldTheClientLeft() {
        // The client leaves the level the room was built in, so it can never hold that level's
        // light any more; the next rebuild in the level it came back to owes its own (#2158).
        FakeWorld separate = new FakeWorld(true, true);
        separate.build(3);
        assertTrue(GrugLightSync.pendingRoomSections() > 0);

        GrugLightSync.forgetRoom();

        assertEquals(0, GrugLightSync.pendingRoomSections());
    }

    @Test
    void theRoomIsTheSameWhetherOrNotTheLoaderCanTell() {
        FakeWorld telling = new FakeWorld(true);
        FakeWorld blind = new FakeWorld(false);
        telling.build(3);
        blind.build(3);
        assertEquals(blind.blocks, telling.blocks);

        // A bigger room after a smaller one, as TestTickContext.set_box_radius asks for.
        telling.build(5);
        blind.build(5);
        assertEquals(blind.blocks, telling.blocks);
        FakeWorld fresh = new FakeWorld(true);
        fresh.build(5);
        assertEquals(fresh.blocks, telling.blocks);
        // The walls of a bigger room reach lower than the area a smaller one clears, so a smaller
        // room after it has always left the lowest rows of those walls, which is no business of a
        // test: both ways of building leave the same world.

        // And a smaller one after a bigger one, which is the next test's default room.
        telling.build(3);
        blind.build(3);
        assertEquals(blind.blocks, telling.blocks);
    }
}
