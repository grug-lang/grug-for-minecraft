package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.util.Collections;

class GrugItemViewTest {
    private static GrugStore store(int records) {
        GrugStore.clearAll();
        GrugStore store = GrugStore.forMod("view_test");
        for (int i = 0; i < records; i++) {
            store.listAppend("items");
            store.setListItem("items", i, "item", "item" + i);
            store.setListNumber("items", i, "count", i);
        }
        return store;
    }

    @Test
    void readsTheListAndScrollsInRowsUpToTheLastPage() {
        GrugStore store = store(30);
        store.listAppend("items");
        GrugItemView view = new GrugItemView(store, "items", 8, 18, 3);
        assertTrue(view.refresh(String::valueOf));
        assertFalse(view.refresh(String::valueOf));
        // The record with no item is left out.
        assertEquals(30, view.rows.size());
        view.visibleRows = 4;
        assertEquals(6, view.maxScroll());
        view.scrollBy(100);
        assertEquals(6, view.scroll);
        assertEquals("item18", view.rowAt(0).itemName);
        assertNull(view.rowAt(12));
        view.scrollBy(-100);
        assertEquals(0, view.scroll);
        assertEquals(4, view.cellAt(18, 18));
        assertEquals(-1, view.cellAt(-2, 0));
        assertEquals(-1, view.cellAt(54, 0));
        assertEquals(-1, view.cellAt(0, -2));
        assertEquals(-1, view.cellAt(0, 72));
        assertEquals("pick:1:4", view.press("pick", 4, 1));

        store.setListNumber("items", 0, "count", 7);
        assertTrue(view.refresh(String::valueOf));
        store.setListNumber("items", 0, "damage", 1);
        assertTrue(view.refresh(String::valueOf));
        store.setListItem("items", 0, "item", "other");
        assertTrue(view.refresh(String::valueOf));
    }

    @Test
    void aWheelPressScrollsTheViewItNames() {
        GrugItemView view = new GrugItemView(store(30), "items", 8, 18, 3);
        view.refresh(String::valueOf);
        String press = GrugItemView.wheelPress(0, 2, 4);
        assertTrue(GrugItemView.applyWheel(Collections.singletonList(view), press));
        assertEquals(2, view.scroll);
        assertFalse(GrugItemView.applyWheel(Collections.singletonList(view), "pick:0:1"));
        assertFalse(GrugItemView.sent("items", 0, 0, 1).refresh(String::valueOf));
    }
}
