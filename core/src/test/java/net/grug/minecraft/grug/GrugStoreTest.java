package net.grug.minecraft.grug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** The rows behind the grug {@code Store} class (#1836, #2439). */
class GrugStoreTest {
    @AfterEach
    void clear() {
        GrugStore.clearAll();
    }

    private static String problem(Runnable call) {
        return assertThrows(GrugStore.Problem.class, call::run).getMessage();
    }

    @Test
    void rowsBelongToOneModAndAreClearedTogether() {
        GrugStore store = GrugStore.forMod("a");
        assertSame(store, GrugStore.forMod("a"));
        assertNotSame(store, GrugStore.forMod("b"));
        store.setNumber("n", 1);
        GrugStore.clearAll();
        assertFalse(GrugStore.forMod("a").has("n"));
    }

    @Test
    void aBagCrossesAStreamWithItsNumbersAndTexts() throws IOException {
        GrugStore bag = GrugStore.forBag("from");
        bag.setNumber("n", 2);
        bag.listAppend("l");
        bag.setListNumber("l", 0, "x", 5);
        bag.setListText("l", 0, "y", "text");
        bag.setListItem("l", 0, "i", new Object());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        GrugStore.writeBag("from", new DataOutputStream(bytes));
        GrugStore.forBag("to").setNumber("stale", 1);
        GrugStore.readBag(
                "to", new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        GrugStore copy = GrugStore.forBag("to");
        assertFalse(copy.has("stale"));
        assertEquals(2, copy.getNumber("n"));
        assertEquals(1, copy.listSize("l"));
        assertEquals(5, copy.getListNumber("l", 0, "x"));
        assertEquals("text", copy.getListText("l", 0, "y"));
        assertNull(copy.getListItem("l", 0, "i"));
    }

    @Test
    void numbers() {
        GrugStore store = GrugStore.forMod("a");
        assertEquals(0, store.getNumber("n"));
        store.setNumber("n", 2);
        store.setNumber("n", 3);
        assertEquals(3, store.getNumber("n"));
        assertTrue(store.has("n"));
        store.remove("n");
        assertFalse(store.has("n"));
    }

    @Test
    void records() {
        GrugStore store = GrugStore.forMod("a");
        assertEquals(0, store.listSize("l"));
        assertEquals(0, store.listAppend("l"));
        assertEquals(1, store.listAppend("l"));
        assertEquals(2, store.listSize("l"));
        assertEquals(0, store.getListNumber("l", 0, "x"));
        assertEquals("", store.getListText("l", 0, "x"));
        assertNull(store.getListItem("l", 0, "x"));
        Object item = new Object();
        store.setListNumber("l", 1, "x", 5);
        store.setListText("l", 1, "x", "text");
        store.setListItem("l", 1, "x", item);
        store.listRemove("l", 0);
        assertEquals(1, store.listSize("l"));
        assertEquals(5, store.getListNumber("l", 0, "x"));
        assertEquals("text", store.getListText("l", 0, "x"));
        assertSame(item, store.getListItem("l", 0, "x"));
    }

    @Test
    void sortingIsStableBothWays() {
        GrugStore store = GrugStore.forMod("a");
        store.sortList("never written", "x", false);
        double[] numbers = {2, 1, 2, 0};
        for (int i = 0; i < numbers.length; i++) {
            store.listAppend("l");
            store.setListNumber("l", i, "x", numbers[i]);
            store.setListNumber("l", i, "id", i);
        }
        store.sortList("l", "x", false);
        assertEquals("3 1 0 2", ids(store));
        store.sortList("l", "x", true);
        assertEquals("0 2 1 3", ids(store));
        store.setListText("l", 0, "name", "b");
        store.setListText("l", 1, "name", "a");
        store.sortList("l", "name", false);
        assertEquals("1 3 2 0", ids(store));
        store.sortList("l", "name", true);
        assertEquals("0 2 1 3", ids(store));
        // A record with the field sorts after the ones without, whichever side is asked first.
        store.sortList("l", "name", false);
        assertEquals("1 3 2 0", ids(store));
    }

    @Test
    void aRecordWithoutTheTextSortsFirstFromEitherSide() {
        GrugStore store = GrugStore.forMod("a");
        for (int with = 0; with < 2; with++) {
            store.remove("l");
            store.listAppend("l");
            store.listAppend("l");
            store.setListText("l", with, "name", "a");
            store.setListNumber("l", with, "id", 1);
            store.sortList("l", "name", false);
            assertEquals("0 1", ids(store));
        }
    }

    private static String ids(GrugStore store) {
        StringBuilder ids = new StringBuilder();
        for (int i = 0; i < store.listSize("l"); i++) {
            ids.append((int) store.getListNumber("l", i, "id")).append(' ');
        }
        return ids.toString().trim();
    }

    @Test
    void theOtherKindAndABadIndexAreRefused() {
        GrugStore store = GrugStore.forMod("a");
        store.setNumber("n", 1);
        store.listAppend("l");
        assertEquals(
                "Store.get_number: the key l holds a list, not a number",
                problem(() -> store.getNumber("l")));
        assertEquals(
                "Store.set_number: the key l holds a list, so remove it first to reuse the name",
                problem(() -> store.setNumber("l", 1)));
        assertEquals(
                "Store.list_size: the key n holds a number, not a list",
                problem(() -> store.listSize("n")));
        assertEquals(
                "Store.list_append: the key n holds a number, so remove it first to reuse the name",
                problem(() -> store.listAppend("n")));
        assertEquals(
                "Store.sort_list: the key n holds a number, not a list",
                problem(() -> store.sortList("n", "x", false)));
        assertEquals(
                "The index has to be a whole number from 0 to 0",
                problem(() -> store.listRemove("l", 0.5)));
        assertEquals(
                "The index has to be a whole number from 0 to 0",
                problem(() -> store.listRemove("l", -1)));
        assertEquals(
                "The index has to be a whole number from 0 to 0",
                problem(() -> store.listRemove("missing", 1e10)));
        assertEquals("There is no record at index 1", problem(() -> store.listRemove("l", 1)));
        assertEquals("There is no record at index 0", problem(() -> store.listRemove("n", 0)));
    }
}
