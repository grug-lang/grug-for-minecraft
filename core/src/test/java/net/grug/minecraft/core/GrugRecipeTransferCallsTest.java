package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The transfer button's two halves, {@link GrugRecipeTransferCalls#state} and {@link
 * GrugRecipeTransferCalls#performOnServer}, which read the client's screen and the server's menu
 * through the adapter (#867). Each test names the screen kind and the menu it has, so the arm a
 * loader answers is the one being pinned.
 */
class GrugRecipeTransferCallsTest {

    private static final Object OAK_LOG = "oak log";

    /**
     * A menu of a crafting table whose slots are arrays: the output, the 3 by 3 grid and the
     * player's own 36 slots, which is the reference's layout. A slot that is locked refuses a
     * pickup and a placement, which is how the reference's menu says a slot is not free.
     */
    private static final class Menu implements GrugRecipeTransfer.Slots {
        final Object[] items = new Object[46];
        final int[] counts = new int[46];
        final boolean[] locked = new boolean[46];
        boolean changed;

        @Override
        public int slotCount() {
            return items.length;
        }

        @Override
        public Object item(int slot) {
            return items[slot];
        }

        @Override
        public int count(int slot) {
            return counts[slot];
        }

        @Override
        public int maxStack(int slot, Object item) {
            return 64;
        }

        @Override
        public boolean mayPickup(int slot) {
            return !locked[slot];
        }

        @Override
        public boolean mayPlace(int slot, Object item) {
            return !locked[slot];
        }

        @Override
        public int insert(int slot, Object item, int count, int limit) {
            if (items[slot] != null && !items[slot].equals(item)) {
                return 0;
            }
            int room = Math.min(count, Math.min(limit, 64 - counts[slot]));
            items[slot] = item;
            counts[slot] += room;
            return room;
        }

        @Override
        public int remove(int slot, int count) {
            int taken = Math.min(count, counts[slot]);
            counts[slot] -= taken;
            if (counts[slot] == 0) {
                items[slot] = null;
            }
            return taken;
        }

        @Override
        public void set(int slot, Object item, int count) {
            items[slot] = item;
            counts[slot] = count;
        }

        @Override
        public void drop(Object item, int count) {}

        @Override
        public void changed() {
            changed = true;
        }
    }

    /** The adapter's answer to the calls the two transfer halves make, and nothing else. */
    private static ModLoaderAdapter adapter(
            boolean possible, String screenKind, GrugRecipeTransfer.Slots slots) {
        return adapter(possible, screenKind, "crafting", slots);
    }

    private static ModLoaderAdapter adapter(
            boolean possible, String screenKind, String menuKind, GrugRecipeTransfer.Slots slots) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            switch (method.getName()) {
                                case "containerTransferPossible":
                                    return possible;
                                case "containerScreenKind":
                                    return screenKind;
                                case "containerMenuKind":
                                    return menuKind;
                                case "containerSlots":
                                    return slots;
                                case "recipeCategoryReference":
                                    return "crafting";
                                case "recipeCategoryCount":
                                    return 1;
                                case "recipeCount":
                                    return 1;
                                case "recipeEntry":
                                    return logRecipe();
                                default:
                                    throw new AssertionError(
                                            "unexpected adapter call: " + method.getName());
                            }
                        });
    }

    /** A 3 by 3 recipe whose only input is one log, so the grid's first cell takes it. */
    private static GrugRecipeBook.Entry logRecipe() {
        List<GrugRecipeBook.Slot> slots = new ArrayList<GrugRecipeBook.Slot>();
        slots.add(new GrugRecipeBook.Slot(new ArrayList<Object>(Arrays.asList(OAK_LOG)), 1));
        for (int index = 1; index < 9; index++) {
            slots.add(new GrugRecipeBook.Slot(new ArrayList<Object>(), 1));
        }
        return new GrugRecipeBook.Entry(slots, 1);
    }

    private static Menu menuWithLog() {
        Menu menu = new Menu();
        menu.set(10, OAK_LOG, 1);
        return menu;
    }

    @Test
    void noServerCanCarryTheMove() {
        Menu menu = menuWithLog();
        assertEquals(
                GrugRecipeTransfer.NO_SERVER,
                GrugRecipeTransferCalls.state(adapter(false, "crafting", menu), 0, 0));
    }

    @Test
    void aMenuNoHandlerNamesIsInternal() {
        Menu menu = menuWithLog();
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransferCalls.state(adapter(true, "furnace", menu), 0, 0));
    }

    @Test
    void aMissingMenuIsInternal() {
        Menu menu = menuWithLog();
        assertEquals(
                GrugRecipeTransfer.INTERNAL,
                GrugRecipeTransferCalls.state(adapter(true, "crafting", null), 0, 0));
    }

    @Test
    void anItemTheMenuHoldsIsAvailable() {
        Menu menu = menuWithLog();
        assertEquals(
                GrugRecipeTransfer.AVAILABLE,
                GrugRecipeTransferCalls.state(adapter(true, "crafting", menu), 0, 0));
    }

    @Test
    void anItemTheMenuDoesNotHoldIsMissing() {
        Menu menu = new Menu();
        assertEquals(
                GrugRecipeTransfer.MISSING,
                GrugRecipeTransferCalls.state(adapter(true, "crafting", menu), 0, 0));
    }

    @Test
    void theMenuWhenThereIsNoScreenNamesTheKind() {
        Menu menu = menuWithLog();
        ModLoaderAdapter adapter = adapter(true, null, menu);
        assertEquals(GrugRecipeTransfer.AVAILABLE, GrugRecipeTransferCalls.state(adapter, 0, 0));
    }

    @Test
    void theServerMovesTheRecipeIntoItsOwnMenu() {
        Menu menu = menuWithLog();
        assertTrue(
                GrugRecipeTransferCalls.performOnServer(
                        adapter(true, "crafting", menu), "player", 0, 0, false));
        assertEquals(OAK_LOG, menu.items[1]);
        assertEquals(1, menu.counts[1]);
        assertNull(menu.items[10]);
        assertTrue(menu.changed);
    }

    @Test
    void theServerMovesNothingWhenTheRecipeIsMissing() {
        Menu menu = new Menu();
        assertFalse(
                GrugRecipeTransferCalls.performOnServer(
                        adapter(true, "crafting", menu), "player", 0, 0, false));
    }

    @Test
    void theServerMovesNothingForARecipeTheBookDoesNotHold() {
        Menu menu = menuWithLog();
        ModLoaderAdapter adapter = adapter(true, "crafting", menu);
        for (int[] pair : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            assertFalse(
                    GrugRecipeTransferCalls.performOnServer(
                            adapter, "player", pair[0], pair[1], false));
        }
        assertEquals(OAK_LOG, menu.items[10]);
    }

    @Test
    void theServerPicksTheHandlerByItsOwnMenuNotTheScreen() {
        Menu menu = menuWithLog();
        assertFalse(
                GrugRecipeTransferCalls.performOnServer(
                        adapter(true, "crafting", "furnace", menu), "player", 0, 0, false));
        assertEquals(OAK_LOG, menu.items[10]);
    }

    @Test
    void aMoveOutdatesASettledAnswer() {
        long before = GrugWorldRevision.current();
        GrugRecipeTransferCalls.performOnServer(
                adapter(true, "crafting", menuWithLog()), "player", 0, 0, false);
        assertTrue(GrugWorldRevision.current() > before);
    }

    @Test
    void theServerMovesNothingWithoutAMenu() {
        assertFalse(
                GrugRecipeTransferCalls.performOnServer(
                        adapter(true, "crafting", null), "player", 0, 0, false));
    }

    @Test
    void theServerMovesNothingWithoutAHandler() {
        Menu menu = menuWithLog();
        assertFalse(
                GrugRecipeTransferCalls.performOnServer(
                        adapter(true, "crafting", "furnace", menu), "player", 0, 0, false));
    }
}
