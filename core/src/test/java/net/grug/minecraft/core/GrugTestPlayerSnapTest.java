package net.grug.minecraft.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Covers where the runner snaps the test player to, and which side's player it moves. See #609. */
class GrugTestPlayerSnapTest {

    @Test
    void everyTestOfARunStartsWhereItsFirstOneDid() {
        GrugTestPlayerSnap.RunStart start = new GrugTestPlayerSnap.RunStart();
        assertArrayEquals(new double[] {37.5, 71.5, 24.5}, start.pin(37.5, 71.5, 24.5));
        assertArrayEquals(new double[] {37.5, 71.5, 24.5}, start.pin(37.5, 71.5, 24.5));
        assertArrayEquals(new double[] {37.5, 71.5, 24.5}, start.pin(38.5, 71.5, 24.5));
        assertArrayEquals(new double[] {37.5, 71.5, 24.5}, start.pin(37.5, 72.5, 24.5));
        assertArrayEquals(new double[] {37.5, 71.5, 24.5}, start.pin(37.5, 71.5, 25.5));
        start.forget();
        assertArrayEquals(new double[] {38.5, 71.5, 24.5}, start.pin(38.5, 71.5, 24.5));
    }

    @Test
    void snapsToTheCentreOfTheBlockWhateverTheStartingOffset() {
        // The saved world starts the player at 0.8897..., so a snap that only rounded would leave
        // them off-centre and a fixture would not sit where a capture expects it on every loader.
        assertEquals(0.5, GrugTestPlayerSnap.blockCentre(0.8897178721096088));
        assertEquals(52.5, GrugTestPlayerSnap.blockCentre(52.100027604011224));
        assertEquals(0.5, GrugTestPlayerSnap.blockCentre(0.5));
        assertEquals(-0.5, GrugTestPlayerSnap.blockCentre(-0.1));
        assertEquals(-1.5, GrugTestPlayerSnap.blockCentre(-1.2));
    }

    @Test
    void snapsTheLocalPlayerOnAClient() throws Throwable {
        AtomicInteger clientSnaps = new AtomicInteger();
        AtomicInteger serverSnaps = new AtomicInteger();

        adapter(GrugSide.CLIENT, clientSnaps, serverSnaps).snapPlayerForTest();

        assertEquals(1, clientSnaps.get());
        assertEquals(0, serverSnaps.get());
    }

    @Test
    void snapsTheServersPlayerCopyOnADedicatedServer() throws Throwable {
        // The server has no local player, but it does have its copy of the joined player, which is
        // the player the room, the origin and the capture are built around (#1161).
        AtomicInteger clientSnaps = new AtomicInteger();
        AtomicInteger serverSnaps = new AtomicInteger();

        adapter(GrugSide.DEDICATED_SERVER, clientSnaps, serverSnaps).snapPlayerForTest();

        assertEquals(0, clientSnaps.get());
        assertEquals(1, serverSnaps.get());
    }

    @Test
    void leavesADedicatedServerWithoutAServerSnapAlone() throws Throwable {
        // The server half's default moves nothing, so a server whose adapter has not wired a
        // player copy fails no test at the start of one.
        AtomicInteger clientSnaps = new AtomicInteger();

        adapter(GrugSide.DEDICATED_SERVER, clientSnaps).snapPlayerForTest();

        assertEquals(0, clientSnaps.get());
    }

    /**
     * The server half's snap writes the block centre and a level view, and the y the floor hold
     * owns rather than a height of its own. A dedicated server has no client player object in the
     * adapter, so this state is the only record of where the player was (#1161).
     */
    @Test
    void serverSnapWritesTheBlockCentreAndALevelView() {
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.save(new Object(), 12.3, 64.0, -7.8, 90.0F, -12.5F, "overworld");

        assertEquals(12.5, save.snappedX());
        assertEquals(64.0, save.snappedY());
        assertEquals(-7.5, save.snappedZ());
        assertEquals(0.0F, save.snappedYaw());
        assertEquals(0.0F, save.snappedPitch());
    }

    /**
     * Every test end asks every loader to restore, whether the test passed, failed or aborted, so
     * the server's saved copy is what the next test inherits: exactly the position and view the
     * snap found, not the snapped half block or a view a test turned (#1161).
     */
    @Test
    void serverRestorePutsBackExactlyWhatTheSnapFound() {
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.save(new Object(), 12.3, 64.0, -7.8, 90.0F, -12.5F, "overworld");

        assertEquals(12.3, save.savedX());
        assertEquals(64.0, save.savedY());
        assertEquals(-7.8, save.savedZ());
        assertEquals(90.0F, save.savedYaw());
        assertEquals(-12.5F, save.savedPitch());
        assertEquals("overworld", save.savedDimension());

        save.clear();

        assertFalse(save.isSaved());
        assertNull(save.savedDimension());
    }

    /**
     * A test can end in another dimension, and the restore travels back to the one the snap found
     * before it puts the position back, so the next test's room is built there (#2302).
     */
    @Test
    void serverRestoreRemembersTheDimensionTheSnapFound() {
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.save(new Object(), 12.3, 64.0, -7.8, 90.0F, -12.5F, "the_nether");

        assertEquals("the_nether", save.savedDimension());

        save.clear();

        assertNull(save.savedDimension());
    }

    /**
     * A player who dropped onto a lower floor during a test starts the next one at the held height,
     * and is put back there when it ends (#3216).
     */
    @Test
    void heldHeightReplacesTheHeightTheSnapFound() {
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.holdHeight(70.00000001);

        save.save(new Object(), 12.3, 67.0, -7.8, 0.0F, 0.0F, "overworld");

        assertEquals(70.0, save.snappedY());
        assertEquals(70.0, save.savedY());

        save.save(new Object(), 12.3, 70.0, -7.8, 0.0F, 0.0F, "overworld");

        assertEquals(70.0, save.snappedY());
    }

    /** A server that has not snapped yet, or has already restored, has nothing to put back. */
    @Test
    void serverRestoreKnowsNothingBeforeASnap() {
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();

        assertFalse(save.isSaved());

        save.save(new Object(), 0.0, 64.0, 0.0, 0.0F, 0.0F, "overworld");
        save.clear();
        assertFalse(save.isSaved());

        save.save(new Object(), 0.0, 64.0, 0.0, 0.0F, 0.0F, "overworld");
        assertTrue(save.isSaved());
    }

    /**
     * The starter can disconnect during the tick that ends a test, so the restore finds another
     * player (or none) where the starter was. The snapshot holds the starter's position and view,
     * and applying it to someone else teleports a stranger (#1308).
     */
    @Test
    void serverRestoreRefusesAPlayerOtherThanTheOneSaved() {
        Object starter = new Object();
        Object other = new Object();
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.save(starter, 12.3, 64.0, -7.8, 90.0F, -12.5F, "overworld");

        assertFalse(save.claimRestore(other));
        assertFalse(save.isSaved());
        // The refusal discarded the snapshot, so even the starter cannot restore it afterwards.
        assertFalse(save.claimRestore(starter));
    }

    @Test
    void serverRestoreRefusesWhenTheOwnerIsGone() {
        Object starter = new Object();
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();
        save.save(starter, 0.0, 64.0, 0.0, 0.0F, 0.0F, "overworld");

        assertFalse(save.claimRestore(null));
        assertFalse(save.isSaved());
    }

    @Test
    void serverRestoreAcceptsTheOwnerAndKeepsTheSnapshotForThePut() {
        Object starter = new Object();
        GrugTestPlayerSnap.ServerSave save = new GrugTestPlayerSnap.ServerSave();

        assertFalse(save.claimRestore(starter));

        save.save(starter, 12.3, 64.0, -7.8, 90.0F, -12.5F, "overworld");

        assertTrue(save.claimRestore(starter));
        assertEquals(12.3, save.savedX());
    }

    @Test
    void clearsTheInventoryOfTheTestPlayer() throws Throwable {
        // The runner empties the hotbar before every test, so an item an earlier test or an earlier
        // pass of a repeated run left there never reaches a capture. See #930.
        List<Object> cleared = new ArrayList<>();
        Object player = new Object();

        inventoryAdapter(player, cleared).resetPlayerInventoryForTest();

        assertEquals(List.of(player), cleared);
    }

    @Test
    void leavesTheInventoryAloneWhenThereIsNoPlayer() throws Throwable {
        List<Object> cleared = new ArrayList<>();

        inventoryAdapter(null, cleared).resetPlayerInventoryForTest();

        assertEquals(List.of(), cleared);
    }

    @Test
    void healsTheTestPlayer() throws Throwable {
        // The runner puts the health back before every test, so a heart an earlier test took can
        // not reach this test's capture. See #1831.
        List<Object> healed = new ArrayList<>();
        Object player = new Object();

        healthAdapter(player, healed).resetPlayerHealthForTest();

        assertEquals(List.of(player), healed);
    }

    @Test
    void leavesTheHealthAloneWhenThereIsNoPlayer() throws Throwable {
        List<Object> healed = new ArrayList<>();

        healthAdapter(null, healed).resetPlayerHealthForTest();

        assertEquals(List.of(), healed);
    }

    @Test
    void aSideWithNoAchievementsMarksNothingEarned() throws Throwable {
        // The default is a no-op, so Alpha, the dedicated servers and 1.20.6 (which clears its
        // toasts every tick) need no override. See #1576.
        inventoryAdapter(null, new ArrayList<>()).markAchievementsEarnedForTest();
    }

    private static ModLoaderAdapter inventoryAdapter(Object player, List<Object> cleared) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("testPlayer")) return player;
                            if (method.getName().equals("clearInventoryOf")) {
                                cleared.add(args[0]);
                                return null;
                            }
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }

    private static ModLoaderAdapter healthAdapter(Object player, List<Object> healed) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("testPlayer")) return player;
                            if (method.getName().equals("healOf")) {
                                healed.add(args[0]);
                                return null;
                            }
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }

    @Test
    void aFixedStartSnapsToTheSameBlockWhereverTheJoinedPlayerWasFound() {
        // The singleplayer client starts at the save's own position, -18.5, -63.5, and snaps to
        // the centre of that block. A joined client that drifted a block or a half block, on
        // either side of zero, must be put at the same place (#1550).
        double[][] found = {
            {-18.5, -63.5}, {-17.5, -63.5}, {-17.0, -62.99}, {-18.01, -64.0}, {0.0, 0.0}
        };
        for (double[] at : found) {
            GrugTestPlayerSnap.ServerSave fixed = new GrugTestPlayerSnap.ServerSave(-18.5, -63.5);
            fixed.save(new Object(), at[0], 70.0, at[1], 0.0F, 0.0F, "overworld");
            assertEquals(-18.5, fixed.snappedX());
            assertEquals(-63.5, fixed.snappedZ());
            assertEquals(70.0, fixed.snappedY());
        }
        // A start given off the block centre is the centre of its block, as the singleplayer snap
        // would make it, including for a negative coordinate.
        GrugTestPlayerSnap.ServerSave off = new GrugTestPlayerSnap.ServerSave(-18.2, -63.9);
        off.save(new Object(), 5.0, 70.0, 5.0, 0.0F, 0.0F, "overworld");
        assertEquals(GrugTestPlayerSnap.blockCentre(-18.2), off.snappedX());
        assertEquals(GrugTestPlayerSnap.blockCentre(-63.9), off.snappedZ());
        // Without a start the snap still follows the player's block.
        GrugTestPlayerSnap.ServerSave free = new GrugTestPlayerSnap.ServerSave();
        free.save(new Object(), -17.3, 70.0, -63.2, 0.0F, 0.0F, "overworld");
        assertEquals(-17.5, free.snappedX());
        assertEquals(-63.5, free.snappedZ());
    }

    /**
     * An adapter that says which side it is on and counts the client snaps. It leaves the server
     * half to its default, which is the no-op a server adapter without a player copy uses.
     */
    private static ModLoaderAdapter adapter(GrugSide side, AtomicInteger clientSnaps) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("getSide")) return side;
                            if (method.getName().equals("snapPlayerForTestOnClient")) {
                                clientSnaps.incrementAndGet();
                                return null;
                            }
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }

    /** An adapter that says which side it is on and counts both halves of the snap. */
    private static ModLoaderAdapter adapter(
            GrugSide side, AtomicInteger clientSnaps, AtomicInteger serverSnaps) {
        return (ModLoaderAdapter)
                Proxy.newProxyInstance(
                        ModLoaderAdapter.class.getClassLoader(),
                        new Class<?>[] {ModLoaderAdapter.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("getSide")) return side;
                            if (method.getName().equals("snapPlayerForTestOnClient")) {
                                clientSnaps.incrementAndGet();
                                return null;
                            }
                            if (method.getName().equals("snapPlayerForTestOnServer")) {
                                serverSnaps.incrementAndGet();
                                return null;
                            }
                            return InvocationHandler.invokeDefault(proxy, method, args);
                        });
    }
}
