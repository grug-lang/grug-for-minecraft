package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Covers the host functions that read and write the world (#2439). */
class HostFunctionsWorldAccessTest {
    private static final class World implements GrugWorldAccess {
        final Map<String, String> blocks = new HashMap<>();
        final List<String> calls = new ArrayList<>();
        Object entity;
        Object online;

        static String key(double x, double y, double z) {
            return (int) x + "," + (int) y + "," + (int) z;
        }

        String at(double x, double y, double z) {
            return blocks.getOrDefault(key(x, y, z), "minecraft:air");
        }

        @Override
        public boolean isPlainOpaqueBlock(Object item) {
            return true;
        }

        @Override
        public String itemBlock(Object item, int damage) {
            return item + ":" + damage;
        }

        @Override
        public void breakBlock(Object level, double x, double y, double z) {
            calls.add("break");
        }

        @Override
        public double blockHardness(Object level, double x, double y, double z) {
            return 1.5;
        }

        @Override
        public double explosionResistance(Object level, double x, double y, double z) {
            return 10;
        }

        @Override
        public int blockMetadata(Object level, double x, double y, double z) {
            return 3;
        }

        @Override
        public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
            calls.add("metadata " + metadata);
        }

        @Override
        public boolean swapInBlock(Object level, double x, double y, double z, String name) {
            if (name.equals("grug:gone")) return false;
            blocks.put(key(x, y, z), name);
            return true;
        }

        @Override
        public int groundLevel(Object level) {
            return 64;
        }

        @Override
        public int height(Object level, double x, double z) {
            return 70;
        }

        @Override
        public Object itemEntityAt(
                Object level, double x, double y, double z, double radius, int index) {
            return index == 0 ? entity : null;
        }

        @Override
        public Object player(Object level, String name) {
            return online;
        }

        @Override
        public int redstoneOutput(Object level, double x, double y, double z, int face) {
            return face;
        }

        @Override
        public int redstoneSignal(Object level, double x, double y, double z) {
            return 15;
        }

        @Override
        public boolean isSideSolid(Object level, double x, double y, double z, int face) {
            return face == 1;
        }

        @Override
        public void setLight(Object blockEntity, int light) {
            calls.add("light " + light);
        }

        @Override
        public void setRedstoneOutput(Object blockEntity, int face, int strength) {
            calls.add("redstone " + face + " " + strength);
        }
    }

    private final World world = new World();
    private boolean hasAccess = true;
    private ModLoaderAdapter savedAdapter;
    private boolean savedRunActive;

    private static Field adapterField() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        return field;
    }

    @BeforeEach
    void install() throws Exception {
        savedAdapter = (ModLoaderAdapter) adapterField().get(null);
        savedRunActive = GrugTestState.testRunActive;
        GrugTestState.testRunActive = true;
        GrugEntities.entityData.clear();
        GrugErrors.takeHostFunctionException();
        GrugStore.clearAll();
        adapterField()
                .set(
                        null,
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    switch (method.getName()) {
                                        case "worldAccess":
                                            return hasAccess ? world : null;
                                        case "getBlock":
                                            return world.at(
                                                    (double) args[1],
                                                    (double) args[2],
                                                    (double) args[3]);
                                        default:
                                            return null;
                                    }
                                }));
    }

    @AfterEach
    void restore() throws Exception {
        adapterField().set(null, savedAdapter);
        GrugTestState.testRunActive = savedRunActive;
        GrugErrors.takeHostFunctionException();
        GrugStore.clearAll();
        GrugEntities.entityData.clear();
    }

    private static long id(GrugEntityType type, Object object) {
        return GrugEntities.addEntity(type, object);
    }

    private static long level() {
        return id(GrugEntityType.Level, "level");
    }

    private static Object valueOf(long option) {
        Object inner = ((GrugOption) GrugEntities.entityData.get(option).object).value();
        return inner == null ? null : GrugEntities.entityData.get((Long) inner).object;
    }

    private static boolean reported() {
        return GrugErrors.takeHostFunctionException() != null;
    }

    @Test
    void readsAndWritesReachTheLoader() {
        long level = level();
        long item = id(GrugEntityType.Item, "stone");
        assertTrue(HostFunctions.is_plain_opaque_block(item));
        assertEquals("stone:2", HostFunctions.Level_item_block(level, item, 2));
        HostFunctions.Level_break_block(level, 0, 0, 0);
        assertEquals(1.5, HostFunctions.Level_get_block_hardness(level, 0, 0, 0));
        assertEquals(10.0, HostFunctions.Level_get_explosion_resistance(level, 0, 0, 0));
        assertEquals(3.0, HostFunctions.Level_get_block_metadata(level, 0, 0, 0));
        HostFunctions.Level_set_block_metadata(level, 0, 0, 0, 4);
        assertEquals(64.0, HostFunctions.Level_get_ground_level(level));
        assertEquals(70.0, HostFunctions.Level_get_height(level, 0, 0));
        assertEquals(2.0, HostFunctions.Level_get_redstone_output(level, 0, 0, 0, 2));
        assertEquals(15.0, HostFunctions.Level_get_redstone_signal(level, 0, 0, 0));
        assertTrue(HostFunctions.Level_is_side_solid(level, 0, 0, 0, 1));
        long be = id(GrugEntityType.BlockEntity, "be");
        HostFunctions.BlockEntity_set_light(be, 7);
        HostFunctions.BlockEntity_set_redstone_output(be, 1, 15);
        assertEquals("[break, metadata 4, light 7, redstone 1 15]", world.calls.toString());
        assertFalse(reported());
    }

    @Test
    void entitiesAndPlayersAreOptions() {
        long level = level();
        assertNull(valueOf(HostFunctions.Level_get_item_entity(level, 0, 0, 0, 1, 0)));
        assertNull(valueOf(HostFunctions.Level_get_player(level, "Bob")));
        world.entity = new Object();
        world.online = new Object();
        assertSame(
                world.entity, valueOf(HostFunctions.Level_get_item_entity(level, 0, 0, 0, 1, 0)));
        for (double index : new double[] {-1, 0.5, 1}) {
            assertNull(valueOf(HostFunctions.Level_get_item_entity(level, 0, 0, 0, 1, index)));
        }
        assertSame(world.online, valueOf(HostFunctions.Level_get_player(level, "Bob")));
    }

    @Test
    void valuesOutOfRangeAreErrors() {
        long level = level();
        long be = id(GrugEntityType.BlockEntity, "be");
        HostFunctions.Level_set_block_metadata(level, 0, 0, 0, 16);
        assertTrue(reported());
        assertEquals(0.0, HostFunctions.Level_get_redstone_output(level, 0, 0, 0, 6));
        assertTrue(reported());
        assertFalse(HostFunctions.Level_is_side_solid(level, 0, 0, 0, -1));
        assertTrue(reported());
        HostFunctions.BlockEntity_set_light(be, 0.5);
        assertTrue(reported());
        HostFunctions.BlockEntity_set_redstone_output(be, 6, 0);
        assertTrue(reported());
        HostFunctions.BlockEntity_set_redstone_output(be, 0, 16);
        assertTrue(reported());
        assertTrue(world.calls.isEmpty());
    }

    @Test
    void aRegionIsStoredAndGivenBack() {
        long level = level();
        long store = id(GrugEntityType.Store, GrugStore.forBag("cell"));
        world.blocks.put("1,0,1", "minecraft:stone");
        assertTrue(HostFunctions.Level_swap_region(level, store, 2, 1, 2, 0, 0, 0));
        assertEquals("minecraft:air", world.at(1, 0, 1));
        assertEquals(4.0, HostFunctions.Store_list_size(store, "blocks"));
        assertEquals(1.0, HostFunctions.Store_get_list_number(store, "blocks", 3, "ox"));
        assertEquals(1.0, HostFunctions.Store_get_list_number(store, "blocks", 3, "oz"));
        world.blocks.put("0,0,0", "minecraft:dirt");
        assertTrue(HostFunctions.Level_swap_region(level, store, 2, 1, 2, 0, 0, 0));
        assertEquals("minecraft:stone", world.at(1, 0, 1));
        assertEquals("minecraft:air", world.at(0, 0, 0));
        assertEquals(
                "minecraft:dirt", HostFunctions.Store_get_list_text(store, "blocks", 0, "block"));
        assertFalse(HostFunctions.Level_swap_region(level, store, 1, 1, 2, 0, 0, 0));
        assertFalse(HostFunctions.Level_swap_region(level, store, 2, 2, 2, 0, 0, 0));
        assertFalse(HostFunctions.Level_swap_region(level, store, 2, 1, 1, 0, 0, 0));
        assertFalse(reported());
    }

    @Test
    void aStoreWithOnlySomeSizesIsNotEmpty() {
        long level = level();
        for (String size : new String[] {"size_y", "size_z"}) {
            long store = id(GrugEntityType.Store, GrugStore.forBag(size));
            HostFunctions.Store_set_number(store, size, 1);
            assertFalse(HostFunctions.Level_swap_region(level, store, 1, 1, 1, 0, 0, 0));
        }
        assertFalse(reported());
    }

    @Test
    void aBrokenRegionIsReported() {
        long level = level();
        long store = id(GrugEntityType.Store, GrugStore.forBag("cell"));
        assertFalse(HostFunctions.Level_swap_region(level, store, 0, 1, 1, 0, 0, 0));
        assertTrue(reported());
        assertFalse(HostFunctions.Level_swap_region(level, store, 1, 1.5, 1, 0, 0, 0));
        assertTrue(reported());
        HostFunctions.Store_set_number(store, "size_x", 1);
        HostFunctions.Store_set_number(store, "size_y", 1);
        HostFunctions.Store_set_number(store, "size_z", 1);
        assertFalse(HostFunctions.Level_swap_region(level, store, 1, 1, 1, 0, 0, 0));
        assertTrue(reported());
        HostFunctions.Store_list_append(store, "blocks");
        HostFunctions.Store_set_list_text(store, "blocks", 0, "block", "grug:gone");
        assertTrue(HostFunctions.Level_swap_region(level, store, 1, 1, 1, 0, 0, 0));
        assertTrue(reported());
    }

    @Test
    void aLoaderWithoutWorldOperationsReportsEachCall() {
        hasAccess = false;
        long level = level();
        assertEquals(0.0, HostFunctions.Level_get_ground_level(level));
        assertTrue(reported());
        HostFunctions.BlockEntity_set_light(id(GrugEntityType.BlockEntity, "be"), 1);
        assertTrue(reported());
        HostFunctions.BlockEntity_set_redstone_output(id(GrugEntityType.BlockEntity, "be"), 1, 1);
        assertTrue(reported());
    }
}
