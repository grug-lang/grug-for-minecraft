package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.grug.minecraft.grug.GrugErrors;
import net.grug.minecraft.grug.GrugTestState;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * The give path from a script to the player: the local give singleplayer does, and the item the
 * client of a server-driven run names to the server instead (#1099).
 */
class GrugGiveCallsTest {
    /**
     * The parts of the adapter a give uses, and nothing else: a list of named items by index, the
     * player a give goes to and the give itself. Any other call fails the test, which is how a give
     * that started asking the adapter something else is noticed.
     */
    private static final class Items {
        final List<Object> list = new ArrayList<>();
        final Map<Object, String> names = new IdentityHashMap<>();
        final List<String> given = new ArrayList<>();

        /** The items the player was given, so a test can say which one of a shared name it was. */
        final List<Object> givenItems = new ArrayList<>();

        Object player = "the player";

        /** A count to answer instead of the list's, for a loader whose item list is absent. */
        Integer countOverride = null;

        /** Whether the player is an operator. */
        boolean operator = true;

        /** Whether this process is a client joined to a server, which the give names itself to. */
        boolean joined = false;

        final List<String> asked = new ArrayList<>();

        Object add(String name) {
            Object item = new Object();
            list.add(item);
            names.put(item, name);
            return item;
        }

        ModLoaderAdapter adapter() {
            return (ModLoaderAdapter)
                    java.lang.reflect.Proxy.newProxyInstance(
                            ModLoaderAdapter.class.getClassLoader(),
                            new Class<?>[] {ModLoaderAdapter.class},
                            (proxy, method, args) -> {
                                switch (method.getName()) {
                                    case "itemCount":
                                        return countOverride != null ? countOverride : list.size();
                                    case "itemByIndex":
                                        int index = (Integer) args[0];
                                        return index >= 0 && index < list.size()
                                                ? list.get(index)
                                                : null;
                                    case "itemName":
                                        return names.get(args[0]);
                                    case "testPlayer":
                                        return player;
                                    case "isOperator":
                                        return operator;
                                    case "askServerToGive":
                                        if (joined) asked.add(args[0] + "x" + args[1]);
                                        return joined;
                                    case "giveItemCountToPlayer":
                                        given.add(
                                                args[0] + " " + names.get(args[1]) + "x" + args[2]);
                                        givenItems.add(args[1]);
                                        return null;
                                    default:
                                        throw new AssertionError(
                                                "a give does not ask " + method.getName());
                                }
                            });
        }
    }

    /**
     * Whether a run was active before this test, put back afterwards. A dropped give is reported as
     * the running test's error, so the tests here choose the run state instead of inheriting
     * whatever the last test class left.
     */
    private boolean savedRunActive;

    @BeforeEach
    void startWithNoRunActive() {
        savedRunActive = GrugTestState.testRunActive;
        GrugTestState.testRunActive = false;
        GrugErrors.takeHostFunctionException();
    }

    @AfterEach
    void restoreTheRunAndWhatWasReported() {
        GrugTestState.testRunActive = savedRunActive;
        GrugErrors.takeHostFunctionException();
        synchronized (GrugErrors.runtimeErrorQueue) {
            GrugErrors.runtimeErrorQueue.clear();
        }
    }

    @Test
    void anItemIsNamedByTheNameItsLoaderGivesIt() {
        Items items = new Items();
        Object stone = items.add("minecraft:stone");
        Object dirt = items.add("minecraft:dirt");
        ModLoaderAdapter adapter = items.adapter();

        assertEquals("minecraft:stone", adapter.itemName(stone));
        assertEquals("minecraft:dirt", adapter.itemName(dirt));
        assertNull(adapter.itemName(new Object()), "an item no loader made has no name");
    }

    @Test
    void aProcessWithNoRunGivesThroughItsOwnAdapter() {
        Items items = new Items();
        Object stone = items.add("minecraft:stone");
        // A client that never started a run is the singleplayer case: this process holds the
        // player, so the give is its own.
        new GrugControlClient(
                noLink(), noCapture(), GrugControlClient.adapterCaller(items::adapter), -1, -1);

        GrugGiveCalls.give(items.adapter(), items.player, stone, 1, "give_item");

        assertEquals(List.of("the player minecraft:stonex1"), items.given);
    }

    @Test
    void aJoinedClientNamesTheItemToTheServerAndGivesNothingItself() {
        Items items = new Items();
        items.add("minecraft:stone");
        Object dirt = items.add("minecraft:dirt");
        List<byte[]> sent = new ArrayList<>();
        GrugControlClient client =
                new GrugControlClient(
                        sent::add,
                        noCapture(),
                        GrugControlClient.adapterCaller(items::adapter),
                        -1,
                        -1);
        client.beginRun();
        sent.clear();

        GrugGiveCalls.give(items.adapter(), items.player, dirt, 64, "give_item_stack");

        assertEquals(1, sent.size());
        GrugControlWire.Message give = GrugControlWire.decode(sent.get(0));
        assertEquals(GrugControlWire.GIVE_REQUEST, give.type);
        assertEquals("minecraft:dirt", give.text);
        assertEquals(64, give.x1);
        assertTrue(items.given.isEmpty(), "the client's own copy is not written");
    }

    @Test
    void aGiveQueuedWhileItsTestRunsAppliesOnce() {
        List<String> applied = new ArrayList<>();

        // The give captured the reset count 3 and nothing has reset since, so this give is the
        // test's own and lands exactly once, which is the arm a normal give takes.
        GrugGiveCalls.applyQueuedGiveIfCurrent(3, 3, () -> applied.add("minecraft:stone"));

        assertEquals(List.of("minecraft:stone"), applied);
    }

    @Test
    void aGiveQueuedAsItsTestEndedIsDroppedByTheNextTestsReset() {
        List<String> applied = new ArrayList<>();

        // The give captured 3 but the runner reset in between, which clears the inventory for the
        // next test: applying it now would leak the item into a test that never asked for it, so it
        // never runs (#1144). This is the arm the game run reaches only when the give-queue tests
        // land in one order, and the unit test is its deterministic proof.
        GrugGiveCalls.applyQueuedGiveIfCurrent(3, 4, () -> applied.add("minecraft:stone"));

        assertTrue(applied.isEmpty(), "a give the next test's reset dropped is not applied");
    }

    @Test
    void anItemTheClientCannotNameIsReportedAndNothingIsGiven() {
        Items items = new Items();
        List<byte[]> sent = joinedClient(items);
        Object nameless = new Object();

        String report = giveAndReadReport(items, nameless);

        // No name identifies the item, so no give is sent and nothing is written to a copy the
        // server would overwrite; the call is an err instead, which is what the printed report is.
        assertTrue(sent.isEmpty());
        assertTrue(items.given.isEmpty());
        assertTrue(report.contains("cannot name the item"), report);
    }

    @Test
    void anItemTheClientNamesAsTheEmptyStringIsReportedAndNothingIsGiven() {
        Items items = new Items();
        List<byte[]> sent = joinedClient(items);
        Object emptyNamed = items.add("");

        String report = giveAndReadReport(items, emptyNamed);

        // A loader whose item names itself as nothing has not named it either: the server would
        // find no item under the empty name, so this is the same report as an item with no name.
        assertTrue(sent.isEmpty());
        assertTrue(items.given.isEmpty());
        assertTrue(report.contains("cannot name the item"), report);
    }

    @Test
    void theServerGivesTheItemItsOwnListNames() {
        Items items = new Items();
        items.add("minecraft:stone");
        Object dirt = items.add("minecraft:dirt");

        GrugGiveCalls.giveOnServer(items.adapter(), "minecraft:dirt", 64);

        assertEquals(List.of("the player minecraft:dirtx64"), items.given);
        assertNull(GrugGiveCalls.itemNamed(items.adapter(), "minecraft:gravel"));
        assertEquals(dirt, GrugGiveCalls.itemNamed(items.adapter(), "minecraft:dirt"));
    }

    @Test
    void theServerScanSkipsASlotItsListHoldsNoItemIn() {
        Items items = new Items();
        items.list.add(null);
        Object dirt = items.add("minecraft:dirt");

        // A list can hold an empty slot, which names nothing: the scan goes past it rather than
        // treating it as an item or stopping at it, so the give still finds the item after it.
        assertEquals(dirt, GrugGiveCalls.itemNamed(items.adapter(), "minecraft:dirt"));
    }

    @Test
    void itemsWhoseLoaderNamesThemAlikeAreToldApartByTheirPlaceAmongThem() {
        Items items = new Items();
        Object stone = items.add("minecraft:stone");
        Object first = items.add("item.record");
        Object second = items.add("item.record");
        Object third = items.add("item.record");
        // A list can hold an empty slot, which names nothing: the count of a name goes past it
        // rather than letting it stand in for one of the items that answer the name.
        items.list.add(0, null);
        ModLoaderAdapter adapter = items.adapter();

        // 1.2.5 names its eleven music discs alike, so the name alone is not an identity: each
        // disc's name says which of them it is, and the stone keeps the name it always had.
        assertEquals("item.record#0", GrugGiveCalls.giveName(adapter, first));
        assertEquals("item.record#1", GrugGiveCalls.giveName(adapter, second));
        assertEquals("item.record#2", GrugGiveCalls.giveName(adapter, third));
        assertEquals("minecraft:stone", GrugGiveCalls.giveName(adapter, stone));

        assertEquals(first, GrugGiveCalls.itemNamed(adapter, "item.record#0"));
        assertEquals(third, GrugGiveCalls.itemNamed(adapter, "item.record#2"));
        // A bare name is still the first item of that name, which is what a client whose loader
        // cannot tell them apart sends, and what every loader's items answer.
        assertEquals(first, GrugGiveCalls.itemNamed(adapter, "item.record"));
    }

    @Test
    void aSharedNameIsTheSameItemInTwoListsThatIndexTheirItemsDifferently() {
        // The two lists hold the same items in a different order, which is the case the name
        // exists for (#1099): each disc's place among the discs is the same in both, so the server
        // finds the disc the client clicked even though its own list puts it elsewhere.
        Items client = new Items();
        client.add("minecraft:stone");
        client.add("item.record");
        Object clicked = client.add("item.record");
        client.list.add(0, new Object());

        Items server = new Items();
        server.add("item.record");
        server.add("minecraft:stone");
        Object serverSecond = server.add("item.record");

        String name = GrugGiveCalls.giveName(client.adapter(), clicked);
        assertEquals("item.record#1", name);
        GrugGiveCalls.giveOnServer(server.adapter(), name, 1);

        assertEquals(List.of(serverSecond), server.givenItems);
        assertTrue(client.givenItems.isEmpty(), "the client gives it to no player of its own");
    }

    @Test
    void aNameThatIsNoPlaceAmongTheItemsIsNotAnItem() {
        Items items = new Items();
        items.list.add(null);
        items.add("minecraft:stone");
        items.add("item.record");
        ModLoaderAdapter adapter = items.adapter();

        // Odd messages name nothing: no message at all, a place that is not a number, an empty
        // place, a place past the last item of that name, and one past what an int holds.
        assertNull(GrugGiveCalls.itemNamed(adapter, null));
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#x"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#1"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#999999999999999999999"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "#0"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "minecraft:gravel"));
    }

    @Test
    void anOccurrenceNameIsTheOccurrenceEvenWhenAnItemIsLiterallyNamedThat() {
        Items items = new Items();
        Object first = items.add("item.record");
        Object second = items.add("item.record");
        Object literal = items.add("item.record#1");
        ModLoaderAdapter adapter = items.adapter();

        // The occurrence form exists because the discs share a name, so item.record#1 is the
        // second disc even when an item is literally named item.record#1. A literal name that
        // ends in a place is escaped with its own place instead, so the item is still reachable
        // and its own give name does not silently name another item.
        Object named = GrugGiveCalls.itemNamed(adapter, "item.record#1");
        assertTrue(
                named == second,
                "item.record#1 names the second disc, not the item literally named item.record#1");
        assertEquals("item.record#1#0", GrugGiveCalls.giveName(adapter, literal));
        assertEquals(literal, GrugGiveCalls.itemNamed(adapter, "item.record#1#0"));
        assertEquals(first, GrugGiveCalls.itemNamed(adapter, "item.record"));
    }

    @Test
    void theNameChoiceReadsAPlaceBeforeALiteralName() {
        List<String> names =
                Arrays.asList("item.record", null, "item.record", "item.record#1", "item.record#x");

        // Index 0 is the first record, index 2 the second, index 3 the item literally named
        // item.record#1, and index 4 one whose # is not a place. The place is read first, so
        // item.record#1 is index 2 even though index 3 has that whole name; the escaped name
        // giveName writes for index 3 reads that whole name as the base of its own place.
        assertEquals(2, GrugGiveCalls.itemIndexNamed(names, "item.record#1"));
        assertEquals(0, GrugGiveCalls.itemIndexNamed(names, "item.record"));
        assertEquals(0, GrugGiveCalls.itemIndexNamed(names, "item.record#0"));
        assertEquals(3, GrugGiveCalls.itemIndexNamed(names, "item.record#1#0"));
        assertEquals(4, GrugGiveCalls.itemIndexNamed(names, "item.record#x"));

        // A place past the last item of the name, a name with no # that is not listed, the empty
        // name, a place that is no number, a negative place, and no message at all are no item.
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, "item.record#2"));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, "minecraft:stone"));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, ""));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, "item.record#"));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, "item.record#-1"));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, "#0"));
        assertEquals(-1, GrugGiveCalls.itemIndexNamed(names, null));
    }

    @Test
    void anItemWithNoNameOrOneTheListDoesNotHoldIsNamedByItsNameAlone() {
        Items items = new Items();
        Object lone = items.add("item.record");
        Object orphan = items.add("minecraft:gravel");
        items.list.remove(orphan);
        // An orphan whose own name ends in a place is escaped like any other, because a list that
        // does hold it would read the bare name as an occurrence of the item before that place.
        Object orphanPlace = items.add("item.record#1");
        items.list.remove(orphanPlace);
        ModLoaderAdapter adapter = items.adapter();

        // A loader that cannot name the item sends nothing, an empty name is no name either, and
        // an item its own list does not hold has no place to count, so its name is all a give can
        // carry and the server reports the give it cannot find.
        assertNull(GrugGiveCalls.giveName(adapter, new Object()));
        assertEquals("", GrugGiveCalls.giveName(adapter, items.add("")));
        assertEquals("minecraft:gravel", GrugGiveCalls.giveName(adapter, orphan));
        assertEquals("item.record#1#0", GrugGiveCalls.giveName(adapter, orphanPlace));
        assertEquals("item.record", GrugGiveCalls.giveName(adapter, lone));

        // The escape is not a promise that a list without the item finds it: an item the server
        // does not hold is still a give the server reports. It is the escape that keeps the name
        // literal, so a list that does hold the item resolves it to the item itself.
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#1#0"));
        List<String> holding = Arrays.asList("item.record#1");
        assertEquals(0, GrugGiveCalls.itemIndexNamed(holding, "item.record#1#0"));
    }

    @Test
    void aLoaderWithNoItemListNamesNoItemAndEscapesALiteralPlace() {
        Items items = new Items();
        Object stone = items.add("minecraft:stone");
        Object literal = items.add("item.record#1");
        items.countOverride = -1;
        ModLoaderAdapter adapter = items.adapter();

        // The default item count is -1 for a loader with no list to enumerate, so the scan names no
        // item and a give against it is reported instead of the capacity throwing (#3053).
        assertNull(GrugGiveCalls.itemNamed(adapter, "minecraft:stone"));
        assertNull(GrugGiveCalls.itemNamed(adapter, "item.record#0"));
        // The escape does not need the list either: a literal place still gets its own, so its name
        // reads as a literal even against the list that could not enumerate it.
        assertEquals("minecraft:stone", GrugGiveCalls.giveName(adapter, stone));
        assertEquals("item.record#1#0", GrugGiveCalls.giveName(adapter, literal));
    }

    @Test
    void twoItemsLiterallyNamedAPlaceAreToldApartByTheirOwnPlace() {
        Items items = new Items();
        Object first = items.add("item.record#1");
        Object second = items.add("item.record#1");
        ModLoaderAdapter adapter = items.adapter();

        // The escape is an occurrence name too, so two items whose own name ends in a place get a
        // place each and neither reads as the other or as the disc at that place.
        assertEquals("item.record#1#0", GrugGiveCalls.giveName(adapter, first));
        assertEquals("item.record#1#1", GrugGiveCalls.giveName(adapter, second));
        assertTrue(first == GrugGiveCalls.itemNamed(adapter, "item.record#1#0"));
        assertTrue(second == GrugGiveCalls.itemNamed(adapter, "item.record#1#1"));
    }

    @Test
    void theDefaultLinkGiveGivesTheNamedItemToTheServersOwnPlayer() throws Exception {
        Items items = new Items();
        items.add("minecraft:stone");
        items.add("minecraft:dirt");

        // Every loader's link leaves applyGive inherited, so this is the give a joined client's
        // click performs: the server finds the item its own list names and gives it to its own
        // copy of the test player, in the count the client sent.
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        throw new AssertionError("a give does not send");
                    }

                    @Override
                    public void flushWorld() {
                        throw new AssertionError("a give does not flush");
                    }

                    @Override
                    public boolean mayStartRun(Object sender) {
                        throw new AssertionError("a give does not start a run");
                    }

                    @Override
                    public void applyClientWork() {
                        throw new AssertionError("a give does not drain");
                    }
                };

        Field adapter = GrugCore.class.getDeclaredField("adapter");
        adapter.setAccessible(true);
        ModLoaderAdapter saved = (ModLoaderAdapter) adapter.get(null);
        adapter.set(null, items.adapter());
        try {
            link.applyGive("minecraft:dirt", 64);
        } finally {
            adapter.set(null, saved);
        }

        assertEquals(List.of("the player minecraft:dirtx64"), items.given);
    }

    @Test
    void theDefaultLinkClearGoesToTheAdaptersOwnCursor() throws Exception {
        List<String> calls = new java.util.ArrayList<>();
        ModLoaderAdapter recorder =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) -> {
                                    calls.add(method.getName());
                                    return null;
                                });
        GrugControlServer.Link link =
                new GrugControlServer.Link() {
                    @Override
                    public boolean sendToStarter(Object starter, byte[] message) {
                        throw new AssertionError("a clear does not send");
                    }

                    @Override
                    public void flushWorld() {
                        throw new AssertionError("a clear does not flush");
                    }

                    @Override
                    public boolean mayStartRun(Object sender) {
                        throw new AssertionError("a clear does not start a run");
                    }

                    @Override
                    public void applyClientWork() {
                        throw new AssertionError("a clear does not drain");
                    }
                };

        Field adapter = GrugCore.class.getDeclaredField("adapter");
        adapter.setAccessible(true);
        ModLoaderAdapter saved = (ModLoaderAdapter) adapter.get(null);
        adapter.set(null, recorder);
        try {
            link.applyDeleteCarried();
        } finally {
            adapter.set(null, saved);
        }

        assertEquals(List.of("deleteCarriedItem"), calls);
    }

    @Test
    void theServerGiveMovesTheWorldRevisionSoARememberedSettleAnswerCannotOutliveIt() {
        Items items = new Items();
        items.add("minecraft:stone");
        long before = GrugWorldRevision.current();

        // The give changes the player's inventory on the server, which is a world change like the
        // local give's. A settle answer the server remembered for the old revision must not hold
        // past it, or a capture after an overlay click takes a frame from before the sync.
        GrugGiveCalls.giveOnServer(items.adapter(), "minecraft:stone", 1);
        assertEquals(before + 1, GrugWorldRevision.current());

        // A give that was dropped changed nothing, so it moves nothing either.
        items.player = null;
        String dropped = giveOnServerAndReadReport(items, "minecraft:stone", 1);
        assertTrue(dropped.contains("no player has joined yet"), dropped);
        assertEquals(before + 1, GrugWorldRevision.current());
    }

    @Test
    void aGiveWithNoPlayerOrNoSuchItemIsReportedAsTheAskingTestsError() {
        Items items = new Items();
        items.add("minecraft:stone");

        // No player has joined yet, and a name the list does not hold, each drop the give rather
        // than give some other item. A test that clicked for an item would only see an empty hand,
        // so each drop is the error of that test, which is the bounded defect that fails its scope.
        items.player = null;
        String noPlayer = giveOnServerAndReadReport(items, "minecraft:stone", 1);
        items.player = "the player";
        String noItem = giveOnServerAndReadReport(items, "minecraft:gravel", 1);

        assertTrue(items.given.isEmpty());
        assertTrue(noPlayer.contains("no player has joined yet"), noPlayer);
        assertTrue(noItem.contains("minecraft:gravel"), noItem);
        assertTrue(noItem.contains("item list has no item"), noItem);
    }

    /**
     * Runs a server give as a test that is asking for it, and answers the error it reported. The
     * run has to be active for the record path: this drain runs between two of the test's calls,
     * with no call of its own to fail.
     */
    private static String giveOnServerAndReadReport(Items items, String name, int count) {
        GrugTestState.testRunActive = true;
        try {
            GrugGiveCalls.giveOnServer(items.adapter(), name, count);
        } finally {
            GrugTestState.testRunActive = false;
        }
        return GrugErrors.takeHostFunctionException();
    }

    /**
     * Makes this test's process a client that started a run, so a give names its item to the
     * server, and answers the list its messages are recorded in.
     */
    private static List<byte[]> joinedClient(Items items) {
        List<byte[]> sent = new ArrayList<>();
        GrugControlClient client =
                new GrugControlClient(
                        sent::add,
                        noCapture(),
                        GrugControlClient.adapterCaller(items::adapter),
                        -1,
                        -1);
        client.beginRun();
        sent.clear();
        return sent;
    }

    /**
     * Runs a give with {@code System.out} captured, and answers the report it printed. The err a
     * reported give queues is dropped afterwards, so it cannot fail the test after this one.
     */
    private static String giveAndReadReport(Items items, Object item) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PrintStream saved = System.out;
        try {
            System.setOut(new PrintStream(out, true, StandardCharsets.UTF_8));
            GrugGiveCalls.give(items.adapter(), items.player, item, 1, "give_item");
        } finally {
            System.setOut(saved);
            synchronized (GrugErrors.runtimeErrorQueue) {
                GrugErrors.runtimeErrorQueue.clear();
            }
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static GrugControlClient.Link noLink() {
        return message -> {
            throw new AssertionError("nothing was expected to be sent");
        };
    }

    private static GrugControlClient.Capturer noCapture() {
        return (eye, x1, y1, x2, y2, done, failed) -> {
            throw new AssertionError("no capture was expected");
        };
    }

    @Test
    void anOperatorsOwnGiveIsAppliedToThatPlayer() {
        Items items = new Items();
        items.add("minecraft:stone");
        items.add("minecraft:dirt");

        String refusal = GrugGiveCalls.giveToPlayer(items.adapter(), "bob", "minecraft:dirt", 3);

        assertNull(refusal);
        assertEquals(List.of("bob minecraft:dirtx3"), items.given);
    }

    @Test
    void aPlayerWhoIsNotAnOperatorIsRefusedWithAnErrorAndGivenNothing() {
        Items items = new Items();
        items.add("minecraft:stone");
        items.operator = false;

        String refusal = GrugGiveCalls.giveToPlayer(items.adapter(), "bob", "minecraft:stone", 1);

        assertEquals("You must be an operator to give yourself items.", refusal);
        assertTrue(items.given.isEmpty());
    }

    @Test
    void anItemTheServerDoesNotKnowIsRefusedByName() {
        Items items = new Items();
        items.add("minecraft:stone");

        String refusal = GrugGiveCalls.giveToPlayer(items.adapter(), "bob", "minecraft:gravel", 1);

        assertEquals("The server has no item named minecraft:gravel.", refusal);
        assertTrue(items.given.isEmpty());
    }

    @Test
    void aClientJoinedWithNoRunAsksItsServerAndGivesNothingItself() {
        Items items = new Items();
        Object stone = items.add("minecraft:stone");
        items.joined = true;
        // A client of no run, so a run an earlier test left active is not this process's.
        new GrugControlClient(
                noLink(), noCapture(), GrugControlClient.adapterCaller(items::adapter), -1, -1);

        GrugGiveCalls.give(items.adapter(), items.player, stone, 2, "give_item");

        assertEquals(List.of("minecraft:stonex2"), items.asked);
        assertTrue(items.given.isEmpty(), "the client's own copy is not written");
    }

    @Test
    void anItemWithNoNameIsGivenLocallyWithoutAskingAServer() {
        Items items = new Items();
        Object unnamed = new Object();
        Object emptyNamed = items.add("");
        items.joined = true;
        // A client of no run, so a run an earlier test left active is not this process's.
        new GrugControlClient(
                noLink(), noCapture(), GrugControlClient.adapterCaller(items::adapter), -1, -1);

        GrugGiveCalls.give(items.adapter(), items.player, unnamed, 1, "give_item");
        GrugGiveCalls.give(items.adapter(), items.player, emptyNamed, 1, "give_item");

        assertTrue(items.asked.isEmpty());
        assertEquals(2, items.given.size());
    }

    @Test
    void aLoaderThatDoesNotOverrideAskServerToGiveAsksNobody() {
        ModLoaderAdapter adapter =
                (ModLoaderAdapter)
                        java.lang.reflect.Proxy.newProxyInstance(
                                ModLoaderAdapter.class.getClassLoader(),
                                new Class<?>[] {ModLoaderAdapter.class},
                                (proxy, method, args) ->
                                        java.lang.reflect.InvocationHandler.invokeDefault(
                                                proxy, method, args));

        assertFalse(adapter.askServerToGive("minecraft:stone", 1));
    }
}
