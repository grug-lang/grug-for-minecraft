package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.ModLoaderAdapter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** Covers the host functions that reach a whole item stack (#2439). */
class HostFunctionsStacksTest {
    private static final class Stack {
        final String item;
        double damage;
        double count;
        String dataId;
        String name;

        Stack(String item, double damage, double count) {
            this.item = item;
            this.damage = damage;
            this.count = count;
        }
    }

    private static final class Stacks implements GrugStacks {
        final Stack[] slots = new Stack[2];
        final Stack[] inventory = new Stack[36];
        Stack held;
        Stack cursor;
        Stack result;
        final List<String> calls = new ArrayList<>();

        @Override
        public Object stackInSlot(Object blockEntity, int slot) {
            return slots[slot];
        }

        @Override
        public void setStackInSlot(Object blockEntity, int slot, Object stack) {
            slots[slot] = (Stack) stack;
        }

        @Override
        public String dataId(Object stack) {
            return ((Stack) stack).dataId;
        }

        @Override
        public void setDataId(Object stack, String id) {
            ((Stack) stack).dataId = id;
        }

        @Override
        public String customName(Object stack) {
            return ((Stack) stack).name;
        }

        @Override
        public void setCustomName(Object stack, String name) {
            ((Stack) stack).name = name;
        }

        @Override
        public boolean wear(Object stack, int amount) {
            calls.add("wear " + amount);
            return true;
        }

        @Override
        public String blockCustomName(Object blockEntity) {
            return "Named";
        }

        @Override
        public Object heldStack(Object player) {
            return held;
        }

        @Override
        public Object cursorStack(Object player) {
            return cursor;
        }

        @Override
        public void setCursorStack(Object player, Object stack) {
            cursor = (Stack) stack;
        }

        @Override
        public Object inventoryStack(Object player, int slot) {
            return inventory[slot];
        }

        @Override
        public int giveStack(Object player, Object stack) {
            return 3;
        }

        @Override
        public int takeInventoryItems(Object player, int slot, int count) {
            calls.add("take " + slot + " " + count);
            return count;
        }

        @Override
        public Object smeltResult(Object item, int damage) {
            return "sand".equals(item) ? new Stack("glass", 0, 1) : null;
        }

        @Override
        public Object copyStack(Object stack) {
            Stack source = (Stack) stack;
            return new Stack(source.item, source.damage, source.count);
        }

        @Override
        public void addSmeltingRecipe(Object item, int damage, Object output, float experience) {
            calls.add("smelt " + item + " " + damage + " " + experience);
        }
    }

    private final Stacks stacks = new Stacks();
    private boolean hasStacks = true;
    private final Object blockEntity = new Object();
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
                                        case "stacks":
                                            return hasStacks ? stacks : null;
                                        case "getStackCount":
                                            return ((Stack) args[0]).count;
                                        case "getStackDamage":
                                            return ((Stack) args[0]).damage;
                                        case "getStackItem":
                                            return ((Stack) args[0]).item;
                                        case "getItemBurnTime":
                                            return "coal".equals(args[0]) ? 1600 : 0;
                                        case "getResultStack":
                                            return stacks.result;
                                        case "getInventorySize":
                                            return 2.0;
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

    private static long stackId(Stack stack) {
        return id(GrugEntityType.ItemStack, stack);
    }

    private static Object valueOf(long option) {
        GrugOption value = (GrugOption) GrugEntities.entityData.get(option).object;
        Object inner = value.value();
        if (inner instanceof Long) return GrugEntities.entityData.get((Long) inner).object;
        return inner;
    }

    private static String report() {
        Object thrown = GrugErrors.takeHostFunctionException();
        return thrown == null ? null : thrown.toString();
    }

    @Test
    void aStackAnswersWhatItHoldsAndItsFuelValue() {
        long coal = stackId(new Stack("coal", 1, 5));
        assertEquals(5.0, HostFunctions.ItemStack_count(coal));
        assertEquals(1.0, HostFunctions.ItemStack_damage(coal));
        assertEquals(
                "coal", GrugEntities.entityData.get(HostFunctions.ItemStack_item(coal)).object);
        assertEquals(1600.0, HostFunctions.ItemStack_get_burn_time(coal));
    }

    @Test
    void dataBelongsToTheStackAndTheIdIsKeptWithIt() {
        Stack cell = new Stack("cell", 0, 1);
        long first = HostFunctions.ItemStack_get_data(stackId(cell));
        HostFunctions.Store_set_number(first, "bytes", 8);
        assertNotNull(cell.dataId);
        long again = HostFunctions.ItemStack_get_data(stackId(cell));
        assertEquals(8.0, HostFunctions.Store_get_number(again, "bytes"));
        long other = HostFunctions.ItemStack_get_data(stackId(new Stack("cell", 0, 1)));
        assertEquals(0.0, HostFunctions.Store_get_number(other, "bytes"));
    }

    @Test
    void anAddedRecipeAnswersItsOwnDamageAndReplacesTheOneBefore() {
        long input = id(GrugEntityType.Item, "stick");
        HostFunctions.add_smelting_recipe(input, 0, stackId(new Stack("coal", 1, 2)), 0.5);
        Stack first = (Stack) valueOf(HostFunctions.item_smelt_result(input, 0));
        assertEquals("coal", first.item);
        assertEquals(2.0, first.count);
        assertNull(valueOf(HostFunctions.item_smelt_result(input, 1)));
        HostFunctions.add_smelting_recipe(input, 0, stackId(new Stack("flint", 0, 1)), 0);
        assertEquals("flint", ((Stack) valueOf(HostFunctions.item_smelt_result(input, 0))).item);
        assertEquals("smelt stick 0 0.5", stacks.calls.get(0));
        assertNull(report());
    }

    @Test
    void negativeExperienceAddsNoRecipe() {
        long input = id(GrugEntityType.Item, "bone");
        HostFunctions.add_smelting_recipe(input, 0, stackId(new Stack("coal", 0, 1)), -1);
        assertNotNull(report());
        assertNull(valueOf(HostFunctions.item_smelt_result(input, 0)));
    }

    @Test
    void aStackIsNamedAndWorn() {
        Stack tool = new Stack("tool", 0, 1);
        assertNull(valueOf(HostFunctions.ItemStack_get_custom_name(stackId(tool))));
        HostFunctions.ItemStack_set_custom_name(stackId(tool), "Bob");
        assertEquals("Bob", valueOf(HostFunctions.ItemStack_get_custom_name(stackId(tool))));
        assertTrue(HostFunctions.ItemStack_wear(stackId(tool), 2));
        assertEquals("wear 2", stacks.calls.get(0));
    }

    @Test
    void smeltingAnswersAStackOrNone() {
        long sand = HostFunctions.item_smelt_result(id(GrugEntityType.Item, "sand"), 0);
        assertEquals("glass", ((Stack) valueOf(sand)).item);
        assertNull(valueOf(HostFunctions.item_smelt_result(id(GrugEntityType.Item, "dirt"), 0)));
    }

    @Test
    void thePlayersHandCursorAndInventory() {
        long player = id(GrugEntityType.Player, new Object());
        assertNull(valueOf(HostFunctions.Player_get_held_stack(player)));
        stacks.held = new Stack("a", 0, 0);
        assertNull(valueOf(HostFunctions.Player_get_held_stack(player)));
        stacks.held = new Stack("a", 0, 2);
        assertSame(stacks.held, valueOf(HostFunctions.Player_get_held_stack(player)));
        Stack carried = new Stack("b", 0, 1);
        HostFunctions.Player_set_cursor_stack(player, stackId(carried));
        assertSame(carried, valueOf(HostFunctions.Player_get_cursor_stack(player)));
        HostFunctions.Player_clear_cursor_stack(player);
        assertNull(valueOf(HostFunctions.Player_get_cursor_stack(player)));
        stacks.inventory[35] = new Stack("c", 0, 1);
        assertSame(
                stacks.inventory[35],
                valueOf(HostFunctions.Player_get_inventory_stack(player, 35)));
        assertEquals(3.0, HostFunctions.Player_give_stack(player, stackId(carried)));
        assertEquals(4.0, HostFunctions.Player_take_inventory_items(player, 0, 4));
        assertNull(report());
        assertEquals(0.0, HostFunctions.Player_take_inventory_items(player, 0, -1));
        assertEquals(
                "Player.take_inventory_items: The count has to be a whole number of 0 or more,"
                        + " and was -1.",
                report());
    }

    @Test
    void anInventorySlotOutsideThePlayersIsAnError() {
        long player = id(GrugEntityType.Player, new Object());
        for (double slot : new double[] {-1, 36, 0.5}) {
            assertEquals(0L, HostFunctions.Player_get_inventory_stack(player, slot));
            assertNotNull(report());
        }
        assertEquals(0.0, HostFunctions.Player_take_inventory_items(player, 36, 1));
        assertNotNull(report());
        assertTrue(stacks.calls.isEmpty());
    }

    @Test
    void aBlockEntitysSlotsResultAndName() {
        long be = id(GrugEntityType.BlockEntity, blockEntity);
        assertNull(valueOf(HostFunctions.BlockEntity_get_item_stack_in_slot(be, 1)));
        Stack stack = new Stack("a", 0, 1);
        HostFunctions.BlockEntity_set_item_stack_in_slot(be, 1, stackId(stack));
        assertSame(stack, valueOf(HostFunctions.BlockEntity_get_item_stack_in_slot(be, 1)));
        assertEquals(0.0, HostFunctions.BlockEntity_get_crafting_result_count(be));
        assertNull(valueOf(HostFunctions.BlockEntity_get_crafting_result_stack(be)));
        stacks.result = stack;
        assertEquals(1.0, HostFunctions.BlockEntity_get_crafting_result_count(be));
        assertSame(stack, valueOf(HostFunctions.BlockEntity_get_crafting_result_stack(be)));
        assertEquals("Named", valueOf(HostFunctions.BlockEntity_get_custom_name(be)));
        for (double slot : new double[] {-1, 2, 0.5}) {
            assertEquals(0L, HostFunctions.BlockEntity_get_item_stack_in_slot(be, slot));
            assertNotNull(report());
        }
        HostFunctions.BlockEntity_set_item_stack_in_slot(be, 2, stackId(stack));
        assertNotNull(report());
    }

    @Test
    void aLoaderWithoutStackOperationsReportsEachCall() {
        hasStacks = false;
        long be = id(GrugEntityType.BlockEntity, blockEntity);
        assertFalse(HostFunctions.ItemStack_wear(stackId(new Stack("a", 0, 1)), 1));
        assertNotNull(report());
        assertEquals(0L, HostFunctions.BlockEntity_get_item_stack_in_slot(be, 0));
        assertNotNull(report());
        HostFunctions.BlockEntity_set_item_stack_in_slot(be, 0, 1);
        assertNotNull(report());
        assertEquals(0L, HostFunctions.BlockEntity_get_custom_name(be));
        assertNotNull(report());
    }
}
