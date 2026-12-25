package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Covers the host functions that reach players, entities and use contexts (#2439). */
class HostFunctionsEntityAccessTest {
    private final List<String> calls = new ArrayList<>();

    private final Object player = new Object();

    private final Object entity = new Object();

    private final Object stack = new Object();

    private boolean hasAccess = true;

    private GrugEntityAccess.RayHit hit;

    private double held = 3;

    private boolean sneaking = true;

    private ModLoaderAdapter savedAdapter;

    private boolean savedRunActive;

    private static Field adapterField() throws Exception {
        Field field = GrugCore.class.getDeclaredField("adapter");
        field.setAccessible(true);
        return field;
    }

    private GrugEntityAccess access() {
        return (GrugEntityAccess)
                Proxy.newProxyInstance(
                        getClass().getClassLoader(),
                        new Class<?>[] {GrugEntityAccess.class},
                        (proxy, method, args) -> {
                            calls.add(method.getName());
                            switch (method.getName()) {
                                case "health":
                                    return 7.0;
                                case "entityStack":
                                    return stack;
                                case "playerName":
                                    return "Notch";
                                case "isSneaking":
                                    return sneaking;
                                case "rayTrace":
                                    return hit;
                                default:
                                    return null;
                            }
                        });
    }

    @BeforeEach
    void install() throws Exception {
        savedAdapter = (ModLoaderAdapter) adapterField().get(null);
        savedRunActive = GrugTestState.testRunActive;
        GrugTestState.testRunActive = true;
        GrugEntities.entityData.clear();
        GrugErrors.takeHostFunctionException();
        GrugStore.clearAll();
        GrugAchievements.clearHeld();
        adapterField()
                .set(
                        null,
                        Proxy.newProxyInstance(
                                getClass().getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    switch (method.getName()) {
                                        case "entityAccess":
                                            return hasAccess ? access() : null;
                                        case "getEntityPosition":
                                            return new Vec3(1, 2, 3);
                                        case "getHeldCount":
                                            return held;
                                        case "setHeldItemCount":
                                            calls.add("count " + args[1]);
                                            return null;
                                        case "setHeldItem":
                                            calls.add("item " + args[1]);
                                            return null;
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
        GrugAchievements.clearHeld();
        GrugEntities.entityData.clear();
        GrugBlockUse.closeContext();
        GrugItemUse.closeContext();
    }

    private static long id(GrugEntityType type, Object object) {
        return GrugEntities.addEntity(type, object);
    }

    private static Object unwrap(long option) {
        Object inner = ((GrugOption) GrugEntities.entityData.get(option).object).value();
        return inner instanceof Long ? GrugEntities.entityData.get((Long) inner).object : inner;
    }

    private static String report() {
        Object thrown = GrugErrors.takeHostFunctionException();
        return thrown == null ? null : thrown.toString();
    }

    private long blockContext(Object clicker) {
        return id(
                GrugEntityType.BlockUseContext,
                GrugBlockUse.openContext(clicker, new BlockPos(1, 2, 3)));
    }

    private long itemContext(BlockPos pos, int face) {
        return id(
                GrugEntityType.ItemUseContext, GrugItemUse.openContext("level", player, pos, face));
    }

    @Test
    void theBlockContextReadsTheClickingPlayer() {
        long context = blockContext(player);
        assertTrue(HostFunctions.BlockUseContext_is_sneaking(context));
        hit = GrugEntityAccess.RayHit.block(1, 2, 3, 4, 1.5, 2.0, 3.5);
        assertEquals(4, HostFunctions.BlockUseContext_get_face(context));
        hit = GrugEntityAccess.RayHit.block(1, 2, 4, 4, 1.5, 2.0, 3.5);
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(context));
        hit = GrugEntityAccess.RayHit.entity(entity, 4.0, 5.0, 6.0);
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(context));
        hit = null;
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(context));
        HostFunctions.BlockUseContext_take_held_item(context);
        assertTrue(calls.contains("takeHeldItem"));
        assertNull(report());
    }

    @Test
    void theBlockContextRefusesWhenClosedOrWithoutPlayerOrAccess() {
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(0));
        assertFalse(HostFunctions.BlockUseContext_is_sneaking(0));
        HostFunctions.BlockUseContext_take_held_item(0);
        long context = blockContext(null);
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(context));
        assertFalse(HostFunctions.BlockUseContext_is_sneaking(context));
        HostFunctions.BlockUseContext_take_held_item(context);
        assertNotNull(report());
        hasAccess = false;
        context = blockContext(player);
        assertEquals(-1, HostFunctions.BlockUseContext_get_face(context));
        assertFalse(HostFunctions.BlockUseContext_is_sneaking(context));
        HostFunctions.BlockUseContext_take_held_item(context);
        assertNotNull(report());
    }

    @Test
    void theItemContextAnswersTheClick() {
        long context = itemContext(new BlockPos(1, 2, 3), 2);
        assertEquals(
                new BlockPos(1, 2, 3), unwrap(HostFunctions.ItemUseContext_get_block_pos(context)));
        assertEquals(2, HostFunctions.ItemUseContext_get_face(context));
        long level = HostFunctions.ItemUseContext_get_level(context);
        assertEquals("level", GrugEntities.entityData.get(level).object);
        assertTrue(HostFunctions.ItemUseContext_is_sneaking(context));
        long item = id(GrugEntityType.Item, "grug:other");
        HostFunctions.ItemUseContext_replace_held_item(context, item);
        held = 1;
        HostFunctions.ItemUseContext_replace_held_item(context, item);
        assertTrue(calls.contains("count 2"));
        assertTrue(calls.contains("item grug:other"));
        HostFunctions.ItemUseContext_replace_held_item(context, id(GrugEntityType.Item, null));
        assertNotNull(report());
    }

    @Test
    void theItemContextAtTheAirAndClosed() {
        long context = itemContext(null, -1);
        assertNull(unwrap(HostFunctions.ItemUseContext_get_block_pos(context)));
        hasAccess = false;
        assertFalse(HostFunctions.ItemUseContext_is_sneaking(context));
        assertNotNull(report());
        GrugItemUse.closeContext();
        assertNull(unwrap(HostFunctions.ItemUseContext_get_block_pos(context)));
        assertEquals(-1, HostFunctions.ItemUseContext_get_face(context));
        assertEquals(0L, HostFunctions.ItemUseContext_get_level(context));
        assertFalse(HostFunctions.ItemUseContext_is_sneaking(context));
        HostFunctions.ItemUseContext_replace_held_item(context, 0);
    }

    @Test
    void entitiesAndItemEntities() {
        long target = id(GrugEntityType.Entity, entity);
        HostFunctions.Entity_damage(target, 2);
        assertEquals(7, HostFunctions.Entity_health(target));
        HostFunctions.Entity_set_on_fire(target, 3);
        HostFunctions.Entity_set_sheep_color(target, 4);
        HostFunctions.Entity_set_sheep_color(target, 16);
        assertNotNull(report());
        long item = id(GrugEntityType.ItemEntity, entity);
        long stackHandle = HostFunctions.ItemEntity_stack(item);
        assertSame(stack, GrugEntities.entityData.get(stackHandle).object);
        HostFunctions.ItemEntity_set_stack(item, stackHandle);
        HostFunctions.ItemEntity_set_unlimited_lifetime(item);
        long position = HostFunctions.ItemEntity_position(item);
        assertEquals(2, ((Vec3) GrugEntities.entityData.get(position).object).y());
        long data = HostFunctions.ItemEntity_get_data(item);
        assertSame(GrugStore.forEntity(entity), GrugEntities.entityData.get(data).object);
        HostFunctions.ItemEntity_discard(item);
        assertNull(GrugEntities.entityData.get(item));
        for (String name :
                new String[] {
                    "damage",
                    "setOnFire",
                    "setSheepColor",
                    "setEntityStack",
                    "keepForever",
                    "discard"
                }) {
            assertTrue(calls.contains(name), name);
        }
    }

    @Test
    void aPlayerWhoStandsAndALoaderWithoutAccess() {
        sneaking = false;
        assertFalse(HostFunctions.BlockUseContext_is_sneaking(blockContext(player)));
        assertFalse(HostFunctions.ItemUseContext_is_sneaking(itemContext(null, -1)));
        hasAccess = false;
        assertEquals(0, HostFunctions.Entity_health(id(GrugEntityType.Entity, entity)));
        assertNotNull(report());
    }

    @Test
    void playersAndAchievements() {
        long id = id(GrugEntityType.Player, player);
        assertEquals("Notch", HostFunctions.Player_get_name(id));
        HostFunctions.Player_close_screen(id);
        assertTrue(calls.contains("closeScreen"));
        HostFunctions.register_achievement("t.root", 0, 0, 0, "");
        HostFunctions.register_achievement("t.child", 0, 1, 0, "t.root");
        HostFunctions.Player_award_achievement(id, "t.child");
        assertFalse(HostFunctions.Player_has_achievement(id, "t.child"));
        HostFunctions.Player_award_achievement(id, "t.root");
        HostFunctions.Player_award_achievement(id, "t.child");
        assertTrue(HostFunctions.Player_has_achievement(id, "t.child"));
        assertNull(report());
        HostFunctions.register_achievement("t.bad", 0, 0, 0, "t.none");
        assertNotNull(report());
        HostFunctions.Player_award_achievement(id, "t.none");
        assertNotNull(report());
        assertFalse(HostFunctions.Player_has_achievement(id, "t.none"));
        assertNotNull(report());
    }

    @Test
    void rayTraceAndHits() {
        long id = id(GrugEntityType.Player, player);
        assertNull(unwrap(HostFunctions.Player_ray_trace(id, 5)));
        hit = GrugEntityAccess.RayHit.block(1, 2, 3, 4, 1.5, 2.0, 3.5);
        Object blockHit = unwrap(HostFunctions.Player_ray_trace(id, 5));
        long blockId = id(GrugEntityType.RayHit, blockHit);
        assertEquals(new BlockPos(1, 2, 3), unwrap(HostFunctions.RayHit_block_pos(blockId)));
        assertNull(unwrap(HostFunctions.RayHit_entity(blockId)));
        assertEquals(4, HostFunctions.RayHit_face(blockId));
        assertEquals(
                new Vec3(1.5, 2.0, 3.5),
                GrugEntities.entityData.get(HostFunctions.RayHit_position(blockId)).object);
        long entityHit =
                id(GrugEntityType.RayHit, GrugEntityAccess.RayHit.entity(entity, 4.0, 5.0, 6.0));
        assertNull(unwrap(HostFunctions.RayHit_block_pos(entityHit)));
        assertSame(entity, unwrap(HostFunctions.RayHit_entity(entityHit)));
        assertEquals(-1, HostFunctions.RayHit_face(entityHit));
    }
}
