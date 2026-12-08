package net.grug.minecraft.core;

import net.grug.minecraft.grug.Grug;

import java.util.ArrayList;
import java.util.List;

/**
 * The give host functions' path from a script to the player, in one place, so the process that runs
 * the script and the process that holds the player give the same way (#1099).
 *
 * <p>A give runs where the script's call runs. In singleplayer, and on a dedicated server's own
 * test, that process holds the player and the adapter gives there. A client joined to a server that
 * drives a run is the case that differs: the overlay's {@code click()} is the caller, and the
 * player the test asserts on is the server's copy, so the client names the item to the server and
 * the server gives it. A write to the client's copy would be overwritten by the next inventory
 * packet and the test would never see it (#882).
 *
 * <p>The item is named by {@link ModLoaderAdapter#itemName}, which both processes compute from the
 * same game and mods, so the give names an item rather than a place in a list: two lists can index
 * the same item differently, and an index would then give the wrong item with no error. A version
 * whose names are not unique, such as 1.2.5's eleven music discs or a lit block and its unlit twin,
 * is named by its place among the items of that name as well, which {@link #giveName} counts, and a
 * name whose own text ends in a place is escaped with one so it is not read as another item's.
 */
public final class GrugGiveCalls {
    @net.grug.minecraft.grug.GrugGenerated("utility class: never instantiated")
    private GrugGiveCalls() {}

    /**
     * Gives {@code count} of the item to {@code player}, which is the test player of the side this
     * runs on. A client that has started a run names the item to the server instead, so the give
     * lands in the copy of the player the test reads.
     *
     * <p>{@code method} is the host function's name, which the report of an item the client cannot
     * name has to carry: it is what tells a mod which of its calls did not give.
     */
    public static void give(
            ModLoaderAdapter adapter, Object player, Object item, int count, String method) {
        if (GrugControlClient.runActiveHere()) {
            String name = giveName(adapter, item);
            if (name == null || name.isEmpty()) {
                // A joined client can only name an item its own loader can name, and a give it
                // cannot name is reported rather than written to a copy the server would overwrite.
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        method
                                + ": This loader cannot name the item, so a client joined to a"
                                + " server cannot ask the server that holds the player to give"
                                + " it.");
                return;
            }
            GrugControlClient.giveToServer(name, count);
            return;
        }
        String name = giveName(adapter, item);
        if (name != null && !name.isEmpty() && adapter.askServerToGive(name, count)) {
            return;
        }
        adapter.giveItemCountToPlayer(player, item, count);
    }

    /**
     * Applies a give the joined client sent, on the server's own copy of the test player (#1099).
     * Called on the server thread, by the drain that follows the forwarded call the give was part
     * of.
     *
     * <p>The item is found by the name the client sent, not by an index, so a client and a server
     * whose item lists differ still give the same item: the client's name is compared with each of
     * the server's own names. A name several items share carries which of them the client clicked,
     * counted by {@link #giveName}, so a version whose names repeat still gives that item (#2474).
     * A name no item has is reported as the error of the test that asked, rather than given as some
     * other item.
     *
     * <p>The give moves the world revision here, explicitly: the local give does it through {@code
     * HostFunctions.worldChanged}, which counts only a write made while a test's own export is
     * running, and this drain runs between two runner ticks (see {@code
     * GrugControlServer.applyClientWork}). Without the bump a settle answer the server remembered
     * for the old revision would outlive the give, so a test that clicks the overlay, asks for a
     * settled world and then captures would take a frame from before the inventory sync reached the
     * client.
     */
    public static void giveOnServer(ModLoaderAdapter adapter, String itemName, int count) {
        Object player = adapter.testPlayer();
        if (player == null) {
            report(itemName, count, "no player has joined yet");
            return;
        }
        Object item = itemNamed(adapter, itemName);
        if (item == null) {
            report(itemName, count, "the item list has no item with that name");
            return;
        }
        GrugWorldRevision.bump();
        adapter.giveItemCountToPlayer(player, item, count);
    }

    /**
     * Gives a player the item their own client named, if the player is an operator (#882), the way
     * the reference JEI's server half does: {@code ServerCommandUtil.executeGive} refuses a player
     * who lacks the cheat permission. It is not the game's {@code /give} command and does not go
     * through the command parser.
     *
     * <p>Returns null when the item was given, and otherwise the one-line error to show the player,
     * so a refusal is never a silent no-op. Called on the server thread, with the player the
     * request came from rather than the run's test player.
     */
    public static String giveToPlayer(
            ModLoaderAdapter adapter, Object player, String itemName, int count) {
        if (!adapter.isOperator(player)) {
            return "You must be an operator to give yourself items.";
        }
        Object item = itemNamed(adapter, itemName);
        if (item == null) {
            return "The server has no item named " + itemName + ".";
        }
        GrugWorldRevision.bump();
        adapter.giveItemCountToPlayer(player, item, count);
        return null;
    }

    /**
     * Applies a give that was queued for another thread, unless a test's reset has run since it was
     * queued (#1144).
     *
     * <p>A give the client asked for as its test ended belongs to no test's inventory: the reset
     * that starts the next test clears the player's inventory and bumps the count before the queued
     * give lands, so applying it now would leak an item into a test that never asked for it. A give
     * queued while its own test runs still applies, because no reset runs between the two reads.
     * {@code resets} is the count the give captured when it was queued and {@code current} the
     * count read where the give would land.
     *
     * <p>The decision lives here rather than in the loader's queue lambda so it is a pure function
     * of the two counts: the unit tests enter both arms, whereas a loader's game run reaches the
     * drop only when the give-queue tests happen to run in one order.
     */
    public static void applyQueuedGiveIfCurrent(long resets, long current, Runnable apply) {
        if (resets != current) return;
        apply.run();
    }

    /**
     * The name a give carries for {@code item}: the loader's own name, and, when more than one item
     * of the list answers that name, which of them it is (#2474).
     *
     * <p>A version with a registry key names every item apart, so the name alone identifies one. A
     * version without one names its items the way the game does, and the game reuses a name: 1.2.5
     * calls its eleven music discs {@code item.record}, and names a lit block exactly as its unlit
     * twin is named, so a name alone would give the first of them instead of the one the player
     * clicked, with no error. The count is the item's place among the items of its name in the
     * list's order, which both processes build from the same game and mods, so it tells those items
     * apart even when the two lists index them differently (#1099). A name only one item answers
     * keeps no count, which is every item of every version with a registry key, so its message is
     * the one it always was, except a name that already ends in a place, which the next paragraph
     * covers.
     *
     * <p>An item's own name that ends in a place, such as {@code item.record#1}, is given a place
     * of its own whatever the rest of the list holds: {@link #itemNamed} reads a trailing place as
     * the occurrence it names, and the extra place keeps the literal item reachable instead of
     * letting its name silently name a different item (#3053). The escape applies to an item the
     * list does not hold as well, whose place is 0 because nothing was found before it, so an
     * orphan's name still reads as a literal wherever a list does hold it.
     */
    static String giveName(ModLoaderAdapter adapter, Object item) {
        String name = adapter.itemName(item);
        if (name == null || name.isEmpty()) {
            return name;
        }
        int count = adapter.itemCount();
        int before = 0;
        int total = 0;
        boolean found = false;
        for (int index = 0; index < count; index++) {
            Object candidate = adapter.itemByIndex(index);
            if (candidate == null || !name.equals(adapter.itemName(candidate))) {
                continue;
            }
            total++;
            if (found) {
                continue;
            }
            if (candidate == item) {
                found = true;
            } else {
                before++;
            }
        }
        if (placeOf(name) < 0 && (!found || total < 2)) {
            return name;
        }
        return name + "#" + before;
    }

    /**
     * The place an occurrence suffix names, or -1 when {@code name} has none. The suffix is the
     * last {@code #} followed by one or more digits of a non-negative int, so a name that holds a
     * {@code #} any other way, or a run of digits too long for an int, is only a name. {@link
     * #giveName} reads this to escape a literal name that would otherwise be read as an occurrence,
     * and {@link #itemIndexNamed} reads it to choose the occurrence.
     */
    static int placeOf(String name) {
        int hash = name.lastIndexOf('#');
        if (hash < 0 || hash + 1 == name.length()) {
            return -1;
        }
        int place = 0;
        for (int index = hash + 1; index < name.length(); index++) {
            char digit = name.charAt(index);
            if (digit < '0' || digit > '9') {
                return -1;
            }
            int value = digit - '0';
            if (place > (Integer.MAX_VALUE - value) / 10) {
                // A run of digits too long for an int is part of a literal name, not a place.
                return -1;
            }
            place = place * 10 + value;
        }
        return place;
    }

    /**
     * The index in {@code names} of the item a give name addresses, or -1 when the list has none. A
     * null entry is an empty slot in a loader's list, which answers no name.
     *
     * <p>The occurrence suffix is read before the whole name, because it exists exactly for the
     * names several items share: {@code item.record#1} is the second item named {@code
     * item.record}, even when some item is literally named {@code item.record#1} (#3053). {@link
     * #giveName} escapes a literal name that ends in a place, so that item keeps a name of its own.
     * A name with no occurrence suffix is the item's whole name, and a place past the last item of
     * that name is no item, which the caller reports rather than giving some other item.
     */
    static int itemIndexNamed(List<String> names, String itemName) {
        if (itemName == null) {
            return -1;
        }
        int place = placeOf(itemName);
        if (place >= 0) {
            String name = itemName.substring(0, itemName.lastIndexOf('#'));
            int seen = 0;
            for (int index = 0; index < names.size(); index++) {
                if (!name.equals(names.get(index))) {
                    continue;
                }
                if (seen == place) {
                    return index;
                }
                seen++;
            }
            return -1;
        }
        for (int index = 0; index < names.size(); index++) {
            if (itemName.equals(names.get(index))) {
                return index;
            }
        }
        return -1;
    }

    /**
     * The item this loader lists under the name a give carried, or null when it lists none. The
     * scan compares names, not objects, because the name is the whole of what a client can send:
     * the item object lives in one process and the server's copy is its own.
     *
     * <p>Which name that is, and which item it addresses, is {@link #itemIndexNamed}'s rule, so the
     * choice is a pure function of the names and is unit-tested apart from a game.
     */
    static Object itemNamed(ModLoaderAdapter adapter, String itemName) {
        int count = adapter.itemCount();
        // A loader with no item list answers -1, and a give against it names nothing. The capacity
        // is clamped rather than the count, so the loop below still names no item and the caller
        // reports the give it could not find, as the scan did before it read occurrences (#3053).
        List<String> names = new ArrayList<>(Math.max(count, 0));
        for (int index = 0; index < count; index++) {
            Object candidate = adapter.itemByIndex(index);
            names.add(candidate == null ? null : adapter.itemName(candidate));
        }
        int index = itemIndexNamed(names, itemName);
        return index < 0 ? null : adapter.itemByIndex(index);
    }

    /**
     * Reports a give that was dropped, so the test that clicked for an item fails rather than
     * passing with an empty hand. This drain runs between two calls of the test that sent the give
     * and can see no call to fail, so it reports the bounded defect that fails that test, the way
     * the joined client's half does when its loader cannot name the item: the give did not happen,
     * and the test's own process cannot tell.
     */
    private static void report(String itemName, int count, String reason) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "A give of "
                        + count
                        + " of "
                        + itemName
                        + " that the run's client named was dropped: "
                        + reason
                        + ".");
    }
}
