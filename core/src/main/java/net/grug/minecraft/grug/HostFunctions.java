package net.grug.minecraft.grug;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.grug.minecraft.core.GrugClickAreas;
import net.grug.minecraft.core.GrugClientTestCalls;
import net.grug.minecraft.core.GrugControlServer;
import net.grug.minecraft.core.GrugControlWire;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugEnderTeleports;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugForcedNormalization;
import net.grug.minecraft.core.GrugFrameRequest;
import net.grug.minecraft.core.GrugGiveCalls;
import net.grug.minecraft.core.GrugItemSearch;
import net.grug.minecraft.core.GrugItemStacks;
import net.grug.minecraft.core.GrugOperatorCalls;
import net.grug.minecraft.core.GrugPrimedBlocks;
import net.grug.minecraft.core.GrugRecipeTransfer;
import net.grug.minecraft.core.GrugRecipeTransferCalls;
import net.grug.minecraft.core.GrugRunWindow;
import net.grug.minecraft.core.GrugScreenCalls;
import net.grug.minecraft.core.GrugSettleReport;
import net.grug.minecraft.core.GrugSoundArgs;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.GrugTemporaryBlocks;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.GrugWorldRevision;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.grug.minecraft.gui.GrugGuiWidgets;
import net.grug.minecraft.gui.GrugShiftKey;
import net.grug.minecraft.gui.GrugTextField;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class HostFunctions extends PendingHostFunctions {

    @GrugGenerated("utility class: never instantiated")
    private HostFunctions() {}

    /**
     * The world a client shows changed, so a settle answer a server remembered for an older
     * revision no longer describes it (#1086). Every host function through which a test can write a
     * block, a block entity's saved data, inventory, energy or NBT, a slot a client may be showing,
     * an entity, a dropped item or the player's hand calls this, and so does a test that advances
     * the world's simulation. It is what lets a forwarded {@code TestTickContext.world_settled}
     * wait without freezing the world on every poll.
     *
     * <p>It counts only a write made while a test's own export is running: the game ticks a mod's
     * block entities between calls, and a machine that saves its progress every tick must not move
     * the revision, or a settle wait on it could never end.
     */
    private static void worldChanged() {
        // A write is a test edit only while the test's own export is running. The game ticks a
        // mod's
        // block entities between those calls, so a fixture that saves a number every tick would
        // otherwise move the revision on every settle ask: the client would see a new revision each
        // time, forget its frames and answer 0 without ever asking its adapter, so the wait could
        // not end (#1086). A test that changes the world every tick still moves it, and a world
        // that
        // keeps changing is one that never settles.
        if (GrugTestState.inTestCall()) {
            GrugWorldRevision.bump();
        }
    }

    // Entities

    public static void TestTickContext_assert(long contextId, boolean condition, String message) {
        if (!requireTickContext("TestTickContext.assert", contextId)) return;
        if (!condition) {
            // A runtime error, not Grug.fatal: a failed assertion should fail just the test, not
            // take the whole game down.
            // The suffix says why the world was not settled, for a wait that gave up (#3130).
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "Assertion failed: " + message + GrugSettleReport.suffix());
        }
    }

    public static long TestTickContext_get_client_level(long contextId) {
        if (!requireTickContext("TestTickContext.get_client_level", contextId)) return 0;
        return addLevel("TestTickContext.get_client_level", GrugCore.getAdapter().getLevel());
    }

    /**
     * Test only: {@code Level.place_block} in the test's level, undone when the test ends. See
     * {@link GrugTemporaryBlocks}.
     */
    public static void TestTickContext_place_temporary_block(
            long contextId, double x, double y, double z, String blockName) {
        if (!requireTickContext("TestTickContext.place_temporary_block", contextId)) return;
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        // The restore runs after the runner has brought the player back to the overworld, so a
        // block
        // placed in another dimension would be put back into the wrong one.
        if (!"overworld".equals(adapter.testPlayerDimension())) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.place_temporary_block: Only the overworld's blocks can be put"
                            + " back.");
            return;
        }
        worldChanged();
        GrugTemporaryBlocks.place(adapter, x, y, z, blockName);
    }

    private static long addLevel(String method, Object level) {
        if (level == null) {
            // Which side it is matters to whoever reads this: a client has a world the moment one
            // is loaded, and a dedicated server has its level from the moment it starts, so an
            // empty one means a server with no world yet.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": There is no level to test in on "
                            + GrugCore.getAdapter().getSide().description()
                            + " yet.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Level, level);
    }

    public static void BlockUseContext_decline_use(long contextId) {
        if (!requireContext(
                "BlockUseContext.decline_use", "use", contextId, GrugBlockUse.context())) {
            return;
        }
        GrugBlockUse.decline();
    }

    /**
     * Takes the item the block used up off the stack the player who made the click held, and gives
     * them {@code item} for it.
     *
     * <p>The last item of a stack is replaced by {@code item}. A stack of several loses one and
     * keeps its item, and {@code item} goes into the inventory, or is dropped when it is full, as
     * the game's own bucket does. A client's prediction of the click only shrinks its stack: the
     * server gives the item on its own run of the click, and a second give here would hand out two.
     */
    public static void BlockUseContext_replace_held_item(long contextId, long itemId) {
        if (!requireContext(
                "BlockUseContext.replace_held_item", "use", contextId, GrugBlockUse.context())) {
            return;
        }
        worldChanged();
        Object player = clicker("BlockUseContext.replace_held_item");
        if (player == null) return;
        replaceHeld("BlockUseContext.replace_held_item", player, itemId);
    }

    private static void replaceHeld(String method, Object player, long itemId) {
        withEntity(
                method,
                "item",
                itemId,
                item -> {
                    if (item == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method
                                        + ": No item has that name, so the player's hand is"
                                        + " unchanged.");
                        return;
                    }
                    ModLoaderAdapter adapter = GrugCore.getAdapter();
                    double held = adapter.getHeldCount(player);
                    if (held >= 2) {
                        adapter.setHeldItemCount(player, (int) held - 1);
                        if (!GrugBlockUse.inClientPrediction()) {
                            adapter.giveItemCountToPlayer(player, item, 1);
                        }
                    } else {
                        adapter.setHeldItem(player, item);
                    }
                });
    }

    public static void ShapeContext_add_collision_box(
            long contextId, double x1, double y1, double z1, double x2, double y2, double z2) {
        addShapeBox("ShapeContext.add_collision_box", contextId, x1, y1, z1, x2, y2, z2, true);
    }

    public static void ShapeContext_add_selection_box(
            long contextId, double x1, double y1, double z1, double x2, double y2, double z2) {
        addShapeBox("ShapeContext.add_selection_box", contextId, x1, y1, z1, x2, y2, z2, false);
    }

    /**
     * Records one box a block's shape declared, on whichever of the two lists applies.
     *
     * <p>Both methods share this so they refuse a box the same way: the only difference between
     * them is the list and the name in the message.
     */
    private static void addShapeBox(
            String method,
            long contextId,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            boolean collision) {
        if (!requireShapeContext(method, contextId)) return;

        GrugBox box = new GrugBox(x1, y1, z1, x2, y2, z2);
        boolean recorded =
                collision ? GrugShapes.recordCollision(box) : GrugShapes.recordSelection(box);
        if (!recorded) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": The box was not recorded. Its corners have to be the right way"
                            + " round: the first of each pair is the near corner and must be no"
                            + " greater than the second, so add it as (0, 0, 0, 1, 1, 1) and not as"
                            + " (1, 0, 0, 0, 1, 1).");
        }
    }

    public static double DisplayTickContext_random(long contextId) {
        if (!requireDisplayTickContext("DisplayTickContext.random", contextId)) return 0;

        return GrugDisplayTicks.context().random();
    }

    public static void DisplayTickContext_add_particle(
            long contextId,
            String name,
            double x,
            double y,
            double z,
            double vx,
            double vy,
            double vz) {
        String method = "DisplayTickContext.add_particle";
        if (!requireDisplayTickContext(method, contextId)) return;

        String problem = GrugDisplayTicks.particleProblem(name, x, y, z, vx, vy, vz);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return;
        }

        GrugDisplayTicks.context().spawn(name, x, y, z, vx, vy, vz);
    }

    public static void DisplayTickContext_add_dust(
            long contextId, double x, double y, double z, long colorId) {
        String method = "DisplayTickContext.add_dust";
        if (!requireDisplayTickContext(method, contextId)) return;

        String problem = GrugDisplayTicks.particleProblem("reddust", x, y, z, 0, 0, 0);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return;
        }

        withEntity(
                method,
                "color",
                colorId,
                color -> GrugDisplayTicks.context().dust(x, y, z, ((Color) color).getRGB()));
    }

    public static long Player_position(long playerId) {
        return withEntity(
                "Player.position",
                "player",
                playerId,
                player ->
                        GrugEntities.addEntity(
                                GrugEntityType.Vec3, GrugCore.getAdapter().playerPosition(player)),
                0L);
    }

    public static double Player_yaw(long playerId) {
        return withEntity("Player.yaw", "player", playerId, GrugCore.getAdapter()::playerYaw, 0.0);
    }

    public static double Player_pitch(long playerId) {
        return withEntity(
                "Player.pitch", "player", playerId, GrugCore.getAdapter()::playerPitch, 0.0);
    }

    public static long Player_get_held_item(long playerId) {
        return withEntity(
                "Player.get_held_item",
                "player",
                playerId,
                player -> {
                    Object item = GrugCore.getAdapter().getHeldItem(player);
                    if (item == null) {
                        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
                    }
                    return GrugEntities.addEntity(
                            GrugEntityType.Option,
                            new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
                },
                0L);
    }

    public static void TestTickContext_set_held_item(long contextId, long playerId, long itemId) {
        if (!requireTickContext("TestTickContext.set_held_item", contextId)) return;
        worldChanged();
        withEntities(
                "TestTickContext.set_held_item",
                "player",
                playerId,
                "item",
                itemId,
                (player, item) -> GrugCore.getAdapter().setHeldItem(player, item));
    }

    public static void TestTickContext_clear_held_item(long contextId, long playerId) {
        if (!requireTickContext("TestTickContext.clear_held_item", contextId)) return;
        worldChanged();
        withEntity(
                "TestTickContext.clear_held_item",
                "player",
                playerId,
                player -> GrugCore.getAdapter().setHeldItem(player, null));
    }

    /**
     * Test only: runs the same inventory reset the runner runs between tests, so one test can
     * observe that reset itself instead of leaving it to the next test (#2136).
     *
     * <p>It is the adapter's own {@code resetPlayerInventoryForTest}, the call the runner makes
     * before every test, so a loader's fix to the reset reaches both and this call cannot drift
     * from it. A test calls it after it has put something in its own inventory and captures the
     * hotbar, which shows what the reset left where.
     */
    public static void TestTickContext_clear_inventory(long contextId) {
        if (!requireTickContext("TestTickContext.clear_inventory", contextId)) return;
        worldChanged();
        GrugCore.getAdapter().resetPlayerInventoryForTest();
    }

    /**
     * Test only: how many items the player's main hand holds, so a test can tell one item from a
     * full stack. The held item itself is what {@code Player.get_held_item} answers.
     */
    public static double TestTickContext_get_held_count(long contextId, long playerId) {
        if (!requireTickContext("TestTickContext.get_held_count", contextId)) return 0.0;
        return withEntity(
                "TestTickContext.get_held_count",
                "player",
                playerId,
                player -> GrugCore.getAdapter().getHeldCount(player),
                0.0);
    }

    /**
     * The joined client's copy on a dedicated server, whose own copy holds a given item whether or
     * not the client was ever told of it (#3189), and the loader's own otherwise.
     */
    private static double inventoryCount(ModLoaderAdapter adapter, Object player, Object item) {
        GrugClientTestCalls.Forwarded client = adapter.forwardedClientTestCalls();
        if (client != null && client.hasJoinedClient()) {
            return client.inventoryCount(adapter, item);
        }
        return adapter.countInventoryItem(player, item);
    }

    /**
     * Test only: how many of the item the player's whole inventory holds, which is how a test sees
     * an item a click gave to a slot other than the hand.
     */
    public static double TestTickContext_count_inventory_item(
            long contextId, long playerId, long itemId) {
        String method = "TestTickContext.count_inventory_item";
        if (!requireTickContext(method, contextId)) return 0.0;
        return withEntity(
                method,
                "player",
                playerId,
                player ->
                        withEntity(
                                method,
                                "item",
                                itemId,
                                item -> inventoryCount(GrugCore.getAdapter(), player, item),
                                0.0),
                0.0);
    }

    /**
     * Test only: puts one of the item on the mouse cursor of the open container screen, which is
     * where the reference reads the stack a left click deletes.
     */
    @GrugGenerated("asks the adapter to touch the game's own screen: a unit test has no game")
    public static void TestTickContext_set_carried_item(long contextId, long itemId) {
        if (!requireTickContext("TestTickContext.set_carried_item", contextId)) return;
        withEntity(
                "TestTickContext.set_carried_item",
                "item",
                itemId,
                item -> GrugCore.getAdapter().setCarriedItem(item));
    }

    /**
     * Test only: parks the cursor at a window pixel, so a capture shows the hover a player would
     * see where the mouse is over a slot of the overlay's own drawing.
     *
     * <p>A run parks the cursor in the window's corner, which is outside every centred GUI, so no
     * capture depends on where the invisible cursor happens to be. A test that asks for a look
     * which depends on the hover, such as the reference's delete message, names the point instead;
     * the run parks there for the rest of the test. The point is in window pixels from the window's
     * top-left, the measure a screenshot's crop takes, which the loader's own GUI scale turns into
     * the scaled pixels {@code OverlayRenderContext.mouse_x} reports. The loader hands the point to
     * its overlay whether or not its own pointer followed the warp, so a capture never depends on
     * which pointer the game happened to read.
     *
     * <p>Only a client can move its cursor, so a dedicated server reports the call rather than
     * pretending the cursor moved: a test that captures a hover skips itself there.
     */
    public static void TestTickContext_set_mouse_position(long contextId, double x, double y) {
        if (!requireTickContext("TestTickContext.set_mouse_position", contextId)) return;
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_mouse_position: The position has to be finite, and was "
                            + x
                            + ", "
                            + y
                            + ".");
            return;
        }
        if (GrugCore.getAdapter().refuseWithoutAClient("TestTickContext.set_mouse_position")) {
            return;
        }
        GrugRunWindow.parkAt(x, y);
    }

    /**
     * Test only: the width of the open screen in scaled pixels, so a test of an overlay can work
     * out where the screen put its GUI and its display area instead of assuming a window size.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_screen_width(long contextId) {
        if (!requireTickContext("TestTickContext.screen_width", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.SCREEN_WIDTH);
    }

    /** Test only: the x of the open container screen's GUI, the same measure an overlay gets. */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_left(long contextId) {
        if (!requireTickContext("TestTickContext.gui_left", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.GUI_LEFT);
    }

    /**
     * Test only: the width of the open container screen's GUI, the same measure an overlay gets.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_width(long contextId) {
        if (!requireTickContext("TestTickContext.gui_width", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.GUI_WIDTH);
    }

    /** Test only: the y of the open container screen's GUI, the same measure an overlay gets. */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_top(long contextId) {
        if (!requireTickContext("TestTickContext.gui_top", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.GUI_TOP);
    }

    /**
     * Test only: the height of the open container screen's GUI, the same measure an overlay gets.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_height(long contextId) {
        if (!requireTickContext("TestTickContext.gui_height", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.GUI_HEIGHT);
    }

    /**
     * Test only: clears the mouse cursor of the open container screen, on the client and on the
     * integrated server, so a test starts a press with nothing carried.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static void TestTickContext_clear_carried_item(long contextId) {
        if (!requireTickContext("TestTickContext.clear_carried_item", contextId)) return;
        GrugCore.getAdapter().deleteCarriedItem();
    }

    /** Test only: the item on the mouse cursor of the open container screen, if it holds one. */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static long TestTickContext_get_carried_item(long contextId) {
        if (!requireTickContext("TestTickContext.get_carried_item", contextId)) return 0;
        Object item = GrugCore.getAdapter().carriedItem();
        if (item == null) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        return GrugEntities.addEntity(
                GrugEntityType.Option,
                new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
    }

    public static long TestTickContext_get_player(long contextId) {
        if (!requireTickContext("TestTickContext.get_player", contextId)) return 0;
        return addPlayer(GrugCore.getAdapter().testPlayer());
    }

    /**
     * Test only: the dimension key of the level the test player is in, which a test asserts after a
     * travel or after the runner's restore. It is the player's own level on both sides, unlike
     * {@link #TestTickContext_get_client_level}, whose dedicated answer is the server's world 0
     * (the overworld) whatever dimension the player is in, and unlike the level's own {@code
     * dimension} on 1.20.6, which is the integrated server's overworld.
     */
    public static String TestTickContext_get_player_dimension(long contextId) {
        if (!requireTickContext("TestTickContext.get_player_dimension", contextId)) return "";
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        if (adapter.testPlayer() == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_player_dimension: There is no test player to ask on "
                            + adapter.getSide().description()
                            + " yet.");
            return "";
        }
        return adapter.testPlayerDimension();
    }

    /**
     * Test only: the running test's own mod configuration, so a mod whose overlay reads its options
     * from a world pass can assert the values it reads. The overlay's own context hands the same
     * config, and has no assert to check one with.
     */
    public static long TestTickContext_get_config(long contextId) {
        if (!requireTickContext("TestTickContext.get_config", contextId)) return 0;
        String mod = GrugTestState.currentTestMod;
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_config: The running test is not one of a mod, so it has"
                            + " no config.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Config, GrugConfig.forMod(mod));
    }

    /**
     * Test only: the squares a hostile mob may stand in around the test player's feet, which is
     * what an overlay's world pass answers for the camera's player. A test sets the player position
     * and asserts the scan, since the world pass has no assert of its own.
     *
     * <p>It scans the same level {@link #TestTickContext_get_client_level} answers, the one a test
     * places its fixture in, so the scan works on a client and on a dedicated server alike. An
     * overlay's own pass scans its client's copy, which is the only side that draws.
     */
    public static long TestTickContext_get_spawn_squares(long contextId, double radius) {
        if (!requireTickContext("TestTickContext.get_spawn_squares", contextId)) return 0;
        if (!spawnRadiusOk("TestTickContext.get_spawn_squares", radius)) return 0;
        Object level = GrugCore.getAdapter().getLevel();
        if (level == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_spawn_squares: There is no level to scan yet.");
            return 0;
        }
        Object player = GrugCore.getAdapter().testPlayer();
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_spawn_squares: There is no player to scan around on "
                            + GrugCore.getAdapter().getSide().description()
                            + " yet.");
            return 0;
        }
        Vec3 feet = GrugCore.getAdapter().playerPosition(player);
        return GrugEntities.addEntity(
                GrugEntityType.SpawnSquares,
                GrugSpawnSquares.scan(
                        GrugCore.getAdapter(),
                        level,
                        (int) Math.floor(feet.x()),
                        (int) Math.floor(feet.y()),
                        (int) Math.floor(feet.z()),
                        (int) radius));
    }

    private static long addPlayer(Object player) {
        if (player == null) {
            // Which side it is matters to whoever reads this: on a client there is a local player
            // the moment a world is loaded, so an empty one means the test is running too early,
            // and on a dedicated server it means nobody has joined yet.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_player: There is no player to test from on "
                            + GrugCore.getAdapter().getSide().description()
                            + " yet.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Player, player);
    }

    public static void TestTickContext_round_trip_nbt(long contextId, long blockEntityId) {
        if (!requireTickContext("TestTickContext.round_trip_nbt", contextId)) return;
        worldChanged();
        GrugCore.getAdapter().roundTripNbt(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    /**
     * Test only: proves that a block id above 255 survives the game's own chunk save and load, and
     * that the loader's block-id search reaches such an id once the ids below are used up.
     *
     * <p>The work happens in the loader: 1.2.5's search must spill from its low range into the ids
     * above 255 when a pack uses the low range up, and the id it then hands out has to come back
     * through the save's 12-bit form. The answer is the id the test block got, so the test can
     * check it is one of the high ones rather than take the round trip on its own word; a loader
     * whose block ids never reach above 255 has no such id to round trip, and answers -1, which is
     * a no-op rather than an err. See #518.
     */
    public static double TestTickContext_high_block_round_trip(long contextId) {
        if (!requireTickContext("TestTickContext.high_block_round_trip", contextId)) return 0.0;
        worldChanged();
        return GrugCore.getAdapter().highBlockRoundTrip();
    }

    /**
     * Test only: runs a grug block entity's tick {@code ticks} times in a row, within the one game
     * tick the test is in.
     *
     * <p>A machine whose state builds over minutes, such as an engine that gains one energy every
     * 20 ticks, would otherwise make its test wait those minutes on every loader. The extra ticks
     * run within the current game tick and leave the clock {@code Level.get_time} reads alone, as
     * machine accelerators such as ProjectE's Watch of Flowing Time do, which call a block entity's
     * tick several times per game tick. Only a grug block entity has a tick to run, and only a
     * whole, non-negative number of ticks means anything, so anything else is reported rather than
     * rounded.
     */
    public static void TestTickContext_tick_block_entity(
            long contextId, long blockEntityId, double ticks) {
        if (!requireTickContext("TestTickContext.tick_block_entity", contextId)) return;
        worldChanged();
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedNumbers.isHolder(blockEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.tick_block_entity: Only a grug block entity has a tick to"
                            + " run.");
            return;
        }
        String problem = GrugTestState.checkTickCount(ticks);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "TestTickContext.tick_block_entity: " + problem);
            return;
        }
        for (int tick = 0; tick < ticks; tick++) {
            GrugCore.getAdapter().tickBlockEntity(blockEntity);
        }
    }

    /**
     * Test only: runs the level's own tick {@code ticks} times in a row, within the one game tick
     * the test is in, and answers how many of them ran.
     *
     * <p>A test that waits for the world to reach a state, such as an engine gathering energy and a
     * pipe carrying an item, spends a rendered frame on every tenth tick at the speed the game's
     * clock runs, and the advance spends none: it runs the ticks the game would have run, in the
     * loader's order, with no frame, no screen and no client packet between them. What it cannot do
     * is make the client catch up, so anything the client draws or receives still needs a real
     * tick. The clock {@code Level.get_time} reads moves one per tick and the level's random is
     * drawn from, unlike {@code TestTickContext.tick_block_entity}, which leaves both alone.
     *
     * <p>Only a whole, non-negative number of ticks means anything, so anything else is reported
     * rather than rounded. The advances run past the runner's tick budget, which counts the test's
     * own ticks: a long one is bounded only by the run timeout. The answer is what the loader ran,
     * which is the count asked for on a loader that can advance its level and 0 on one that cannot
     * yet, so a test can tell an advance that did nothing from one that worked. See #753 and #780.
     */
    public static double TestTickContext_tick_level(long contextId, long levelId, double ticks) {
        if (!requireTickContext("TestTickContext.tick_level", contextId)) return 0.0;
        worldChanged();
        String problem = GrugTestState.checkTickCount(ticks);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "TestTickContext.tick_level: " + problem);
            return 0;
        }
        return withEntity(
                "TestTickContext.tick_level",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().tickLevel(level, (int) ticks),
                0.0);
    }

    /**
     * Test only: the day time, the level's clock the sky follows, which on 1.20.6 is the counter
     * that stops while the daylight cycle is off. {@code Level.get_time} reads the counter that
     * keeps counting instead, so a test can prove the two apart: with the cycle off, the game time
     * moves and the day time does not. The answer is -1 on a loader with one clock and no separate
     * day time to read, a documented no-op rather than an err, so a test that gets -1 knows the day
     * time is not there and does not assert on it. See #1762.
     */
    public static double TestTickContext_get_day_time(long contextId, long levelId) {
        if (!requireTickContext("TestTickContext.get_day_time", contextId)) return -1;
        return withEntity(
                "TestTickContext.get_day_time",
                "level",
                levelId,
                level -> GrugCore.getAdapter().getDayTime(level),
                -1.0);
    }

    /**
     * Test only: the hour the client's own copy of the world holds, which is the clock its frame
     * pass draws from. It answers -1 on a dedicated server, which holds only the simulated copy, so
     * a test skips the arm there rather than passing it without a second copy. See {@link
     * ModLoaderAdapter#clientDayTime} and #2111.
     */
    public static double TestTickContext_client_day_time(long contextId) {
        if (!requireTickContext("TestTickContext.client_day_time", contextId)) return -1;
        return GrugCore.getAdapter().clientDayTime();
    }

    /**
     * Test only: how many enderman teleports the run has refused since the game started, so a test
     * can wait until a refusal happened. See {@link GrugEnderTeleports} and #3091.
     */
    public static double TestTickContext_held_ender_teleports(long contextId) {
        if (!requireTickContext("TestTickContext.held_ender_teleports", contextId)) return 0;
        return GrugEnderTeleports.held();
    }

    /**
     * Test only: turns the level's daylight cycle on or off and answers whether this loader did so,
     * so a test can prove that {@code Level.get_time} keeps counting while the sky stands still.
     * False on a loader with no such rule (Alpha, Beta and 1.2.5) is a documented no-op and not an
     * err, like {@code set_game_speed}'s answer: a test that gets false skips that arm rather than
     * passing without it. See #1762.
     */
    public static boolean TestTickContext_set_daylight_cycle(
            long contextId, long levelId, boolean on) {
        if (!requireTickContext("TestTickContext.set_daylight_cycle", contextId)) return false;
        worldChanged();
        return withEntity(
                "TestTickContext.set_daylight_cycle",
                "level",
                levelId,
                level -> GrugCore.getAdapter().setDaylightCycle(level, on),
                false);
    }

    /**
     * The forwarding end of a mod file call, or null when the call is this process's own. A
     * dedicated server forwards the files only a client reads, a resource under {@code assets/} or
     * an overlay script (#1500), because its own copy reloads nothing a client draws and counts
     * nothing the client did; any other script, a recipe or any other file the server compiles and
     * reloads itself stays here (#1040).
     */
    private static GrugClientTestCalls.Forwarded forwardedModFileCalls(String relativePath) {
        GrugClientTestCalls.Forwarded forwarded = GrugCore.getAdapter().forwardedClientTestCalls();
        if (forwarded == null || !GrugModsWatcher.isClientFile(relativePath)) {
            return null;
        }
        return forwarded;
    }

    /**
     * Puts a mod file into a named state, remembering its pristine text the first time so the
     * {@code "normal"} state restores it exactly.
     *
     * <p>The record outlives the process, so a run killed before it restored the file leaves
     * nothing behind for the next run to trip over. See {@link GrugModFileStates}.
     */
    public static void TestTickContext_set_mod_file_state(
            long contextId, String relativePath, String state) {
        if (!requireTickContext("TestTickContext.set_mod_file_state", contextId)) return;
        worldChanged();
        GrugClientTestCalls.Forwarded forwarded = forwardedModFileCalls(relativePath);
        if (forwarded != null) {
            forwarded.modFileState(relativePath, state);
            return;
        }
        try {
            GrugModFileStates.set(
                    GrugCore.getAdapter().getGrugModsDirectory(), relativePath, state);
        } catch (Exception e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "TestTickContext.set_mod_file_state: " + e);
        }
    }

    /**
     * How many changes to {@code relativePath} the engine has reported so far.
     *
     * <p>A hot-reload test records this, changes the file, then waits for the count to rise instead
     * of assuming its write was observed. That makes the test independent of filesystem timestamp
     * granularity, and idempotent: an aborted run leaves the file disturbed, but a re-run sets the
     * same state rather than flipping past it, and the next startup puts the file back.
     */
    public static double TestTickContext_hot_reload_count(long contextId, String relativePath) {
        if (!requireTickContext("TestTickContext.hot_reload_count", contextId)) return 0.0;
        GrugClientTestCalls.Forwarded forwarded = forwardedModFileCalls(relativePath);
        if (forwarded != null) {
            return forwarded.hotReloadCount(relativePath);
        }
        return GrugModsWatcher.reportedChangeCount(relativePath);
    }

    /**
     * How many times a loader has finished reloading after a change to {@code relativePath}.
     *
     * <p>{@link #TestTickContext_hot_reload_count} says the engine saw the change; this says the
     * loader has answered it. A test that checks what the reload rendered waits on this, because
     * the engine's report only means the loader was told.
     */
    public static double TestTickContext_reload_count(long contextId, String relativePath) {
        if (!requireTickContext("TestTickContext.reload_count", contextId)) return 0.0;
        GrugClientTestCalls.Forwarded forwarded = forwardedModFileCalls(relativePath);
        if (forwarded != null) {
            return forwarded.reloadCount(relativePath);
        }
        return GrugModsWatcher.loaderReloadCount(relativePath);
    }

    /**
     * Test only: the one origin a test builds from, which is the camera's position plus 3 on every
     * loader. The runner snaps the player to the centre of their block before a test starts, so the
     * first call in a test is already at a known place, and later calls reuse it. See #609.
     *
     * <p>With no test player to measure from, as on a dedicated server nobody has joined, it
     * reports an error naming this function and answers 0, the way {@link
     * #TestTickContext_get_client_level} and {@link #TestTickContext_get_player} answer without a
     * level or a player. See #188.
     */
    // TODO: Allow tests to set their own origin, and change this to 10000,100,10000
    public static long TestTickContext_get_origin(long contextId) {
        if (!requireTickContext("TestTickContext.get_origin", contextId)) return 0;
        return origin();
    }

    /**
     * The same origin, asked from {@code init()}: the first call of a test captures it, so a test
     * that reads it here proves it is already the player's after the runner snapped them.
     */
    public static long TestInitContext_get_origin(long contextId) {
        if (!requireInitContext("TestInitContext.get_origin", contextId)) return 0;
        return origin();
    }

    private static long origin() {
        return addOrigin(
                GrugTestState.captureTestOrigin(() -> GrugCore.getAdapter().getTestOrigin()));
    }

    private static long addOrigin(Vec3 origin) {
        if (origin == null) {
            // Which side it is matters to whoever reads this: a client has a player the moment a
            // world is loaded, so an empty one means the test is running too early, and on a
            // dedicated server it means nobody has joined yet.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.get_origin: There is no test player to measure an origin from"
                            + " on "
                            + GrugCore.getAdapter().getSide().description()
                            + " yet.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Vec3, origin);
    }

    /**
     * Test only: the render camera of the client that draws the tests, which is the eye its
     * player's origin is measured from. On a client that is its own camera; on a dedicated server
     * it is the joined client's, which the server asks (#1161), so a test can assert that the
     * client draws from the point the room was built around rather than from wherever its own view
     * has drifted to. With no camera to read, it reports the reason and answers 0, the way {@link
     * #TestTickContext_get_origin} does without a player.
     */
    public static long TestTickContext_camera(long contextId) {
        if (!requireTickContext("TestTickContext.camera", contextId)) return 0;
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        // A forwarded read that failed already says why, so this does not add a second reason for
        // the same call; see play_ui_sound.
        GrugControlServer.clearFailure();
        return addCamera(adapter.testCamera(), adapter);
    }

    @GrugGenerated(
            "no camera: a client has a player by its first tick, so only a dedicated server whose"
                    + " joined client could not be asked reaches it")
    private static long addCamera(Vec3 camera, ModLoaderAdapter adapter) {
        if (camera == null) {
            if (!GrugControlServer.failed()) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        "TestTickContext.camera: There is no test camera to measure on "
                                + adapter.getSide().description()
                                + " yet.");
            }
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Vec3, camera);
    }

    /**
     * Test only: the number saved under {@code name} by the joined client's own copy of a block
     * entity, which is the copy its frame pass reads (#1162).
     *
     * <p>A test that saves a number and waits for its frame to change can only see that something
     * moved, which a light step or a section being built again can do too. This says whether the
     * save reached the copy the frame is drawn from, so a test can wait for the data itself and
     * then ask what the frame shows. In singleplayer the copy is this process's own, and a
     * dedicated server asks the client of the player who started the run.
     *
     * <p>The answer is 0 when the client holds no block entity at the position or the number was
     * never saved there, which is also a number a script may have saved: a test whose number starts
     * at 0 cannot tell the two apart, so it saves a value it knows is not the starting one.
     */
    public static double TestTickContext_client_saved_number(
            long contextId, long blockEntityId, String name) {
        if (!requireTickContext("TestTickContext.client_saved_number", contextId)) return 0.0;
        BlockPos pos =
                GrugCore.getAdapter()
                        .getBlockPosOfBlockEntity(
                                HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        return GrugCore.getAdapter().savedNumberOnClient(pos.x(), pos.y(), pos.z(), name);
    }

    /**
     * Test only: whether the joined client's own copy of the world holds a block entity at the
     * position, read from its chunk's block-entity map rather than through the game's lookup
     * (#2107).
     *
     * <p>The lookup is not a read: {@code World.getBlockEntity} makes a block entity for a block
     * that has none, so a tile the client kept after its block went would answer as absent from the
     * lookup the moment a test asked. The map is the one fact a later placement cannot overwrite,
     * which is what a test of the stale tile has to read. A dedicated server asks the client of the
     * player who started the run.
     */
    public static boolean TestTickContext_client_block_entity_present(
            long contextId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.client_block_entity_present", contextId)) {
            return false;
        }
        String problem = clientBlockEntityPresentProblem(x, y, z);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().clientBlockEntityPresent(x, y, z);
    }

    /**
     * Why TestTickContext.client_block_entity_present refuses this position, or null when it can.
     */
    static String clientBlockEntityPresentProblem(double x, double y, double z) {
        for (double position : new double[] {x, y, z}) {
            if (!Double.isFinite(position)) {
                return "TestTickContext.client_block_entity_present: The position has to be finite,"
                        + " and was ("
                        + x
                        + ", "
                        + y
                        + ", "
                        + z
                        + ").";
            }
        }
        return null;
    }

    /**
     * Test only: applies a real StationAPI flattened block-change packet to the client's packet
     * handler while the client has no world, which is the state a kick leaves behind when {@code
     * Connection.tick} keeps draining the packets queued after it (#2389, #2422), and answers
     * whether the guard cancelled that packet.
     *
     * <p>The call runs the handler StationAPI registers for the packet, so a guard that is missing
     * or attached to the wrong handler makes the handler read the null world and throw, which the
     * host reports as the test's failure. The answer is the guard's own cancellation, not whether a
     * handler exists, so a handler that tolerated a null world answers false, as does a
     * game-instance lookup that answers a stale world, because the guard then reads a live world
     * and does not cancel. False is a documented no-op on every loader and side that has no such
     * handler rather than an err.
     */
    public static boolean TestTickContext_client_packet_without_world(long contextId) {
        if (!requireTickContext("TestTickContext.client_packet_without_world", contextId)) {
            return false;
        }
        return GrugCore.getAdapter().clientPacketWithoutWorld();
    }

    /**
     * Test only: asks the JVM for a full garbage collection.
     *
     * <p>Host entities are weakly held, so a test that proves an entity is still rooted has to make
     * the collection deterministic instead of hoping GC timing lines up.
     */
    public static void TestTickContext_force_gc(long contextId) {
        if (!requireTickContext("TestTickContext.force_gc", contextId)) return;
        System.gc();
    }

    /**
     * Test only: resets the smoketest host's per-entry host call counts, so the block a run prints
     * with {@code SMOKETEST_CALL_COUNTS} set covers only the calls made after this one (#2487).
     *
     * <p>A scenario calls it once its setup is done, because the setup (placing the machine,
     * filling the chest, registering the nodes) differs by design and would otherwise dominate the
     * tick the architecture variants measure. A game host counts no calls, so this does nothing.
     */
    public static void TestTickContext_reset_host_call_counts(long contextId) {
        if (!requireTickContext("TestTickContext.reset_host_call_counts", contextId)) return;
    }

    /**
     * Test only: the size the smoketest's benchmark mode was started with, so one benchmark file
     * builds its scenario at every size the harness asks for (#3104).
     *
     * <p>It answers 0 in an ordinary test run, and on a game host, which runs no benchmark mode
     * yet, so a scenario that reads it builds nothing there rather than guessing a size.
     */
    public static double TestTickContext_benchmark_size(long contextId) {
        if (!requireTickContext("TestTickContext.benchmark_size", contextId)) return 0;
        return 0;
    }

    /** Test only: stages a number in a block entity's own NBT. See {@link GrugBlockEntityNbt}. */
    public static void TestTickContext_set_nbt_number(
            long contextId, long blockEntityId, String path, String type, double value) {
        if (!requireTickContext("TestTickContext.set_nbt_number", contextId)) return;
        GrugBlockEntityNbt.report(
                "TestTickContext.set_nbt_number",
                GrugBlockEntityNbt.stageNumber(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), path, type, value));
    }

    /** Test only: stages an item in a block entity's own NBT. See {@link GrugBlockEntityNbt}. */
    public static void TestTickContext_set_nbt_item(
            long contextId, long blockEntityId, String path, long itemId) {
        if (!requireTickContext("TestTickContext.set_nbt_item", contextId)) return;
        withEntity(
                "TestTickContext.set_nbt_item",
                "item",
                itemId,
                item ->
                        GrugBlockEntityNbt.report(
                                "TestTickContext.set_nbt_item",
                                GrugBlockEntityNbt.stageItem(
                                        HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                        path,
                                        item)));
    }

    /** Test only: loads a block entity's staged NBT edits. See {@link GrugBlockEntityNbt}. */
    public static void TestTickContext_load_nbt(long contextId, long blockEntityId) {
        if (!requireTickContext("TestTickContext.load_nbt", contextId)) return;
        worldChanged();
        GrugBlockEntityNbt.report(
                "TestTickContext.load_nbt",
                GrugBlockEntityNbt.load(HostFunctionHelpers.resolveBlockEntity(blockEntityId)));
    }

    /**
     * Test only: makes the world read a block entity as one whose chunk is not loaded, which is the
     * state a real unload leaves for the calls that reach it. {@link #Level_get_block_entity}
     * answers none at the position while the block and the entity's saved data stay as they are, so
     * a test can publish a group table that cannot reach the member, then make the member readable
     * again and tick the source, exactly as a chunk that loads again does. No test can unload a
     * chunk and drive those calls itself, so this switch stands in for it (#2166).
     */
    public static void TestTickContext_set_block_entity_unloaded(
            long contextId, long levelId, double x, double y, double z, boolean unloaded) {
        if (!requireTickContext("TestTickContext.set_block_entity_unloaded", contextId)) return;
        String problem =
                blockEntityPositionProblem("TestTickContext.set_block_entity_unloaded", x, y, z);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return;
        }
        withEntity(
                "TestTickContext.set_block_entity_unloaded",
                "level",
                levelId,
                level -> {
                    Object blockEntity = GrugCore.getAdapter().getBlockEntity(level, x, y, z);
                    if (blockEntity == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "TestTickContext.set_block_entity_unloaded: There is no block"
                                        + " entity at that position.");
                        return;
                    }
                    // The switch is kept by position, so a block replaced at this one is read as
                    // unloaded too, and releasing it can never leave an earlier entity marked.
                    GrugUnloadedBlockEntities.set(level, x, y, z, unloaded);
                });
    }

    /** Why this position cannot be made unloaded, or null when it can. */
    static String blockEntityPositionProblem(String call, double x, double y, double z) {
        for (double position : new double[] {x, y, z}) {
            if (!Double.isFinite(position)) {
                return call
                        + ": The position has to be finite, and was ("
                        + x
                        + ", "
                        + y
                        + ", "
                        + z
                        + ").";
            }
        }
        return null;
    }

    public static boolean Test_is_reference(long testId) {
        return GrugReference.isReferenceRun();
    }

    /**
     * Test only: whether this run is a dedicated server process rather than a client, which is the
     * side a test asks when the answer depends on whether there is a second copy of the world.
     *
     * <p>A dedicated run has a joined client whose world is a copy the server does not share, so a
     * wait that compares the client's copy with the server's is real there. A client-only run of a
     * loader whose client and server share one world has no second copy, so the same wait is true
     * by construction and an assertion about a difference between the copies has nothing to check.
     * {@code client_light_applied} uses this to assert its far section only where the joined
     * client's copy is the one that lacks it. See #1240.
     */
    public static boolean Test_on_dedicated_server(long testId) {
        return GrugCore.getAdapter().getSide().isDedicatedServer();
    }

    /**
     * Test only: whether the loader forced the normalizing GL capabilities for the running test,
     * which the runner does before the first tick of a test whose file name ends with {@link
     * GrugForcedNormalization#MARKER}, on the loaders whose item draw inherits the state.
     *
     * <p>A test asks this to prove the hook really ran. Without it a marked test passes whether or
     * not the state was forced: the overlay's pin makes its capture identical either way, so a
     * loader that lost its hook would leave the capture green and unproven (#1144).
     */
    public static boolean TestTickContext_normalization_forced(long contextId) {
        if (!requireTickContext("TestTickContext.normalization_forced", contextId)) return false;
        return GrugTestState.forcedNormalization;
    }

    /**
     * Test only: whether this loader registers the crafting recipes a mod ships under its {@code
     * data/<namespace>/recipes} tree. Every loader does.
     *
     * <p>A test that asserts one of those recipes asks this first, so a future loader that cannot
     * register the tree does not fail the run for something it cannot do.
     */
    public static boolean Test_registers_mod_recipes(long testId) {
        return GrugCore.getAdapter().registersModRecipes();
    }

    /**
     * Test only: the name of the loader this run is on, such as {@code 1.20.6-forge}.
     *
     * <p>A loader's save keeps a different number of items in a stack, so a test that asks {@code
     * item_stack} to refuse one has to know which limit it is asserting. The name is the same one
     * the adapter already gives the screenshot tree, so it names the loader exactly.
     */
    public static String Test_loader_name(long testId) {
        return GrugCore.getAdapter().getLoaderName();
    }

    /** The longest {@code TestTickContext.stall} may block the game, in milliseconds. */
    static final double MAX_STALL_MILLISECONDS = 10_000;

    /**
     * Test only: blocks the thread the test runs on for a while, the way a garbage collection pause
     * or a world save does.
     *
     * <p>On 1.20.6 the runner is queued on the integrated server's thread from the client's tick,
     * and the client keeps ticking while that thread is busy, so a stall leaves the client with
     * ticks the server has not acted on. The runner coalesces them to at most one frame's worth
     * rather than replaying them (see {@code GrugTickLockstep}), but a test that waits for a packet
     * or a frame still waits for the condition: a stall is how such a test proves it. See #688 and
     * #709.
     */
    public static void TestTickContext_stall(long contextId, double milliseconds) {
        if (!requireTickContext("TestTickContext.stall", contextId)) return;
        stall("TestTickContext.stall", milliseconds);
    }

    /** The same stall, from {@code init()}, which holds the server thread before the first tick. */
    public static void TestInitContext_stall(long contextId, double milliseconds) {
        if (!requireInitContext("TestInitContext.stall", contextId)) return;
        stall("TestInitContext.stall", milliseconds);
    }

    private static void stall(String method, double milliseconds) {
        if (!(milliseconds >= 0 && milliseconds <= MAX_STALL_MILLISECONDS)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": The time has to be from 0 to "
                            + (long) MAX_STALL_MILLISECONDS
                            + " milliseconds, and was "
                            + milliseconds
                            + ".");
            return;
        }
        sleepUninterrupted((long) milliseconds);
    }

    /** Sleeps, and keeps the interrupt of a thread that was told to stop for whoever runs next. */
    static void sleepUninterrupted(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Test only: closes whatever screen is open, which on a dedicated server is the joined client's
     * screen (#1094), and there is nothing else to close there.
     *
     * <p>One client serves the whole run, so a screen a test opened outlives it. A screenshot test
     * that follows one which opened a GUI needs this, or it captures that panel rather than the
     * world, and the golden it writes down silently becomes the panel.
     *
     * <p>The remembered state is cleared too, so the next screen to open is seen as a fresh one and
     * {@link #TestTickContext_screen_open} forgets the settled frames for it.
     */
    public static void TestTickContext_close_screen(long contextId) {
        if (!requireTickContext("TestTickContext.close_screen", contextId)) return;
        GrugScreenCalls.closeScreen(GrugCore.getAdapter());
    }

    /**
     * Test only: whether a screen is open, which on a dedicated server is the joined client's own
     * screen (#1094). A block's GUI is opened by a packet from the server on 1.20.6, so it is not
     * open yet when {@code TestTickContext.use_block} returns, and a settled world does not say it
     * has arrived. See #418.
     *
     * <p>A screen that has just appeared forgets the frames counted so far, so a following {@code
     * world_settled} wait can only be answered by frames drawn after the screen opened. See {@link
     * GrugScreenCalls#screenOpen}.
     */
    public static boolean TestTickContext_screen_open(long contextId) {
        if (!requireTickContext("TestTickContext.screen_open", contextId)) return false;
        return GrugScreenCalls.screenOpen(GrugCore.getAdapter());
    }

    /**
     * Test only: the err the most recent {@code screen_list_row} export reported, or the empty
     * string when the row it was asked for broke no rule.
     *
     * <p>The host asks for a row from the screen's frame pass, between two of the test's ticks, so
     * an export that leaves its response unanswered or answers it twice reports with no call of the
     * test's own to fail and {@code expect_error} cannot match it. The answer is the record {@link
     * GrugListRowResponse} keeps instead; see #1760.
     */
    public static String TestTickContext_list_row_error(long contextId) {
        if (!requireTickContext("TestTickContext.list_row_error", contextId)) return "";
        return GrugListRowResponse.lastDefect();
    }

    /**
     * Test only: how many rows the open screen's {@code screen_list_row} export has been asked
     * since that screen's open time began, which is 0 for a screen whose frame has asked none.
     *
     * <p>A row is asked by the screen's frame pass, between two ticks of the test, so an export
     * that answers within the rules leaves {@link #TestTickContext_list_row_error} empty, and that
     * answer also holds for a frame that asked no row because those rows belong to the last frame
     * that did. A test reads this count before the click that changes a tab and again after the
     * frame drew: a count that grew is the positive proof that the frame asked a row, which the
     * empty error alone is not. See #1760.
     */
    public static double TestTickContext_rows_asked(long contextId) {
        if (!requireTickContext("TestTickContext.rows_asked", contextId)) return 0.0;
        return GrugListRowResponse.askedRows();
    }

    /**
     * Test only: whether this loader ever asked an overlay's exports, which is how a test tells a
     * loader that draws overlays on the inventory and container screens from one that does not. The
     * answer stays false on a loader with no overlay, so a test that needs the overlay to have
     * drawn skips there rather than failing for a missing feature.
     *
     * <p>An overlay is drawn by a client's frame pass, so on a dedicated server this is the joined
     * client's answer, asked of the client of the player who started the run (#1099). See {@link
     * ModLoaderAdapter#overlaySupportedForTest}.
     */
    public static boolean Test_overlay_supported(long testId) {
        return GrugCore.getAdapter().overlaySupportedForTest();
    }

    /**
     * Test only: whether this loader can show a screen a mod owns, which is how a test tells a
     * loader whose screen host has landed from one that answers {@code Screen.open} with an err. A
     * loader without one has no screen to draw, so a test that needs a mod screen skips there
     * rather than failing for a feature the loader does not have yet.
     *
     * <p>The screen belongs to a client, so a test that needs one also skips on a dedicated server.
     * See {@link ModLoaderAdapter#ownedScreensSupported}.
     */
    public static boolean Test_owned_screens_supported(long testId) {
        return GrugCore.getAdapter().ownedScreensSupported();
    }

    /**
     * Test only: whether this client's keyboard repeat events are enabled now, which a held key
     * needs to repeat and which a mod screen's own text field turns on while it is open (#1910). A
     * host that reads back the setting it gave the game proves it enabled it.
     */
    public static boolean Test_repeat_events_enabled(long testId) {
        return GrugCore.getAdapter().repeatEventsEnabled();
    }

    /**
     * Test only: whether a key a test presses types its character into the field of a mod-owned
     * screen that has focus. Every loader's screen host does. The logic smoketest runs a mod
     * screen's exports without the game's own focus and key plumbing, so no field there ever takes
     * a character, and a typing test returns early there instead of failing for a focus the
     * smoketest does not model.
     */
    public static boolean Test_text_field_typing_supported(long testId) {
        return true;
    }

    /**
     * Test only: whether this host draws frames a test can capture and compare, which a test asks
     * before it asserts that two captures differ. Every loader draws them through its own {@code
     * Screenshot.capture}; the logic smoketest paints nothing, so it answers false and a test skips
     * a rendering assertion there instead of failing for a host that draws nothing.
     */
    public static boolean Test_screenshots_supported(long testId) {
        return true;
    }

    /**
     * Test only: whether a frame has drawn the running test's own overlay on the eligible screen
     * that is open now, which a test waits for before it clicks. The mark is cleared when an
     * eligible screen opens, so a test waits for a frame of its own screen rather than for one
     * another mod drew on an earlier one. Asking also asks the client to draw the next frame, the
     * way {@code TestTickContext.world_settled} does, because a test that never captures has its
     * frames skipped and would otherwise wait for a frame that no test asked for. The answer is set
     * on the render thread, so waiting for it is how a test tells a screen that was really drawn
     * from one the game closed before a frame.
     *
     * <p>On a dedicated server the mark belongs to the joined client's frame pass, so the answer
     * comes from the client of the player who started the run, which is told which mod's overlay
     * the running test waits for (#1099). See {@link ModLoaderAdapter#overlayDrawnForTest}.
     */
    public static boolean TestTickContext_overlay_drawn(long contextId) {
        if (!requireTickContext("TestTickContext.overlay_drawn", contextId)) return false;
        return GrugCore.getAdapter().overlayDrawnForTest(GrugTestState.currentTestMod);
    }

    /**
     * Test only: whether the drawn mark was already clear when the first frame of the eligible
     * screen that is open now began.
     *
     * <p>A client that runs the test itself can read {@code overlay_drawn} right after it opens a
     * screen, before any frame, so an unset mark proves the screen-open hook ran. A joined client
     * draws frames of its own between the server's open and the server's read, so this answer is
     * that client's own record at the moment the screen's first frame began: false when the mark
     * was already set then, which is what a hook that ran after the frame, or never ran, leaves
     * behind, and false for a screen whose first frame has not begun. The record names the screen
     * open now, so an earlier screen's clean answer cannot be taken for a reopened one. On a
     * dedicated server the answer comes from the client of the player who started the run (#1391).
     * See {@link ModLoaderAdapter#overlayFirstFrameClearedForTest}.
     */
    public static boolean TestTickContext_overlay_first_frame_cleared(long contextId) {
        if (!requireTickContext("TestTickContext.overlay_first_frame_cleared", contextId)) {
            return false;
        }
        return GrugCore.getAdapter().overlayFirstFrameClearedForTest(GrugTestState.currentTestMod);
    }

    /**
     * Test only: presses a key on the open screen through the same path a real key press takes, and
     * answers whether an overlay took it.
     */
    @GrugGenerated(
            "asks the adapter to press a key on the game's own screen: a unit test has no game")
    public static boolean TestTickContext_press_screen_key(
            long contextId, double key, boolean ctrl, boolean shift, boolean release) {
        if (!requireTickContext("TestTickContext.press_screen_key", contextId)) return false;
        String problem = screenKeyProblem(key);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().pressScreenKey((int) key, ctrl, shift, release);
    }

    /** Why TestTickContext.press_screen_key refuses this key, or null when it can drive it. */
    static String screenKeyProblem(double key) {
        return screenKeyProblem("TestTickContext.press_screen_key", key);
    }

    /** Why the named screen call refuses this key, or null when it can drive it. */
    static String screenKeyProblem(String call, double key) {
        if (!Double.isFinite(key) || key != Math.floor(key) || key < 0) {
            return call + ": The key has to be a whole number from 0 up, and was " + key + ".";
        }
        return null;
    }

    /**
     * Test only: presses one character with control and alt held together, which is how Windows
     * reports an AltGr press, through the same path a real press takes, and answers whether an
     * overlay took it (#1906).
     */
    @GrugGenerated(
            "asks the adapter to press a key on the game's own screen: a unit test has no game")
    public static boolean TestTickContext_press_screen_key_altgr(long contextId, double key) {
        if (!requireTickContext("TestTickContext.press_screen_key_altgr", contextId)) return false;
        String problem = screenAltGrProblem(key);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().pressScreenKeyAltgr((int) key);
    }

    /**
     * Why TestTickContext.press_screen_key_altgr refuses this key, or null when the press types a
     * character. An AltGr press is a character press, so a number that types none, such as 8 or
     * 256, is a press that presses nothing; the loaders make the same comparison on the character
     * their AltGr state produces (#2026).
     */
    static String screenAltGrProblem(double key) {
        String problem = screenKeyProblem("TestTickContext.press_screen_key_altgr", key);
        if (problem != null) return problem;
        if (GrugOverlay.typedCharacterFor((int) key) == 0) {
            return "TestTickContext.press_screen_key_altgr: The number "
                    + (int) key
                    + " types no character.";
        }
        return null;
    }

    /**
     * Test only: opens the player's own inventory screen, so a test can drive what an overlay draws
     * there. The screen is put up on the next frame, which is why a test waits for {@code
     * screen_open} before clicking it.
     */
    @GrugGenerated("asks the adapter to open the game's own screen: a unit test has no game")
    public static void TestTickContext_open_inventory(long contextId, long playerId) {
        if (!requireTickContext("TestTickContext.open_inventory", contextId)) return;
        withEntity(
                "TestTickContext.open_inventory",
                "player",
                playerId,
                player -> GrugCore.getAdapter().openInventory(player));
    }

    /**
     * Test only: presses a mouse button at a screen position, through the same path a real press
     * takes, and answers whether an overlay took the press.
     *
     * <p>The position is in the scaled pixels a screen's own mouse handlers take, which is the same
     * measure an overlay's {@code mouse_x} and {@code mouse_y} answer. True means an overlay took
     * the press, so the vanilla slot under it never saw it. False means no overlay took it, even
     * when the screen handled the press itself, so a test can tell the overlay's take from a click
     * on a vanilla slot. The argument checks live in {@link #screenClickProblem}, which a Java test
     * drives without a game.
     */
    @GrugGenerated("asks the adapter to press on the game's own screen: a unit test has no game")
    public static boolean TestTickContext_click_screen(
            long contextId, double x, double y, double button) {
        if (!requireTickContext("TestTickContext.click_screen", contextId)) return false;
        String problem = screenClickProblem(x, y, button);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().clickScreen(x, y, (int) button);
    }

    /** Why TestTickContext.click_screen refuses this press, or null when it can drive it. */
    static String screenClickProblem(double x, double y, double button) {
        return screenClickProblem("TestTickContext.click_screen", x, y, button);
    }

    /** Why a press or release the call names refuses this point and button, or null when it can. */
    static String screenClickProblem(String call, double x, double y, double button) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return call + ": The position has to be finite.";
        }
        String problem = GrugScreenCalls.buttonProblem(button);
        if (problem != null) {
            return call + ": " + problem;
        }
        return null;
    }

    /**
     * Test only: releases a mouse button at a screen position, through the same path a real release
     * takes.
     *
     * <p>It is the release half of {@code click_screen}, so a test presses with one button and lets
     * go with another, which is what a slider that has to follow the left button alone needs
     * (#1909). The argument checks are the press's own, and live in {@link #screenClickProblem}.
     */
    @GrugGenerated("asks the adapter to release on the game's own screen: a unit test has no game")
    public static void TestTickContext_release_screen(
            long contextId, double x, double y, double button) {
        if (!requireTickContext("TestTickContext.release_screen", contextId)) return;
        String problem = screenClickProblem("TestTickContext.release_screen", x, y, button);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return;
        }
        GrugCore.getAdapter().releaseScreen(x, y, (int) button);
    }

    /**
     * Test only: rebuilds the open mod screen the way the game does when the window is resized, so
     * the screen's own init runs again against the model (#1914). The focused text field keeps its
     * caret and selection across the rebuild when its text did not change.
     */
    @GrugGenerated("asks the adapter to rebuild the game's own screen: a unit test has no game")
    public static void TestTickContext_rebuild_screen(long contextId) {
        if (!requireTickContext("TestTickContext.rebuild_screen", contextId)) return;
        if (GrugCore.getAdapter().refuseWithoutAClient("TestTickContext.rebuild_screen")) return;
        GrugCore.getAdapter().rebuildScreen();
    }

    /**
     * Test only: turns the mouse wheel at a screen position through the same path a real wheel
     * takes, and answers whether an overlay took it.
     */
    @GrugGenerated("asks the adapter to scroll the game's own screen: a unit test has no game")
    public static boolean TestTickContext_scroll_screen(
            long contextId, double x, double y, double delta) {
        if (!requireTickContext("TestTickContext.scroll_screen", contextId)) return false;
        String problem = screenScrollProblem(x, y, delta);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().scrollScreen(x, y, delta);
    }

    /** Why TestTickContext.scroll_screen refuses this movement, or null when it can drive it. */
    static String screenScrollProblem(double x, double y, double delta) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return "TestTickContext.scroll_screen: The position has to be finite.";
        }
        if (!Double.isFinite(delta)) {
            return "TestTickContext.scroll_screen: The delta has to be finite.";
        }
        return null;
    }

    /**
     * Test only: rebuilds the sealed room the runner puts around the player, with a different
     * radius. The runner builds a small one before every test; a test whose fixture reaches further
     * than that calls this at the top of its setup. See #253.
     */
    public static void TestTickContext_set_box_radius(long contextId, double radius) {
        if (!requireTickContext("TestTickContext.set_box_radius", contextId)) return;
        String problem = boxRadiusProblem(radius);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return;
        }
        GrugCore.getAdapter().buildTestBox((int) radius);
    }

    /**
     * The widest room the client is certain to hold. The run sets a render distance of two chunks,
     * so the client holds the player's chunk and two on each side: at least 32 blocks from the
     * player on every side whichever corner of its chunk they stand in. The rebuild owes the client
     * the light of the room and of the 2 blocks around it, and a section the client holds no chunk
     * for can never match the server's, so the settle wait would never pass. See #948.
     */
    static final int MAX_BOX_RADIUS = 30;

    /** Why TestTickContext.set_box_radius refuses this radius, or null when it can build it. */
    static String boxRadiusProblem(double radius) {
        if (!Double.isFinite(radius) || radius != Math.floor(radius) || radius < 0) {
            return "TestTickContext.set_box_radius: The radius has to be a whole number from 0 up,"
                    + " and was "
                    + radius
                    + ".";
        }
        if (radius > MAX_BOX_RADIUS) {
            return "TestTickContext.set_box_radius: The radius has to be at most "
                    + MAX_BOX_RADIUS
                    + " so the room stays inside the chunks the client holds, and was "
                    + radius
                    + ".";
        }
        return null;
    }

    /**
     * Test only: whether the frame a capture would read is one the client had no work left in.
     *
     * <p>The mesh bakes a face's per-vertex light when its section is rebuilt, and a rebuild can
     * run while a light update is still settling, so a capture taken too early can land a light
     * step away from the reference. The loaders answer from their own frame hooks, because a tick
     * is not a frame and the game draws fewer frames than it runs ticks: the frame a capture reads
     * can be several ticks old, so a tick-based answer can pass while the frame it would read is
     * not the settled scene. See #253 and #257.
     *
     * <p>The answer covers the frames the client had drawn when it was given. The capture that
     * follows is served by the first frame drawn after it asks, and a block or light update the
     * server's own simulation sends in between is applied on the client's next tick and is in that
     * frame, so it can be in the capture although nothing here waited for it. A block the test
     * places is counted before this can answer. See {@link GrugRenderSettle} and #1154.
     */
    public static boolean TestTickContext_world_settled(long contextId) {
        if (!requireTickContext("TestTickContext.world_settled", contextId)) return false;
        // A settle wait is about frames, so asking whether the client has a settled one means the
        // test wants one drawn. The frame count was forgotten when this test's room was built, so
        // the two frames that satisfy the wait are frames this call asked for. See
        // GrugFrameRequest.
        GrugFrameRequest.request();
        return GrugCore.getAdapter().isWorldSettled();
    }

    /**
     * Test only: whether the client's copy of the world holds the same light at this position as
     * the world the test edits, which is the light the client's frame pass draws the room with
     * (#1207).
     *
     * <p>A light change reaches a 1.20.6 client in a packet after the block changes a capture
     * settle counts, and two frames of a room drawn from the light it had before the change can
     * agree with each other, so a capture-only settle cannot tell that room from a settled one. A
     * test that captures a room whose light its own change touched waits for this before it
     * captures; it is false while the world's own light engine still has work, so two copies that
     * both still hold the old light do not compare equal. A dedicated server asks the joined client
     * for its copy, and a client-only run of the four older loaders has one shared world, so its
     * answer is true there. 1.2.5's incremental light is history-dependent, so its server cannot
     * verify the room's client copy and answers true for those sections (#1240).
     *
     * <p>A position that is not finite names no section at all: 1.20.6 floors NaN to 0, 0, 0 and
     * reads an unrelated section, and the four older loaders answer the true default, so either
     * answer can end a wait that never checked the room. {@link #lightAppliedProblem} refuses it,
     * and a grug test drives that refusal on every loader.
     */
    public static boolean TestTickContext_light_applied(
            long contextId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.light_applied", contextId)) return false;
        String problem = lightAppliedProblem(x, y, z);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return false;
        }
        return GrugCore.getAdapter().lightApplied(x, y, z);
    }

    /**
     * Why TestTickContext.light_applied refuses this position, or null when it can read the light
     * there.
     */
    static String lightAppliedProblem(double x, double y, double z) {
        for (double position : new double[] {x, y, z}) {
            if (!Double.isFinite(position)) {
                return "TestTickContext.light_applied: The position has to be finite, and was ("
                        + x
                        + ", "
                        + y
                        + ", "
                        + z
                        + ").";
            }
        }
        return null;
    }

    public static void TestTickContext_notify_neighbors(
            long contextId, long levelId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.notify_neighbors", contextId)) return;
        worldChanged();
        withEntity(
                "TestTickContext.notify_neighbors",
                "level",
                levelId,
                level -> GrugCore.getAdapter().notifyNeighbors(level, x, y, z));
    }

    public static void TestTickContext_use_block(
            long contextId, long levelId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.use_block", contextId)) return;
        worldChanged();
        withEntity(
                "TestTickContext.use_block",
                "level",
                levelId,
                level -> GrugCore.getAdapter().useBlockForTest(level, x, y, z));
    }

    /**
     * Breaks the block at a position, dropping what it yields, at the block the coordinates floor
     * to. A position that is not finite names no block at all: the games floor NaN to 0, 0, 0, so a
     * call with one would break an unrelated fixture. It is refused with the same error a position
     * that is not finite gets anywhere else, and a finite fraction still floors to the block below
     * it, as the loader always has.
     */
    public static void TestTickContext_break_block(
            long contextId, long levelId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.break_block", contextId)) return;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.break_block: The position has to be finite, and was "
                            + x
                            + ", "
                            + y
                            + ", "
                            + z
                            + ".");
            return;
        }
        worldChanged();
        withEntity(
                "TestTickContext.break_block",
                "level",
                levelId,
                level -> GrugCore.getAdapter().breakBlockForTest(level, x, y, z));
    }

    public static boolean TestTickContext_mining_crack(
            long contextId, long levelId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.mining_crack", contextId)) return false;
        return withEntity(
                "TestTickContext.mining_crack",
                "level",
                levelId,
                level -> GrugCore.getAdapter().miningCrackForTest(level, x, y, z),
                false);
    }

    public static boolean TestTickContext_block_collision(
            long contextId,
            long levelId,
            double x,
            double y,
            double z,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ) {
        if (!requireTickContext("TestTickContext.block_collision", contextId)) return false;
        return GrugCore.getAdapter()
                .blockCollisionIntersects(
                        GrugEntities.entityData.get(levelId).object,
                        x,
                        y,
                        z,
                        minX,
                        minY,
                        minZ,
                        maxX,
                        maxY,
                        maxZ);
    }

    public static boolean TestTickContext_block_selection(
            long contextId,
            long levelId,
            double x,
            double y,
            double z,
            double pointX,
            double pointY,
            double pointZ) {
        if (!requireTickContext("TestTickContext.block_selection", contextId)) return false;
        return GrugClientTestCalls.blockSelectionContains(
                GrugCore.getAdapter(),
                GrugEntities.entityData.get(levelId).object,
                x,
                y,
                z,
                pointX,
                pointY,
                pointZ);
    }

    public static boolean TestTickContext_block_ray_trace(
            long contextId,
            long levelId,
            double x,
            double y,
            double z,
            double startX,
            double startY,
            double startZ,
            double endX,
            double endY,
            double endZ) {
        if (!requireTickContext("TestTickContext.block_ray_trace", contextId)) return false;
        return GrugCore.getAdapter()
                .blockRayTraceHits(
                        GrugEntities.entityData.get(levelId).object,
                        x,
                        y,
                        z,
                        startX,
                        startY,
                        startZ,
                        endX,
                        endY,
                        endZ);
    }

    public static double TestTickContext_display_tick(
            long contextId, long levelId, double x, double y, double z, double seed) {
        if (!requireTickContext("TestTickContext.display_tick", contextId)) return 0.0;
        return withEntity(
                "TestTickContext.display_tick",
                "level",
                levelId,
                level -> {
                    GrugDisplayTicks.startRecording();
                    try {
                        GrugCore.getAdapter().displayTickForTest(level, x, y, z, (long) seed);
                    } finally {
                        GrugDisplayTicks.stopRecording();
                    }
                    return (double) GrugDisplayTicks.recordedCount();
                },
                0.0);
    }

    public static long TestTickContext_particle_position(long contextId, double index) {
        if (!requireTickContext("TestTickContext.particle_position", contextId)) return 0;
        GrugDisplayTicks.Particle particle = GrugDisplayTicks.recorded((int) index);
        if (particle == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.particle_position: There is no particle number "
                            + (long) index
                            + " in the last TestTickContext.display_tick().");
            return GrugEntities.addEntity(GrugEntityType.Vec3, new Vec3(0, 0, 0));
        }
        return GrugEntities.addEntity(
                GrugEntityType.Vec3, new Vec3(particle.x, particle.y, particle.z));
    }

    /**
     * Where an item entity's own origin is, which a drop test reads because the level's item
     * queries cannot answer where a drop was placed: they take the entity's bounding box, so a
     * point 0.09 from the drop's own position still finds it even when that position is a valid 0.1
     * away.
     *
     * <p>The item entity kind is the {@code ItemEntity} the test holds, and the answer is its
     * position, never its box. See #2031.
     */
    public static long TestTickContext_item_entity_position(long contextId, long itemEntityId) {
        if (!requireTickContext("TestTickContext.item_entity_position", contextId)) return 0;
        return withEntity(
                "TestTickContext.item_entity_position",
                "item entity",
                itemEntityId,
                entity ->
                        GrugEntities.addEntity(
                                GrugEntityType.Vec3,
                                GrugCore.getAdapter().getEntityPosition(entity)),
                0L);
    }

    public static long TestTickContext_screenshot(long contextId) {
        if (!requireTickContext("TestTickContext.screenshot", contextId)) return 0;
        // A test that builds a screenshot entity is about to capture, so it wants frames drawn from
        // here, which is before the settle wait in front of the capture. See GrugFrameRequest.
        GrugFrameRequest.request();
        return GrugEntities.addEntity(GrugEntityType.Screenshot, new GrugScreenshot(0));
    }

    /**
     * Raises the running test's tick budget. Only the test's {@code init()} is passed the context
     * this lives on, so a test can neither call it twice nor after it has started.
     *
     * <p>A test can only raise its budget: the default is the ceiling for a test that did not ask
     * for more, and a smaller number would only make a slow runner fail a test that fits the
     * default. A value that is not a whole number from the default up to what an int holds is a
     * mistake in the mod, reported without changing the budget.
     */
    public static void TestInitContext_set_max_ticks(long contextId, double ticks) {
        if (!requireInitContext("TestInitContext.set_max_ticks", contextId)) return;
        if (ticks != Math.floor(ticks)
                || ticks < GrugTestRunner.DEFAULT_MAX_TEST_TICKS
                || ticks > Integer.MAX_VALUE) {
            GrugModTreeDefect.report(
                    "TestInitContext.set_max_ticks: The ticks have to be a whole number from "
                            + GrugTestRunner.DEFAULT_MAX_TEST_TICKS
                            + " to "
                            + Integer.MAX_VALUE
                            + ", and were "
                            + ticks
                            + ".");
            return;
        }
        GrugTestState.maxTestTicks = (int) ticks;
    }

    public static double TestTickContext_count_rooted_entities(long contextId) {
        if (!requireTickContext("TestTickContext.count_rooted_entities", contextId)) return 0.0;
        return (double) GrugEntities.rootedCount();
    }

    public static double TestTickContext_current_tick(long contextId) {
        if (!requireTickContext("TestTickContext.current_tick", contextId)) return 0.0;
        return (double) GrugTestState.currentTestTick;
    }

    /**
     * Test only: the upper case character code of the default key another mod declares for one of
     * its bindings, which is the value the host's own press path compares a pressed key with. A
     * test that observes another mod's default key press can therefore pin its premise instead of
     * relying on that mod's about.json staying unchanged (#1987). An absent mod, an absent binding
     * and a binding declared without a {@code default_key} all answer 0, because no letter or digit
     * has that code.
     */
    public static double TestTickContext_declared_binding_key(
            long contextId, String mod, String id) {
        if (!requireTickContext("TestTickContext.declared_binding_key", contextId)) return 0.0;
        GrugMetadata.Key key = GrugMetadata.forCallerMod(mod).key(id);
        if (key == null) return 0.0;
        int code = key.code();
        return GrugWorldKeys.tracked(code) ? (double) code : 0.0;
    }

    public static double TestTickContext_elapsed_millis(long contextId) {
        if (!requireTickContext("TestTickContext.elapsed_millis", contextId)) return 0.0;
        return GrugTestState.elapsedTestMilliseconds();
    }

    /**
     * Test only: how much health this run has put back on the test player since it started, which
     * is how a test proves an action cost the player nothing. A loader whose runner does not heal
     * between ticks answers 0; see {@link ModLoaderAdapter#healedHealthForTest}.
     */
    public static double TestTickContext_healed_health(long contextId) {
        if (!requireTickContext("TestTickContext.healed_health", contextId)) return 0.0;
        return GrugCore.getAdapter().healedHealthForTest();
    }

    public static void TestTickContext_not_done(long contextId) {
        if (!requireTickContext("TestTickContext.not_done", contextId)) return;
        GrugTestState.testNotDone = true;
    }

    public static void TestTickContext_expect_error(long contextId, String message) {
        if (!requireTickContext("TestTickContext.expect_error", contextId)) return;
        GrugTestState.testExpectedError = message;
    }

    // BlockEntity methods

    public static boolean BlockEntity_is_slot_extractable(long blockEntityId, double slot) {
        return GrugSlotAccess.isExtractable(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot);
    }

    public static boolean BlockEntity_is_slot_insertable(long blockEntityId, double slot) {
        return GrugSlotAccess.isInsertable(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot);
    }

    public static double BlockEntity_ask_extract_item(long blockEntityId, double fromSide) {
        worldChanged();
        return GrugSpecialInventory.askExtract(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), fromSide);
    }

    public static double BlockEntity_extract_item_into(
            long blockEntityId, long destinationId, double destinationSlot, double fromSide) {
        worldChanged();
        return GrugSpecialInventory.extractInto(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                HostFunctionHelpers.resolveBlockEntity(destinationId),
                destinationSlot,
                fromSide);
    }

    public static double BlockEntity_add_item(
            long blockEntityId,
            long itemId,
            double damage,
            double count,
            double fromSide,
            boolean add) {
        worldChanged();
        return withEntity(
                "BlockEntity.add_item",
                "item",
                itemId,
                item ->
                        GrugSpecialInventory.addItem(
                                HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                item,
                                itemId,
                                damage,
                                count,
                                fromSide,
                                add),
                0.0);
    }

    public static void BlockEntity_consume_crafting_ingredients(
            long blockEntityId, double startSlot) {
        worldChanged();
        GrugCore.getAdapter()
                .consumeCraftingIngredients(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), startSlot);
    }

    public static double BlockEntity_count_item_in_inventory(
            long blockEntityId, long itemId, double damage) {
        return withEntity(
                "BlockEntity.count_item_in_inventory",
                "item",
                itemId,
                item ->
                        GrugCore.getAdapter()
                                .countItemInInventory(
                                        HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                        item,
                                        damage),
                0.0);
    }

    public static double BlockEntity_extract_item_from_inventory(
            long blockEntityId, long itemId, double damage, double amount) {
        worldChanged();
        return withEntity(
                "BlockEntity.extract_item_from_inventory",
                "item",
                itemId,
                item ->
                        GrugCore.getAdapter()
                                .extractItemFromInventory(
                                        HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                        item,
                                        damage,
                                        amount),
                0.0);
    }

    public static double BlockEntity_insert_item_into_inventory(
            long blockEntityId,
            long itemId,
            double damage,
            double amount,
            double fromSide,
            boolean insert) {
        if (!Double.isFinite(fromSide)
                || fromSide != Math.floor(fromSide)
                || fromSide < 0
                || fromSide > 5) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "BlockEntity.insert_item_into_inventory: from_side has to be a whole number"
                            + " from 0 to 5, and was "
                            + fromSide
                            + ".");
            return 0;
        }
        worldChanged();
        return withEntity(
                "BlockEntity.insert_item_into_inventory",
                "item",
                itemId,
                item ->
                        GrugCore.getAdapter()
                                .insertItemIntoInventory(
                                        HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                        item,
                                        damage,
                                        amount,
                                        fromSide,
                                        insert),
                0.0);
    }

    public static long BlockEntity_level(long blockEntityId) {
        Object level =
                GrugCore.getAdapter()
                        .getBlockEntityLevel(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        return GrugEntities.addEntity(GrugEntityType.Level, level);
    }

    public static long BlockEntity_block_pos(long blockEntityId) {
        BlockPos pos =
                GrugCore.getAdapter()
                        .getBlockPosOfBlockEntity(
                                HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        return GrugEntities.addEntity(GrugEntityType.BlockPos, pos);
    }

    public static double BlockEntity_get_crafting_result_damage(long blockEntityId) {
        Object stack =
                GrugCore.getAdapter()
                        .getResultStack(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        return stack != null ? GrugCore.getAdapter().getStackDamage(stack) : 0;
    }

    public static long BlockEntity_get_crafting_result_item(long blockEntityId) {
        Object stack =
                GrugCore.getAdapter()
                        .getResultStack(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        if (stack != null) {
            return GrugEntities.addEntity(
                    GrugEntityType.Option,
                    new GrugOption(
                            GrugEntities.addEntity(
                                    GrugEntityType.Item,
                                    GrugCore.getAdapter().getStackItem(stack))));
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
    }

    public static double BlockEntity_get_inventory_size(long blockEntityId) {
        return GrugCore.getAdapter()
                .getInventorySize(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    public static double BlockEntity_get_item_count_in_slot(long blockEntityId, double slot) {
        return GrugCore.getAdapter()
                .getItemCountInSlot(HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot);
    }

    public static double BlockEntity_get_item_damage_in_slot(long blockEntityId, double slot) {
        return GrugCore.getAdapter()
                .getItemDamageInSlot(HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot);
    }

    public static long BlockEntity_get_item_in_slot(long blockEntityId, double slot) {
        Object item =
                GrugCore.getAdapter()
                        .getItemInSlot(HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot);
        if (item != null) {
            return GrugEntities.addEntity(
                    GrugEntityType.Option,
                    new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
    }

    public static long BlockEntity_get_liquid(long blockEntityId) {
        return stringOption(
                GrugLiquids.getLiquid(HostFunctionHelpers.resolveBlockEntity(blockEntityId)));
    }

    public static double BlockEntity_get_liquid_amount(long blockEntityId) {
        return GrugLiquids.amount(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    public static double BlockEntity_get_liquid_capacity(long blockEntityId) {
        return GrugLiquids.capacity(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    public static double BlockEntity_offer_liquid(
            long blockEntityId, String liquid, double amount, double fromSide, boolean fill) {
        String canonical = requireLiquid("BlockEntity.offer_liquid", liquid);
        if (canonical == null) {
            return 0;
        }
        if (!requireLiquidAmount("BlockEntity.offer_liquid", amount)) {
            return 0;
        }
        worldChanged();
        return GrugLiquids.offer(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                canonical,
                amount,
                fromSide,
                fill);
    }

    public static double BlockEntity_take_liquid(long blockEntityId, double amount, boolean take) {
        if (!requireLiquidAmount("BlockEntity.take_liquid", amount)) {
            return 0;
        }
        worldChanged();
        return GrugLiquids.take(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), amount, take);
    }

    public static double BlockEntity_offer_liquid_here(
            long blockEntityId, String liquid, double amount, double fromSide, boolean fill) {
        String canonical = requireLiquid("BlockEntity.offer_liquid_here", liquid);
        if (canonical == null) {
            return 0;
        }
        if (!requireLiquidAmount("BlockEntity.offer_liquid_here", amount)) {
            return 0;
        }
        worldChanged();
        return GrugLiquids.offerHere(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                canonical,
                amount,
                fromSide,
                fill);
    }

    public static double BlockEntity_take_liquid_here(
            long blockEntityId, double amount, boolean take) {
        if (!requireLiquidAmount("BlockEntity.take_liquid_here", amount)) {
            return 0;
        }
        worldChanged();
        return GrugLiquids.takeHere(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), amount, take);
    }

    public static long BlockEntity_get_saved_string(long blockEntityId, String name) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedStrings.isHolder(blockEntity)) {
            reportNotSavingString("get_saved_string");
            return stringOption(null);
        }
        return stringOption(GrugSavedStrings.get(blockEntity, name));
    }

    public static void BlockEntity_set_saved_string(long blockEntityId, String name, String value) {
        worldChanged();
        if (!GrugSavedStrings.set(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), name, value)) {
            reportNotSavingString("set_saved_string");
        }
    }

    public static double BlockEntity_get_saved_number(long blockEntityId, String name) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedNumbers.isHolder(blockEntity)) {
            reportNotSaving("get_saved_number");
            return 0;
        }
        return GrugSavedNumbers.get(blockEntity, name);
    }

    public static void BlockEntity_set_saved_number(long blockEntityId, String name, double value) {
        worldChanged();
        if (!GrugSavedNumbers.set(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), name, value)) {
            reportNotSaving("set_saved_number");
        }
    }

    public static double BlockEntity_get_saved_list_size(long blockEntityId, String name) {
        return withSavedLists(
                "get_saved_list_size",
                blockEntityId,
                blockEntity -> (double) GrugSavedLists.size(blockEntity, name),
                ZERO);
    }

    public static double BlockEntity_append_saved_list_record(long blockEntityId, String name) {
        worldChanged();
        return withSavedLists(
                "append_saved_list_record",
                blockEntityId,
                blockEntity -> (double) GrugSavedLists.append(blockEntity, name),
                ZERO);
    }

    public static void BlockEntity_remove_saved_list_record(
            long blockEntityId, String name, double index) {
        worldChanged();
        withSavedRecord(
                "remove_saved_list_record",
                blockEntityId,
                name,
                index,
                (blockEntity, record) -> {
                    GrugSavedLists.remove(blockEntity, name, (int) index);
                    return null;
                },
                NO_RESULT);
    }

    public static double BlockEntity_get_saved_list_number(
            long blockEntityId, String name, double index, String key) {
        return withSavedRecord(
                "get_saved_list_number",
                blockEntityId,
                name,
                index,
                (blockEntity, record) -> {
                    Double value = record.numbers().get(key);
                    return value != null ? value : 0.0;
                },
                ZERO);
    }

    public static void BlockEntity_set_saved_list_number(
            long blockEntityId, String name, double index, String key, double value) {
        worldChanged();
        withSavedRecord(
                "set_saved_list_number",
                blockEntityId,
                name,
                index,
                (blockEntity, record) -> {
                    GrugSavedLists.setNumber(blockEntity, record, key, value);
                    return null;
                },
                NO_RESULT);
    }

    public static long BlockEntity_get_saved_list_item(
            long blockEntityId, String name, double index) {
        return withSavedRecord(
                "get_saved_list_item",
                blockEntityId,
                name,
                index,
                (blockEntity, record) -> itemOption(record.item()),
                EMPTY_ITEM_OPTION);
    }

    public static void BlockEntity_set_saved_list_item(
            long blockEntityId, String name, double index, long itemId) {
        worldChanged();
        withSavedRecord(
                "set_saved_list_item",
                blockEntityId,
                name,
                index,
                (blockEntity, record) ->
                        withEntity(
                                "BlockEntity.set_saved_list_item",
                                "item",
                                itemId,
                                item -> {
                                    GrugSavedLists.setItem(blockEntity, record, item);
                                    return null;
                                },
                                NO_RESULT),
                NO_RESULT);
    }

    public static void BlockEntityInitContext_set_power_receiver(long contextId, double maxStored) {
        Object blockEntity =
                requireBlockEntityInitContext(
                        "BlockEntityInitContext.set_power_receiver", contextId);
        if (blockEntity == null) return;

        String problem = GrugPower.checkEnergy("The most a receiver holds", maxStored);
        if (problem != null) {
            // A bounded defect: the block entity stays what it was, and the report names the call.
            GrugModTreeDefect.report("BlockEntityInitContext.set_power_receiver: " + problem);
            return;
        }
        GrugPower.declare(blockEntity, maxStored);
    }

    /**
     * The block entity whose {@code init()} {@code contextId} was passed to, or null, after a
     * report, when that call is not the one running now.
     */
    private static Object requireBlockEntityInitContext(String method, long contextId) {
        if (!requireContext(method, "init", contextId, GrugEntities.blockEntityInitContext())) {
            return null;
        }
        return GrugEntities.blockEntityInitContext().blockEntity;
    }

    public static boolean BlockEntity_is_power_receiver(long blockEntityId) {
        return GrugPower.isReceiver(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    public static double BlockEntity_get_energy_stored(long blockEntityId) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        String problem = GrugPower.checkIsReceiver(blockEntity);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "get_energy_stored: " + problem);
            return 0;
        }
        return GrugPower.stored(blockEntity);
    }

    public static double BlockEntity_receive_energy(long blockEntityId, double amount) {
        worldChanged();
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        String problem = GrugPower.checkIsReceiver(blockEntity);
        if (problem == null) {
            problem = GrugPower.checkEnergy("The amount", amount);
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "receive_energy: " + problem);
            return 0;
        }
        return GrugPower.receive(blockEntity, amount);
    }

    public static double BlockEntity_extract_energy(long blockEntityId, double max) {
        worldChanged();
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        String problem = GrugPower.checkIsReceiver(blockEntity);
        if (problem == null) {
            problem = GrugPower.checkEnergy("The most to take", max);
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "extract_energy: " + problem);
            return 0;
        }
        return GrugPower.extract(blockEntity, max);
    }

    public static void BlockEntity_redraw(long blockEntityId) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedNumbers.isHolder(blockEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "redraw: Only a grug block entity has a render function to draw again.");
            return;
        }
        worldChanged();
        GrugCore.getAdapter().redraw(blockEntity);
    }

    public static void BlockEntity_set_item_count_in_slot(
            long blockEntityId, double slot, double count) {
        worldChanged();
        GrugCore.getAdapter()
                .setItemCountInSlot(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot, count);
    }

    public static void BlockEntity_set_item_damage_in_slot(
            long blockEntityId, double slot, double damage) {
        worldChanged();
        GrugCore.getAdapter()
                .setItemDamageInSlot(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot, damage);
    }

    public static void BlockEntity_set_item_in_slot(
            long blockEntityId, double slot, long itemId, double count) {
        worldChanged();
        withEntity(
                "BlockEntity.set_item_in_slot",
                "item",
                itemId,
                item ->
                        net.grug.minecraft.core.GrugInventoryCalls.setItemInSlot(
                                GrugCore.getAdapter(),
                                HostFunctionHelpers.resolveBlockEntity(blockEntityId),
                                slot,
                                item,
                                count,
                                "BlockEntity.set_item_in_slot"));
    }

    public static void BlockEntityInitContext_set_extractable_slots(
            long contextId, double first, double last) {
        Object blockEntity =
                requireBlockEntityInitContext(
                        "BlockEntityInitContext.set_extractable_slots", contextId);
        if (blockEntity == null) return;

        GrugSlotAccess.declareExtractable(blockEntity, first, last);
    }

    public static void BlockEntityInitContext_set_insertable_slots(
            long contextId, double first, double last) {
        Object blockEntity =
                requireBlockEntityInitContext(
                        "BlockEntityInitContext.set_insertable_slots", contextId);
        if (blockEntity == null) return;

        GrugSlotAccess.declareInsertable(blockEntity, first, last);
    }

    public static double BlockEntity_take_crafting_result(long blockEntityId, double amount) {
        worldChanged();
        return GrugCore.getAdapter()
                .takeCraftingResult(HostFunctionHelpers.resolveBlockEntity(blockEntityId), amount);
    }

    public static double BlockEntity_take_item_from_slot(
            long blockEntityId, double slot, double amount) {
        worldChanged();
        return GrugCore.getAdapter()
                .takeItemFromSlot(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), slot, amount);
    }

    public static void BlockEntity_update_recipe_output(long blockEntityId, double startSlot) {
        worldChanged();
        GrugCore.getAdapter()
                .updateRecipeOutput(
                        HostFunctionHelpers.resolveBlockEntity(blockEntityId), startSlot);
    }

    // Classes

    public static void ExtractResponse_refuse(long responseId) {
        withEntity(
                "ExtractResponse.refuse",
                "response",
                responseId,
                response -> ((ExtractResponse) response).refuse());
    }

    public static void ExtractResponse_give_from_slot(long responseId, double slot, double amount) {
        withEntity(
                "ExtractResponse.give_from_slot",
                "response",
                responseId,
                response -> ((ExtractResponse) response).giveFromSlot(slot, amount));
    }

    public static void ExtractResponse_give_crafting_result(long responseId) {
        withEntity(
                "ExtractResponse.give_crafting_result",
                "response",
                responseId,
                response -> ((ExtractResponse) response).giveCraftingResult());
    }

    public static void ExtractResponse_give_crafting_result_consumed(long responseId) {
        withEntity(
                "ExtractResponse.give_crafting_result_consumed",
                "response",
                responseId,
                response -> ((ExtractResponse) response).giveCraftingResultConsumed());
    }

    public static void AddResponse_refuse(long responseId) {
        withEntity(
                "AddResponse.refuse",
                "response",
                responseId,
                response -> ((AddResponse) response).refuse());
    }

    public static void AddResponse_accept_into_slot(long responseId, double slot) {
        withEntity(
                "AddResponse.accept_into_slot",
                "response",
                responseId,
                response -> ((AddResponse) response).acceptIntoSlot(slot));
    }

    public static void LiquidResponse_answer_amount(long responseId, double amount) {
        withEntity(
                "LiquidResponse.answer_amount",
                "response",
                responseId,
                response -> ((LiquidResponse) response).answerAmount(amount));
    }

    public static void LiquidResponse_answer_liquid(long responseId, String liquid) {
        withEntity(
                "LiquidResponse.answer_liquid",
                "response",
                responseId,
                response -> ((LiquidResponse) response).answerLiquid(liquid));
    }

    public static void LiquidResponse_answer_none(long responseId) {
        withEntity(
                "LiquidResponse.answer_none",
                "response",
                responseId,
                response -> ((LiquidResponse) response).answerNone());
    }

    public static long BlockDrop_item(long blockDropId) {
        return withEntity(
                "BlockDrop.item",
                "block drop",
                blockDropId,
                drop -> GrugEntities.addEntity(GrugEntityType.Item, ((BlockDrop) drop).item()),
                0L);
    }

    public static double BlockDrop_count(long blockDropId) {
        return withEntity(
                "BlockDrop.count",
                "block drop",
                blockDropId,
                drop -> (double) ((BlockDrop) drop).count(),
                0.0);
    }

    public static double BlockDrop_damage(long blockDropId) {
        return withEntity(
                "BlockDrop.damage",
                "block drop",
                blockDropId,
                drop -> (double) ((BlockDrop) drop).damage(),
                0.0);
    }

    public static long BlockPos_above_n(long blockPosId, double n) {
        return withEntity(
                "BlockPos.above_n",
                "block position",
                blockPosId,
                position -> {
                    BlockPos pos = (BlockPos) position;
                    return GrugEntities.addEntity(
                            GrugEntityType.BlockPos,
                            new BlockPos(pos.x(), pos.y() + (int) n, pos.z()));
                },
                0L);
    }

    public static double BlockPos_x(long blockPosId) {
        return withEntity(
                "BlockPos.x",
                "block position",
                blockPosId,
                position -> (double) ((BlockPos) position).x(),
                0.0);
    }

    public static double BlockPos_y(long blockPosId) {
        return withEntity(
                "BlockPos.y",
                "block position",
                blockPosId,
                position -> (double) ((BlockPos) position).y(),
                0.0);
    }

    public static double BlockPos_z(long blockPosId) {
        return withEntity(
                "BlockPos.z",
                "block position",
                blockPosId,
                position -> (double) ((BlockPos) position).z(),
                0.0);
    }

    public static long BlockPos_center(long blockPosId) {
        return withEntity(
                "BlockPos.center",
                "block position",
                blockPosId,
                position -> {
                    BlockPos pos = (BlockPos) position;
                    return GrugEntities.addEntity(
                            GrugEntityType.Vec3,
                            new Vec3(pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5));
                },
                0L);
    }

    /**
     * Adds a line to the local player's chat. The adapter refuses a dedicated server, and its
     * client override hands the line to the game's own chat HUD.
     */
    public static void Chat_send(String text) {
        GrugCore.getAdapter().chatSend(text);
    }

    public static long Color_rgb(double r, double g, double b) {
        return GrugEntities.addEntity(GrugEntityType.Color, new Color((int) r, (int) g, (int) b));
    }

    /** A color with an alpha, each value a whole number from 0 to 255. */
    public static long Color_rgba(double r, double g, double b, double a) {
        String problem = colorProblem(r, g, b, a);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Color.rgba: " + problem);
            return 0;
        }
        return GrugEntities.addEntity(
                GrugEntityType.Color, new Color((int) r, (int) g, (int) b, (int) a));
    }

    /** Why Color.rgba refuses these values, or null when each is a whole number from 0 to 255. */
    static String colorProblem(double r, double g, double b, double a) {
        for (double value : new double[] {r, g, b, a}) {
            if (!(value >= 0 && value <= 255) || value != Math.floor(value)) {
                return "Each value has to be a whole number from 0 to 255, and the values were "
                        + numberText(r)
                        + ", "
                        + numberText(g)
                        + ", "
                        + numberText(b)
                        + " and "
                        + numberText(a)
                        + ".";
            }
        }
        return null;
    }

    public static void Entity_set_delta_movement(long entityId, long vec3Id) {
        worldChanged();
        withEntities(
                "Entity.set_delta_movement",
                "entity",
                entityId,
                "vec3",
                vec3Id,
                (entity, vec) -> {
                    Vec3 movement = (Vec3) vec;
                    GrugCore.getAdapter()
                            .setEntityDeltaMovement(
                                    entity, movement.x(), movement.y(), movement.z());
                });
    }

    public static long Entity_get_delta_movement(long entityId) {
        return withEntity(
                "Entity.get_delta_movement",
                "entity",
                entityId,
                entity ->
                        GrugEntities.addEntity(
                                GrugEntityType.Vec3,
                                GrugCore.getAdapter().getEntityDeltaMovement(entity)),
                0L);
    }

    public static void Entity_spawn(long entityId, long levelId) {
        worldChanged();
        withEntities(
                "Entity.spawn",
                "entity",
                entityId,
                "level",
                levelId,
                (entity, world) -> GrugCore.getAdapter().spawnEntity(world, entity));
    }

    /**
     * Whether one more record of a GUI layout's kind fits, or answers false after reporting the
     * call that would have added it.
     *
     * <p>A client's reader refuses a layout with more than {@link GrugGuiLayoutCodec#MAX_ENTRIES}
     * records of a kind, and a client that refuses a layout loses the connection the server sent it
     * over, so the call that would make one is the thing that fails. That names the grug call that
     * asked for too many records, and leaves the connection alone.
     */
    private static boolean layoutRecordFits(String method, int count, String what) {
        return layoutFits(method, count, what, GrugGuiLayoutCodec.MAX_ENTRIES);
    }

    /**
     * As {@link #layoutRecordFits}, for slots, of which a screen such as a workbench holds more.
     */
    private static boolean layoutSlotFits(String method, int count, String what) {
        return layoutFits(method, count, what, GrugGuiLayoutCodec.MAX_SLOTS);
    }

    private static boolean layoutFits(String method, int count, String what, int most) {
        if (count < most) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": A GUI holds at most "
                        + most
                        + " "
                        + what
                        + ", so this one is not added.");
        return false;
    }

    /**
     * Whether a label of {@code text}'s length fits a GUI layout, or answers false after reporting
     * the call that would have added it.
     *
     * <p>A client's reader refuses a layout whose text is longer than {@link
     * GrugGuiLayoutCodec#MAX_TEXT} bytes, and a client that refuses a layout loses the connection
     * the server sent it over, so the call that would add one is the thing that fails. That names
     * the grug call that asked for the text, and leaves the connection alone.
     */
    private static boolean layoutTextFits(String method, String text) {
        return layoutTextFits(method, text, "text", GrugGuiLayoutCodec.MAX_TEXT);
    }

    /**
     * Whether a text of {@code what}'s length fits {@code bound} bytes, or answers false after
     * reporting the call that would have added it. A saved-number name is not bounded by the
     * layout's text bound but by the store's key bound, because that name is the key the bar reads
     * every frame and the store refuses a longer one.
     */
    private static boolean layoutTextFits(String method, String text, String what, int bound) {
        int bytes = GrugGuiLayoutCodec.textBytes(text);
        if (bytes <= bound) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": A GUI's "
                        + what
                        + " is at most "
                        + bound
                        + " bytes long, so this one of "
                        + bytes
                        + " bytes is not added.");
        return false;
    }

    public static void GUI_add_crafting_grid(long guiId, double startSlot, double x, double y) {
        withEntity(
                "GUI.add_crafting_grid",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutRecordFits(
                            "GUI.add_crafting_grid",
                            builder.craftingGrids.size(),
                            "crafting grids")) {
                        return;
                    }
                    builder.craftingGrids.add(
                            new GrugGuiBuilder.CraftingGridDef((int) startSlot, (int) x, (int) y));
                });
    }

    public static void GUI_add_crafting_result(long guiId, double x, double y) {
        withEntity(
                "GUI.add_crafting_result",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutRecordFits(
                            "GUI.add_crafting_result",
                            builder.craftingResults.size(),
                            "crafting results")) {
                        return;
                    }
                    builder.craftingResults.add(
                            new GrugGuiBuilder.CraftingResultDef((int) x, (int) y));
                });
    }

    public static void GUI_add_player_inventory(
            long guiId, double mainX, double mainY, double hotbarX, double hotbarY) {
        withEntity(
                "GUI.add_player_inventory",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    builder.hasPlayerInventory = true;
                    builder.playerInvX = (int) mainX;
                    builder.playerInvY = (int) mainY;
                    builder.hotbarX = (int) hotbarX;
                    builder.hotbarY = (int) hotbarY;
                });
    }

    public static void GUI_add_progress_bar(
            long guiId,
            String savedNumber,
            double x,
            double y,
            double width,
            double height,
            double u,
            double v) {
        withEntity(
                "GUI.add_progress_bar",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutRecordFits(
                            "GUI.add_progress_bar", builder.progressBars.size(), "progress bars")) {
                        return;
                    }
                    if (!layoutTextFits(
                            "GUI.add_progress_bar",
                            savedNumber,
                            "saved number name",
                            GrugControlWire.MAX_NAME)) {
                        return;
                    }
                    builder.progressBars.add(
                            new GrugGuiBuilder.ProgressBarDef(
                                    savedNumber,
                                    (int) x,
                                    (int) y,
                                    (int) width,
                                    (int) height,
                                    (int) u,
                                    (int) v));
                });
    }

    public static void GUI_add_liquid_gauge(
            long guiId, String savedNumber, String savedLiquid, double x, double y, double height) {
        withEntity(
                "GUI.add_liquid_gauge",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutRecordFits(
                            "GUI.add_liquid_gauge", builder.liquidGauges.size(), "liquid gauges")) {
                        return;
                    }
                    if (!layoutTextFits(
                            "GUI.add_liquid_gauge",
                            savedNumber,
                            "saved number name",
                            GrugControlWire.MAX_NAME)) {
                        return;
                    }
                    if (!layoutTextFits(
                            "GUI.add_liquid_gauge",
                            savedLiquid,
                            "saved liquid name",
                            GrugControlWire.MAX_NAME)) {
                        return;
                    }
                    builder.liquidGauges.add(
                            new GrugGuiBuilder.LiquidGaugeDef(
                                    savedNumber, savedLiquid, (int) x, (int) y, (int) height));
                });
    }

    public static void GUI_add_image(
            long guiId, double x, double y, double u, double v, double width, double height) {
        withEntity(
                "GUI.add_image",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutRecordFits("GUI.add_image", builder.images.size(), "images")) {
                        return;
                    }
                    builder.images.add(
                            new GrugGuiBuilder.ImageDef(
                                    (int) x, (int) y, (int) u, (int) v, (int) width, (int) height));
                });
    }

    public static void GUI_add_slot(long guiId, double slot, double x, double y) {
        withEntity(
                "GUI.add_slot",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!layoutSlotFits("GUI.add_slot", builder.slots.size(), "slots")) {
                        return;
                    }
                    builder.slots.add(new GrugGuiBuilder.SlotDef((int) slot, (int) x, (int) y));
                });
    }

    public static void GUI_add_text(long guiId, String text, double x, double y, long colorId) {
        withEntity(
                "GUI.add_text",
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                "GUI.add_text",
                                "color",
                                colorId,
                                color -> {
                                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                                    if (!layoutRecordFits(
                                            "GUI.add_text", builder.texts.size(), "texts")) {
                                        return;
                                    }
                                    if (!layoutTextFits("GUI.add_text", text)) {
                                        return;
                                    }
                                    builder.texts.add(
                                            new GrugGuiBuilder.TextDef(
                                                    text,
                                                    (int) x,
                                                    (int) y,
                                                    ((Color) color).getRGB()));
                                }));
    }

    public static void GUI_add_button(
            long guiId, String name, String label, double x, double y, double w, double h) {
        addButton("GUI.add_button", guiId, name, label, x, y, w, h, false, false, false);
    }

    public static void GUI_add_top_button(
            long guiId, String name, String label, double x, double y, double w, double h) {
        addButton("GUI.add_top_button", guiId, name, label, x, y, w, h, true, false, false);
    }

    public static void GUI_add_cycle_button(
            long guiId, String name, String label, double x, double y, double w, double h) {
        addButton("GUI.add_cycle_button", guiId, name, label, x, y, w, h, false, true, false);
    }

    public static void GUI_add_item_view(
            long guiId, String list, double x, double y, double columns) {
        String method = "GUI.add_item_view";
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (widgets.views.size() >= GrugItemView.MAX_VIEWS
                            || !layoutTextFits(method, list)
                            || !wholeInRange(method, "x", x, -4096, 4096)
                            || !wholeInRange(method, "y", y, -4096, 4096)
                            || !wholeInRange(method, "column count", columns, 1, 9)) {
                        if (widgets.views.size() >= GrugItemView.MAX_VIEWS) {
                            Grug.hostFunctionErrorHappened(
                                    Grug.statePtr, method + ": A GUI holds at most 8 item views.");
                        }
                        return;
                    }
                    widgets.views.add(
                            new GrugItemView(
                                    GrugStore.forMod(GrugScriptDispatch.runningMod()),
                                    list,
                                    (int) x,
                                    (int) y,
                                    (int) columns));
                });
    }

    public static void GUI_set_item_view_button(long guiId, String name) {
        String method = "GUI.set_item_view_button";
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    if (layoutTextFits(method, name)) {
                        ((GrugGuiBuilder) gui).widgets.viewButton = name;
                    }
                });
    }

    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_item_view_count(
            long contextId, double view, double cell) {
        String method = "TestTickContext.gui_item_view_count";
        if (!requireTickContext(method, contextId)) return 0.0;
        GrugItemView.Row row = itemViewRow(method, view, cell);
        return row == null ? 0.0 : row.count;
    }

    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static long TestTickContext_gui_item_view_item(
            long contextId, double view, double cell) {
        String method = "TestTickContext.gui_item_view_item";
        if (!requireTickContext(method, contextId)) return 0;
        GrugItemView.Row row = itemViewRow(method, view, cell);
        Object item = row == null ? null : GrugCore.getAdapter().itemByName(row.itemName);
        if (item == null) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        return GrugEntities.addEntity(
                GrugEntityType.Option,
                new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
    }

    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    private static GrugItemView.Row itemViewRow(String method, double view, double cell) {
        List<GrugItemView> views = GrugCore.getAdapter().openItemViews();
        if (view < 0 || view >= views.size() || view != Math.floor(view)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": The open screen has no item view " + view + ".");
            return null;
        }
        return views.get((int) view).rowAt((int) cell);
    }

    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_gui_terminal_rows(long contextId) {
        if (!requireTickContext("TestTickContext.gui_terminal_rows", contextId)) return 0.0;
        return GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.TERMINAL_ROWS);
    }

    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static double TestTickContext_screen_height(long contextId) {
        if (!requireTickContext("TestTickContext.screen_height", contextId)) return 0.0;
        double height = GrugScreenCalls.read(GrugCore.getAdapter(), GrugScreenCalls.SCREEN_HEIGHT);
        if (height == 0.0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.screen_height: There is no screen this loader can measure.");
        }
        return height;
    }

    public static void GUI_add_press_area(
            long guiId, String name, double x, double y, double w, double h) {
        addButton("GUI.add_press_area", guiId, name, "", x, y, w, h, false, true, true);
    }

    private static void addButton(
            String method,
            long guiId,
            String name,
            String label,
            double x,
            double y,
            double width,
            double height,
            boolean top,
            boolean any,
            boolean area) {
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (!layoutRecordFits(method, widgets.buttons.size(), "buttons")
                            || !layoutTextFits(method, name)
                            || !layoutTextFits(method, label)) {
                        return;
                    }
                    if (Double.isNaN(x)
                            || Double.isInfinite(x)
                            || Double.isNaN(y)
                            || Double.isInfinite(y)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method + ": The position has to be finite in both directions.");
                        return;
                    }
                    if (!wholeInRange(method, "width", width, 1, 4096)
                            || !wholeInRange(method, "height", height, 1, 4096)) {
                        return;
                    }
                    widgets.buttons.add(
                            new GrugGuiWidgets.Button(
                                    name,
                                    label,
                                    (int) x,
                                    (int) y,
                                    (int) width,
                                    (int) height,
                                    top,
                                    any,
                                    area));
                });
    }

    private static boolean wholeInRange(
            String method, String what, double value, int least, int most) {
        if (value >= least && value <= most && value == Math.floor(value)) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The "
                        + what
                        + " has to be a whole number from "
                        + least
                        + " to "
                        + most
                        + ", and was "
                        + String_from_number(value)
                        + ".");
        return false;
    }

    public static void GUI_add_press_grid(
            long guiId, String name, double x, double y, double columns, double rows) {
        withEntity(
                "GUI.add_press_grid",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (widgets.pressGrids.size() >= GrugGuiWidgets.MAX_PRESS_GRIDS) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.add_press_grid: A GUI holds at most 4 press grids, so this one"
                                        + " is not added.");
                        return;
                    }
                    if (!layoutTextFits("GUI.add_press_grid", name)) {
                        return;
                    }
                    widgets.pressGrids.add(
                            new GrugGuiWidgets.PressGrid(
                                    name, (int) x, (int) y, (int) columns, (int) rows));
                });
    }

    public static void GUI_add_scrollbar(
            long guiId,
            String name,
            double x,
            double y,
            double height,
            double last,
            double value,
            double step) {
        String method = "GUI.add_scrollbar";
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (widgets.scrollbar != null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, method + ": A GUI holds one scrollbar.");
                        return;
                    }
                    if (!layoutTextFits(method, name)
                            || !wholeInRange(method, "x", x, -4096, 4096)
                            || !wholeInRange(method, "y", y, -4096, 4096)
                            || !wholeInRange(method, "height", height, 15, 4096)
                            || !wholeInRange(method, "last row", last, 0, 1000000)
                            || !wholeInRange(method, "value", value, 0, (int) last)
                            || !wholeInRange(method, "step", step, 1, 1000000)) {
                        return;
                    }
                    widgets.scrollbar =
                            new GrugGuiWidgets.Scrollbar(
                                    name,
                                    (int) x,
                                    (int) y,
                                    (int) height,
                                    (int) last,
                                    (int) value,
                                    (int) step);
                });
    }

    public static void GUI_add_ticker(long guiId, String name, double ticks) {
        withEntity(
                "GUI.add_ticker",
                "GUI",
                guiId,
                gui -> {
                    if (!(ticks >= 1) || ticks != Math.floor(ticks)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.add_ticker: the ticks have to be a whole number of at least"
                                        + " 1, and were "
                                        + String_from_number(ticks)
                                        + ".");
                        return;
                    }
                    if (!layoutTextFits("GUI.add_ticker", name)) {
                        return;
                    }
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    widgets.tickerName = name;
                    widgets.tickerTicks = (int) ticks;
                });
    }

    public static void GUI_set_shift_click_button(long guiId, String name) {
        withEntity(
                "GUI.set_shift_click_button",
                "GUI",
                guiId,
                gui -> {
                    if (layoutTextFits("GUI.set_shift_click_button", name)) {
                        ((GrugGuiBuilder) gui).widgets.shiftClickButton = name;
                    }
                });
    }

    public static void GUI_add_slot_filter(long guiId, double slot, long itemId, double max) {
        withEntity(
                "GUI.add_slot_filter",
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                "GUI.add_slot_filter",
                                "item",
                                itemId,
                                item -> {
                                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                                    if (hasSlot("GUI.add_slot_filter", builder, slot)) {
                                        builder.widgets.filters.add(
                                                new GrugGuiWidgets.Filter(
                                                        (int) slot,
                                                        GrugCore.getAdapter().canonicalItem(item),
                                                        (int) max));
                                    }
                                }));
    }

    public static void GUI_set_slot_limit(long guiId, double slot, double limit) {
        withEntity(
                "GUI.set_slot_limit",
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!hasSlot("GUI.set_slot_limit", builder, slot)) {
                        return;
                    }
                    if (!(limit >= 1)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.set_slot_limit: The limit has to be at least 1, and was "
                                        + String_from_number(limit)
                                        + ".");
                        return;
                    }
                    builder.widgets.limits.add(new int[] {(int) slot, (int) limit});
                });
    }

    private static boolean hasSlot(String method, GrugGuiBuilder builder, double slot) {
        for (GrugGuiBuilder.BoundSlotDef def : builder.boundSlots) {
            if (def.kind == GrugGuiBuilder.BoundSlotDef.ITEM && def.index == (int) slot) {
                return true;
            }
        }
        for (GrugGuiBuilder.SlotDef def : builder.slots) {
            if (def.slot() == (int) slot) {
                return true;
            }
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method + ": add_slot has added no slot " + String_from_number(slot) + ".");
        return false;
    }

    public static void GUI_set_terminal_size(
            long guiId, double width, double base, double reserved, double maxRows) {
        withEntity(
                "GUI.set_terminal_size",
                "GUI",
                guiId,
                gui -> {
                    String method = "GUI.set_terminal_size";
                    if (!wholeInRange(method, "width", width, 1, 4096)
                            || !wholeInRange(method, "base height", base, 0, 4096)
                            || !wholeInRange(method, "reserved space", reserved, 0, 4096)
                            || !wholeInRange(method, "row cap", maxRows, 3, 64)) {
                        return;
                    }
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    builder.width = (int) width;
                    builder.widgets.fit = true;
                    builder.widgets.fitBase = (int) base;
                    builder.widgets.fitReserved = (int) reserved;
                    builder.widgets.fitMaxRows = (int) maxRows;
                });
    }

    public static boolean Player_is_shift_down(long playerId) {
        return GrugShiftKey.down();
    }

    public static void TestTickContext_set_shift_down(long ctxId, boolean shift) {
        if (!requireTickContext("TestTickContext.set_shift_down", ctxId)) return;
        GrugShiftKey.heldByTest = shift;
    }

    public static void GUI_add_item(
            long guiId, long itemId, double damage, double x, double y, String tooltip) {
        withEntity(
                "GUI.add_item",
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                "GUI.add_item",
                                "item",
                                itemId,
                                item -> {
                                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                                    if (!layoutRecordFits(
                                            "GUI.add_item",
                                            builder.widgets.icons.size(),
                                            "items")) {
                                        return;
                                    }
                                    String name = GrugCore.getAdapter().itemName(item);
                                    builder.widgets.icons.add(
                                            new GrugGuiWidgets.Icon(
                                                    item,
                                                    name == null ? "" : name,
                                                    (int) x,
                                                    (int) y,
                                                    tooltip));
                                }));
    }

    public static void GUI_set_size(long guiId, double width, double height) {
        withEntity(
                "GUI.set_size",
                "GUI",
                guiId,
                gui -> {
                    if (!panelEdge("width", width) || !panelEdge("height", height)) {
                        return;
                    }
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    builder.width = (int) width;
                    builder.height = (int) height;
                    builder.widgets.fit = false;
                });
    }

    private static boolean panelEdge(String edge, double value) {
        if (value >= 1 && value <= 4096 && value == Math.floor(value)) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "GUI.set_size: The "
                        + edge
                        + " has to be a whole number from 1 to 4096, and was "
                        + String_from_number(value)
                        + ".");
        return false;
    }

    public static void GUI_add_rect(
            long guiId, double x, double y, double width, double height, long colorId) {
        withEntity(
                "GUI.add_rect",
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                "GUI.add_rect",
                                "color",
                                colorId,
                                color -> {
                                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                                    if (!layoutRecordFits(
                                            "GUI.add_rect", builder.rects.size(), "rectangles")) {
                                        return;
                                    }
                                    builder.rects.add(
                                            new GrugGuiBuilder.RectDef(
                                                    (int) x,
                                                    (int) y,
                                                    (int) width,
                                                    (int) height,
                                                    ((Color) color).getRGB()));
                                }));
    }

    public static void GUI_add_overlay_rect(
            long guiId, double x, double y, double width, double height, long colorId) {
        String method = "GUI.add_overlay_rect";
        withEntity(
                method,
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                method,
                                "color",
                                colorId,
                                color -> {
                                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                                    if (!layoutRecordFits(
                                            method,
                                            widgets.overlayRects.size(),
                                            "overlay rectangles")) {
                                        return;
                                    }
                                    widgets.overlayRects.add(
                                            new GrugGuiBuilder.RectDef(
                                                    (int) x,
                                                    (int) y,
                                                    (int) width,
                                                    (int) height,
                                                    ((Color) color).getRGB()));
                                }));
    }

    public static void GUI_add_texture(
            long guiId,
            String path,
            double x,
            double y,
            double u,
            double v,
            double width,
            double height) {
        String method = "GUI.add_texture";
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (!layoutRecordFits(method, widgets.sheets.size(), "textures")
                            || !layoutTextFits(method, path)) {
                        return;
                    }
                    widgets.sheets.add(
                            new GrugGuiWidgets.Sheet(
                                    path,
                                    (int) x,
                                    (int) y,
                                    (int) u,
                                    (int) v,
                                    (int) width,
                                    (int) height));
                });
    }

    public static void GUI_add_text_field(
            long guiId, String name, String text, double x, double y, double w, double h) {
        addField("GUI.add_text_field", guiId, name, text, x, y, w, h, false);
    }

    public static void GUI_add_search_field(
            long guiId, String name, String text, double x, double y, double w, double h) {
        addField("GUI.add_search_field", guiId, name, text, x, y, w, h, true);
    }

    private static void addField(
            String method,
            long guiId,
            String name,
            String text,
            double x,
            double y,
            double width,
            double height,
            boolean search) {
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiWidgets widgets = ((GrugGuiBuilder) gui).widgets;
                    if (widgets.textField != null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, method + ": A GUI holds one text field.");
                        return;
                    }
                    if (!layoutTextFits(method, name)
                            || !layoutTextFits(method, text)
                            || !wholeInRange(method, "x", x, -4096, 4096)
                            || !wholeInRange(method, "y", y, -4096, 4096)
                            || !wholeInRange(method, "width", width, 1, 4096)
                            || !wholeInRange(method, "height", height, 1, 4096)) {
                        return;
                    }
                    widgets.textField =
                            new GrugTextField(
                                    name,
                                    text,
                                    (int) x,
                                    (int) y,
                                    (int) width,
                                    (int) height,
                                    search);
                });
    }

    public static void GUI_add_aligned_text(
            long guiId, String text, double x, double y, long colorId, double align, double scale) {
        if (Double.isNaN(align) || Double.isInfinite(align)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "GUI.add_aligned_text: The alignment has to be finite.");
            return;
        }
        if (!(scale > 0) || Double.isInfinite(scale)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "GUI.add_aligned_text: The scale has to be a finite number above 0, and was "
                            + String_from_number(scale)
                            + ".");
            return;
        }
        addLabel("GUI.add_aligned_text", guiId, text, x, y, colorId, align, scale, 0);
    }

    public static void GUI_add_trimmed_text(
            long guiId, String text, double x, double y, long colorId, double width) {
        addLabel("GUI.add_trimmed_text", guiId, text, x, y, colorId, 0, 1, (int) width);
    }

    private static void addLabel(
            String method,
            long guiId,
            String text,
            double x,
            double y,
            long colorId,
            double align,
            double scale,
            int maxWidth) {
        withEntity(
                method,
                "GUI",
                guiId,
                gui ->
                        withEntity(
                                method,
                                "color",
                                colorId,
                                color -> {
                                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                                    if (!layoutRecordFits(
                                                    method, builder.labels.size(), "aligned texts")
                                            || !layoutTextFits(method, text)) {
                                        return;
                                    }
                                    builder.labels.add(
                                            new GrugGuiBuilder.LabelDef(
                                                    text,
                                                    (int) x,
                                                    (int) y,
                                                    ((Color) color).getRGB(),
                                                    (float) align,
                                                    (float) scale,
                                                    maxWidth));
                                }));
    }

    public static void GUI_open(long guiId, long playerId, long blockEntityId) {
        withEntities(
                "GUI.open",
                "GUI",
                guiId,
                "player",
                playerId,
                (gui, player) -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    Object be = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
                    if (builder.hasItemSlots()) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.open: add_item_slot keeps its slot in an item stack, so only"
                                        + " open_item shows it.");
                        return;
                    }

                    // A script can pass any block entity, including ones without an inventory
                    int inventorySize = (int) GrugCore.getAdapter().getInventorySize(be);
                    OptionalInt badSlot = builder.firstSlotOutsideInventory(inventorySize);
                    if (badSlot.isPresent()) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.open: The GUI uses slot "
                                        + badSlot.getAsInt()
                                        + ", but the block entity only has "
                                        + inventorySize
                                        + " inventory slots.");
                        return;
                    }

                    if (!builder.widgets.views.isEmpty() && !builder.widgets.fit) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "GUI.open: An item view needs a GUI sized with set_terminal_size.");
                        return;
                    }

                    // A fitted panel's height is the client's window's, so the client resolves it.
                    if (!builder.widgets.fit) {
                        builder.resolveBottomEdge();
                    }
                    // A click's prediction leaves the screen to the server's run of the click.
                    if (!GrugBlockUse.inClientPrediction()) {
                        GrugCore.getAdapter().openGui(player, be, builder);
                    }
                });
    }

    public static long ItemEntity_entity(long itemEntityId) {
        return itemEntityId;
    }

    public static double ItemEntity_damage(long itemEntityId) {
        return withEntity(
                "ItemEntity.damage",
                "item entity",
                itemEntityId,
                itemEntity -> GrugCore.getAdapter().getItemEntityDamage(itemEntity),
                0.0);
    }

    public static double ItemEntity_count(long itemEntityId) {
        return withEntity(
                "ItemEntity.count",
                "item entity",
                itemEntityId,
                itemEntity -> GrugCore.getAdapter().getItemEntityCount(itemEntity),
                0.0);
    }

    public static double ItemEntity_pickup_delay(long itemEntityId) {
        return withEntity(
                "ItemEntity.pickup_delay",
                "item entity",
                itemEntityId,
                itemEntity -> GrugCore.getAdapter().getItemEntityPickupDelay(itemEntity),
                0.0);
    }

    public static void ItemEntity_set_pickup_delay(long itemEntityId, double ticks) {
        withEntity(
                "ItemEntity.set_pickup_delay",
                "item entity",
                itemEntityId,
                itemEntity ->
                        GrugCore.getAdapter().setItemEntityPickupDelay(itemEntity, (int) ticks));
    }

    public static long Level_get_block_entity(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.get_block_entity",
                "level",
                levelId,
                level -> {
                    // A position a test has made unloaded answers none, as a chunk that is not
                    // loaded does, while its block and saved data stay as they are (#2166).
                    if (GrugUnloadedBlockEntities.isUnloaded(level, x, y, z)) {
                        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
                    }
                    Object be = GrugCore.getAdapter().getBlockEntity(level, x, y, z);
                    // TODO: Should this not call Grug.hostFunctionErrorHappened when be is null?
                    if (be != null) {
                        return GrugEntities.addEntity(
                                GrugEntityType.Option,
                                new GrugOption(
                                        GrugEntities.addEntity(GrugEntityType.BlockEntity, be)));
                    }
                    return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
                },
                0L);
    }

    public static void Level_place_block(
            long levelId, double x, double y, double z, String blockName) {
        worldChanged();
        withEntity(
                "Level.place_block",
                "level",
                levelId,
                level -> GrugCore.getAdapter().placeBlock(level, x, y, z, blockName));
    }

    public static void Level_explode(long levelId, double x, double y, double z, double power) {
        String[] names = {"x", "y", "z", "power"};
        double[] values = {x, y, z, power};
        for (int i = 0; i < values.length; i++) {
            if (!Double.isFinite(values[i])) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        "explode: " + names[i] + " must be finite, got " + values[i]);
                return;
            }
        }
        // The games take a float, and a finite double beyond its range would become an infinite
        // explosion in the cast.
        if (power < 0 || power > Float.MAX_VALUE) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "explode: power must be from 0 to " + Float.MAX_VALUE + ", got " + power);
            return;
        }
        worldChanged();
        withEntity(
                "Level.explode",
                "level",
                levelId,
                level -> GrugCore.getAdapter().explode(level, x, y, z, power));
    }

    public static boolean Level_has_neighbor_signal(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.has_neighbor_signal",
                "level",
                levelId,
                level -> GrugCore.getAdapter().hasNeighborSignal(level, x, y, z),
                false);
    }

    public static double Level_get_time(long levelId) {
        return withEntity(
                "Level.get_time",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().getWorldTime(level),
                0.0);
    }

    /**
     * The largest tick count a double holds exactly, so every accepted time is the one asked for.
     */
    private static final double MAX_WORLD_TIME = 9007199254740991.0;

    public static void Level_set_time(long levelId, double ticks) {
        if (!(ticks >= 0) || ticks > MAX_WORLD_TIME || ticks != Math.floor(ticks)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "set_time: The time has to be a whole number of ticks from 0 to "
                            + (long) MAX_WORLD_TIME
                            + ", and was "
                            + ticks
                            + ".");
            return;
        }
        worldChanged();
        withEntity(
                "Level.set_time",
                "level",
                levelId,
                level -> GrugCore.getAdapter().setWorldTime(level, (long) ticks));
    }

    public static double Level_random_int(long levelId, double bound) {
        if (bound < 1 || bound > Integer.MAX_VALUE || bound != Math.floor(bound)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "random_int: The bound has to be a whole number from 1 to "
                            + Integer.MAX_VALUE
                            + ", and was "
                            + bound
                            + ".");
            return 0;
        }
        return withEntity(
                "Level.random_int",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().nextRandomInt(level, (int) bound),
                0.0);
    }

    public static double Level_random_float(long levelId) {
        return withEntity(
                "Level.random_float",
                "level",
                levelId,
                level -> GrugCore.getAdapter().nextRandomFloat(level),
                0.0);
    }

    public static double Level_random_gaussian(long levelId) {
        return withEntity(
                "Level.random_gaussian",
                "level",
                levelId,
                level -> GrugCore.getAdapter().nextRandomGaussian(level),
                0.0);
    }

    public static String Level_get_block(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.get_block",
                "level",
                levelId,
                level -> GrugCore.getAdapter().getBlock(level, x, y, z),
                "");
    }

    public static long Level_get_block_drop(long levelId, double x, double y, double z) {
        String problem = blockDropProblem(x, y, z);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return 0L;
        }
        return withEntity(
                "Level.get_block_drop",
                "level",
                levelId,
                level -> {
                    BlockDrop drop = GrugCore.getAdapter().getBlockDrop(level, x, y, z);
                    Object handle =
                            drop != null
                                    ? GrugEntities.addEntity(GrugEntityType.BlockDrop, drop)
                                    : null;
                    return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
                },
                0L);
    }

    /**
     * Why Level.get_block_drop refuses this position, or null when it can read the drop there.
     *
     * <p>A position that is not finite names no block: 1.20.6 floors NaN to 0, 0, 0 and reads an
     * unrelated block's drop, and the four older loaders floor it to the integer the cast names, so
     * the answer would be a drop of whatever that block is rather than an error. A mod that
     * computes a position from a division can reach one, and the wrong item it would route is
     * silent, so the call reports it. A position below or above the world is not this case: it
     * names no block anywhere and the loaders answer an empty Option there.
     */
    static String blockDropProblem(double x, double y, double z) {
        for (double position : new double[] {x, y, z}) {
            if (!Double.isFinite(position)) {
                return "Level.get_block_drop: The position has to be finite, and was ("
                        + x
                        + ", "
                        + y
                        + ", "
                        + z
                        + ").";
            }
        }
        return null;
    }

    public static long Level_get_liquid(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.get_liquid",
                "level",
                levelId,
                level -> stringOption(GrugCore.getAdapter().getLiquid(level, x, y, z)),
                0L);
    }

    /**
     * Whether the space holds the still form of the liquid it holds, so the caller can tell a
     * source from a flowing liquid that {@link #Level_get_liquid} names alike.
     *
     * <p>What a source is differs per version: the four loaders before 1.20.6 have a separate
     * flowing block, and 1.20.6 has one block per liquid and reads its fluid state's source flag.
     * The adapter answers each version's own question, and a loader that has not implemented it
     * answers false rather than guessing.
     */
    public static boolean Level_is_liquid_source(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.is_liquid_source",
                "level",
                levelId,
                level -> GrugCore.getAdapter().isLiquidSource(level, x, y, z),
                false);
    }

    public static boolean Level_is_air(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.is_air",
                "level",
                levelId,
                level -> GrugCore.getAdapter().isAir(level, x, y, z),
                false);
    }

    public static double Level_get_block_light(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.get_block_light",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().getBlockLight(level, x, y, z),
                0.0);
    }

    public static double Level_get_sky_light(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.get_sky_light",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().getSkyLight(level, x, y, z),
                0.0);
    }

    public static double Level_get_hostile_block_light_limit(long levelId) {
        return withEntity(
                "Level.get_hostile_block_light_limit",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().getHostileBlockLightLimit(level),
                0.0);
    }

    public static boolean Level_is_hostile_spawn_space(long levelId, double x, double y, double z) {
        return withEntity(
                "Level.is_hostile_spawn_space",
                "level",
                levelId,
                level -> GrugCore.getAdapter().isHostileSpawnSpace(level, x, y, z),
                false);
    }

    public static double Level_count_mobs(long levelId, String category) {
        if (rejectMobCategory("Level.count_mobs", category)) return 0.0;
        return withEntity(
                "Level.count_mobs",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().countMobs(level, category),
                0.0);
    }

    public static double Level_get_mob_cap(long levelId, String category) {
        if (rejectMobCategory("Level.get_mob_cap", category)) return 0.0;
        return withEntity(
                "Level.get_mob_cap",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().getMobCap(level, category),
                0.0);
    }

    public static boolean Level_has_mob_category(long levelId, String category) {
        return GrugCore.getAdapter().hasMobCategory(category);
    }

    /**
     * Moves the player to a position, the feet at x, y, z, so a test can stand inside or outside a
     * shape drawn around a point. The chunk there has to be loaded, or the call reports why.
     */
    public static void TestTickContext_set_player_position(
            long contextId, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.set_player_position", contextId)) return;
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_player_position: The position has to be finite, and was "
                            + x
                            + ", "
                            + y
                            + ", "
                            + z
                            + ".");
            return;
        }
        worldChanged();
        if (!GrugCore.getAdapter().setPlayerPositionForTest(x, y, z)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_player_position: The chunk at "
                            + x
                            + ", "
                            + z
                            + " is not loaded, so the player was not moved. Move in steps and wait"
                            + " for the world to settle between them.");
        }
    }

    public static void TestTickContext_set_player_rotation(
            long contextId, double yaw, double pitch) {
        if (!requireTickContext("TestTickContext.set_player_rotation", contextId)) return;
        if (!Double.isFinite(yaw) || !Double.isFinite(pitch)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_player_rotation: The angles have to be finite, and were "
                            + yaw
                            + ", "
                            + pitch
                            + ".");
            return;
        }
        worldChanged();
        GrugCore.getAdapter().setPlayerRotationForTest(yaw, pitch);
    }

    /**
     * Test only: moves the test player into the named dimension, the key {@code Level.dimension}
     * answers, so a test can prove what a mod keeps per dimension (#2158). True when the player is
     * in it afterwards, false when this version of the game has no such dimension, which is a
     * documented no-op rather than an err, as {@code TestTickContext.set_daylight_cycle}'s false is
     * read.
     */
    public static boolean TestTickContext_set_dimension(long contextId, String dimension) {
        if (!requireTickContext("TestTickContext.set_dimension", contextId)) return false;
        if (!dimensionNameOk(dimension)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_dimension: The dimension has to be the key"
                            + " Level.dimension answers, which is overworld, the_nether, the_end,"
                            + " dimension_<number>, or dimension_<namespace>~<path with + for />,"
                            + " and was \""
                            + dimension
                            + "\".");
            return false;
        }
        boolean moved = GrugCore.getAdapter().setDimensionForTest(dimension);
        if (moved) {
            worldChanged();
        }
        return moved;
    }

    /**
     * Whether {@code dimension} is a key {@link GrugLevelKey} can write, so a typo is an error
     * rather than a no-op a test reads as a loader that lacks the dimension.
     */
    private static boolean dimensionNameOk(String dimension) {
        return GrugLevelKey.parse(dimension) != null;
    }

    /**
     * Reports a category that is not one of the three, or that this version of the game does not
     * have, and answers whether it refused it.
     */
    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    private static boolean rejectMobCategory(String method, String category) {
        if (GrugMobCap.indexOf(category) < 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": The category has to be one of "
                            + String.join(", ", GrugMobCap.CATEGORIES)
                            + ", and was \""
                            + category
                            + "\".");
            return true;
        }
        if (!GrugCore.getAdapter().hasMobCategory(category)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": This version of the game has no \""
                            + category
                            + "\" mobs, which Level.has_mob_category tells beforehand.");
            return true;
        }
        return false;
    }

    public static void TestTickContext_spawn_mob(
            long contextId, long levelId, String id, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.spawn_mob", contextId)) return;
        withEntity(
                "TestTickContext.spawn_mob",
                "level",
                levelId,
                level -> spawnMobOrReport(level, id, x, y, z));
    }

    private static void spawnMobOrReport(Object level, String id, double x, double y, double z) {
        if (!GrugCore.getAdapter().spawnMob(level, id, x, y, z)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "TestTickContext.spawn_mob: \"" + id + "\" is not a mob id.");
            return;
        }
        // The mob is in the world the next capture reads, so a settle answer taken before the spawn
        // cannot outlive it (#2169).
        worldChanged();
    }

    public static void TestTickContext_spawn_world_mob(
            long contextId, long levelId, String id, double x, double y, double z) {
        if (!requireTickContext("TestTickContext.spawn_world_mob", contextId)) return;
        withEntity(
                "TestTickContext.spawn_world_mob",
                "level",
                levelId,
                level -> spawnWorldMobOrReport(level, id, x, y, z));
    }

    private static void spawnWorldMobOrReport(
            Object level, String id, double x, double y, double z) {
        if (!GrugCore.getAdapter().spawnWorldMob(level, id, x, y, z)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.spawn_world_mob: \"" + id + "\" is not a mob id.");
            return;
        }
        // The mob is in the world the next capture reads, so a settle answer taken before the spawn
        // cannot outlive it (#2169).
        worldChanged();
    }

    public static void TestTickContext_remove_entities(long contextId, long levelId, String kind) {
        if (!requireTickContext("TestTickContext.remove_entities", contextId)) return;
        if (!"item".equals(kind) && rejectMobCategory("TestTickContext.remove_entities", kind)) {
            return;
        }
        withEntity(
                "TestTickContext.remove_entities",
                "level",
                levelId,
                level -> {
                    GrugCore.getAdapter().removeEntities(level, kind);
                    // The removed entities are gone from the world the next capture reads, so a
                    // settle answer taken before the removal cannot outlive it (#2169).
                    worldChanged();
                });
    }

    public static double Level_count_item_entities(
            long levelId, double x, double y, double z, double radius) {
        return withEntity(
                "Level.count_item_entities",
                "level",
                levelId,
                level -> GrugCore.getAdapter().countItemEntities(level, x, y, z, radius),
                0.0);
    }

    public static double Level_count_item_entities_of(
            long levelId, double x, double y, double z, double radius, long itemId) {
        return withEntities(
                "Level.count_item_entities_of",
                "level",
                levelId,
                "item",
                itemId,
                (level, item) ->
                        GrugCore.getAdapter().countItemEntitiesOf(level, x, y, z, radius, item),
                0.0);
    }

    public static long Level_find_item_entity(
            long levelId, double x, double y, double z, double radius) {
        return withEntity(
                "Level.find_item_entity",
                "level",
                levelId,
                level -> {
                    Object entity = GrugCore.getAdapter().findItemEntity(level, x, y, z, radius);
                    if (entity != null) {
                        return GrugEntities.addEntity(
                                GrugEntityType.Option,
                                new GrugOption(
                                        GrugEntities.addEntity(GrugEntityType.ItemEntity, entity)));
                    }
                    return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
                },
                0L);
    }

    public static boolean Option_has(long optionId) {
        return withEntity(
                "Option.has", "option", optionId, option -> ((GrugOption) option).has(), false);
    }

    // The generated GenericHostFunctions bridge resolves Option's $Value generic down to one of the
    // four base types before calling in, so set() needs an overload per base type to keep the JNI
    // calls from autoboxing. grug's type inference fixes $Value at the Option's declaration, so
    // only
    // the overload matching the declared type is ever selected; the others are dead but required
    // for
    // the bridge to compile.
    public static void Option_set(long optionId, double value) {
        setOptionValue(optionId, value);
    }

    @GrugGenerated("Option.set(bool): $Value is fixed at the Option's declaration")
    public static void Option_set(long optionId, boolean value) {
        setOptionValue(optionId, value);
    }

    @GrugGenerated("Option.set(string): $Value is fixed at the Option's declaration")
    public static void Option_set(long optionId, String value) {
        setOptionValue(optionId, value);
    }

    public static void Option_set(long optionId, long value) {
        setOptionValue(optionId, value);
    }

    // Mutate the existing Option in place rather than replacing the object under its id: the
    // replacement would be created during the current call and rooted only by that call's entity
    // list, so a member Option could be collected once the call returned. Mutating in place keeps
    // the object the member already points at.
    private static void setOptionValue(long optionId, Object value) {
        GrugObject existing = GrugEntities.entityData.get(optionId);
        if (existing == null) {
            GrugEntities.addEntityWithId(optionId, GrugEntityType.Option, new GrugOption(value));
            return;
        }
        ((GrugOption) existing.object).set(value);
    }

    public static Object Option_unwrap(long optionId) {
        return withEntity(
                "Option.unwrap",
                "option",
                optionId,
                option -> {
                    GrugOption opt = (GrugOption) option;
                    if (!opt.has()) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, "Tried to unwrap an empty Option!");
                        return null;
                    }
                    return opt.value();
                },
                null);
    }

    public static long Option_new() {
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
    }

    /**
     * A random stream seeded from the clock and a counter every new stream moves, exactly as the
     * reference mods' {@code new Random()} does, so two streams made in one tick still differ.
     */
    public static long Random_new() {
        return GrugEntities.addEntity(GrugEntityType.Random, new GrugRandom(new Random()));
    }

    /**
     * A random stream that repeats Java's own sequence for {@code seed}, so a test can pin the
     * values a mod draws.
     *
     * <p>A seed that is not a whole number a Java {@code long} holds is reported and the call
     * answers a stream from no seed, which the report fails the call before a draw reaches the mod;
     * a fractional or an out-of-range seed is not rounded or truncated into one Java would accept,
     * because the sequence of the rounded seed is a different one and no caller could tell.
     */
    public static long Random_new_seeded(double seed) {
        if (seed != Math.floor(seed)
                || seed < -9223372036854775808.0
                || seed >= 9223372036854775808.0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Random.new_seeded: The seed has to be a whole number from "
                            + Long.MIN_VALUE
                            + " to "
                            + Long.MAX_VALUE
                            + ", and was "
                            + seed
                            + ".");
            return Random_new();
        }
        return GrugEntities.addEntity(
                GrugEntityType.Random, new GrugRandom(new Random((long) seed)));
    }

    public static double Random_next_double(long randomId) {
        return withEntity(
                "Random.next_double",
                "random",
                randomId,
                random -> ((GrugRandom) random).nextDouble(),
                0.0);
    }

    public static double Random_next_float(long randomId) {
        return withEntity(
                "Random.next_float",
                "random",
                randomId,
                random -> ((GrugRandom) random).nextFloat(),
                0.0);
    }

    public static double Random_next_int32(long randomId) {
        return withEntity(
                "Random.next_int32",
                "random",
                randomId,
                random -> (double) ((GrugRandom) random).nextInt32(),
                0.0);
    }

    public static double Random_next_int(long randomId, double bound) {
        if (bound < 1 || bound > Integer.MAX_VALUE || bound != Math.floor(bound)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Random.next_int: The bound has to be a whole number from 1 to "
                            + Integer.MAX_VALUE
                            + ", and was "
                            + bound
                            + ".");
            return 0;
        }
        return withEntity(
                "Random.next_int",
                "random",
                randomId,
                random -> (double) ((GrugRandom) random).nextInt((int) bound),
                0.0);
    }

    public static long Screenshot_tolerance(long screenshotId, double percent) {
        String problem = GrugTestState.checkTolerance(percent);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.tolerance: " + problem);
            return 0;
        }
        // GrugScreenshot is immutable, so setting a tolerance replaces the object stored under the
        // entity id rather than mutating it in place, the same way Option.set works.
        GrugEntities.addEntityWithId(
                screenshotId, GrugEntityType.Screenshot, new GrugScreenshot(percent));
        return screenshotId;
    }

    public static void Screenshot_equals(
            long screenshotId, String referencePath, double x1, double y1, double x2, double y2) {
        // A capture reads a drawn frame, so the test wants one even if it reached this call without
        // TestTickContext.screenshot. See GrugFrameRequest.
        GrugFrameRequest.request();
        // The rectangle is checked here, before the adapter is asked, so a typo is reported as a
        // typo on every side (#1040).
        String bad = GrugScreenshots.rectangleProblem(x1, y1, x2, y2);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Screenshot.equals: " + bad);
            return;
        }
        withEntity(
                "Screenshot.equals",
                "screenshot",
                screenshotId,
                screenshot -> {
                    // captureScreenshot reads this client's frame, or forwards the read to the
                    // joined client on a dedicated server, so both sides compare the same way.
                    BufferedImage capture = GrugCore.getAdapter().captureScreenshot(x1, y1, x2, y2);
                    if (capture == null) {
                        // The adapter has already reported a capture it could not take, which its
                        // contract makes every null: a null with no report would let the assertion
                        // pass. See #1154.
                        return;
                    }
                    // grug resolves a resource to "<mod name>/<path relative to the mod>", so
                    // joining it onto the mods root gives the reference directory on disk. That
                    // directory holds PNGs named after the loaders that produced them, and the
                    // assertion passes if the capture matches any of them; see GrugScreenshots.
                    File referenceDirectory =
                            new File(GrugCore.getAdapter().getGrugModsDirectory(), referencePath);
                    GrugScreenshots.verify(
                            capture,
                            referenceDirectory,
                            referencePath,
                            ((GrugScreenshot) screenshot).tolerancePercent());
                });
    }

    /**
     * Reads the rectangle into this entity, so a later {@code Screenshot.differs_from} can compare
     * it with another capture of the same rectangle.
     *
     * <p>Whole percentages only on {@code differs_from}, for the same reason {@code tolerance} is:
     * the arithmetic is over a pixel count.
     */
    public static long Screenshot_capture(
            long screenshotId, double x1, double y1, double x2, double y2) {
        // A capture reads a drawn frame. See GrugFrameRequest.
        GrugFrameRequest.request();
        withEntity(
                "Screenshot.capture",
                "screenshot",
                screenshotId,
                screenshot -> {
                    BufferedImage capture = GrugCore.getAdapter().captureScreenshot(x1, y1, x2, y2);
                    // The adapter has already reported a capture it could not take, so the null
                    // is stored rather than thrown from here. Storing it is what lets
                    // differs_from name the missing capture, which tells a test author which of
                    // the two screenshots to look at, where an unchecked one would throw a
                    // NullPointerException from inside the comparison and leave them to guess.
                    GrugEntities.addEntityWithId(
                            screenshotId,
                            GrugEntityType.Screenshot,
                            ((GrugScreenshot) screenshot).withCapture(capture));
                });
        return screenshotId;
    }

    /**
     * How much of this capture differs from another, as a percentage, without failing the test, so
     * a test can wait for a frame drawn on another side to catch up and assert once with {@code
     * differs_from}.
     */
    public static double Screenshot_change_from(long screenshotId, long otherId) {
        String name = "Screenshot.change_from";
        Double changed =
                withEntity(
                        name,
                        "screenshot",
                        screenshotId,
                        screenshot ->
                                withEntity(
                                        name,
                                        "screenshot",
                                        otherId,
                                        other -> {
                                            GrugScreenshot shot = (GrugScreenshot) screenshot;
                                            GrugScreenshot otherShot = (GrugScreenshot) other;
                                            if (shot.captured() == null
                                                    || otherShot.captured() == null) {
                                                Grug.hostFunctionErrorHappened(
                                                        Grug.statePtr,
                                                        name
                                                                + ": both screenshots have to be"
                                                                + " captured first, with"
                                                                + " Screenshot.capture, before"
                                                                + " they can be compared.");
                                                return null;
                                            }
                                            try {
                                                return GrugScreenshots.changedPercent(
                                                        shot.captured(), otherShot.captured());
                                            } catch (IllegalArgumentException e) {
                                                Grug.hostFunctionErrorHappened(
                                                        Grug.statePtr,
                                                        name + ": " + e.getMessage());
                                                return null;
                                            }
                                        },
                                        null),
                        null);
        return changed == null ? 0 : changed;
    }

    /**
     * Whether this capture and another are the same rendering: the same size, and no pixel whose
     * red, green or blue channel differs. Alpha is ignored, as {@code equals} ignores it.
     *
     * <p>This is the exact comparison a golden gets, with none of the floor {@link
     * GrugScreenshots#changedPercent} allows, so a test can settle on the frame a golden will be
     * compared with rather than on one it may reject. See #2085.
     */
    public static boolean Screenshot_same_as(long screenshotId, long otherId) {
        String name = "Screenshot.same_as";
        Boolean same =
                withEntity(
                        name,
                        "screenshot",
                        screenshotId,
                        screenshot ->
                                withEntity(
                                        name,
                                        "screenshot",
                                        otherId,
                                        other -> {
                                            GrugScreenshot shot = (GrugScreenshot) screenshot;
                                            GrugScreenshot otherShot = (GrugScreenshot) other;
                                            if (shot.captured() == null
                                                    || otherShot.captured() == null) {
                                                Grug.hostFunctionErrorHappened(
                                                        Grug.statePtr,
                                                        name
                                                                + ": both screenshots have to be"
                                                                + " captured first, with"
                                                                + " Screenshot.capture, before"
                                                                + " they can be compared.");
                                                return null;
                                            }
                                            return GrugScreenshots.sameRendering(
                                                    shot.captured(), otherShot.captured());
                                        },
                                        null),
                        null);
        return same != null && same;
    }

    public static void Screenshot_differs_from(long screenshotId, long otherId, double percent) {
        String name = "Screenshot.differs_from";
        withEntity(
                name,
                "screenshot",
                screenshotId,
                screenshot ->
                        withEntity(
                                name,
                                "screenshot",
                                otherId,
                                other -> {
                                    GrugScreenshot shot = (GrugScreenshot) screenshot;
                                    GrugScreenshot otherShot = (GrugScreenshot) other;
                                    if (percent < 0
                                            || percent > 100
                                            || percent != Math.floor(percent)) {
                                        Grug.hostFunctionErrorHappened(
                                                Grug.statePtr,
                                                name
                                                        + ": percent must be a whole number"
                                                        + " between 0 and 100, but got "
                                                        + percent
                                                        + ".");
                                        return null;
                                    }
                                    if (shot.captured() == null || otherShot.captured() == null) {
                                        Grug.hostFunctionErrorHappened(
                                                Grug.statePtr,
                                                name
                                                        + ": both screenshots have to be captured"
                                                        + " first, with Screenshot.capture,"
                                                        + " before they can be compared.");
                                        return null;
                                    }

                                    double changed;
                                    try {
                                        changed =
                                                GrugScreenshots.changedPercent(
                                                        shot.captured(), otherShot.captured());
                                    } catch (IllegalArgumentException e) {
                                        Grug.hostFunctionErrorHappened(
                                                Grug.statePtr, name + ": " + e.getMessage());
                                        return null;
                                    }

                                    if (changed < percent) {
                                        // One decimal place, so a share just short of the
                                        // threshold does not read as having met it, and a whole
                                        // number does not read as if it were rounded down from
                                        // something higher.
                                        Grug.hostFunctionErrorHappened(
                                                Grug.statePtr,
                                                name
                                                        + ": the frame still shows what it showed"
                                                        + " before, since only "
                                                        + String.format(
                                                                Locale.ROOT, "%.1f", changed)
                                                        + "% of its pixels changed and at least "
                                                        + (int) percent
                                                        + "% was asked for.");
                                    }
                                    return null;
                                },
                                null));
    }

    /**
     * Where a host function reports an entity id that no longer resolves.
     *
     * <p>A report goes to the running grug state, which a unit test does not have, so a Java test
     * swaps this for a recorder to drive the guard, and restores it when it is done. Nothing but a
     * test assigns it.
     */
    static Consumer<String> staleIdReport = HostFunctions::reportStaleId;

    @GrugGenerated("a report goes to the live grug state, which a unit test does not have")
    private static void reportStaleId(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    /**
     * Runs {@code use} with the object {@code id} names, or reports the id and answers {@code
     * missing} without touching anything.
     *
     * <p>A host entity is held weakly, so an id resolves only while something roots the object
     * behind it: a test's root list for the whole test (see {@link GrugEntities#createTestEntity}),
     * a block entity's list for the one call that swapped it in, or a script's member list. An id
     * whose object was collected in the meantime dereferenced to null and threw inside the JNI
     * call, which printed and cleared the exception and took the game's main thread down without
     * naming the test. Every host function that resolves an id goes through here, so a stale one is
     * a report naming the method and the id, and the call answers what its signature needs instead
     * of dereferencing nothing. See #895.
     */
    static <T> T withEntity(
            String method, String kind, long id, Function<Object, T> use, T missing) {
        GrugObject object = GrugEntities.entityData.get(id);
        if (object == null) {
            staleIdReport.accept(
                    method
                            + ": the "
                            + kind
                            + " id "
                            + id
                            + " no longer resolves, because the object behind it was collected"
                            + " while the script still held it.");
            return missing;
        }
        return use.apply(object.object);
    }

    /** Runs {@code use} with the object {@code id} names, or reports it and runs nothing. */
    static void withEntity(String method, String kind, long id, Consumer<Object> use) {
        withEntity(
                method,
                kind,
                id,
                object -> {
                    use.accept(object);
                    return null;
                },
                null);
    }

    /**
     * Runs {@code use} with the objects the two ids name, or reports the first that no longer
     * resolves and runs nothing.
     */
    static <T> T withEntities(
            String method,
            String firstKind,
            long firstId,
            String secondKind,
            long secondId,
            BiFunction<Object, Object, T> use,
            T missing) {
        return withEntity(
                method,
                firstKind,
                firstId,
                first ->
                        withEntity(
                                method,
                                secondKind,
                                secondId,
                                second -> use.apply(first, second),
                                missing),
                missing);
    }

    /** Runs {@code use} with the objects the two ids name, or reports one and runs nothing. */
    static void withEntities(
            String method,
            String firstKind,
            long firstId,
            String secondKind,
            long secondId,
            BiConsumer<Object, Object> use) {
        withEntities(
                method,
                firstKind,
                firstId,
                secondKind,
                secondId,
                (first, second) -> {
                    use.accept(first, second);
                    return null;
                },
                null);
    }

    public static long Vec3_new(double x, double y, double z) {
        double[] values = {x, y, z};
        String[] names = {"x", "y", "z"};
        for (int i = 0; i < values.length; i++) {
            if (!Double.isFinite(values[i])) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        "Vec3.new: " + names[i] + " must be finite, got " + values[i]);
                return GrugEntities.addEntity(GrugEntityType.Vec3, new Vec3(0, 0, 0));
            }
        }
        return GrugEntities.addEntity(GrugEntityType.Vec3, new Vec3(x, y, z));
    }

    public static double Vec3_x(long vec3Id) {
        return withEntity("Vec3.x", "vec3", vec3Id, vec3 -> ((Vec3) vec3).x(), 0.0);
    }

    public static double Vec3_y(long vec3Id) {
        return withEntity("Vec3.y", "vec3", vec3Id, vec3 -> ((Vec3) vec3).y(), 0.0);
    }

    public static double Vec3_z(long vec3Id) {
        return withEntity("Vec3.z", "vec3", vec3Id, vec3 -> ((Vec3) vec3).z(), 0.0);
    }

    public static long Vec3_zero() {
        return GrugEntities.addEntity(GrugEntityType.Vec3, new Vec3(0, 0, 0));
    }

    // Host functions

    /**
     * Makes a liquid name a liquid, for a liquid the mod cannot register a block for: BuildCraft's
     * fuel is an item, and its liquid has no block, so nothing else could name it. A name is a
     * resource id, such as {@code buildcraft:fuel}, and declaring one twice is not an error.
     */
    public static void declare_liquid(String name) {
        if (!GrugRecipeTree.isResourceId(name)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "declare_liquid: "
                            + name
                            + " is not a resource id. A liquid name is a namespace, a colon and a"
                            + " path, such as buildcraft:fuel.");
            return;
        }
        GrugLiquids.declare(name);
    }

    public static void drop_inventory(long levelId, double x, double y, double z) {
        worldChanged();
        withEntity(
                "drop_inventory",
                "level",
                levelId,
                level ->
                        net.grug.minecraft.core.GrugInventoryCalls.dropInventory(
                                GrugCore.getAdapter(), level, x, y, z));
    }

    public static boolean equals(Object a, Object b) {
        return valuesEqual(a, b);
    }

    @GrugGenerated("equality: the entity-id branch cannot be produced from grug without crashing")
    private static boolean valuesEqual(Object a, Object b) {
        if (a instanceof Long && b instanceof Long) {
            Long idA = (Long) a;
            Long idB = (Long) b;
            GrugObject objA = GrugEntities.entityData.get(idA);
            GrugObject objB = GrugEntities.entityData.get(idB);
            if (objA != null && objB != null) {
                ModLoaderAdapter adapter = GrugCore.getAdapter();
                return java.util.Objects.equals(
                        adapter.canonicalItem(objA.object), adapter.canonicalItem(objB.object));
            }
        }
        return java.util.Objects.equals(a, b);
    }

    /**
     * Gives the player one of the item, the way the game gives an item to a player: into their
     * inventory, and dropped at their feet if it is full. This is what the overlay's click() calls,
     * so a click on its list hands the clicked item to the player.
     *
     * <p>The item reaches the player a test reads. In singleplayer and on a dedicated server's own
     * test that is this process's copy; on a client joined to a server that drives the run, the
     * overlay's click runs here but the player is the server's, so the give is named to the server
     * and applied to its copy (#1099, #882). See {@link GrugGiveCalls}.
     */
    public static void give_item(long itemId) {
        worldChanged();
        withEntity("give_item", "item", itemId, item -> HostFunctions.giveItem("give_item", item));
    }

    /**
     * Gives one of {@code item} to the player a test runs as.
     *
     * <p>Reading that player and giving through it needs a game, so it stays behind {@link
     * GrugGenerated}; what a unit test drives, and does, is the id guard in the caller and the
     * stale item it reports.
     */
    @GrugGenerated("gives through the adapter's player: a unit test has no game")
    private static void giveItem(String method, Object item) {
        Object player = playerToGiveTo(method);
        if (player != null) {
            GrugGiveCalls.give(GrugCore.getAdapter(), player, item, 1, method);
        }
    }

    /**
     * Gives the player a full stack of the item, the way the game gives a player an item: into
     * their inventory, and dropped at their feet if it is full. The stack holds the item's maximum
     * stack size, which is the amount the reference's stack binding gives, so a tool still comes as
     * one item and a block as 64.
     *
     * <p>It reaches the player through the same path as {@code give_item}, the joined client's
     * server included (#1099).
     */
    public static void give_item_stack(long itemId) {
        worldChanged();
        withEntity(
                "give_item_stack",
                "item",
                itemId,
                item -> HostFunctions.giveItemStack("give_item_stack", item));
    }

    /**
     * Gives a full stack of {@code item} to the player a test runs as. The count is the item's own
     * maximum stack, which the client sends with the give and the server applies as it is, so both
     * sides agree on the size of the stack the test asserts on.
     */
    @GrugGenerated("gives through the adapter's player: a unit test has no game")
    private static void giveItemStack(String method, Object item) {
        Object player = playerToGiveTo(method);
        if (player == null) return;
        int count = Math.max(1, GrugCore.getAdapter().getItemMaxStack(item));
        GrugGiveCalls.give(GrugCore.getAdapter(), player, item, count, method);
    }

    /**
     * The player to give an item to, or null after reporting that there is nobody yet.
     *
     * <p>Both giving functions name themselves in the report, since which one a test called is what
     * tells it which item did not arrive.
     */
    @GrugGenerated("asks the adapter for its test player: a unit test has no game")
    private static Object playerToGiveTo(String method) {
        Object player = GrugCore.getAdapter().testPlayer();
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": There is no player to give to yet.");
        }
        return player;
    }

    /**
     * Whether the player a test runs as is an operator, decided by the loader's own server code:
     * the operator list on a dedicated server, and the owner of a singleplayer world counts as one.
     * A client joined to a server that drives the run is reported as the test's error, because the
     * server holds the list (#1331). See {@link GrugOperatorCalls}.
     */
    public static boolean is_operator() {
        return GrugOperatorCalls.isOperator(GrugCore.getAdapter(), "is_operator");
    }

    /**
     * Makes the player a test runs as an operator, or removes that status, the way the game's own
     * operator and deop commands do. The status outlives the test, so a test puts back what it read
     * first (#1331). See {@link GrugOperatorCalls}.
     */
    public static void set_operator(boolean operator) {
        GrugOperatorCalls.setOperator(GrugCore.getAdapter(), operator, "set_operator");
    }

    public static long gui(String texturePath) {
        return GrugEntities.addEntity(GrugEntityType.GUI, new GrugGuiBuilder(texturePath));
    }

    /**
     * The handle whose calls read and write one mod's {@code files} directory, which no other entry
     * can reach and which no entry lets one mod name another mod's.
     *
     * <p>The resource is the compiler's rewrite of {@code r"files"} to {@code <mod>/files}, so the
     * host learns which mod is calling from the literal itself rather than from a mod name a script
     * could lie about. See {@link GrugModData}.
     */
    public static long File_open(String resource) {
        try {
            return GrugEntities.addEntity(
                    GrugEntityType.File, new GrugModFile(GrugModData.modOf(resource)));
        } catch (IllegalArgumentException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "File.open: " + e.getMessage());
            return GrugEntities.addEntity(GrugEntityType.File, new GrugModFile(null));
        }
    }

    public static long File_read_text(long fileId, String path) {
        return withEntity("File.read_text", "file", fileId, file -> readText(file, path), 0L);
    }

    private static long readText(Object fileObj, String path) {
        String text = null;
        try {
            text =
                    GrugModData.read(
                            GrugCore.getAdapter().getGrugModsDirectory(),
                            GrugCore.getAdapter().getGameDirectory(),
                            ((GrugModFile) fileObj).modName(),
                            path);
        } catch (IllegalArgumentException | IOException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "File.read_text: " + e.getMessage());
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(text));
    }

    public static void File_write_text(long fileId, String path, String text) {
        withEntity("File.write_text", "file", fileId, file -> writeText(file, path, text));
    }

    /**
     * The same write as {@link #File_write_text}, answering whether it landed rather than reporting
     * one the filesystem refused, for a mod that has values to keep either way.
     *
     * <p>The host's own refusals are still reported, because a path the host does not allow and a
     * write past the cap are rules a mod has to fix rather than conditions it carries on through;
     * only a write the filesystem itself failed answers false. See {@link GrugModData#write}.
     */
    public static boolean File_try_write_text(long fileId, String path, String text) {
        return withEntity(
                "File.try_write_text",
                "file",
                fileId,
                file -> tryWriteText(file, path, text),
                false);
    }

    private static void writeText(Object fileObj, String path, String text) {
        Exception failure = writeFailure(fileObj, path, text);
        if (failure != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "File.write_text: " + failure.getMessage());
        }
    }

    private static boolean tryWriteText(Object fileObj, String path, String text) {
        Exception failure = writeFailure(fileObj, path, text);
        if (failure == null) {
            return true;
        }
        if (failure instanceof IllegalArgumentException) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "File.try_write_text: " + failure.getMessage());
        }
        return false;
    }

    /**
     * Writes the text exactly as both write entries do, answering the failure it hit or null when
     * it landed: an {@link IllegalArgumentException} when the host's rules refused the write (the
     * path, a case clash, the cap) and an {@link IOException} when the filesystem failed one it
     * allowed.
     */
    private static Exception writeFailure(Object fileObj, String path, String text) {
        try {
            GrugModData.write(
                    GrugCore.getAdapter().getGrugModsDirectory(),
                    GrugCore.getAdapter().getGameDirectory(),
                    ((GrugModFile) fileObj).modName(),
                    path,
                    text);
            return null;
        } catch (IllegalArgumentException | IOException e) {
            return e;
        }
    }

    public static boolean File_exists(long fileId, String path) {
        return withEntity("File.exists", "file", fileId, file -> exists(file, path), false);
    }

    private static boolean exists(Object fileObj, String path) {
        try {
            return GrugModData.exists(
                    GrugCore.getAdapter().getGrugModsDirectory(),
                    GrugCore.getAdapter().getGameDirectory(),
                    ((GrugModFile) fileObj).modName(),
                    path);
        } catch (IllegalArgumentException | IOException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "File.exists: " + e.getMessage());
            return false;
        }
    }

    public static double File_entry_count(long fileId, String path) {
        return withEntity("File.entry_count", "file", fileId, file -> entryCount(file, path), 0.0);
    }

    private static double entryCount(Object fileObj, String path) {
        try {
            return GrugModData.entryCount(
                    GrugCore.getAdapter().getGrugModsDirectory(),
                    GrugCore.getAdapter().getGameDirectory(),
                    ((GrugModFile) fileObj).modName(),
                    path);
        } catch (IllegalArgumentException | IOException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "File.entry_count: " + e.getMessage());
            return 0.0;
        }
    }

    public static String File_entry_name(long fileId, String path, double index) {
        return withEntity(
                "File.entry_name", "file", fileId, file -> entryName(file, path, index), "");
    }

    private static String entryName(Object fileObj, String path, double index) {
        try {
            return GrugModData.entryName(
                    GrugCore.getAdapter().getGrugModsDirectory(),
                    GrugCore.getAdapter().getGameDirectory(),
                    ((GrugModFile) fileObj).modName(),
                    path,
                    index);
        } catch (IllegalArgumentException | IOException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "File.entry_name: " + e.getMessage());
            return "";
        }
    }

    /**
     * The world's own name, as the game stores it, or the address a client joined when the client
     * does not know the name. The loader decides which, and two sides of one world can answer
     * differently; see {@link ModLoaderAdapter#levelName}.
     */
    public static String Level_name(long levelId) {
        return withEntity(
                "Level.name",
                "level",
                levelId,
                level -> GrugCore.getAdapter().levelName(level),
                "");
    }

    /**
     * The dimension's key as one path segment ({@code overworld}, {@code the_nether}, {@code
     * the_end}, or {@code dimension_} followed by the game's own key), so a mod composes a
     * per-world path from it and two dimensions never share a path.
     */
    public static String Level_dimension(long levelId) {
        return withEntity(
                "Level.dimension",
                "level",
                levelId,
                level -> GrugCore.getAdapter().levelDimension(level),
                "");
    }

    /** One above the highest y a block can be placed at in this world. */
    public static double Level_get_build_height(long levelId) {
        return withEntity(
                "Level.get_build_height",
                "level",
                levelId,
                level -> (double) GrugCore.getAdapter().levelBuildHeight(level),
                0.0);
    }

    public static long find_item(long resourceLocationId) {
        return withEntity(
                "find_item",
                "resource location",
                resourceLocationId,
                resourceLocation ->
                        itemOption(GrugCore.getAdapter().getItemFromRegistry(resourceLocation)),
                0L);
    }

    public static long item(long resourceLocationId) {
        return withEntity(
                "item",
                "resource location",
                resourceLocationId,
                resourceLocation -> {
                    Object item = GrugCore.getAdapter().getItemFromRegistry(resourceLocation);
                    if (item == null) {
                        // A name no item answers has to be an err naming it, not an Item entity
                        // holding null that every later pass over it crashes on: set_item_in_slot
                        // built an ItemStack from it, and the loader's own report was a bare
                        // NullPointerException.
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "item: this loader registers no item as "
                                        + GrugCore.getAdapter()
                                                .resourceLocationName(resourceLocation)
                                        + ".");
                        return 0L;
                    }
                    return GrugEntities.addEntity(GrugEntityType.Item, item);
                },
                0L);
    }

    /**
     * The item at index, from 0 up to item_count minus 1, in the order the host lists its items.
     *
     * <p>An index outside that range is reported and answers nothing, since there is no item there
     * to hand back; the report fails the script call, so the zero never reaches the mod. The checks
     * themselves are in {@link #itemIndexProblem} and {@link #itemAtIndexProblem}, which a Java
     * test drives without a game; what is left here is the adapter's own item list.
     */
    @GrugGenerated("reads the adapter's item list: a unit test has no game")
    public static long item_at(double index) {
        String problem = itemIndexProblem(index);
        if (problem == null) {
            problem = itemAtIndexProblem((int) index, GrugCore.getAdapter().listedItemCount());
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
            return 0;
        }

        Object item = GrugCore.getAdapter().listedItemByIndex((int) index);
        if (item == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "item_at: The item at index " + (int) index + " could not be read.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Item, item);
    }

    /** Why item_at refuses this index, or null when it is a whole number from 0 up. */
    static String itemIndexProblem(double index) {
        if (index < 0 || index > Integer.MAX_VALUE || index != Math.floor(index)) {
            return "item_at: The index has to be a whole number from 0 to "
                    + Integer.MAX_VALUE
                    + ", and was "
                    + index
                    + ".";
        }
        return null;
    }

    /**
     * Why item_at cannot answer this index from a list of {@code count} items, or null when it can.
     *
     * <p>A count below zero is a loader that has no item list, which is reported as such rather
     * than as an empty list that draws nothing and says nothing.
     */
    static String itemAtIndexProblem(int index, int count) {
        if (count < 0) {
            return "item_at: This loader has no item list to enumerate.";
        }
        if (index >= count) {
            return "item_at: There is no item at index "
                    + index
                    + ", since item_count is "
                    + count
                    + ".";
        }
        return null;
    }

    /** The search text the cached answer of {@link #searchedItems} was made for. */
    private static String searchedText = null;

    /** The item count the cached {@link #searchedFields} was made for. */
    private static int searchedCount = -1;

    /**
     * The screen serial the cached {@link #searchedFields} was made on. The names and tooltips
     * depend on the language, which only changes on a screen of its own, so a new screen reads them
     * again, and no language or item list change goes unseen however many frames the same screen
     * draws.
     */
    private static double searchedScreen = -1;

    /**
     * What every listed item's name, tooltip, tags and mods say, which is read once per screen and
     * list rather than once per keystroke: the tooltip alone is the game's own tooltip call for
     * every item, which the reference also reads once when it builds its index (#865).
     */
    private static GrugItemSearch.Fields searchedFields = null;

    /** The listed items' indexes that {@link #searchedText} matched. */
    private static List<Integer> searchedIndexes = null;

    /**
     * The listed items' indexes the search text matches, searched again only when the text changed,
     * since an overlay asks once per frame. The text the search matches is read again when the list
     * or the screen changed, which is where the language may have changed under it. Null when this
     * loader has no item list.
     */
    @GrugGenerated("reads the adapter's item list: a unit test has no game")
    private static List<Integer> searchedItems(String method, String text) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        int count = adapter.listedItemCount();
        if (itemListMissing(count)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": This loader has no item list to enumerate.");
            return null;
        }
        double screen = GrugOverlay.screenSerial();
        if (searchedFields == null || count != searchedCount || screen != searchedScreen) {
            searchedFields = searchFields(adapter, count);
            searchedCount = count;
            searchedScreen = screen;
            searchedText = null;
        }
        if (searchedIndexes == null || !text.equals(searchedText)) {
            searchedIndexes = GrugItemSearch.search(text, searchedFields);
            searchedText = text;
        }
        return searchedIndexes;
    }

    /**
     * What the search reads of every listed item, in the list's order: its display name without the
     * game's formatting and in lower case, its tooltip lines cleaned the way the reference's
     * tooltip search cleans them, its tag paths and its mod names, ids and aliases (#865). A loader
     * with no item names names an item by its registry name, and a version with no tags answers
     * none.
     */
    static GrugItemSearch.Fields searchFields(ModLoaderAdapter adapter, int count) {
        String[] names = new String[count];
        String[] tooltips = new String[count];
        String[] tags = new String[count];
        String[] mods = new String[count];
        for (int index = 0; index < count; index++) {
            Object item = adapter.listedItemByIndex(index);
            String registryName = adapter.itemName(item);
            String display = adapter.itemDisplayName(item);
            String name = display != null ? display : registryName != null ? registryName : "";
            // The reference's search name is DisplayNameUtil.getLowercaseDisplayNameForSearch,
            // which removes the chat formatting before it lower cases the name, so an older
            // version's "§6Golden §eApple" matches a quoted "golden apple".
            names[index] = GrugItemSearch.stripFormatting(name).toLowerCase(Locale.ROOT);
            String modId = adapter.itemModId(item);
            if (modId == null) {
                modId = GrugItemSearch.modIdOf(registryName);
            }
            String modName = adapter.itemModName(item);
            tooltips[index] =
                    GrugItemSearch.tooltipText(
                            adapter.itemTooltipLines(item),
                            names[index],
                            modId,
                            modName,
                            registryName);
            tags[index] = GrugItemSearch.tagText(adapter.itemTagIds(item));
            mods[index] = GrugItemSearch.modText(modName, modId);
        }
        return searchFieldsOf(names, tooltips, tags, mods);
    }

    /** The search's view of the item texts {@link #searchFields} read. */
    static GrugItemSearch.Fields searchFieldsOf(
            String[] names, String[] tooltips, String[] tags, String[] mods) {
        return new GrugItemSearch.Fields() {
            @Override
            public int count() {
                return names.length;
            }

            @Override
            public String name(int index) {
                return names[index];
            }

            @Override
            public String tooltip(int index) {
                return tooltips[index];
            }

            @Override
            public String tags(int index) {
                return tags[index];
            }

            @Override
            public String mods(int index) {
                return mods[index];
            }
        };
    }

    /**
     * How many of the host's listed items the search text lists, in the reference JEI's search
     * syntax (see {@link GrugItemSearch}); an empty text lists them all.
     */
    @GrugGenerated("reads the adapter's item list: a unit test has no game")
    public static double search_item_count(String text) {
        List<Integer> indexes = searchedItems("search_item_count", text);
        return indexes == null ? 0.0 : indexes.size();
    }

    /**
     * The item at index among the items the search text lists, from 0 up to search_item_count minus
     * 1, in the order the host lists its items. An index outside that range is reported.
     */
    @GrugGenerated("reads the adapter's item list: a unit test has no game")
    public static long search_item_at(String text, double index) {
        List<Integer> indexes = searchedItems("search_item_at", text);
        if (indexes == null) {
            return 0;
        }
        String problem = searchIndexProblem(index, indexes.size());
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "search_item_at: " + problem);
            return 0;
        }
        Object item = GrugCore.getAdapter().listedItemByIndex(indexes.get((int) index));
        if (item == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "search_item_at: The item at index " + (int) index + " could not be read.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Item, item);
    }

    /** Why search_item_at refuses this index among {@code count} matches, or null when it can. */
    static String searchIndexProblem(double index, int count) {
        if (index < 0 || index > Integer.MAX_VALUE || index != Math.floor(index)) {
            return "The index has to be a whole number from 0 to "
                    + Integer.MAX_VALUE
                    + ", and was "
                    + index
                    + ".";
        }
        if (index >= count) {
            return "There is no item at index "
                    + (int) index
                    + ", since search_item_count is "
                    + count
                    + ".";
        }
        return null;
    }

    /** How many items the host lists, or a refusal for a loader that has no list to enumerate. */
    @GrugGenerated("reads the adapter's item list: a unit test has no game")
    public static double item_count() {
        int count = GrugCore.getAdapter().listedItemCount();
        if (itemListMissing(count)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "item_count: This loader has no item list to enumerate.");
            return 0.0;
        }
        return count;
    }

    /**
     * Whether a loader's answer to {@code itemCount} means it has no item list, which the adapter
     * reports as -1 rather than as an empty list.
     */
    static boolean itemListMissing(int count) {
        return count < 0;
    }

    /**
     * The index of the item in the list {@code item_at} enumerates, or -1 when that list does not
     * hold it.
     *
     * <p>An item a host call answers with is rooted only for the call that made it, so this is how
     * a mod keeps one for later: it keeps the index and resolves it with {@code item_at}. A stale
     * id reports and answers -1, which the report fails the call for, so the -1 never reaches the
     * script as "not listed".
     */
    public static double item_list_index(long itemId) {
        return withEntity(
                "item_list_index",
                "item",
                itemId,
                item -> (double) GrugCore.getAdapter().itemListIndex(item),
                -1.0);
    }

    public static double add_recipe_category(String kind, String name) {
        int category = GrugModRecipes.addCategory(kind, name);
        if (category < 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "add_recipe_category: A mod's category is crafting, stonecutting, anvil or"
                            + " information, and not "
                            + kind
                            + ".");
            return 0.0;
        }
        return category;
    }

    public static double add_category_recipe(double category) {
        String problem = GrugModRecipes.writeProblem(category);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "add_category_recipe: " + problem);
            return 0.0;
        }
        return GrugModRecipes.addRecipe((int) category);
    }

    public static void set_category_recipe_slot(
            double category, double recipe, double slot, long stackId) {
        String method = "set_category_recipe_slot";
        String problem = modRecipeProblem(category, recipe);
        if (problem == null) {
            int slots = GrugModRecipes.slotCount((int) category, (int) recipe);
            problem = indexIntoProblem(slot, slots, "slot");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return;
        }
        withEntity(
                method,
                "item stack",
                stackId,
                stack -> {
                    ModLoaderAdapter adapter = GrugCore.getAdapter();
                    GrugModRecipes.setSlot(
                            (int) category,
                            (int) recipe,
                            (int) slot,
                            adapter.getStackItem(stack),
                            (int) adapter.getStackCount(stack));
                });
    }

    public static void set_category_recipe_text(double category, double recipe, String text) {
        String problem = modRecipeProblem(category, recipe);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "set_category_recipe_text: " + problem);
            return;
        }
        GrugModRecipes.setText((int) category, (int) recipe, text);
    }

    public static String recipe_text(double category, double recipe) {
        int categories = GrugModRecipes.categoryCount();
        String problem =
                recipeProblem(category, recipe, categories, recipeCountOf(category, categories));
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_text: " + problem);
            return "";
        }
        return GrugModRecipes.text((int) category, (int) recipe);
    }

    /** Why a mod cannot write to this recipe, or null when it names one of a mod's category. */
    private static String modRecipeProblem(double category, double recipe) {
        String problem = GrugModRecipes.writeProblem(category);
        if (problem != null) return problem;
        return indexIntoProblem(recipe, GrugModRecipes.count((int) category), "recipe");
    }

    /**
     * How many recipe categories the host names, for the recipe screen's tabs, or 0 when this
     * loader has no recipe list.
     */
    public static double recipe_category_count() {
        return GrugModRecipes.categoryCount();
    }

    /**
     * The layout kind of a category, as the port names it, which decides how its recipes are drawn.
     */
    public static String recipe_category_kind(double category) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        String answer = null;
        if (problem == null) {
            answer = GrugModRecipes.kind((int) category);
            problem = recipeCategoryAnswerProblem(answer, category, categories, "layout");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_category_kind: " + problem);
            return "";
        }
        return answer;
    }

    /** The title of a category in the language the game runs in. */
    public static String recipe_category_name(double category) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        String answer = null;
        if (problem == null) {
            answer = GrugModRecipes.name((int) category);
            problem = recipeCategoryAnswerProblem(answer, category, categories, "name");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_category_name: " + problem);
            return "";
        }
        return answer;
    }

    /** How many recipes a category holds. */
    public static double recipe_count(double category) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_count: " + problem);
            return 0.0;
        }
        return GrugModRecipes.count((int) category);
    }

    /** How many of a category's recipes produce the item, or take it when {@code uses}. */
    public static double recipe_count_for(double category, long itemId, boolean uses) {
        return recipeCounting(category, itemId, uses, "recipe_count_for", null);
    }

    /**
     * The recipe index of the position-th recipe the item is part of, within the category's own
     * list.
     */
    public static double recipe_index_for(
            double category, long itemId, double index, boolean uses) {
        return recipeCounting(category, itemId, uses, "recipe_index_for", index);
    }

    /**
     * The work of {@code recipe_count_for} and {@code recipe_index_for}, which ask the same
     * questions and differ only in whether they then name one of the recipes.
     *
     * @param index the position to name, or null for the count
     */
    private static double recipeCounting(
            double category, long itemId, boolean uses, String method, Double index) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return index == null ? 0.0 : -1.0;
        }
        return withEntity(
                method,
                "item",
                itemId,
                item -> {
                    int count = GrugModRecipes.countFor((int) category, item, uses);
                    if (index == null) {
                        return (double) count;
                    }
                    String positionProblem = indexIntoProblem(index, count, "recipe");
                    if (positionProblem != null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, method + ": " + positionProblem);
                        return -1.0;
                    }
                    return (double)
                            GrugModRecipes.indexFor((int) category, item, index.intValue(), uses);
                },
                index == null ? 0.0 : -1.0);
    }

    /** How many ingredient slots a recipe has. */
    public static double recipe_slot_count(double category, double recipe) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        if (problem == null) {
            problem = indexIntoProblem(recipe, GrugModRecipes.count((int) category), "recipe");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_slot_count: " + problem);
            return 0.0;
        }
        return GrugModRecipes.slotCount((int) category, (int) recipe);
    }

    /** How many items fit one slot of a recipe. */
    public static double recipe_slot_item_count(double category, double recipe, double slot) {
        int categories = GrugModRecipes.categoryCount();
        int recipes = recipeCountOf(category, categories);
        String problem = recipeProblem(category, recipe, categories, recipes);
        int slots = 0;
        if (problem == null) {
            slots = GrugModRecipes.slotCount((int) category, (int) recipe);
            problem = indexIntoProblem(slot, slots, "slot");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_slot_item_count: " + problem);
            return 0.0;
        }
        return GrugModRecipes.slotItemCount((int) category, (int) recipe, (int) slot);
    }

    /** The item at one alternative among the items a recipe's slot accepts. */
    public static long recipe_slot_item(
            double category, double recipe, double slot, double alternative) {
        int categories = GrugModRecipes.categoryCount();
        int recipes = recipeCountOf(category, categories);
        int slots = 0;
        if (recipeProblem(category, recipe, categories, recipes) == null) {
            slots = GrugModRecipes.slotCount((int) category, (int) recipe);
        }
        String problem = recipeSlotProblem(category, recipe, slot, categories, recipes, slots);
        int items = 0;
        if (problem == null) {
            items = GrugModRecipes.slotItemCount((int) category, (int) recipe, (int) slot);
            problem = indexIntoProblem(alternative, items, "alternative");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_slot_item: " + problem);
            return 0;
        }
        Object item =
                GrugModRecipes.slotItem(
                        (int) category, (int) recipe, (int) slot, (int) alternative);
        if (item == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "recipe_slot_item: The item at slot "
                            + (int) slot
                            + ", alternative "
                            + (int) alternative
                            + " could not be read.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Item, item);
    }

    /** How many of a slot's item one icon shows. */
    public static double recipe_slot_amount(double category, double recipe, double slot) {
        int categories = GrugModRecipes.categoryCount();
        int recipes = recipeCountOf(category, categories);
        int slots = 0;
        if (recipeProblem(category, recipe, categories, recipes) == null) {
            slots = GrugModRecipes.slotCount((int) category, (int) recipe);
        }
        String problem = recipeSlotProblem(category, recipe, slot, categories, recipes, slots);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_slot_amount: " + problem);
            return 0.0;
        }
        return GrugModRecipes.slotAmount((int) category, (int) recipe, (int) slot);
    }

    /** A number that describes a recipe, named by what it is, such as its experience. */
    public static double recipe_value(double category, double recipe, String name) {
        int categories = GrugModRecipes.categoryCount();
        int recipes = recipeCountOf(category, categories);
        String problem = recipeProblem(category, recipe, categories, recipes);
        if (problem == null) {
            problem = recipeValueNameProblem(name);
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_value: " + problem);
            return 0.0;
        }
        return GrugModRecipes.value((int) category, (int) recipe, name);
    }

    /**
     * The reference recipe type a category stands for, which the click areas, the catalyst column
     * and the transfer handlers name, or the empty string when the port draws no reference recipe
     * for it.
     */
    @GrugGenerated("reads the adapter's recipe index: a unit test has no game")
    public static String recipe_category_reference(double category) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_category_reference: " + problem);
            return "";
        }
        return GrugModRecipes.reference((int) category);
    }

    /** How many items the reference registers as a category's catalysts. */
    @GrugGenerated("reads the adapter's recipe index: a unit test has no game")
    public static double recipe_catalyst_count(double category) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_catalyst_count: " + problem);
            return 0.0;
        }
        return GrugModRecipes.catalystCount((int) category);
    }

    /** The item at one of a category's catalysts. */
    @GrugGenerated("reads the adapter's recipe index: a unit test has no game")
    public static long recipe_catalyst_item(double category, double index) {
        int categories = GrugModRecipes.categoryCount();
        String problem = indexIntoProblem(category, categories, "category");
        int catalysts = 0;
        if (problem == null) {
            catalysts = GrugModRecipes.catalystCount((int) category);
            problem = indexIntoProblem(index, catalysts, "catalyst");
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "recipe_catalyst_item: " + problem);
            return 0;
        }
        Object item = GrugCore.getAdapter().recipeCatalystItem((int) category, (int) index);
        if (item == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "recipe_catalyst_item: The item at catalyst "
                            + (int) index
                            + " could not be read.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Item, item);
    }

    /**
     * The reference recipe types a press at a GUI-relative point of the open container screen asks
     * for, comma separated, or the empty string when no click area holds the point. The screen's
     * own kind names the table, so a loader with no screen of that kind never answers it.
     */
    @GrugGenerated("reads the open screen: a unit test has no game")
    public static String screen_click_area(double x, double y) {
        if (!GrugClickAreas.isPosition(x, y)) {
            return "";
        }
        return GrugClickAreas.recipeTypesAt(GrugCore.getAdapter().containerScreenKind(), x, y);
    }

    /**
     * Why the transfer button cannot move the category's recipe into the open menu, as one of
     * {@link GrugRecipeTransfer}'s state numbers, or 0 when it can.
     */
    @GrugGenerated("reads the open menu: a unit test has no game")
    public static double container_transfer_state(double category, double recipe) {
        int categories = GrugCore.getAdapter().recipeCategoryCount();
        int recipes = 0;
        if (indexIntoProblem(category, categories, "category") == null) {
            recipes = GrugCore.getAdapter().recipeCount((int) category);
        }
        String problem = recipeProblem(category, recipe, categories, recipes);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "container_transfer_state: " + problem);
            return GrugRecipeTransfer.NO_SERVER;
        }
        return GrugRecipeTransferCalls.state(GrugCore.getAdapter(), (int) category, (int) recipe);
    }

    /**
     * Moves the category's recipe into the open menu, the way the recipe screen's transfer button
     * does, answering whether the reference would have closed its recipe screen for it.
     */
    @GrugGenerated("reads the open menu: a unit test has no game")
    public static boolean container_transfer(double category, double recipe, boolean max) {
        int categories = GrugCore.getAdapter().recipeCategoryCount();
        int recipes = 0;
        if (indexIntoProblem(category, categories, "category") == null) {
            recipes = GrugCore.getAdapter().recipeCount((int) category);
        }
        String problem = recipeProblem(category, recipe, categories, recipes);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "container_transfer: " + problem);
            return false;
        }
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        return adapter.containerTransferPossible()
                && adapter.containerTransfer((int) category, (int) recipe, max);
    }

    /**
     * How many recipes the category at {@code category} holds, or 0 when the category index names
     * none, so a loader is never asked about a category it did not count.
     */
    private static int recipeCountOf(double category, int categories) {
        if (indexIntoProblem(category, categories, "category") != null) {
            return 0;
        }
        return GrugModRecipes.count((int) category);
    }

    /** The recipe values the screen draws, which a name has to be one of. */
    static final List<String> RECIPE_VALUES =
            java.util.Arrays.asList(
                    "experience",
                    "cooking_time",
                    "burn_time",
                    "chance",
                    "shapeless",
                    "brewing_steps");

    /** Why recipe_value refuses this name, or null when the screen draws a value for it. */
    static String recipeValueNameProblem(String name) {
        if (RECIPE_VALUES.contains(name)) {
            return null;
        }
        return "The value has to be one of "
                + String.join(", ", RECIPE_VALUES)
                + ", and was "
                + name
                + ".";
    }

    /**
     * Why a whole-number index into {@code count} entries is refused, or null when it names one. A
     * count of 0 says there is nothing to read rather than naming an empty range, because a
     * category with no recipes is a real answer and not a mistake the caller made.
     */
    static String indexIntoProblem(double value, int count, String what) {
        boolean whole = value == Math.floor(value) && value >= 0 && value <= Integer.MAX_VALUE;
        if (whole && (int) value < count) {
            return null;
        }
        if (count <= 0) {
            return "There is no " + what + " to read: there are none.";
        }
        return "The "
                + what
                + " has to be a whole number from 0 to "
                + (count - 1)
                + ", and was "
                + value
                + ".";
    }

    /**
     * Why a category and recipe pair is refused, or null when each names an entry of the counts the
     * loader gave for it. The counts are passed in, so this is a pure function a Java test drives
     * without a game.
     */
    static String recipeProblem(double category, double recipe, int categories, int recipes) {
        String problem = indexIntoProblem(category, categories, "category");
        if (problem == null) {
            problem = indexIntoProblem(recipe, recipes, "recipe");
        }
        return problem;
    }

    /**
     * Why a category, recipe and slot triple is refused, or null when each names an entry of the
     * counts the loader gave for it.
     */
    static String recipeSlotProblem(
            double category, double recipe, double slot, int categories, int recipes, int slots) {
        String problem = recipeProblem(category, recipe, categories, recipes);
        if (problem != null) {
            return problem;
        }
        return indexIntoProblem(slot, slots, "slot");
    }

    /**
     * Why the loader's answer for a category is refused, or null when it gave one. A loader that
     * counts a category but answers no layout kind or no title for it is a loader defect, and the
     * message says which entry is missing.
     */
    static String recipeCategoryAnswerProblem(
            String answer, double category, int categories, String what) {
        if (answer != null) {
            return null;
        }
        return recipeCategoryAnswerMissing(category, categories, what);
    }

    /** Why a category's own answer is missing, which is a loader defect rather than a mod's. */
    static String recipeCategoryAnswerMissing(double category, int categories, String what) {
        return "The category at index "
                + (int) category
                + " has no "
                + what
                + " to read, although the loader counts "
                + categories
                + " categories.";
    }

    /** See {@link GrugSoundArgs#nameProblem}. */
    static String soundNameProblem(String name) {
        return GrugSoundArgs.nameProblem(name);
    }

    /** See {@link GrugSoundArgs#levelsProblem}. */
    static String soundLevelsProblem(double volume, double pitch) {
        return GrugSoundArgs.levelsProblem(volume, pitch);
    }

    /**
     * Whether the game has the sound a name asks for. Only the {@code minecraft} namespace is the
     * game's own sound table; any other namespace would be a sound a mod ships, which no loader
     * reads yet, so the adapter is not asked and the answer is no.
     */
    static boolean soundKnown(ModLoaderAdapter adapter, String name) {
        int colon = name.indexOf(':');
        return name.substring(0, colon).equals("minecraft")
                && adapter.hasSound(name.substring(colon + 1));
    }

    /**
     * Whether the game has a sound under this name, for a mod to ask before it plays one the
     * versions it runs on do not all have.
     */
    public static boolean has_sound(String name) {
        String problem = soundNameProblem(name);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "has_sound: " + problem);
            return false;
        }
        return soundKnown(GrugCore.getAdapter(), name);
    }

    /**
     * Why a sound cannot be played, or null when it can. The empty string means the adapter already
     * reported the cause (a forwarded call that failed), so nothing more is said.
     */
    static String playUiSoundProblem(
            ModLoaderAdapter adapter, String name, double volume, double pitch) {
        String problem = soundNameProblem(name);
        if (problem == null) {
            problem = soundLevelsProblem(volume, pitch);
        }
        if (problem == null) {
            GrugControlServer.clearFailure();
            if (!soundKnown(adapter, name)) {
                problem =
                        GrugControlServer.failed()
                                ? ""
                                : "The game has no sound named \""
                                        + name
                                        + "\". Ask has_sound first for a sound the versions the"
                                        + " mod runs on do not all have.";
            }
        }
        return problem;
    }

    /** Reports a problem of {@link #playUiSoundProblem}, unless the adapter already did. */
    static void reportPlayProblem(String problem, java.util.function.Consumer<String> report) {
        if (!problem.isEmpty()) {
            report.accept("play_ui_sound: " + problem);
        }
    }

    /** Plays one of the game's sounds to the player as a sound of the interface. */
    public static void play_ui_sound(String name, double volume, double pitch) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        String problem = playUiSoundProblem(adapter, name, volume, pitch);
        if (problem != null) {
            reportPlayProblem(problem, text -> Grug.hostFunctionErrorHappened(Grug.statePtr, text));
            return;
        }
        adapter.playUiSound(name.substring(name.indexOf(':') + 1), volume, pitch);
    }

    public static long item_entity(long levelId, double x, double y, double z, long itemStackId) {
        worldChanged();
        return withEntities(
                "item_entity",
                "item stack",
                itemStackId,
                "level",
                levelId,
                (itemStack, level) ->
                        GrugEntities.addEntity(
                                GrugEntityType.ItemEntity,
                                GrugCore.getAdapter().createItemEntity(level, x, y, z, itemStack)),
                0L);
    }

    /**
     * The largest stack the item can come in, as the item itself answers it: for example 64 for
     * most blocks and ingredients, 16 for a snowball, and one for a cake, a tool, a piece of
     * armour, a potion or a filled bucket. A rule that asks whether two stacks would merge needs
     * it, since two items that each stack to one never do.
     */
    public static double item_max_stack(long itemId) {
        return withEntity(
                "item_max_stack",
                "item",
                itemId,
                item -> (double) GrugCore.getAdapter().getItemMaxStack(item),
                0.0);
    }

    /**
     * The ticks the item burns for in the game's own furnace, with the given damage, or 0 for an
     * item that is no fuel there. A machine that burns what a furnace burns reads this rather than
     * keeping its own table, so the version's own fuels are the game's answer (#2429).
     */
    public static double item_burn_time(long itemId, double damage) {
        return withEntity(
                "item_burn_time",
                "item",
                itemId,
                item -> (double) GrugCore.getAdapter().getItemBurnTime(item, (int) damage),
                0.0);
    }

    /**
     * The item left behind when the item is consumed as an ingredient, the way a lava bucket leaves
     * an empty one, or no item when it leaves nothing (#2429).
     */
    public static long item_container_item(long itemId) {
        return withEntity(
                "item_container_item",
                "item",
                itemId,
                item -> itemOption(GrugCore.getAdapter().getItemContainerItem(item)),
                0L);
    }

    /**
     * The item's name as the game's own tooltip shows it, with the game's legacy formatting codes
     * where the version styles it, or the empty string on a version with no item names. A stack's
     * custom name is not read, because the caller has an item and not a stack. It is the first line
     * of the game's tooltip, which {@link #item_tooltip} answers the rest of, so a mod that draws
     * the whole tooltip asks for both. The adapter answers a list that is never null and holds no
     * null line, so only emptiness has to be checked here.
     */
    public static String item_name(long itemId) {
        return withEntity(
                "item_name",
                "item",
                itemId,
                item -> {
                    List<String> lines = GrugCore.getAdapter().itemTooltipLines(item);
                    return lines.isEmpty() ? "" : lines.get(0);
                },
                "");
    }

    /**
     * The rest of the game's own item tooltip below the name, one line per entry and separated by
     * {@code \n}: the item's own default lines, such as a diamond sword's attack damage and, on
     * 1.20.6, a goat horn's instrument, and the advanced details while the game's advanced tooltips
     * are on. A line carries the game's legacy formatting codes where the version styles it. A
     * stack built from the item carries no lore or enchantment, so those are never among the lines.
     * A tooltip with only a name answers the empty string. The adapter answers a list that is never
     * null and holds no null line, so only its length has to be checked here.
     */
    public static String item_tooltip(long itemId) {
        return withEntity(
                "item_tooltip",
                "item",
                itemId,
                item -> {
                    List<String> lines = GrugCore.getAdapter().itemTooltipLines(item);
                    if (lines.size() < 2) {
                        return "";
                    }
                    StringBuilder text = new StringBuilder();
                    for (int index = 1; index < lines.size(); index++) {
                        if (index > 1) {
                            text.append('\n');
                        }
                        text.append(lines.get(index));
                    }
                    return text.toString();
                },
                "");
    }

    /**
     * The name the game shows for the item's mod, without formatting, which the hover tooltip's mod
     * line draws after the item's own lines. A version with no mod list answers the mod id with its
     * first letter upper-cased, the reference's fallback ({@code ModIdHelper}).
     */
    public static String item_mod_name(long itemId) {
        return withEntity(
                "item_mod_name",
                "item",
                itemId,
                item -> stripLegacyFormatting(GrugCore.getAdapter().itemModName(item)),
                "");
    }

    /** {@code text} without the {@code §} codes the game's own text may carry. */
    static String stripLegacyFormatting(String text) {
        return GrugItemSearch.stripFormatting(text);
    }

    public static long item_stack(long itemId, double damage, double count) {
        return withEntity(
                "item_stack",
                "item",
                itemId,
                item -> {
                    // The limit is asked for only after the item resolves, so a stale id is
                    // reported before the adapter is touched at all, as every host function is.
                    int maxCount = GrugCore.getAdapter().maxItemStackCount();
                    String problem = GrugItemStacks.countProblem(count, maxCount);
                    if (problem != null) {
                        Grug.hostFunctionErrorHappened(Grug.statePtr, "item_stack: " + problem);
                        return 0L;
                    }
                    return GrugEntities.addEntity(
                            GrugEntityType.ItemStack,
                            GrugCore.getAdapter().createItemStack(item, damage, count));
                },
                0L);
    }

    // Stacks and slots (#2439). What the adapter already reads of a stack is used on every loader,
    // and the rest goes through the loader's GrugStacks, whose absence is reported by name.

    private static GrugStacks stacks(String method) {
        GrugStacks stacks = GrugCore.getAdapter().stacks();
        if (stacks == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
        }
        return stacks;
    }

    /** Runs {@code use} with the object the id names and the loader's stack operations. */
    private static <T> T withStacks(
            String method, String kind, long id, BiFunction<GrugStacks, Object, T> use, T missing) {
        return withEntity(
                method,
                kind,
                id,
                object -> {
                    GrugStacks stacks = stacks(method);
                    return stacks == null ? missing : use.apply(stacks, object);
                },
                missing);
    }

    /** The stack as an {@code Option[ItemStack]}, empty for none and for a stack of nothing. */
    private static long stackOption(Object stack) {
        boolean some = stack != null && GrugCore.getAdapter().getStackCount(stack) > 0;
        Object handle = some ? GrugEntities.addEntity(GrugEntityType.ItemStack, stack) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    private static <T> T withStack(
            String method, long stackId, Function<Object, T> use, T missing) {
        return withEntity(method, "item stack", stackId, use, missing);
    }

    /** The cell of a whole slot from 0 to 8, or null for an empty one and for a bad slot. */
    private static <T> T withCell(
            String method, long contextId, double slot, Function<Object, T> use, T empty) {
        return withEntity(
                method,
                "crafting context",
                contextId,
                context -> {
                    if (!wholeInRange(method, "slot", slot, 0, 8)) {
                        return empty;
                    }
                    Object stack = ((GrugCraftingContext) context).cells[(int) slot];
                    return stack == null ? empty : use.apply(stack);
                },
                empty);
    }

    public static long CraftingContext_get_item(long contextId, double slot) {
        long item =
                withCell(
                        "CraftingContext.get_item",
                        contextId,
                        slot,
                        stack ->
                                GrugEntities.addEntity(
                                        GrugEntityType.Item,
                                        GrugCore.getAdapter().getStackItem(stack)),
                        0L);
        return GrugEntities.addEntity(
                GrugEntityType.Option, new GrugOption(item == 0L ? null : item));
    }

    public static double CraftingContext_get_damage(long contextId, double slot) {
        return withCell(
                "CraftingContext.get_damage",
                contextId,
                slot,
                GrugCore.getAdapter()::getStackDamage,
                0.0);
    }

    public static void CraftingContext_set_result(long contextId, long stackId) {
        String method = "CraftingContext.set_result";
        withEntity(
                method,
                "crafting context",
                contextId,
                context ->
                        withStack(
                                method,
                                stackId,
                                stack -> {
                                    ((GrugCraftingContext) context).result = stack;
                                    return true;
                                },
                                false),
                false);
    }

    public static boolean Level_place_item(
            long levelId, double x, double y, double z, double face, long stackId) {
        String method = "Level.place_item";
        return withEntity(
                method,
                "level",
                levelId,
                level ->
                        withStack(
                                method,
                                stackId,
                                stack -> {
                                    if (!wholeInRange(method, "face", face, 0, 5)) {
                                        return false;
                                    }
                                    return GrugCore.getAdapter()
                                            .placeItem(level, x, y, z, (int) face, stack);
                                },
                                false),
                false);
    }

    public static void Level_add_bolt(
            long levelId,
            double x,
            double y,
            double z,
            double toX,
            double toY,
            double toZ,
            long colorId) {
        String method = "Level.add_bolt";
        if (!finite(method, x, y, z, toX, toY, toZ)) return;
        withEntities(
                method,
                "level",
                levelId,
                "color",
                colorId,
                (level, color) ->
                        GrugCore.getAdapter()
                                .addBolt(
                                        level,
                                        new double[] {x, y, z},
                                        new double[] {toX, toY, toZ},
                                        ((Color) color).getRGB()));
    }

    public static void Level_add_glow_particle(
            long levelId,
            String texture,
            double x,
            double y,
            double z,
            double velocityX,
            double velocityY,
            double velocityZ,
            long colorId,
            double size,
            double endSize,
            double ticks) {
        String method = "Level.add_glow_particle";
        if (!finite(method, x, y, z, velocityX, velocityY, velocityZ, size, endSize)
                || !wholeInRange(method, "tick count", ticks, 1, 1200)) {
            return;
        }
        withEntities(
                method,
                "level",
                levelId,
                "color",
                colorId,
                (level, color) ->
                        GrugCore.getAdapter()
                                .addGlowParticle(
                                        level,
                                        texture,
                                        new double[] {x, y, z},
                                        new double[] {velocityX, velocityY, velocityZ},
                                        ((Color) color).getRGB(),
                                        (float) size,
                                        (float) endSize,
                                        (int) ticks));
    }

    private static boolean finite(String method, double... values) {
        for (double value : values) {
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr, method + ": Every number has to be finite.");
                return false;
            }
        }
        return true;
    }

    public static double ItemStack_count(long stackId) {
        return withStack("ItemStack.count", stackId, GrugCore.getAdapter()::getStackCount, 0.0);
    }

    public static double ItemStack_damage(long stackId) {
        return withStack("ItemStack.damage", stackId, GrugCore.getAdapter()::getStackDamage, 0.0);
    }

    public static long ItemStack_item(long stackId) {
        return withStack(
                "ItemStack.item",
                stackId,
                stack ->
                        GrugEntities.addEntity(
                                GrugEntityType.Item, GrugCore.getAdapter().getStackItem(stack)),
                0L);
    }

    public static double ItemStack_get_burn_time(long stackId) {
        return withStack(
                "ItemStack.get_burn_time",
                stackId,
                stack -> {
                    ModLoaderAdapter adapter = GrugCore.getAdapter();
                    return (double)
                            adapter.getItemBurnTime(
                                    adapter.getStackItem(stack),
                                    (int) adapter.getStackDamage(stack));
                },
                0.0);
    }

    /** One of the extra stacks an item or block listed in init(), or empty past the last. */
    public static long TestTickContext_get_listed_stack(long contextId, long itemId, double index) {
        String method = "TestTickContext.get_listed_stack";
        if (!requireTickContext(method, contextId)) return stackOption(null);
        return withStacks(
                method,
                "item",
                itemId,
                (stacks, item) -> {
                    String name = GrugCore.getAdapter().itemName(item);
                    GrugItemData items = GrugDeclarations.declaredItems.get(name);
                    GrugBlockData blocks = GrugDeclarations.declaredBlocks.get(name);
                    List<GrugStore> listed =
                            items != null && !items.listedStacks.isEmpty()
                                    ? items.listedStacks
                                    : blocks != null ? blocks.listedStacks : null;
                    if (listed == null
                            || index < 0
                            || index >= listed.size()
                            || index != Math.floor(index)) {
                        return stackOption(null);
                    }
                    Object stack = GrugCore.getAdapter().createItemStack(item, 0, 1);
                    stacks.setDataId(stack, GrugStore.newBag(listed.get((int) index)));
                    return stackOption(stack);
                },
                0L);
    }

    public static void TestTickContext_set_custom_name(
            long contextId, long blockEntityId, String name) {
        String method = "TestTickContext.set_custom_name";
        if (!requireTickContext(method, contextId)) return;
        worldChanged();
        withStacks(
                method,
                "block entity",
                blockEntityId,
                (stacks, blockEntity) -> {
                    stacks.setBlockCustomName(blockEntity, name);
                    return null;
                },
                null);
    }

    public static long ItemStack_get_data(long stackId) {
        return withStacks(
                "ItemStack.get_data",
                "item stack",
                stackId,
                (stacks, stack) -> {
                    String id = stacks.dataId(stack);
                    if (id == null) {
                        id = UUID.randomUUID().toString();
                        stacks.setDataId(stack, id);
                    }
                    return GrugEntities.addEntity(GrugEntityType.Store, GrugStore.forBag(id));
                },
                0L);
    }

    public static long ItemStack_get_custom_name(long stackId) {
        return withStacks(
                "ItemStack.get_custom_name",
                "item stack",
                stackId,
                (stacks, stack) -> stringOption(stacks.customName(stack)),
                0L);
    }

    public static void ItemStack_set_custom_name(long stackId, String name) {
        worldChanged();
        withStacks(
                "ItemStack.set_custom_name",
                "item stack",
                stackId,
                (stacks, stack) -> {
                    stacks.setCustomName(stack, name);
                    return null;
                },
                null);
    }

    public static boolean ItemStack_wear(long stackId, double amount) {
        worldChanged();
        return withStacks(
                "ItemStack.wear",
                "item stack",
                stackId,
                (stacks, stack) -> stacks.wear(stack, (int) amount),
                false);
    }

    public static long item_smelt_result(long itemId, double damage) {
        return withStacks(
                "item_smelt_result",
                "item",
                itemId,
                (stacks, item) -> {
                    int input = (int) damage;
                    if (!GrugSmelting.has(item)) {
                        return stackOption(stacks.smeltResult(item, input));
                    }
                    Object added = GrugSmelting.result(item, input);
                    return stackOption(added == null ? null : stacks.copyStack(added));
                },
                0L);
    }

    public static void add_smelting_recipe(
            long inputId, double damage, long outputId, double experience) {
        if (!(experience >= 0)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "add_smelting_recipe: The experience has to be at least 0, and was "
                            + String_from_number(experience)
                            + ".");
            return;
        }
        withStacks(
                "add_smelting_recipe",
                "item",
                inputId,
                (stacks, item) ->
                        withStack(
                                "add_smelting_recipe",
                                outputId,
                                stack -> {
                                    Object output = stacks.copyStack(stack);
                                    GrugSmelting.add(item, (int) damage, output);
                                    stacks.addSmeltingRecipe(
                                            item, (int) damage, output, (float) experience);
                                    return null;
                                },
                                null),
                null);
    }

    public static long Player_get_held_stack(long playerId) {
        return withStacks(
                "Player.get_held_stack",
                "player",
                playerId,
                (stacks, player) -> stackOption(stacks.heldStack(player)),
                0L);
    }

    public static long Player_get_cursor_stack(long playerId) {
        return withStacks(
                "Player.get_cursor_stack",
                "player",
                playerId,
                (stacks, player) -> stackOption(stacks.cursorStack(player)),
                0L);
    }

    public static void Player_set_cursor_stack(long playerId, long stackId) {
        worldChanged();
        withStacks(
                "Player.set_cursor_stack",
                "player",
                playerId,
                (stacks, player) ->
                        withStack(
                                "Player.set_cursor_stack",
                                stackId,
                                stack -> {
                                    stacks.setCursorStack(player, stack);
                                    return null;
                                },
                                null),
                null);
    }

    public static void Player_clear_cursor_stack(long playerId) {
        worldChanged();
        withStacks(
                "Player.clear_cursor_stack",
                "player",
                playerId,
                (stacks, player) -> {
                    stacks.setCursorStack(player, null);
                    return null;
                },
                null);
    }

    /** Whether {@code slot} is one of the player's 36 inventory slots, reporting it when not. */
    private static boolean inventorySlot(String method, double slot) {
        if (slot >= 0 && slot <= 35 && slot == Math.floor(slot)) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method + ": The slot has to be a whole number from 0 to 35, and was " + slot + ".");
        return false;
    }

    public static long Player_get_inventory_stack(long playerId, double slot) {
        return withStacks(
                "Player.get_inventory_stack",
                "player",
                playerId,
                (stacks, player) ->
                        inventorySlot("Player.get_inventory_stack", slot)
                                ? stackOption(stacks.inventoryStack(player, (int) slot))
                                : 0L,
                0L);
    }

    public static double Player_give_stack(long playerId, long stackId) {
        worldChanged();
        return withStacks(
                "Player.give_stack",
                "player",
                playerId,
                (stacks, player) ->
                        withStack(
                                "Player.give_stack",
                                stackId,
                                stack -> (double) stacks.giveStack(player, stack),
                                0.0),
                0.0);
    }

    public static double Player_take_inventory_items(long playerId, double slot, double count) {
        if (!(count >= 0 && count == Math.floor(count))) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Player.take_inventory_items: The count has to be a whole number of 0 or more,"
                            + " and was "
                            + String_from_number(count)
                            + ".");
            return 0.0;
        }
        worldChanged();
        return withStacks(
                "Player.take_inventory_items",
                "player",
                playerId,
                (stacks, player) ->
                        inventorySlot("Player.take_inventory_items", slot)
                                ? (double)
                                        stacks.takeInventoryItems(player, (int) slot, (int) count)
                                : 0.0,
                0.0);
    }

    /** Whether the block entity has the slot, reporting it when not. */
    private static boolean blockSlot(String method, Object blockEntity, double slot) {
        double size = GrugCore.getAdapter().getInventorySize(blockEntity);
        if (slot >= 0 && slot < size && slot == Math.floor(slot)) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The block entity has no slot "
                        + slot
                        + " among its "
                        + (int) size
                        + ".");
        return false;
    }

    public static long BlockEntity_get_item_stack_in_slot(long blockEntityId, double slot) {
        String method = "BlockEntity.get_item_stack_in_slot";
        GrugStacks stacks = stacks(method);
        if (stacks == null) return 0L;
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!blockSlot(method, blockEntity, slot)) return 0L;
        return stackOption(stacks.stackInSlot(blockEntity, (int) slot));
    }

    public static void BlockEntity_set_item_stack_in_slot(
            long blockEntityId, double slot, long stackId) {
        String method = "BlockEntity.set_item_stack_in_slot";
        worldChanged();
        GrugStacks stacks = stacks(method);
        if (stacks == null) return;
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!blockSlot(method, blockEntity, slot)) return;
        withStack(
                method,
                stackId,
                stack -> {
                    stacks.setStackInSlot(blockEntity, (int) slot, stack);
                    return null;
                },
                null);
    }

    public static double BlockEntity_get_crafting_result_count(long blockEntityId) {
        Object stack =
                GrugCore.getAdapter()
                        .getResultStack(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
        return stack != null ? GrugCore.getAdapter().getStackCount(stack) : 0;
    }

    public static long BlockEntity_get_crafting_result_stack(long blockEntityId) {
        return stackOption(
                GrugCore.getAdapter()
                        .getResultStack(HostFunctionHelpers.resolveBlockEntity(blockEntityId)));
    }

    public static long BlockEntity_get_custom_name(long blockEntityId) {
        GrugStacks stacks = stacks("BlockEntity.get_custom_name");
        if (stacks == null) return 0L;
        return stringOption(
                stacks.blockCustomName(HostFunctionHelpers.resolveBlockEntity(blockEntityId)));
    }

    /** The object as an {@code Option} of the given entity type, empty for null. */
    private static long entityOption(GrugEntityType type, Object object) {
        Object handle = object != null ? GrugEntities.addEntity(type, object) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    // Players, entities, dropped items and use contexts (#2439), through the loader's
    // GrugEntityAccess, whose absence is reported by name.

    private static GrugEntityAccess entityAccess(String method) {
        GrugEntityAccess access = GrugCore.getAdapter().entityAccess();
        if (access == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
        }
        return access;
    }

    private static <T> T withAccess(
            String method,
            String kind,
            long id,
            BiFunction<GrugEntityAccess, Object, T> use,
            T missing) {
        return withEntity(
                method,
                kind,
                id,
                object -> {
                    GrugEntityAccess access = entityAccess(method);
                    return access == null ? missing : use.apply(access, object);
                },
                missing);
    }

    private static void changeAccess(
            String method, String kind, long id, BiConsumer<GrugEntityAccess, Object> change) {
        worldChanged();
        withAccess(
                method,
                kind,
                id,
                (access, object) -> {
                    change.accept(access, object);
                    return null;
                },
                null);
    }

    private static boolean requireUseContext(String method, long contextId) {
        return requireContext(method, "use", contextId, GrugBlockUse.context());
    }

    private static boolean requireItemContext(String method, long contextId) {
        return requireContext(method, "use", contextId, GrugItemUse.context());
    }

    /** The player of the open block click, reporting one that no longer resolves. */
    private static Object clicker(String method) {
        Object player = GrugBlockUse.context().player();
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": The click's player no longer resolves.");
        }
        return player;
    }

    public static double BlockUseContext_get_face(long contextId) {
        String method = "BlockUseContext.get_face";
        if (!requireUseContext(method, contextId)) return -1;
        if (GrugBlockUse.forcedFace() >= 0) return GrugBlockUse.forcedFace();
        // A test names the face it clicks, since it has no camera to aim.
        if (GrugUseBlockFace.forced() >= 0) return GrugUseBlockFace.forced();
        Object player = clicker(method);
        GrugEntityAccess access = entityAccess(method);
        if (player == null || access == null) return -1;
        GrugEntityAccess.RayHit hit = access.rayTrace(player, 8);
        BlockPos clicked = GrugBlockUse.context().pos();
        return hit != null && hit.block != null && hit.block.equals(clicked) ? hit.face : -1;
    }

    /** Whether the player sneaks, with a test's held or lifted key taking the place of theirs. */
    private static boolean sneaking(GrugEntityAccess access, Object player) {
        Boolean forced = GrugTestState.forcedSneaking;
        return forced != null ? forced : access.isSneaking(player);
    }

    public static boolean BlockUseContext_is_sneaking(long contextId) {
        String method = "BlockUseContext.is_sneaking";
        if (!requireUseContext(method, contextId)) return false;
        Object player = clicker(method);
        GrugEntityAccess access = entityAccess(method);
        return player != null && access != null && sneaking(access, player);
    }

    public static void BlockUseContext_take_held_item(long contextId) {
        String method = "BlockUseContext.take_held_item";
        if (!requireUseContext(method, contextId)) return;
        worldChanged();
        Object player = clicker(method);
        GrugEntityAccess access = entityAccess(method);
        if (player != null && access != null) access.takeHeldItem(player);
    }

    public static long ItemUseContext_get_block_pos(long contextId) {
        BlockPos pos =
                requireItemContext("ItemUseContext.get_block_pos", contextId)
                        ? GrugItemUse.context().pos()
                        : null;
        Object handle = pos != null ? GrugEntities.addEntity(GrugEntityType.BlockPos, pos) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    public static double ItemUseContext_get_face(long contextId) {
        if (!requireItemContext("ItemUseContext.get_face", contextId)) return -1;
        return GrugItemUse.context().face();
    }

    public static long ItemUseContext_get_level(long contextId) {
        if (!requireItemContext("ItemUseContext.get_level", contextId)) return 0L;
        return GrugEntities.addEntity(GrugEntityType.Level, GrugItemUse.context().level());
    }

    public static boolean ItemUseContext_is_sneaking(long contextId) {
        String method = "ItemUseContext.is_sneaking";
        if (!requireItemContext(method, contextId)) return false;
        GrugEntityAccess access = entityAccess(method);
        return access != null && sneaking(access, GrugItemUse.context().player());
    }

    public static void ItemUseContext_replace_held_item(long contextId, long itemId) {
        String method = "ItemUseContext.replace_held_item";
        if (!requireItemContext(method, contextId)) return;
        worldChanged();
        replaceHeld(method, GrugItemUse.context().player(), itemId);
    }

    public static void Entity_damage(long entityId, double amount) {
        changeAccess(
                "Entity.damage",
                "entity",
                entityId,
                (access, entity) -> access.damage(entity, amount));
    }

    public static double Entity_health(long entityId) {
        return withAccess("Entity.health", "entity", entityId, GrugEntityAccess::health, 0.0);
    }

    public static boolean TestTickContext_is_on_fire(long contextId, long entityId) {
        String method = "TestTickContext.is_on_fire";
        if (!requireTickContext(method, contextId)) return false;
        return withAccess(method, "entity", entityId, GrugEntityAccess::isOnFire, false);
    }

    public static void Entity_set_on_fire(long entityId, double seconds) {
        changeAccess(
                "Entity.set_on_fire",
                "entity",
                entityId,
                (access, entity) -> access.setOnFire(entity, (int) seconds));
    }

    public static void Entity_set_sheep_color(long entityId, double color) {
        if (!wholeUpTo("Entity.set_sheep_color", "colour", color, 15)) return;
        changeAccess(
                "Entity.set_sheep_color",
                "entity",
                entityId,
                (access, entity) -> access.setSheepColor(entity, (int) color));
    }

    public static void ItemEntity_discard(long entityId) {
        changeAccess("ItemEntity.discard", "item entity", entityId, GrugEntityAccess::discard);
        GrugEntities.removeEntity(entityId);
    }

    public static long ItemEntity_get_data(long entityId) {
        return withEntity(
                "ItemEntity.get_data",
                "item entity",
                entityId,
                entity -> GrugEntities.addEntity(GrugEntityType.Store, GrugStore.forEntity(entity)),
                0L);
    }

    public static long ItemEntity_position(long entityId) {
        return withEntity(
                "ItemEntity.position",
                "item entity",
                entityId,
                entity ->
                        GrugEntities.addEntity(
                                GrugEntityType.Vec3,
                                GrugCore.getAdapter().getEntityPosition(entity)),
                0L);
    }

    public static void ItemEntity_set_stack(long entityId, long stackId) {
        changeAccess(
                "ItemEntity.set_stack",
                "item entity",
                entityId,
                (access, entity) ->
                        withStack(
                                "ItemEntity.set_stack",
                                stackId,
                                stack -> {
                                    access.setEntityStack(entity, stack);
                                    return null;
                                },
                                null));
    }

    public static void ItemEntity_set_unlimited_lifetime(long entityId) {
        changeAccess(
                "ItemEntity.set_unlimited_lifetime",
                "item entity",
                entityId,
                GrugEntityAccess::keepForever);
    }

    public static long ItemEntity_stack(long entityId) {
        return withAccess(
                "ItemEntity.stack",
                "item entity",
                entityId,
                (access, entity) ->
                        GrugEntities.addEntity(
                                GrugEntityType.ItemStack, access.entityStack(entity)),
                0L);
    }

    public static String Player_get_name(long playerId) {
        return withAccess("Player.get_name", "player", playerId, GrugEntityAccess::playerName, "");
    }

    public static void Player_close_screen(long playerId) {
        changeAccess("Player.close_screen", "player", playerId, GrugEntityAccess::closeScreen);
    }

    public static void register_achievement(
            String id, long iconId, double column, double row, String parent) {
        if (!GrugAchievements.register(id, parent)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "register_achievement: The parent "
                            + parent
                            + " is not a registered achievement.");
        }
    }

    /** Runs {@code use} with the player's name for an achievement that was declared. */
    private static <T> T withAchievement(
            String method, long playerId, String id, Function<String, T> use, T missing) {
        if (!GrugAchievements.isRegistered(id)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": " + id + " is not a registered achievement.");
            return missing;
        }
        return withAccess(
                method,
                "player",
                playerId,
                (access, player) -> use.apply(access.playerName(player)),
                missing);
    }

    public static void Player_award_achievement(long playerId, String id) {
        worldChanged();
        withAchievement(
                "Player.award_achievement",
                playerId,
                id,
                name -> {
                    GrugAchievements.award(name, id);
                    return null;
                },
                null);
    }

    public static boolean Player_has_achievement(long playerId, String id) {
        return withAchievement(
                "Player.has_achievement",
                playerId,
                id,
                name -> GrugAchievements.has(name, id),
                false);
    }

    public static long Player_ray_trace(long playerId, double reach) {
        GrugEntityAccess.RayHit hit =
                withAccess(
                        "Player.ray_trace",
                        "player",
                        playerId,
                        (access, player) -> access.rayTrace(player, reach),
                        null);
        Object handle = hit != null ? GrugEntities.addEntity(GrugEntityType.RayHit, hit) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    public static long RayHit_block_pos(long hitId) {
        return withEntity(
                "RayHit.block_pos",
                "ray hit",
                hitId,
                object -> {
                    BlockPos pos = ((GrugEntityAccess.RayHit) object).block;
                    Object handle =
                            pos != null
                                    ? GrugEntities.addEntity(GrugEntityType.BlockPos, pos)
                                    : null;
                    return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
                },
                0L);
    }

    public static long RayHit_entity(long hitId) {
        return withEntity(
                "RayHit.entity",
                "ray hit",
                hitId,
                object ->
                        entityOption(
                                GrugEntityType.Entity, ((GrugEntityAccess.RayHit) object).entity),
                0L);
    }

    public static long RayHit_position(long hitId) {
        return withEntity(
                "RayHit.position",
                "ray hit",
                hitId,
                object ->
                        GrugEntities.addEntity(
                                GrugEntityType.Vec3, ((GrugEntityAccess.RayHit) object).position),
                0L);
    }

    public static double RayHit_face(long hitId) {
        return withEntity(
                "RayHit.face",
                "ray hit",
                hitId,
                object -> (double) ((GrugEntityAccess.RayHit) object).face,
                -1.0);
    }

    // World reads and writes (#2439), through the loader's GrugWorldAccess, whose absence is
    // reported by name.

    private static GrugWorldAccess worldAccess(String method) {
        GrugWorldAccess access = GrugCore.getAdapter().worldAccess();
        if (access == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
        }
        return access;
    }

    private static <T> T withPrimed(
            String method,
            String kind,
            long id,
            BiFunction<GrugPrimedBlocks, Object, T> use,
            T missing) {
        return withEntity(
                method,
                kind,
                id,
                object -> {
                    GrugPrimedBlocks blocks = GrugCore.getAdapter().primedBlocks();
                    if (blocks == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method + " is not implemented on this loader yet (#2439).");
                        return missing;
                    }
                    return use.apply(blocks, object);
                },
                missing);
    }

    public static long primed_block(
            long levelId, String blockName, double x, double y, double z, double fuse) {
        return withPrimed(
                "primed_block",
                "level",
                levelId,
                (blocks, level) -> {
                    Object primed = blocks.create(level, blockName, x, y, z, (int) fuse);
                    if (primed == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "primed_block: '" + blockName + "' is not a grug block");
                        return 0L;
                    }
                    return GrugEntities.addEntity(GrugEntityType.PrimedBlock, primed);
                },
                0L);
    }

    public static void PrimedBlock_spawn(long primedId) {
        worldChanged();
        withPrimed(
                "PrimedBlock.spawn",
                "primed block",
                primedId,
                (blocks, primed) -> {
                    if (!blocks.spawn(primed)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "PrimedBlock.spawn: it is already spawned or discarded");
                    }
                    return null;
                },
                null);
    }

    public static long PrimedBlock_position(long primedId) {
        return withPrimed(
                "PrimedBlock.position",
                "primed block",
                primedId,
                (blocks, primed) ->
                        GrugEntities.addEntity(GrugEntityType.Vec3, blocks.position(primed)),
                0L);
    }

    public static void PrimedBlock_discard(long primedId) {
        worldChanged();
        withPrimed(
                "PrimedBlock.discard",
                "primed block",
                primedId,
                (blocks, primed) -> {
                    if (!blocks.discard(primed)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, "PrimedBlock.discard: it is already discarded");
                    }
                    return null;
                },
                null);
    }

    public static double TestTickContext_primed_block_count(
            long contextId,
            long levelId,
            String blockName,
            double x,
            double y,
            double z,
            double radius) {
        String method = "TestTickContext.primed_block_count";
        if (!requireTickContext(method, contextId)) return 0.0;
        return withPrimed(
                method,
                "level",
                levelId,
                (blocks, level) -> blocks.count(level, blockName, x, y, z, radius),
                0.0);
    }

    public static void TestTickContext_dispense(
            long contextId, long levelId, double x, double y, double z, double face) {
        String method = "TestTickContext.dispense";
        if (!requireTickContext(method, contextId)) return;
        worldChanged();
        withPrimed(
                method,
                "level",
                levelId,
                (blocks, level) -> {
                    blocks.dispense(level, x, y, z, (int) face);
                    return null;
                },
                null);
    }

    public static void TestTickContext_shoot_arrow(
            long contextId, long levelId, double x, double y, double z, boolean burning) {
        String method = "TestTickContext.shoot_arrow";
        if (!requireTickContext(method, contextId)) return;
        worldChanged();
        withPrimed(
                method,
                "level",
                levelId,
                (blocks, level) -> {
                    blocks.shootArrow(level, x, y, z, burning);
                    return null;
                },
                null);
    }

    public static void BlockPlaceContext_refuse(long contextId) {
        withEntity(
                "BlockPlaceContext.refuse",
                "context",
                contextId,
                context -> ((GrugBlockEvents.PlaceContext) context).refused = true);
    }

    public static long TestTickContext_find_mob(
            long contextId, long levelId, double x, double y, double z, double radius) {
        String method = "TestTickContext.find_mob";
        if (!requireTickContext(method, contextId)) return 0L;
        return withEntity(
                method,
                "level",
                levelId,
                level -> {
                    GrugEntityAccess access = entityAccess(method);
                    return access == null
                            ? 0L
                            : entityOption(
                                    GrugEntityType.Entity, access.findMob(level, x, y, z, radius));
                },
                0L);
    }

    public static void TestTickContext_attack_entity(long contextId, long playerId, long entityId) {
        String method = "TestTickContext.attack_entity";
        if (!requireTickContext(method, contextId)) return;
        worldChanged();
        withEntity(
                method,
                "player",
                playerId,
                player ->
                        withEntity(
                                method,
                                "entity",
                                entityId,
                                entity -> {
                                    GrugEntityAccess access = entityAccess(method);
                                    if (access != null) access.attack(player, entity);
                                }));
    }

    public static double TestTickContext_sheep_color(long contextId, long entityId) {
        String method = "TestTickContext.sheep_color";
        if (!requireTickContext(method, contextId)) return -1.0;
        return withEntity(
                method,
                "entity",
                entityId,
                entity -> {
                    GrugEntityAccess access = entityAccess(method);
                    return access == null ? -1.0 : (double) access.sheepColor(entity);
                },
                -1.0);
    }

    public static void TestTickContext_mine_block(
            long contextId, long levelId, double x, double y, double z) {
        String method = "TestTickContext.mine_block";
        if (!requireTickContext(method, contextId)) return;
        worldChanged();
        withEntity(
                method,
                "level",
                levelId,
                level -> {
                    GrugEntityAccess access = entityAccess(method);
                    if (access == null) return;
                    access.mineBlock(
                            GrugCore.getAdapter().testPlayer(),
                            level,
                            (int) Math.floor(x),
                            (int) Math.floor(y),
                            (int) Math.floor(z));
                });
    }

    private static <T> T withWorld(
            String method,
            String kind,
            long id,
            BiFunction<GrugWorldAccess, Object, T> use,
            T missing) {
        return withEntity(
                method,
                kind,
                id,
                object -> {
                    GrugWorldAccess access = worldAccess(method);
                    return access == null ? missing : use.apply(access, object);
                },
                missing);
    }

    private static void changeWorld(
            String method, String kind, long id, BiConsumer<GrugWorldAccess, Object> change) {
        worldChanged();
        withWorld(
                method,
                kind,
                id,
                (access, object) -> {
                    change.accept(access, object);
                    return null;
                },
                null);
    }

    /** Whether {@code value} is a whole number from 0 to {@code max}, reporting it when not. */
    private static boolean wholeUpTo(String method, String what, double value, int max) {
        if (value >= 0 && value <= max && value == Math.floor(value)) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The "
                        + what
                        + " has to be a whole number from 0 to "
                        + max
                        + ", and was "
                        + value
                        + ".");
        return false;
    }

    public static boolean is_plain_opaque_block(long itemId) {
        return withWorld(
                "is_plain_opaque_block",
                "item",
                itemId,
                GrugWorldAccess::isPlainOpaqueBlock,
                false);
    }

    public static String Level_item_block(long levelId, long itemId, double damage) {
        return withWorld(
                "Level.item_block",
                "item",
                itemId,
                (access, item) -> access.itemBlock(item, (int) damage),
                "");
    }

    public static void Level_break_block(long levelId, double x, double y, double z) {
        changeWorld(
                "Level.break_block",
                "level",
                levelId,
                (access, level) -> access.breakBlock(level, x, y, z));
    }

    public static double Level_get_block_hardness(long levelId, double x, double y, double z) {
        return withWorld(
                "Level.get_block_hardness",
                "level",
                levelId,
                (access, level) -> access.blockHardness(level, x, y, z),
                0.0);
    }

    public static double Level_get_explosion_resistance(
            long levelId, double x, double y, double z) {
        return withWorld(
                "Level.get_explosion_resistance",
                "level",
                levelId,
                (access, level) -> access.explosionResistance(level, x, y, z),
                0.0);
    }

    public static double Level_get_block_metadata(long levelId, double x, double y, double z) {
        return withWorld(
                "Level.get_block_metadata",
                "level",
                levelId,
                (access, level) -> (double) access.blockMetadata(level, x, y, z),
                0.0);
    }

    public static void Level_set_block_metadata(
            long levelId, double x, double y, double z, double value) {
        if (!wholeUpTo("Level.set_block_metadata", "value", value, 15)) return;
        changeWorld(
                "Level.set_block_metadata",
                "level",
                levelId,
                (access, level) -> access.setBlockMetadata(level, x, y, z, (int) value));
    }

    public static double Level_get_ground_level(long levelId) {
        return withWorld(
                "Level.get_ground_level",
                "level",
                levelId,
                (access, level) -> (double) access.groundLevel(level),
                0.0);
    }

    public static double Level_get_height(long levelId, double x, double z) {
        return withWorld(
                "Level.get_height",
                "level",
                levelId,
                (access, level) -> (double) access.height(level, x, z),
                0.0);
    }

    public static long Level_get_item_entity(
            long levelId, double x, double y, double z, double radius, double index) {
        return withWorld(
                "Level.get_item_entity",
                "level",
                levelId,
                (access, level) -> {
                    Object entity =
                            index >= 0 && index == Math.floor(index)
                                    ? access.itemEntityAt(level, x, y, z, radius, (int) index)
                                    : null;
                    return entityOption(GrugEntityType.ItemEntity, entity);
                },
                0L);
    }

    public static long Level_get_player(long levelId, String name) {
        return withWorld(
                "Level.get_player",
                "level",
                levelId,
                (access, level) -> entityOption(GrugEntityType.Player, access.player(level, name)),
                0L);
    }

    public static double Level_get_redstone_output(
            long levelId, double x, double y, double z, double face) {
        if (!wholeUpTo("Level.get_redstone_output", "face", face, 5)) return 0;
        return withWorld(
                "Level.get_redstone_output",
                "level",
                levelId,
                (access, level) -> (double) access.redstoneOutput(level, x, y, z, (int) face),
                0.0);
    }

    public static boolean Level_is_side_solid(
            long levelId, double x, double y, double z, double face) {
        if (!wholeUpTo("Level.is_side_solid", "face", face, 5)) return false;
        return withWorld(
                "Level.is_side_solid",
                "level",
                levelId,
                (access, level) -> access.isSideSolid(level, x, y, z, (int) face),
                false);
    }

    public static void BlockEntity_set_light(long blockEntityId, double value) {
        String method = "BlockEntity.set_light";
        if (!wholeUpTo(method, "value", value, 15)) return;
        worldChanged();
        GrugWorldAccess access = worldAccess(method);
        if (access == null) return;
        access.setLight(HostFunctionHelpers.resolveBlockEntity(blockEntityId), (int) value);
    }

    public static void BlockEntity_set_redstone_output(
            long blockEntityId, double face, double strength) {
        String method = "BlockEntity.set_redstone_output";
        if (!wholeUpTo(method, "face", face, 5) || !wholeUpTo(method, "strength", strength, 15)) {
            return;
        }
        worldChanged();
        GrugWorldAccess access = worldAccess(method);
        if (access == null) return;
        access.setRedstoneOutput(
                HostFunctionHelpers.resolveBlockEntity(blockEntityId), (int) face, (int) strength);
    }

    public static boolean Level_swap_region(
            long levelId,
            long storeId,
            double sizeX,
            double sizeY,
            double sizeZ,
            double x,
            double y,
            double z) {
        String method = "Level.swap_region";
        for (double size : new double[] {sizeX, sizeY, sizeZ}) {
            if (!(size >= 1 && size == Math.floor(size))) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        method
                                + ": Each size has to be a whole number of at least 1, and one was "
                                + size
                                + ".");
                return false;
            }
        }
        worldChanged();
        return withWorld(
                method,
                "level",
                levelId,
                (access, level) ->
                        withStore(
                                method,
                                storeId,
                                store ->
                                        swapRegion(
                                                access,
                                                level,
                                                store,
                                                new int[] {(int) sizeX, (int) sizeY, (int) sizeZ},
                                                new double[] {x, y, z}),
                                false),
                false);
    }

    /**
     * Trades the level's cuboid for the region the store holds, or for air when it holds none. The
     * blocks are the records of "blocks" in x, then y, then z order.
     */
    private static boolean swapRegion(
            GrugWorldAccess access, Object level, GrugStore store, int[] size, double[] from) {
        double[] stored = {
            store.getNumber("size_x"), store.getNumber("size_y"), store.getNumber("size_z")
        };
        boolean empty = stored[0] == 0 && stored[1] == 0 && stored[2] == 0;
        if (!empty && (stored[0] != size[0] || stored[1] != size[1] || stored[2] != size[2])) {
            return false;
        }
        int volume = size[0] * size[1] * size[2];
        if (!empty && store.listSize("blocks") != volume) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Level.swap_region: The store holds "
                            + (int) store.listSize("blocks")
                            + " blocks and its size needs "
                            + volume
                            + ".");
            return false;
        }
        String[] incoming = new String[volume];
        for (int i = 0; i < volume; i++) {
            incoming[i] = empty ? "minecraft:air" : store.getListText("blocks", i, "block");
        }
        String[] outgoing = new String[volume];
        for (int i = 0; i < volume; i++) {
            double[] at = cell(size, from, i);
            outgoing[i] = GrugCore.getAdapter().getBlock(level, at[0], at[1], at[2]);
        }
        for (int i = 0; i < volume; i++) {
            double[] at = cell(size, from, i);
            if (!access.swapInBlock(level, at[0], at[1], at[2], incoming[i])) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr, "Level.swap_region: Could not resolve block " + incoming[i]);
            }
        }
        store.remove("blocks");
        for (int i = 0; i < volume; i++) {
            store.listAppend("blocks");
            store.setListNumber("blocks", i, "ox", i / (size[1] * size[2]));
            store.setListNumber("blocks", i, "oy", i / size[2] % size[1]);
            store.setListNumber("blocks", i, "oz", i % size[2]);
            store.setListText("blocks", i, "block", outgoing[i]);
        }
        store.setNumber("size_x", size[0]);
        store.setNumber("size_y", size[1]);
        store.setNumber("size_z", size[2]);
        return true;
    }

    private static double[] cell(int[] size, double[] from, int index) {
        return new double[] {
            from[0] + index / (size[1] * size[2]),
            from[1] + index / size[2] % size[1],
            from[2] + index % size[2]
        };
    }

    public static <T> void print(T a) {
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.add(HostFunctionHelpers.prettyFormat(a));
        }
    }

    public static <T, U> void print2(T a, U b) {
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.add(
                    HostFunctionHelpers.prettyFormat(a)
                            + " "
                            + HostFunctionHelpers.prettyFormat(b));
        }
    }

    public static <T, U, V> void print3(T a, U b, V c) {
        synchronized (GrugErrors.printQueue) {
            GrugErrors.printQueue.add(
                    HostFunctionHelpers.prettyFormat(a)
                            + " "
                            + HostFunctionHelpers.prettyFormat(b)
                            + " "
                            + HostFunctionHelpers.prettyFormat(c));
        }
    }

    public static long resource_location(String resourceLocationString) {
        return GrugEntities.addEntity(
                GrugEntityType.ResourceLocation,
                GrugCore.getAdapter().createResourceLocation(resourceLocationString));
    }

    public static void BlockInitContext_set_block_entity(long contextId, String entityString) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_block_entity", contextId);
        if (block == null) return;

        String cleanName = entityString.substring(entityString.lastIndexOf(':') + 1);

        if (!GrugEntities.entityFileIdsByName.containsKey(cleanName)) {
            // A bounded defect: the block still loads, without a block entity, and the report
            // names the block and the script it asked for.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_block_entity: Block entity script '"
                            + entityString
                            + "' does not exist.");
            return;
        }

        block.blockEntityString = entityString;
    }

    /**
     * Whether {@code contextId} is the context of the pass that is open right now.
     *
     * <p>A context is only valid while the export it was passed to is running. The engine makes a
     * fresh one for every pass and destroys it when the pass closes, so a script that saves it in a
     * member variable holds either a context that no longer exists or one from an earlier pass.
     * Either way what it drew no longer belongs to any pass, and silently ignoring it would leave
     * the author with a shape that is missing a piece and no line saying why.
     *
     * <p>Reported as a mod-tree defect rather than a host function error: a context used outside
     * its call is a mistake in the mod, not a call that a game refused. The report names the method
     * and the rule, and the run fails on it.
     */
    private static boolean requireContext(String method, long contextId) {
        return requireContext(method, "render", contextId, GrugRenderPass.context());
    }

    /** The same rule for the context a test's {@code tick()} was passed. */
    private static boolean requireTickContext(String method, long contextId) {
        return requireContext(method, "tick", contextId, GrugTestState.tickContext());
    }

    /** The same rule for the context a test's {@code init()} was passed. */
    private static boolean requireInitContext(String method, long contextId) {
        return requireContext(method, "init", contextId, GrugTestState.initContext());
    }

    /** The same rule for the context a block's {@code display_tick()} was passed. */
    private static boolean requireDisplayTickContext(String method, long contextId) {
        return requireContext(method, "display_tick", contextId, GrugDisplayTicks.context());
    }

    /** The same rule for the context a block's {@code shape()} was passed. */
    private static boolean requireShapeContext(String method, long contextId) {
        return requireContext(method, "shape", contextId, GrugShapes.context());
    }

    /** The same rule for the context a block entity's {@code render_bounds()} was passed. */
    private static boolean requireBoundsContext(String method, long contextId) {
        return requireContext(method, "render_bounds", contextId, GrugRenderPass.boundsContext());
    }

    private static boolean requireContext(
            String method, String kind, long contextId, Object openContext) {
        GrugObject object = GrugEntities.entityData.get(contextId);
        if (object != null && openContext != null && object.object == openContext) {
            return true;
        }
        reportRefusedContext(method, kind);
        return false;
    }

    private static void reportRefusedContext(String method, String kind) {
        GrugModTreeDefect.report(
                method
                        + ": A "
                        + kind
                        + " context is only valid while the export it was passed to is"
                        + " running. A context saved in a member variable and used later is"
                        + " refused.");
    }

    /**
     * The same rule for the context an overlay's {@code render()} was passed.
     *
     * <p>The kind is checked before the id is: a render method called during a click pass, even
     * with the click pass's own context, is refused, because the two passes carry different state
     * and the render methods would answer a click's geometry as if it were a frame's.
     */
    private static boolean requireOverlayRenderContext(String method, long contextId) {
        if (!GrugOverlay.isRender()) {
            reportRefusedContext(method, "render");
            return false;
        }
        return requireContext(method, "render", contextId, GrugOverlay.context());
    }

    /** The same rule for the context an overlay's {@code click()} was passed. */
    private static boolean requireOverlayClickContext(String method, long contextId) {
        if (!GrugOverlay.isClick()) {
            reportRefusedContext(method, "click");
            return false;
        }
        return requireContext(method, "click", contextId, GrugOverlay.context());
    }

    /** The same rule for the context an overlay's {@code scroll()} was passed. */
    private static boolean requireOverlayScrollContext(String method, long contextId) {
        if (!GrugOverlay.isScroll()) {
            reportRefusedContext(method, "scroll");
            return false;
        }
        return requireContext(method, "scroll", contextId, GrugOverlay.context());
    }

    public static void RenderContext_draw_box(
            long contextId, double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!requireContext("RenderContext.draw_box", contextId)) return;

        if (!GrugRenderPass.record(x1, y1, z1, x2, y2, z2)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "RenderContext.draw_box: The box was not recorded. Its corners have to be the"
                        + " right way round: the first of each pair is the near corner and must be"
                        + " no greater than the second, so draw_box(0, 0, 0, 1, 1, 1) and not"
                        + " draw_box(1, 0, 0, 0, 1, 1).");
        }
    }

    public static void RenderContext_draw_block_box(
            long contextId,
            long itemId,
            double damage,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2) {
        String method = "RenderContext.draw_block_box";
        if (!requireContext(method, contextId) || !requireBlockBoxes(method)) return;
        withEntity(
                method,
                "item",
                itemId,
                item -> {
                    Object block = GrugCore.getAdapter().blockOfItem(item);
                    if (block == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, method + ": The item has no block form.");
                    } else if (!GrugRenderPass.recordBlockBox(
                            block, (int) damage, x1, y1, z1, x2, y2, z2)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method
                                        + ": The box was not recorded. Its corners have to be the"
                                        + " right way round.");
                    }
                });
    }

    public static void RenderContext_draw_decal(
            long contextId,
            String texture,
            double face,
            double u,
            double v,
            double half,
            double inset,
            long colorId,
            boolean glowing) {
        String method = "RenderContext.draw_decal";
        if (!requireContext(method, contextId) || !requireBlockBoxes(method)) return;
        if (face < 0 || face > 5 || face != Math.floor(face)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": " + face + " is not a face from 0 to 5.");
            return;
        }
        int assets = texture.startsWith("assets/") ? 0 : texture.indexOf("/assets/") + 1;
        String reference = GrugModels.textureReference(texture.substring(assets));
        if (reference == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": " + texture + " is not a PNG under assets/.");
            return;
        }
        withEntity(
                method,
                "color",
                colorId,
                color -> {
                    if (!GrugRenderPass.recordDecal(
                            reference,
                            (int) face,
                            u,
                            v,
                            half,
                            inset,
                            ((Color) color).getRGB(),
                            glowing)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, method + ": It is only legal in render().");
                    }
                });
    }

    private static boolean requireBlockBoxes(String method) {
        if (GrugCore.getAdapter().drawsBlockBoxesAndDecals()) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
        return false;
    }

    public static void RenderContext_set_model_texture(long contextId, String key, String texture) {
        String method = "RenderContext.set_model_texture";
        if (!requireContext(method, contextId)) return;
        // A resource string arrives with its mod's directory in front of assets/.
        int assets = texture.startsWith("assets/") ? 0 : texture.indexOf("/assets/") + 1;
        if (!texture.startsWith("assets/", assets) || !texture.endsWith(".png")) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": " + texture + " is not a PNG under assets/.");
            return;
        }
        String reference = GrugModels.textureReference(texture.substring(assets));
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), texture);
        if (reference == null || file == null || !file.isFile()) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": There is no texture at " + texture + ".");
            return;
        }
        GrugRenderPass.setModelTexture(key, reference);
    }

    public static void RenderContext_set_full_bright(long contextId, boolean full) {
        if (!requireContext("RenderContext.set_full_bright", contextId)) return;
        GrugRenderPass.setFullBright(full);
    }

    /**
     * Draws a model JSON's elements, each face with the texture the model names for it, turned
     * about the block's centre by multiples of 90 degrees, which is how a model renderer faces one
     * set of boxes six ways. The model is read with {@link GrugModels}, which every loader draws
     * from, and what can go wrong is decided there and in {@link GrugRenderPass}, where a Java test
     * reaches it.
     */
    public static void RenderContext_draw_model(
            long contextId,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        if (!requireContext("RenderContext.draw_model", contextId)) return;

        String problem =
                GrugRenderPass.recordModel(
                        GrugCore.getAdapter().getGrugModsDirectory(),
                        modelPath,
                        xDegrees,
                        yDegrees,
                        zDegrees,
                        dx,
                        dy,
                        dz);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "RenderContext.draw_model: " + problem);
        }
    }

    /**
     * Draws a model JSON's elements for this frame, each face with the texture the model names for
     * it, turned and moved the same way as {@link #RenderContext_draw_model} does.
     *
     * <p>The faces are drawn on top of the chunk geometry every frame, so they are placed
     * separately from the chunk's mesh, which is what a part that moves every tick needs: a
     * renderer that draws its vertices near the block matches a reference that draws it from a
     * block entity renderer, where a baked vertex sits at the block's place in the world. Nothing
     * here is lit by the world's direction: a model drawn this way is drawn at full brightness, the
     * way a reference that draws its own block entity with OpenGL lighting off draws it.
     */
    public static void RenderFrameContext_draw_model(
            long contextId,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        if (!requireContext("RenderFrameContext.draw_model", contextId)) return;

        String problem =
                GrugRenderPass.recordFrameModel(
                        GrugCore.getAdapter().getGrugModsDirectory(),
                        modelPath,
                        xDegrees,
                        yDegrees,
                        zDegrees,
                        dx,
                        dy,
                        dz);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderFrameContext.draw_model: " + problem);
        }
    }

    /**
     * Draws one stack the way the game draws a dropped item, on top of the chunk geometry, for this
     * frame.
     *
     * <p>A stack has to be drawn this way rather than with draw_box because a dropped item's flat
     * sprite turns to face the camera every frame, and a chunk pass bakes its geometry once. The
     * loader decides what the item looks like, because that is the game's own dropped-item drawing;
     * what is decided here is that the call is legal and that its numbers are usable. See the
     * {@code mod_api.json} description for what is drawn.
     */
    public static void RenderFrameContext_draw_item(
            long contextId,
            long itemId,
            double damage,
            double count,
            double x,
            double y,
            double z) {
        if (!requireContext("RenderFrameContext.draw_item", contextId)) return;

        String problem = GrugItemDraw.problem(damage, count, x, y, z);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderFrameContext.draw_item: " + problem);
            return;
        }

        withEntity(
                "RenderFrameContext.draw_item",
                "item",
                itemId,
                item -> GrugRenderPass.recordItem(item, (int) damage, (int) count, x, y, z));
    }

    /**
     * Draws a box with one of the mod's own textures, on top of the chunk geometry, for this frame,
     * the way the reference's {@code RenderEntityBlock} draws a block entity's boxes.
     *
     * <p>The texture is resolved here rather than in the loader, so a texture no mod ships is
     * reported at the call that named it instead of at a frame that quietly left it out. What the
     * loader draws is the box split into unit cubes with the game's own brightness, which the
     * {@code mod_api.json} description says.
     */
    public static void RenderFrameContext_draw_box(
            long contextId,
            String texture,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2) {
        if (!requireContext("RenderFrameContext.draw_box", contextId)) return;

        String problem = boxTextureProblem(texture);
        if (problem == null) {
            problem = GrugRenderPass.recordBox(texture, x1, y1, z1, x2, y2, z2);
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderFrameContext.draw_box: " + problem);
        }
    }

    /**
     * What is wrong with a {@code draw_box} texture, or null when a mod ships it as a readable PNG.
     *
     * <p>The compiler rewrites {@code r"assets/..."} to {@code <mod>/assets/...}, so the resource
     * names its mod first and joining it onto the mods directory finds the file. The texture has to
     * be a PNG under that mod's {@code textures/block}, which is the tree every loader's block
     * atlas is stitched from, so one path draws the same box on all of them instead of being drawn
     * by the four older loaders and dropped by 1.20.6. A path outside the assets tree, a link that
     * points out of it, a file no mod ships, a name a resource path refuses, and a file that is not
     * a PNG this game can read are all reported and drawn as nothing, which is the answer {@link
     * #overlayTextureFile} and {@link GrugPngSize} already give for an overlay's own texture. The
     * whole image is decoded once here as well, because a header alone does not prove the data, and
     * a loader that decodes it later would abort its frame instead of leaving the box out.
     */
    private static String boxTextureProblem(String texture) {
        String path = texture.replace('\\', '/');
        if (pathEscapesAssets(path)) {
            return "The texture "
                    + texture
                    + " climbs out of the assets tree, and a texture has"
                    + " to be a file inside a mod's assets/ directory.";
        }
        int assets = path.indexOf("/assets/");
        if (assets <= 0) {
            return "The texture " + texture + " is not a file under assets/.";
        }
        String resource = path.substring(assets + "/assets/".length());
        int namespace = resource.indexOf('/');
        if (namespace <= 0 || !resource.startsWith("textures/block/", namespace + 1)) {
            return "The texture "
                    + texture
                    + " is not a PNG under a mod's textures/block, which is the tree a block atlas"
                    + " is stitched from.";
        }
        String refused = resourceCharacterProblem(texture, resource);
        if (refused != null) {
            return refused;
        }
        File file = overlayTextureFile(path);
        if (file == null) {
            return "The texture " + texture + " is not a file the mod ships.";
        }
        if (GrugPngSize.of(file) == null) {
            return "The texture " + texture + " is not a PNG this game can read.";
        }
        if (GrugPngImage.decode(file) == null) {
            return "The texture " + texture + " is not a PNG this game can decode.";
        }
        return null;
    }

    /**
     * Draws a liquid's own still texture on a box, on top of the chunk geometry, for this frame.
     *
     * <p>The texture belongs to the game, not to the mod, so a loader looks the liquid up in its
     * own tables; what is decided here is that the call is legal, that the name is a liquid and
     * that the box is the right way round. See the {@code mod_api.json} description for what is
     * drawn.
     */
    public static void RenderFrameContext_draw_liquid(
            long contextId,
            String liquid,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2) {
        if (!requireContext("RenderFrameContext.draw_liquid", contextId)) return;

        String canonical = requireLiquid("RenderFrameContext.draw_liquid", liquid);
        if (canonical == null) return;

        String problem = GrugRenderPass.recordLiquid(canonical, x1, y1, z1, x2, y2, z2);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderFrameContext.draw_liquid: " + problem);
        }
    }

    /**
     * How much of the current tick has already elapsed, from 0 up to but not including 1, for this
     * frame.
     *
     * <p>A chunk pass runs once per rebuild rather than once per frame, so it has no frame fraction
     * to answer.
     */
    public static double RenderFrameContext_partial_tick(long contextId) {
        if (!requireContext("RenderFrameContext.partial_tick", contextId)) return 0.0;

        return GrugRenderPass.partialTick();
    }

    /**
     * The direction the camera looks in, in degrees, for this frame: the game's own yaw, so 0 looks
     * towards positive z, 90 towards negative x, and it increases clockwise seen from above.
     */
    public static double RenderFrameContext_camera_yaw(long contextId) {
        if (!requireContext("RenderFrameContext.camera_yaw", contextId)) return 0.0;

        return GrugRenderPass.cameraYaw();
    }

    /**
     * Declares one box of the volume the frame pass covers, on the context {@code render_bounds()}
     * was passed, while that call is running.
     *
     * <p>The box is in the block's own coordinates, measured the same way as RenderContext.draw_box
     * and RenderFrameContext.draw_box: from the block's minimum corner, and nothing clips it, so a
     * mark can cover the area it surrounds. Every declared box joins one union, and the loader runs
     * the frame pass while any part of that union is in view, so a block that draws several
     * separate volumes declares each and is culled on all of them together.
     *
     * <p>What the declaration says is what the frame pass draws, no more and no less: declaring
     * nothing means the frame pass is not run, and declaring a volume larger than what is drawn
     * only costs a frame pass. The first of each pair has to be the near corner, `x1 <= x2`, `y1 <=
     * y2` and `z1 <= z2`, and every corner has to be a finite number; a call that breaks either
     * rule is reported and nothing is declared, for the reason RenderContext.draw_box gives. A
     * context saved for later is refused, because its declaration would no longer belong to any
     * pass.
     */
    public static void RenderBoundsContext_declare(
            long contextId, double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!requireBoundsContext("RenderBoundsContext.declare", contextId)) return;

        String problem = GrugRenderPass.declareBounds(x1, y1, z1, x2, y2, z2);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderBoundsContext.declare: " + problem);
        }
    }

    /**
     * The screen geometry and mouse position an overlay's render() or click() is asked about, and
     * the two draws a render pass records.
     *
     * <p>The geometry is the screen's and the GUI's own, in pixels from the window's top-left,
     * which is the same measure the game gives the mouse. The overlay lays its grid out itself from
     * these numbers, so the constants live in the mod rather than in every loader.
     */
    public static double OverlayRenderContext_screen_width(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.screen_width", contextId))
            return 0.0;
        return GrugOverlay.screenWidth();
    }

    public static double OverlayRenderContext_screen_height(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.screen_height", contextId))
            return 0.0;
        return GrugOverlay.screenHeight();
    }

    public static double OverlayRenderContext_gui_left(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.gui_left", contextId)) return 0.0;
        return GrugOverlay.guiLeft();
    }

    public static double OverlayRenderContext_gui_top(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.gui_top", contextId)) return 0.0;
        return GrugOverlay.guiTop();
    }

    public static double OverlayRenderContext_gui_width(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.gui_width", contextId)) return 0.0;
        return GrugOverlay.guiWidth();
    }

    public static double OverlayRenderContext_gui_height(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.gui_height", contextId)) return 0.0;
        return GrugOverlay.guiHeight();
    }

    public static double OverlayRenderContext_mouse_x(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.mouse_x", contextId)) return 0.0;
        return GrugOverlay.mouseX();
    }

    public static double OverlayRenderContext_screen_serial(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.screen_serial", contextId)) {
            return 0.0;
        }
        return GrugOverlay.screenSerial();
    }

    public static double OverlayRenderContext_mouse_y(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.mouse_y", contextId)) return 0.0;
        return GrugOverlay.mouseY();
    }

    /**
     * The width the game's own font draws {@code text} at, which a screen centres or right-aligns
     * its labels with. It measures rather than draws, so it is legal in any frame of the pass.
     */
    public static double OverlayRenderContext_text_width(long contextId, String text) {
        if (!requireOverlayRenderContext("OverlayRenderContext.text_width", contextId)) return 0.0;
        return GrugCore.getAdapter().textWidth(text == null ? "" : text);
    }

    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayRenderContext_draw_item(
            long contextId, long itemId, double count, double x, double y) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_item", contextId)) return;

        String problem = overlayItemProblem(count, x, y);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_item: " + problem);
            return;
        }

        withEntity(
                "OverlayRenderContext.draw_item",
                "item",
                itemId,
                item -> GrugOverlay.recordItem(item, (int) count, x, y));
    }

    /** Why draw_item refuses this stack, or null when it can record the icon. */
    static String overlayItemProblem(double count, double x, double y) {
        if (!Double.isFinite(count)
                || count != Math.rint(count)
                || count < 0
                || count > Integer.MAX_VALUE) {
            return "The count has to be a whole number from 0 to 2147483647, and was "
                    + count
                    + ".";
        }
        return overlayPositionProblem(x, y);
    }

    /** Why a call that places something at one screen pixel refuses it, or null. */
    static String overlayPositionProblem(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return "The position has to be finite, and was " + x + ", " + y + ".";
        }
        return null;
    }

    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayRenderContext_draw_text(
            long contextId, String text, double x, double y, long colorId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_text", contextId)) return;

        String problem = overlayPositionProblem(x, y);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_text: " + problem);
            return;
        }

        withEntity(
                "OverlayRenderContext.draw_text",
                "color",
                colorId,
                color -> GrugOverlay.recordText(text, x, y, ((Color) color).getRGB()));
    }

    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayRenderContext_draw_box(
            long contextId, double x1, double y1, double x2, double y2) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_box", contextId)) return;

        String problem = overlayBoxProblem(x1, y1, x2, y2);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_box: " + problem);
            return;
        }

        GrugOverlay.recordBox(x1, y1, x2, y2);
    }

    /** Why draw_box refuses this box, or null when it can record the highlight. */
    static String overlayBoxProblem(double x1, double y1, double x2, double y2) {
        if (!Double.isFinite(x1)
                || !Double.isFinite(y1)
                || !Double.isFinite(x2)
                || !Double.isFinite(y2)) {
            return "The box was not recorded. Its corners have to be finite, and were "
                    + x1
                    + ", "
                    + y1
                    + ", "
                    + x2
                    + ", "
                    + y2
                    + ".";
        }
        if (x1 > x2 || y1 > y2) {
            return "The box was not recorded. Its corners have to be the right way round: the"
                    + " first of each pair is the near corner and must be no greater than the"
                    + " second.";
        }
        return null;
    }

    /**
     * Fills a rectangle with one flat colour, the reference's way of dimming the window behind a
     * recipe screen.
     *
     * <p>The fill goes in before everything else the pass draws, whatever order the script recorded
     * it in, so it is a backdrop: a texture, an item, a text or a highlight lies over it. Its
     * colour is the script's, alpha included, so 255 hides what is under it and a lower alpha
     * shades it.
     */
    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayRenderContext_draw_fill(
            long contextId, double x1, double y1, double x2, double y2, long colorId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_fill", contextId)) return;

        String problem = overlayBoxProblem(x1, y1, x2, y2);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_fill: " + problem);
            return;
        }

        withEntity(
                "OverlayRenderContext.draw_fill",
                "color",
                colorId,
                color -> GrugOverlay.recordFill(x1, y1, x2, y2, ((Color) color).getARGB()));
    }

    /**
     * Why a texture the script named cannot be drawn, or null when a mod ships it as a readable
     * PNG.
     *
     * <p>A mod names a texture the way {@code GUI.open} names a background, a path under its own
     * {@code assets} directory, and the loader binds that image at its whole tile. A name no mod
     * ships would draw the game's missing-texture checkerboard, which is a mod-tree defect rather
     * than a look, so it is reported instead.
     *
     * <p>The name is checked here rather than when a loader binds it, because 1.20.6 builds a
     * {@code ResourceLocation} from the part after {@code /assets/} during the overlay render
     * event, and a character that location refuses throws on the render thread instead of failing
     * the call. The older loaders would accept such a name, but the same API serves every mod, so a
     * name the newest version cannot draw is refused on all five (#2097).
     */
    static String overlayTextureProblem(String path) {
        if (path == null || path.isEmpty()) {
            return "No texture was named.";
        }
        if (pathEscapesAssets(path.replace('\\', '/'))) {
            return "The texture "
                    + path
                    + " climbs out of the assets tree, and a texture has to be"
                    + " a file inside a mod's assets/ directory.";
        }
        if (GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path)
                == null) {
            return "The texture "
                    + path
                    + " is not under a mod's assets directory, and an overlay texture has to be"
                    + " a file inside one.";
        }
        if (!path.endsWith(".png")) {
            return "The texture " + path + " is not a PNG.";
        }
        File file = overlayTextureFile(path);
        if (file == null) {
            return "No mod ships the texture " + path + ".";
        }
        int assets = path.indexOf("/assets/");
        String refused =
                resourceCharacterProblem(path, path.substring(assets + "/assets/".length()));
        if (refused != null) {
            return refused;
        }
        if (GrugPngSize.of(file) == null) {
            return "The texture " + path + " is not a PNG this game can read.";
        }
        return null;
    }

    /**
     * The characters a 1.20.6 resource path allows: the text {@link #refusedResourceCharacter}
     * looks a name's characters up in.
     */
    private static final String RESOURCE_PATH_CHARACTERS =
            "abcdefghijklmnopqrstuvwxyz0123456789/._-";

    /**
     * Why a texture path has a character this game's resource paths refuse, or null when it has
     * none.
     *
     * <p>1.20.6 builds a {@code ResourceLocation} from the part after {@code /assets/}, whose
     * namespace and path allow only lower case letters, digits, {@code _}, {@code -}, {@code .} and
     * {@code /}. A character outside that set throws on the render thread instead of failing the
     * call, so it is refused on every version.
     */
    private static String resourceCharacterProblem(String texture, String resource) {
        char refused = refusedResourceCharacter(resource);
        if (refused == 0) {
            return null;
        }
        return "The texture "
                + texture
                + " has the character '"
                + refused
                + "', which this game's resource paths refuse: a path may hold only lower case"
                + " letters, digits, '_', '-', '.' and '/'.";
    }

    /**
     * The first character in the resource part of a texture path, after its {@code /assets/}, that
     * 1.20.6 refuses, or {@code 0} when it refuses none.
     *
     * <p>The caller has already established that the path holds {@code /assets/}, since it is
     * called only once {@link GrugResourceIndex#assetsPath} or the texture's own path check has
     * found the resource part.
     */
    private static char refusedResourceCharacter(String resource) {
        for (int i = 0; i < resource.length(); i++) {
            char c = resource.charAt(i);
            if (RESOURCE_PATH_CHARACTERS.indexOf(c) < 0) {
                return c;
            }
        }
        return 0;
    }

    /**
     * The file a texture the script named is shipped in, or null when no mod has it.
     *
     * <p>The compiler rewrites a resource literal to the mod's own path, {@code
     * jei/assets/grug/textures/gui/example.png}, and refuses one that climbs out of the tree, so
     * the file is that path under the mods directory, the same way a loader finds the texture a
     * {@code GUI.open} named. The resolved file has to stay in that mod's own {@code assets} tree,
     * so a link that points out of it is refused as well.
     */
    static File overlayTextureFile(String path) {
        if (path == null || path.isEmpty()) {
            return null;
        }
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), path);
        return file != null && file.isFile() ? file : null;
    }

    /**
     * The largest width or height, in screen pixels, that one overlay texture may be drawn at.
     *
     * <p>An overlay draws in screen pixels, so an 8K display at the game's scale 1 is 7680 by 4320
     * and no box a GUI puts on the screen comes near 32768. A larger size is a mod's own arithmetic
     * gone wrong rather than a look, and a nine-slice over it would tile its middle band once per
     * image pixel until the render thread ran out of heap (#2096), so the size is refused.
     */
    static final int MAX_OVERLAY_TEXTURE_SIZE = 32768;

    /**
     * The most texture quads one overlay frame may draw, across every call it makes.
     *
     * <p>The pass records each quad as an object the render thread then draws, so the count is the
     * frame's allocation: a borderless 1x1 image over 10000 by 10000 is about 10^8 quads, which
     * allocates until the heap is gone (#2096). The bound is the frame's, not the call's, because a
     * script that draws a large slice in a loop spends it just as fast as one oversized call.
     * 262144 is 512 tiles a side, about 25 MB of quad objects, and it admits what a GUI really puts
     * on the screen with room to spare: a 20 by 20 bordered image over a full 4K window at the
     * game's scale 1 is 130351 quads. A call that asks for more than the frame has left is refused
     * rather than drawn.
     */
    static final long MAX_OVERLAY_FRAME_TEXTURE_QUADS = 262144L;

    /**
     * Whether a texture path climbs out of the mods tree, with a {@code ..} segment or an absolute
     * name.
     *
     * <p>The compiler rewrites a resource literal into a mod's own path and refuses one that climbs
     * out, so a script cannot normally name one of these. The check is here because the resource is
     * a string at runtime and the file is opened from it: a path that leaves the tree is a defect,
     * not a picture, and it must be refused rather than read.
     */
    private static boolean pathEscapesAssets(String path) {
        if (path.startsWith("/")) return true;
        // A drive letter is absolute on Windows, where the mods directory is joined the same way.
        if (path.length() >= 2 && path.charAt(1) == ':' && Character.isLetter(path.charAt(0))) {
            return true;
        }
        for (String segment : path.split("/")) {
            if (segment.equals("..")) return true;
        }
        return false;
    }

    /** Why a texture refuses this rectangle, or null when it can record the drawing. */
    static String overlayRectangleProblem(double x, double y, double width, double height) {
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            return "The texture was not recorded. Its position has to be finite, and was "
                    + x
                    + ", "
                    + y
                    + ".";
        }
        if (!Double.isFinite(width) || !Double.isFinite(height)) {
            return "The texture was not recorded. Its width and height have to be finite, and were "
                    + width
                    + ", "
                    + height
                    + ".";
        }
        if (!(width > 0.0) || !(height > 0.0)) {
            return "The texture was not recorded. Its width and height have to be positive, and"
                    + " were "
                    + width
                    + ", "
                    + height
                    + ".";
        }
        if (width > MAX_OVERLAY_TEXTURE_SIZE || height > MAX_OVERLAY_TEXTURE_SIZE) {
            return "The texture was not recorded. Its width and height have to be at most "
                    + MAX_OVERLAY_TEXTURE_SIZE
                    + " pixels, and were "
                    + width
                    + ", "
                    + height
                    + ".";
        }
        return null;
    }

    /**
     * Why a nine-slice refuses these borders, or null when they are whole pixels.
     *
     * <p>A border is cut from the image's own pixels, so a fraction of one cannot be expressed: the
     * reference takes ints, and a call that asks for part of a pixel is refused rather than
     * rounded.
     */
    static String overlayBorderProblem(double left, double right, double top, double bottom) {
        if (!wholePixel(left) || !wholePixel(right) || !wholePixel(top) || !wholePixel(bottom)) {
            return "The nine-slice was not recorded. Its borders have to be whole pixels no smaller"
                    + " than 0, and were "
                    + left
                    + ", "
                    + right
                    + ", "
                    + top
                    + ", "
                    + bottom
                    + ".";
        }
        return null;
    }

    /**
     * Why the borders leave the image no middle tile, or null when they do.
     *
     * <p>The sums are compared in long, so two borders cannot wrap to a negative int and pass. That
     * also catches a border whose double saturated the cast at the call site: such a border is
     * {@code Integer.MAX_VALUE}, which is at least any image's own int-sized dimension, so it
     * leaves no middle and is refused here (#2096).
     */
    static String overlayMiddleProblem(
            int left, int right, int top, int bottom, int textureWidth, int textureHeight) {
        if ((long) left + (long) right >= textureWidth) {
            return "The nine-slice was not recorded. Its left and right borders leave no middle"
                    + " column of a "
                    + textureWidth
                    + " pixel wide image, and were "
                    + left
                    + " and "
                    + right
                    + ".";
        }
        if ((long) top + (long) bottom >= textureHeight) {
            return "The nine-slice was not recorded. Its top and bottom borders leave no middle row"
                    + " of a "
                    + textureHeight
                    + " pixel high image, and were "
                    + top
                    + " and "
                    + bottom
                    + ".";
        }
        return null;
    }

    /**
     * How many quads a nine-slice draws, as the upper bound of what {@link GrugNineSlice} records:
     * four corners, the two horizontal bands tiled once per middle column, the two vertical bands
     * once per middle row, and the middle once per column and row, which is the tile arithmetic of
     * {@code GrugNineSlice.tile}. A border set that leaves no middle draws nothing.
     */
    static long overlayNineSliceQuadCount(
            double width,
            double height,
            int textureWidth,
            int textureHeight,
            int left,
            int right,
            int top,
            int bottom) {
        long middleWidth = (long) textureWidth - left - right;
        long middleHeight = (long) textureHeight - top - bottom;
        if (middleWidth <= 0 || middleHeight <= 0) {
            // A border this large leaves no middle, which the middle check refuses first, so only a
            // direct call gets here and it has nothing to tile.
            return 0L;
        }
        long columns = nineSliceBandTiles(width - left - right, middleWidth);
        long rows = nineSliceBandTiles(height - top - bottom, middleHeight);
        return 4L + 2L * columns + 2L * rows + columns * rows;
    }

    /**
     * Why a nine-slice whose quads are counted refuses to be drawn, or null when the frame has room
     * for them.
     *
     * <p>The count is worked out before the quads are allocated, and the frame's own total is what
     * is compared against, so a loop of slicing calls cannot spend more than one frame's budget
     * however each call looks on its own (#2096).
     */
    static String overlayNineSliceQuadsProblem(
            long recorded,
            long quads,
            double width,
            double height,
            int left,
            int right,
            int top,
            int bottom) {
        if (quads <= MAX_OVERLAY_FRAME_TEXTURE_QUADS - recorded) {
            return null;
        }
        return "The nine-slice was not recorded. It would draw up to "
                + quads
                + " quads, the pass has drawn "
                + recorded
                + " texture quads, and one overlay frame may draw at most "
                + MAX_OVERLAY_FRAME_TEXTURE_QUADS
                + " quads, over its "
                + width
                + " by "
                + height
                + " pixel rectangle with borders "
                + left
                + ", "
                + right
                + ", "
                + top
                + ", "
                + bottom
                + ".";
    }

    /**
     * Why a plain texture refuses to be recorded, or null when the frame has room for its one quad.
     */
    static String overlayTextureQuadsProblem(long recorded) {
        if (1L <= MAX_OVERLAY_FRAME_TEXTURE_QUADS - recorded) {
            return null;
        }
        return "The texture was not recorded. The pass has drawn "
                + recorded
                + " texture quads, and one overlay frame may draw at most "
                + MAX_OVERLAY_FRAME_TEXTURE_QUADS
                + "."
                + " A call that needs more of the frame than this has left is refused rather than"
                + " drawn.";
    }

    /**
     * How many tiles {@link GrugNineSlice} draws over one band of the length given, whose tile is
     * {@code tile} pixels long: the whole tiles the band holds, plus the partial tile its last one
     * can be, which its tile loop draws rather than dropping.
     *
     * <p>A band past the cap saturates there, so a caller that reached this before the size check
     * cannot wrap the product the counts are summed into.
     */
    private static long nineSliceBandTiles(double band, long tile) {
        if (!(band > 0.0)) {
            return 0L;
        }
        return Math.min((long) Math.ceil(band / (double) tile), MAX_OVERLAY_FRAME_TEXTURE_QUADS);
    }

    private static boolean wholePixel(double value) {
        return Double.isFinite(value) && value >= 0.0 && value == Math.rint(value);
    }

    /**
     * Draws one of the mod's textures, the whole image stretched over the rectangle given.
     *
     * <p>The reference reads its chrome from an atlas of its own; a grug mod ships a PNG beside its
     * code instead, so the loader binds that image at its whole tile and draws the one quad this
     * records.
     */
    public static void OverlayRenderContext_draw_texture(
            long contextId, String texture, double x, double y, double width, double height) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_texture", contextId)) return;

        String problem = overlayTextureProblem(texture);
        if (problem == null) {
            problem = overlayRectangleProblem(x, y, width, height);
        }
        if (problem == null) {
            problem = overlayTextureQuadsProblem(GrugOverlay.textureQuads());
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_texture: " + problem);
            return;
        }
        GrugOverlay.recordTextureQuads(1L);
        GrugOverlay.recordTexture(GrugScreenTexture.plain(texture, x, y, width, height));
    }

    /**
     * Draws one of the mod's textures nine-sliced, the reference's {@code
     * DrawableNineSliceTexture}.
     *
     * <p>The image's own size is read from the PNG rather than passed, so a call names only the
     * borders it cuts, and the geometry is the same on every loader: {@link GrugNineSlice} works
     * out the quads here, at the resolution the pass records, and the loader only binds the image.
     */
    public static void OverlayRenderContext_draw_nine_slice(
            long contextId,
            String texture,
            double x,
            double y,
            double width,
            double height,
            double left,
            double right,
            double top,
            double bottom) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_nine_slice", contextId)) return;

        // The whole problem check runs first, so the name's own refusal is the one reported rather
        // than a size null that the name caused; a nine-slice needs the image to know its tile
        // (#2097).
        String problem = overlayTextureProblem(texture);
        int[] size = problem == null ? GrugPngSize.of(overlayTextureFile(texture)) : null;
        if (problem == null) {
            problem = overlayRectangleProblem(x, y, width, height);
        }
        if (problem == null) {
            problem = overlayBorderProblem(left, right, top, bottom);
        }
        if (problem == null) {
            problem =
                    overlayMiddleProblem(
                            (int) left, (int) right, (int) top, (int) bottom, size[0], size[1]);
        }
        long quads = 0L;
        if (problem == null) {
            quads =
                    overlayNineSliceQuadCount(
                            width,
                            height,
                            size[0],
                            size[1],
                            (int) left,
                            (int) right,
                            (int) top,
                            (int) bottom);
            problem =
                    overlayNineSliceQuadsProblem(
                            GrugOverlay.textureQuads(),
                            quads,
                            width,
                            height,
                            (int) left,
                            (int) right,
                            (int) top,
                            (int) bottom);
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_nine_slice: " + problem);
            return;
        }
        GrugOverlay.recordTextureQuads(quads);
        GrugOverlay.recordTexture(
                GrugScreenTexture.nineSlice(
                        texture,
                        x,
                        y,
                        width,
                        height,
                        (int) left,
                        (int) right,
                        (int) top,
                        (int) bottom,
                        size[0],
                        size[1]));
    }

    /**
     * Records one tooltip for the render pass to draw, anchored at the screen pixel given.
     *
     * <p>The reference hides its hover highlight and shows the delete message in a tooltip while a
     * left click would delete the stack on the cursor, so this is how an overlay draws that
     * message: the game's own tooltip, in the loader's own version's look.
     */
    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayRenderContext_draw_tooltip(
            long contextId, String text, double x, double y) {
        if (!requireOverlayRenderContext("OverlayRenderContext.draw_tooltip", contextId)) return;

        String problem = overlayPositionProblem(x, y);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayRenderContext.draw_tooltip: " + problem);
            return;
        }

        GrugOverlay.recordTooltip(text, x, y);
    }

    /**
     * The item on the mouse cursor of the screen the frame is drawn on, if it holds one.
     *
     * <p>The reference reads the stack on the cursor while it draws, to decide whether a left click
     * on the slot under the mouse would delete it rather than give another one, so a render pass
     * can tell carrying from empty.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static long OverlayRenderContext_carried_item(long contextId) {
        if (!requireOverlayRenderContext("OverlayRenderContext.carried_item", contextId)) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        Object item = GrugCore.getAdapter().carriedItem();
        if (item == null) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        return GrugEntities.addEntity(
                GrugEntityType.Option,
                new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
    }

    public static double OverlayClickContext_screen_width(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.screen_width", contextId)) return 0.0;
        return GrugOverlay.screenWidth();
    }

    public static double OverlayClickContext_screen_height(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.screen_height", contextId)) return 0.0;
        return GrugOverlay.screenHeight();
    }

    public static double OverlayClickContext_gui_left(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.gui_left", contextId)) return 0.0;
        return GrugOverlay.guiLeft();
    }

    public static double OverlayClickContext_gui_top(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.gui_top", contextId)) return 0.0;
        return GrugOverlay.guiTop();
    }

    public static double OverlayClickContext_gui_width(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.gui_width", contextId)) return 0.0;
        return GrugOverlay.guiWidth();
    }

    public static double OverlayClickContext_gui_height(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.gui_height", contextId)) return 0.0;
        return GrugOverlay.guiHeight();
    }

    public static double OverlayClickContext_mouse_x(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.mouse_x", contextId)) return 0.0;
        return GrugOverlay.mouseX();
    }

    public static double OverlayClickContext_mouse_y(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.mouse_y", contextId)) return 0.0;
        return GrugOverlay.mouseY();
    }

    public static double OverlayClickContext_button(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.button", contextId)) return 0.0;
        return GrugOverlay.button();
    }

    public static boolean OverlayClickContext_shift(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.shift", contextId)) return false;
        return GrugOverlay.shift();
    }

    /**
     * The item on the mouse cursor of the screen the press is over, if it holds one. This is the
     * stack the reference deletes on a left click, so an overlay can tell carrying from empty
     * before it decides what the press does.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static long OverlayClickContext_carried_item(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.carried_item", contextId)) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        Object item = GrugCore.getAdapter().carriedItem();
        if (item == null) {
            return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(null));
        }
        return GrugEntities.addEntity(
                GrugEntityType.Option,
                new GrugOption(GrugEntities.addEntity(GrugEntityType.Item, item)));
    }

    /**
     * Clears the item on the mouse cursor of the screen the press is over. The reference deletes
     * the carried stack on a left click over its list rather than giving another item.
     */
    @GrugGenerated("asks the adapter about the game's own screen: a unit test has no game")
    public static void OverlayClickContext_delete_carried_item(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.delete_carried_item", contextId)) {
            return;
        }
        GrugCore.getAdapter().deleteCarriedItem();
        if (net.grug.minecraft.core.GrugControlClient.runActiveHere()) {
            // A client joined to a server that drives the run holds only a mirror of the cursor,
            // and a test reads the server's, so the server clears its own too (#1389).
            net.grug.minecraft.core.GrugControlClient.deleteCarriedOnServer();
        }
    }

    /** The same rule for the context an overlay's {@code key()} was passed. */
    private static boolean requireOverlayKeyContext(String method, long contextId) {
        if (!GrugOverlay.isKey()) {
            reportRefusedContext(method, "key");
            return false;
        }
        return requireContext(method, "key", contextId, GrugOverlay.context());
    }

    public static double OverlayKeyContext_key(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.key", contextId)) return 0.0;
        return GrugOverlay.keyCode();
    }

    public static double OverlayKeyContext_character(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.character", contextId)) return 0.0;
        return GrugOverlay.character();
    }

    public static boolean OverlayKeyContext_ctrl(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.ctrl", contextId)) return false;
        return GrugOverlay.ctrl();
    }

    public static boolean OverlayKeyContext_shift(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.shift", contextId)) return false;
        return GrugOverlay.shift();
    }

    public static boolean OverlayKeyContext_repeat(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.repeat", contextId)) return false;
        return GrugOverlay.repeat();
    }

    public static void OverlayKeyContext_take(long contextId) {
        if (!requireOverlayKeyContext("OverlayKeyContext.take", contextId)) return;
        GrugOverlay.take();
    }

    /** The same rule for the context an overlay's {@code render_hud()} was passed. */
    private static boolean requireHudContext(String method, long contextId) {
        if (!GrugWorldOverlay.isHud()) {
            reportRefusedContext(method, "render_hud");
            return false;
        }
        return requireContext(method, "render_hud", contextId, GrugWorldOverlay.context());
    }

    /** The same rule for the context an overlay's {@code render_world()} was passed. */
    private static boolean requireWorldContext(String method, long contextId) {
        if (!GrugWorldOverlay.isWorld()) {
            reportRefusedContext(method, "render_world");
            return false;
        }
        return requireContext(method, "render_world", contextId, GrugWorldOverlay.context());
    }

    /** The same rule for the context an overlay's {@code world_key()} was passed. */
    private static boolean requireWorldKeyContext(String method, long contextId) {
        if (!GrugWorldOverlay.isKey()) {
            reportRefusedContext(method, "world_key");
            return false;
        }
        return requireContext(method, "world_key", contextId, GrugWorldOverlay.context());
    }

    /** The same rule for the context an overlay's {@code world_binding()} was passed. */
    private static boolean requireBindingContext(String method, long contextId) {
        if (!GrugWorldOverlay.isBinding()) {
            reportRefusedContext(method, "world_binding");
            return false;
        }
        return requireContext(method, "world_binding", contextId, GrugWorldOverlay.context());
    }

    public static double OverlayHudContext_screen_width(long contextId) {
        if (!requireHudContext("OverlayHudContext.screen_width", contextId)) return 0.0;
        return GrugWorldOverlay.screenWidth();
    }

    public static double OverlayHudContext_screen_height(long contextId) {
        if (!requireHudContext("OverlayHudContext.screen_height", contextId)) return 0.0;
        return GrugWorldOverlay.screenHeight();
    }

    public static double OverlayHudContext_top_inset(long contextId) {
        if (!requireHudContext("OverlayHudContext.top_inset", contextId)) return 0.0;
        return GrugCore.getAdapter().hudTopInset();
    }

    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayHudContext_add_text(
            long contextId, String text, double x, double y, long colorId) {
        if (!requireHudContext("OverlayHudContext.add_text", contextId)) return;
        if (!Double.isFinite(x) || !Double.isFinite(y)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "OverlayHudContext.add_text: The position has to be finite, and was "
                            + x
                            + ", "
                            + y
                            + ".");
            return;
        }
        withEntity(
                "OverlayHudContext.add_text",
                "color",
                colorId,
                color -> GrugWorldOverlay.recordText(text, x, y, ((Color) color).getRGB()));
    }

    public static long OverlayHudContext_get_level(long contextId) {
        if (!requireHudContext("OverlayHudContext.get_level", contextId)) return 0;
        return addLevel("OverlayHudContext.get_level", GrugCore.getAdapter().clientLevel());
    }

    public static long OverlayWorldContext_get_level(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.get_level", contextId)) return 0;
        return addLevel("OverlayWorldContext.get_level", GrugCore.getAdapter().clientLevel());
    }

    public static double OverlayWorldContext_partial_tick(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.partial_tick", contextId)) return 0.0;
        return GrugWorldOverlay.partialTick();
    }

    public static double OverlayWorldContext_camera_x(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.camera_x", contextId)) return 0.0;
        return GrugWorldOverlay.cameraX();
    }

    public static double OverlayWorldContext_camera_y(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.camera_y", contextId)) return 0.0;
        return GrugWorldOverlay.cameraY();
    }

    public static double OverlayWorldContext_camera_z(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.camera_z", contextId)) return 0.0;
        return GrugWorldOverlay.cameraZ();
    }

    public static double OverlayWorldContext_player_x(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.player_x", contextId)) return 0.0;
        return GrugWorldOverlay.playerX();
    }

    public static double OverlayWorldContext_player_y(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.player_y", contextId)) return 0.0;
        return GrugWorldOverlay.playerY();
    }

    public static double OverlayWorldContext_player_z(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.player_z", contextId)) return 0.0;
        return GrugWorldOverlay.playerZ();
    }

    /**
     * Publishes one number this world pass computed, for the mod's own tests to read with {@code
     * TestTickContext.reported_number}. It is the only way a test can see a value the mod keeps
     * where only the world pass runs, such as the counts a screen's pass publishes, because a test
     * cannot reach a mod's own members (#1957).
     *
     * <p>A mod's value is one name's last report, so a pass that reports every frame keeps the
     * value current and a name a pass stops reporting keeps what it last said. The values are
     * forgotten when a test starts, so a test reads only what its own passes reported.
     */
    public static void OverlayWorldContext_report_number(
            long contextId, String name, double value) {
        if (!requireWorldContext("OverlayWorldContext.report_number", contextId)) return;
        if (name.isEmpty()) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "OverlayWorldContext.report_number: The name has to be a name a test can read"
                            + " the report back with, and was empty.");
            return;
        }
        if (!Double.isFinite(value)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "OverlayWorldContext.report_number: The value has to be finite, and was "
                            + value
                            + ".");
            return;
        }
        String mod = GrugWorldOverlay.mod();
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "OverlayWorldContext.report_number: The overlay is not one of a mod, so it has"
                            + " no tests to report to.");
            return;
        }
        GrugReportedNumbers.report(mod, name, value);
    }

    /**
     * Whether this script's screen was ended without this script hearing {@code screen_closed},
     * which happens when another script's screen was opened over it and the game ended the whole
     * stack (#1939). The answer is taken, so one end is reported to the script once, and it is the
     * pass that runs with no screen of this script's own open that asks it: a mod clears the screen
     * state it kept, which nothing else resets.
     *
     * <p>Only a screen another script covered leaves this true: the screen on top when the game
     * ends the stack hears {@code screen_closed}, and a screen the script closed itself needs no
     * note because the script made the close. A screen the script opens again clears the note. Only
     * legal in {@code render_world()}.
     */
    public static boolean OverlayWorldContext_screen_closed_missed(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.screen_closed_missed", contextId))
            return false;
        return GrugOwnedScreens.takeMissedClose(GrugWorldOverlay.scriptHandle());
    }

    /**
     * Sets the depth test this frame's world geometry is drawn with: false draws it through the
     * blocks in front, as a guide a player can see behind a hill, and true hides it behind them.
     * The value in effect when the export returns is the one the loader applies to that export's
     * lines and triangles, and the game's own depth-test state is restored after the draw.
     */
    public static void OverlayWorldContext_set_depth_test(long contextId, boolean enabled) {
        if (!requireWorldContext("OverlayWorldContext.set_depth_test", contextId)) return;
        GrugWorldOverlay.requestDepthTest(enabled);
    }

    /** The running pass's mod, which owns the configuration a context hands out. */
    private static long addConfig(String method, String callerMod) {
        if (callerMod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method + ": The overlay is not one of a mod, so it has no config.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Config, GrugConfig.forMod(callerMod));
    }

    public static long OverlayWorldContext_get_config(long contextId) {
        if (!requireWorldContext("OverlayWorldContext.get_config", contextId)) return 0;
        return addConfig("OverlayWorldContext.get_config", GrugWorldOverlay.mod());
    }

    public static long OverlayWorldBindingContext_get_config(long contextId) {
        if (!requireBindingContext("OverlayWorldBindingContext.get_config", contextId)) return 0;
        return addConfig("OverlayWorldBindingContext.get_config", GrugWorldOverlay.mod());
    }

    public static String OverlayWorldBindingContext_id(long contextId) {
        if (!requireBindingContext("OverlayWorldBindingContext.id", contextId)) return "";
        String id = GrugWorldOverlay.bindingId();
        return id == null ? "" : id;
    }

    /**
     * Scans the cube around the player's feet block for the squares a hostile mob may stand in.
     *
     * <p>The centre is the block the player's feet are in, floored as {@code
     * MathHelper.floor_double} floors it, so a feet x of -18.5 scans from -19 (#1255).
     */
    public static long OverlayWorldContext_get_spawn_squares(long contextId, double radius) {
        if (!requireWorldContext("OverlayWorldContext.get_spawn_squares", contextId)) return 0;
        if (!spawnRadiusOk("OverlayWorldContext.get_spawn_squares", radius)) return 0;
        Object level = GrugCore.getAdapter().clientLevel();
        if (level == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "OverlayWorldContext.get_spawn_squares: There is no level to scan yet.");
            return 0;
        }
        return GrugEntities.addEntity(
                GrugEntityType.SpawnSquares,
                GrugSpawnSquares.scan(
                        GrugCore.getAdapter(),
                        level,
                        (int) Math.floor(GrugWorldOverlay.playerX()),
                        (int) Math.floor(GrugWorldOverlay.playerY()),
                        (int) Math.floor(GrugWorldOverlay.playerZ()),
                        (int) radius));
    }

    /**
     * Whether a scan radius is the whole number the host's limit allows, reported when it is not.
     */
    private static boolean spawnRadiusOk(String method, double radius) {
        if (Double.isFinite(radius)
                && radius == Math.floor(radius)
                && radius >= 0
                && radius <= GrugSpawnSquares.MAX_RADIUS) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The radius has to be a whole number from 0 to "
                        + GrugSpawnSquares.MAX_RADIUS
                        + ", and was "
                        + radius
                        + ".");
        return false;
    }

    public static boolean Config_bool(long configId, String key) {
        GrugConfig.Values values =
                withEntity(
                        "Config.bool",
                        "config",
                        configId,
                        object -> (GrugConfig.Values) object,
                        null);
        if (values == null) return false;
        return values.bool(key);
    }

    public static double Config_number(long configId, String key) {
        GrugConfig.Values values =
                withEntity(
                        "Config.number",
                        "config",
                        configId,
                        object -> (GrugConfig.Values) object,
                        null);
        if (values == null) return 0.0;
        return values.number(key);
    }

    public static long Config_color(long configId, String key) {
        GrugConfig.Values values =
                withEntity(
                        "Config.color",
                        "config",
                        configId,
                        object -> (GrugConfig.Values) object,
                        null);
        if (values == null) return 0;
        int argb = values.color(key);
        return GrugEntities.addEntity(
                GrugEntityType.Color,
                new Color(
                        (argb >> 16) & 0xFF,
                        (argb >> 8) & 0xFF,
                        argb & 0xFF,
                        (argb >>> 24) & 0xFF));
    }

    private static GrugSpawnSquares squares(String method, long squaresId) {
        return withEntity(
                method, "spawn squares", squaresId, object -> (GrugSpawnSquares) object, null);
    }

    public static double SpawnSquares_count(long squaresId) {
        GrugSpawnSquares squares = squares("SpawnSquares.count", squaresId);
        return squares == null ? 0.0 : squares.count();
    }

    public static double SpawnSquares_x(long squaresId, double index) {
        GrugSpawnSquares squares = squares("SpawnSquares.x", squaresId);
        if (squares == null) return 0.0;
        int i = squareIndex("SpawnSquares.x", squares, index);
        return i < 0 ? 0.0 : squares.x(i);
    }

    public static double SpawnSquares_y(long squaresId, double index) {
        GrugSpawnSquares squares = squares("SpawnSquares.y", squaresId);
        if (squares == null) return 0.0;
        int i = squareIndex("SpawnSquares.y", squares, index);
        return i < 0 ? 0.0 : squares.y(i);
    }

    public static double SpawnSquares_z(long squaresId, double index) {
        GrugSpawnSquares squares = squares("SpawnSquares.z", squaresId);
        if (squares == null) return 0.0;
        int i = squareIndex("SpawnSquares.z", squares, index);
        return i < 0 ? 0.0 : squares.z(i);
    }

    public static double SpawnSquares_block_light(long squaresId, double index) {
        GrugSpawnSquares squares = squares("SpawnSquares.block_light", squaresId);
        if (squares == null) return 0.0;
        int i = squareIndex("SpawnSquares.block_light", squares, index);
        return i < 0 ? 0.0 : squares.blockLight(i);
    }

    public static double SpawnSquares_sky_light(long squaresId, double index) {
        GrugSpawnSquares squares = squares("SpawnSquares.sky_light", squaresId);
        if (squares == null) return 0.0;
        int i = squareIndex("SpawnSquares.sky_light", squares, index);
        return i < 0 ? 0.0 : squares.skyLight(i);
    }

    /** An index into a scan, checked against what it holds and reported when it is not one. */
    private static int squareIndex(String method, GrugSpawnSquares squares, double index) {
        if (!Double.isFinite(index)
                || index != Math.floor(index)
                || index < 0
                || index >= squares.count()) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": The index has to be a whole number from 0 to "
                            + (squares.count() - 1)
                            + ", and was "
                            + index
                            + ".");
            return -1;
        }
        return (int) index;
    }

    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static void OverlayWorldContext_draw_line(
            long contextId,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            long colorId) {
        if (!requireWorldContext("OverlayWorldContext.draw_line", contextId)) return;
        String problem = worldLineProblem(x1, y1, z1, x2, y2, z2);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayWorldContext.draw_line: " + problem);
            return;
        }
        withEntity(
                "OverlayWorldContext.draw_line",
                "color",
                colorId,
                color ->
                        GrugWorldOverlay.recordLine(
                                x1, y1, z1, x2, y2, z2, ((Color) color).getRGB()));
    }

    /**
     * Records one filled triangle, drawn with the color's alpha. A loader that cannot draw it stops
     * the game, like every other call a loader does not support.
     */
    public static void OverlayWorldContext_draw_triangle(
            long contextId,
            double x1,
            double y1,
            double z1,
            double x2,
            double y2,
            double z2,
            double x3,
            double y3,
            double z3,
            long colorId) {
        if (!requireWorldContext("OverlayWorldContext.draw_triangle", contextId)) return;
        if (!GrugWorldOverlay.trianglesSupported()) {
            throw Grug.fatal("OverlayWorldContext.draw_triangle is not supported on this loader");
        }
        double[] corners = {x1, y1, z1, x2, y2, z2, x3, y3, z3};
        String problem = worldTriangleProblem(corners);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "OverlayWorldContext.draw_triangle: " + problem);
            return;
        }
        withEntity(
                "OverlayWorldContext.draw_triangle",
                "color",
                colorId,
                color -> GrugWorldOverlay.recordTriangle(corners, ((Color) color).getARGB()));
    }

    /** Why draw_triangle refuses these corners, or null when it can record the triangle. */
    static String worldTriangleProblem(double[] corners) {
        for (double corner : corners) {
            if (!Double.isFinite(corner)) {
                return "The triangle was not recorded. Its corners have to be finite, and a"
                        + " coordinate was "
                        + corner
                        + ".";
            }
        }
        return null;
    }

    /** Why draw_line refuses these endpoints, or null when it can record the line. */
    static String worldLineProblem(
            double x1, double y1, double z1, double x2, double y2, double z2) {
        if (!Double.isFinite(x1)
                || !Double.isFinite(y1)
                || !Double.isFinite(z1)
                || !Double.isFinite(x2)
                || !Double.isFinite(y2)
                || !Double.isFinite(z2)) {
            return "The line was not recorded. Its endpoints have to be finite, and were "
                    + x1
                    + ", "
                    + y1
                    + ", "
                    + z1
                    + " and "
                    + x2
                    + ", "
                    + y2
                    + ", "
                    + z2
                    + ".";
        }
        return null;
    }

    public static double OverlayWorldKeyContext_key(long contextId) {
        if (!requireWorldKeyContext("OverlayWorldKeyContext.key", contextId)) return 0.0;
        return GrugWorldOverlay.keyCode();
    }

    public static boolean OverlayWorldKeyContext_ctrl(long contextId) {
        if (!requireWorldKeyContext("OverlayWorldKeyContext.ctrl", contextId)) return false;
        return GrugWorldOverlay.ctrl();
    }

    /**
     * Whether this loader calls a block's placed export when a player places the block, which a
     * test asks before it places one with the held item, so a loader without the hook skips it.
     */
    public static boolean Test_placed_supported(long testId) {
        return GrugCore.getAdapter().placedSupportedForTest();
    }

    /**
     * Whether this loader asks an overlay's world key, HUD and world exports, which a test asks
     * before it presses a key and waits for a draw, so a loader without the hooks skips it.
     */
    public static boolean Test_world_overlay_supported(long testId) {
        return GrugCore.getAdapter().worldOverlaySupportedForTest();
    }

    /**
     * Test only: whether a frame has drawn something of the running test's mod through the world
     * overlay's HUD or world export since the last {@code press_world_key}. Asking also asks for a
     * frame, because the runner skips the frames of a test that never captures.
     */
    public static boolean TestTickContext_world_overlay_drawn(long contextId) {
        if (!requireTickContext("TestTickContext.world_overlay_drawn", contextId)) return false;
        return GrugCore.getAdapter().worldOverlayDrawnForTest();
    }

    /**
     * Test only: the last number the running test's mod published under {@code name} with {@code
     * OverlayWorldContext.report_number}, or 0 when it published none since this test started. The
     * values are forgotten when a test starts, so a value here is one this test's own world passes
     * reported.
     */
    public static double TestTickContext_reported_number(long contextId, String name) {
        if (!requireTickContext("TestTickContext.reported_number", contextId)) return 0.0;
        return GrugReportedNumbers.number(GrugTestState.currentTestMod, name);
    }

    /**
     * Test only: delivers one press of a letter or digit key to the running test's mod, the way the
     * game delivers a real one while no screen is open: the mod's {@code world_key} export is
     * asked, and its own bindings whose declared default key is {@code key}. No other mod is asked,
     * so a key another mod binds by default cannot change that mod's state in a test that never
     * meant to touch it (#1873). The key is the number OverlayWorldKeyContext.key answers.
     */
    @GrugGenerated("asks the adapter to press a key in the game's world: a unit test has no game")
    public static void TestTickContext_press_world_key(long contextId, double key, boolean ctrl) {
        if (!requireTickContext("TestTickContext.press_world_key", contextId)) return;
        if (!Double.isFinite(key) || key != Math.floor(key) || !GrugWorldKeys.tracked((int) key)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_world_key: The key has to be the upper case character"
                            + " code of a letter or a digit, and was "
                            + key
                            + ".");
            return;
        }
        GrugCore.getAdapter().pressWorldKey((int) key, ctrl);
    }

    /**
     * Test only: delivers one press of one binding the running test's mod declares in its {@code
     * about.json}, by the id that declaration names, through the same {@code world_binding} path a
     * real press takes while no screen is open. It is how a test presses a binding whose
     * declaration has no {@code default_key}: that binding is registered with the version's unbound
     * key, which no real key press can reach. An id the mod does not declare is reported and not
     * pressed, and no other mod is asked. Only legal on the context tick() was passed, while that
     * call is running: a context saved for later is refused.
     */
    public static void TestTickContext_press_world_key_id(long contextId, String id) {
        if (!requireTickContext("TestTickContext.press_world_key_id", contextId)) return;
        String mod = GrugTestState.currentTestMod;
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_world_key_id: The running test is not one of a mod, so"
                            + " it has no binding to press.");
            return;
        }
        if (GrugMetadata.forCallerMod(mod).key(id) == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_world_key_id: The running test's mod "
                            + mod
                            + " declares no binding named "
                            + id
                            + ".");
            return;
        }
        GrugWorldOverlay.pressBindingForTest(mod, id);
    }

    /**
     * Test only: sets the client's GUI scale, so a capture can be taken at the size it needs rather
     * than the one the client happens to start with. The value is a whole number from 1 to 3, which
     * is every scale the game's own option offers at the runner's window; anything else is reported
     * and not clamped, because a silently different size would move the capture it was meant to
     * fix.
     */
    public static void TestTickContext_set_gui_scale(long contextId, double scale) {
        if (!requireTickContext("TestTickContext.set_gui_scale", contextId)) return;
        if (!Double.isFinite(scale) || scale != Math.floor(scale) || scale < 1 || scale > 3) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.set_gui_scale: The scale has to be a whole number from 1 to"
                            + " 3, and was "
                            + scale
                            + ".");
            return;
        }
        GrugCore.getAdapter().setGuiScale((int) scale);
    }

    /**
     * Test only: presses and releases a key through the client's own key handling, so a binding the
     * game itself polls sees it, which {@code press_world_key} does not reach. The key is the upper
     * case character code of a letter or a digit, the same number {@code press_world_key} takes.
     */
    public static void TestTickContext_press_game_key(long contextId, double key) {
        if (!requireTickContext("TestTickContext.press_game_key", contextId)) return;
        if (!Double.isFinite(key) || key != Math.floor(key) || !GrugWorldKeys.tracked((int) key)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_game_key: The key has to be the upper case character"
                            + " code of a letter or a digit, and was "
                            + key
                            + ".");
            return;
        }
        GrugCore.getAdapter().pressGameKey((int) key);
    }

    public static double OverlayScrollContext_screen_width(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.screen_width", contextId))
            return 0.0;
        return GrugOverlay.screenWidth();
    }

    public static double OverlayScrollContext_screen_height(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.screen_height", contextId))
            return 0.0;
        return GrugOverlay.screenHeight();
    }

    public static double OverlayScrollContext_gui_left(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.gui_left", contextId)) return 0.0;
        return GrugOverlay.guiLeft();
    }

    public static double OverlayScrollContext_gui_top(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.gui_top", contextId)) return 0.0;
        return GrugOverlay.guiTop();
    }

    public static double OverlayScrollContext_gui_width(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.gui_width", contextId)) return 0.0;
        return GrugOverlay.guiWidth();
    }

    public static double OverlayScrollContext_gui_height(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.gui_height", contextId)) return 0.0;
        return GrugOverlay.guiHeight();
    }

    public static double OverlayScrollContext_mouse_x(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.mouse_x", contextId)) return 0.0;
        return GrugOverlay.mouseX();
    }

    public static double OverlayScrollContext_mouse_y(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.mouse_y", contextId)) return 0.0;
        return GrugOverlay.mouseY();
    }

    public static double OverlayScrollContext_delta(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.delta", contextId)) return 0.0;
        return GrugOverlay.scrollDelta();
    }

    public static void OverlayScrollContext_take(long contextId) {
        if (!requireOverlayScrollContext("OverlayScrollContext.take", contextId)) return;
        GrugOverlay.take();
    }

    public static void OverlayClickContext_take(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.take", contextId)) return;
        GrugOverlay.take();
    }

    public static void OverlayClickContext_close_screen(long contextId) {
        if (!requireOverlayClickContext("OverlayClickContext.close_screen", contextId)) return;
        GrugScreenCalls.closeScreen(GrugCore.getAdapter());
    }

    // --- A screen a mod owns ------------------------------------------------------------------

    /**
     * Creates a screen for the overlay script whose member scope is running, which is what {@code
     * Screen.new()} answers.
     *
     * <p>A screen belongs to the script that made it: its widgets are rooted in that script's owner
     * list and its exports are that file's {@code screen_*} functions. A call from a block entity's
     * or a test's member scope has no overlay script to belong to, so it is refused rather than
     * written into another file's owner list.
     */
    public static long Screen_new() {
        GrugOwnedScreens.Created created = GrugOwnedScreens.newScreen(GrugCore.getAdapter());
        if (created.problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, created.problem);
            return 0;
        }
        return created.screen.entityId();
    }

    public static void Screen_open(long screenId) {
        GrugOwnedScreen screen = screenOrReport("Screen.open", screenId);
        if (screen == null) return;
        String problem = GrugOwnedScreens.open(GrugCore.getAdapter(), screen);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
        }
    }

    public static void Screen_open_over(long screenId) {
        GrugOwnedScreen screen = screenOrReport("Screen.open_over", screenId);
        if (screen == null) return;
        String problem = GrugOwnedScreens.openOver(GrugCore.getAdapter(), screen);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
        }
    }

    public static void Screen_close(long screenId) {
        GrugOwnedScreen screen = screenOrReport("Screen.close", screenId);
        if (screen == null) return;
        String problem = GrugOwnedScreens.close(GrugCore.getAdapter(), screen);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, problem);
        }
    }

    public static long Screen_add_button(
            long screenId,
            String name,
            String text,
            double x,
            double y,
            double width,
            double height) {
        GrugOwnedScreen screen = screenOrReport("Screen.add_button", screenId);
        if (screen == null || !requireRectangle("Screen.add_button", x, y, width, height)) {
            return 0;
        }
        return declaredWidget(
                "Screen.add_button", screen.declareButton(name, text, x, y, width, height));
    }

    public static long Screen_add_checkbox(
            long screenId,
            String name,
            String text,
            boolean checked,
            double x,
            double y,
            double width,
            double height) {
        GrugOwnedScreen screen = screenOrReport("Screen.add_checkbox", screenId);
        if (screen == null || !requireRectangle("Screen.add_checkbox", x, y, width, height)) {
            return 0;
        }
        return declaredWidget(
                "Screen.add_checkbox",
                screen.declareCheckbox(name, text, checked, x, y, width, height));
    }

    public static long Screen_add_list(
            long screenId,
            String name,
            double x,
            double y,
            double width,
            double height,
            double rowHeight) {
        GrugOwnedScreen screen = screenOrReport("Screen.add_list", screenId);
        if (screen == null
                || !requireRectangle("Screen.add_list", x, y, width, height)
                || !requireRowHeight("Screen.add_list", rowHeight)) {
            return 0;
        }
        return declaredWidget(
                "Screen.add_list", screen.declareList(name, x, y, width, height, rowHeight));
    }

    public static long Screen_add_slider(
            long screenId,
            String name,
            String text,
            double min,
            double max,
            double value,
            double x,
            double y,
            double width,
            double height) {
        GrugOwnedScreen screen = screenOrReport("Screen.add_slider", screenId);
        if (screen == null || !requireRectangle("Screen.add_slider", x, y, width, height)) {
            return 0;
        }
        return declaredWidget(
                "Screen.add_slider",
                screen.declareSlider(name, text, min, max, value, x, y, width, height));
    }

    public static long Screen_add_text_field(
            long screenId,
            String name,
            String text,
            double x,
            double y,
            double width,
            double height) {
        GrugOwnedScreen screen = screenOrReport("Screen.add_text_field", screenId);
        if (screen == null || !requireRectangle("Screen.add_text_field", x, y, width, height)) {
            return 0;
        }
        return declaredWidget(
                "Screen.add_text_field", screen.declareTextField(name, text, x, y, width, height));
    }

    public static double ScreenInitContext_screen_width(long contextId) {
        GrugScreenInitContext context =
                requireScreenInitContext("ScreenInitContext.screen_width", contextId);
        return context == null ? 0.0 : context.width();
    }

    public static double ScreenInitContext_screen_height(long contextId) {
        GrugScreenInitContext context =
                requireScreenInitContext("ScreenInitContext.screen_height", contextId);
        return context == null ? 0.0 : context.height();
    }

    public static long ScreenWidgetContext_widget(long contextId) {
        GrugScreenWidgetContext context =
                requireScreenWidgetContext("ScreenWidgetContext.widget", contextId);
        return context == null ? 0 : context.widget().entityId();
    }

    public static boolean Widget_checked(long widgetId) {
        GrugWidget widget = widgetOrReport("Widget.checked", widgetId, GrugWidgetKind.CHECKBOX);
        return widget != null && widget.checked();
    }

    public static void Widget_select(long widgetId, double index) {
        GrugWidget widget = widgetOrReport("Widget.select", widgetId, GrugWidgetKind.LIST);
        if (widget == null) return;
        String problem = wholeNumberProblem(index, "index");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Widget.select: " + problem);
            return;
        }
        if (widget.rows() == 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Widget.select: This list has no rows, so there is no row to select.");
            return;
        }
        if (!widget.select((int) index)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Widget.select: This list has "
                            + widget.rows()
                            + " rows, so there is no row "
                            + (int) index
                            + ".");
        }
    }

    public static double Widget_selected(long widgetId) {
        GrugWidget widget = widgetOrReport("Widget.selected", widgetId, GrugWidgetKind.LIST);
        return widget == null ? -1.0 : widget.selected();
    }

    public static void Widget_set_active(long widgetId, boolean active) {
        GrugWidget widget = widgetOrReport("Widget.set_active", widgetId);
        if (widget != null) widget.setActive(active);
    }

    public static void Widget_set_checked(long widgetId, boolean checked) {
        GrugWidget widget = widgetOrReport("Widget.set_checked", widgetId, GrugWidgetKind.CHECKBOX);
        if (widget != null) widget.setChecked(checked);
    }

    public static void Widget_set_position(long widgetId, double x, double y) {
        GrugWidget widget = widgetOrReport("Widget.set_position", widgetId);
        if (widget == null || !requirePoint("Widget.set_position", x, y)) return;
        widget.setPosition(x, y);
    }

    public static void Widget_set_rows(long widgetId, double count) {
        GrugWidget widget = widgetOrReport("Widget.set_rows", widgetId, GrugWidgetKind.LIST);
        if (widget == null) return;
        String problem = wholeNumberProblem(count, "count");
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Widget.set_rows: " + problem);
            return;
        }
        widget.applyRows((int) count);
    }

    public static void Widget_set_text(long widgetId, String text) {
        GrugWidget widget = textWidgetOrReport("Widget.set_text", widgetId);
        if (widget != null) widget.setText(text);
    }

    public static void Widget_set_text_colour(long widgetId, long colourId) {
        GrugWidget widget =
                widgetOrReport("Widget.set_text_colour", widgetId, GrugWidgetKind.TEXT_FIELD);
        if (widget == null) return;
        Integer rgb =
                withEntity(
                        "Widget.set_text_colour",
                        "color",
                        colourId,
                        object -> ((Color) object).getRGB(),
                        null);
        if (rgb != null) widget.setTextColour(rgb);
    }

    public static void Widget_set_value(long widgetId, double value) {
        GrugWidget widget = widgetOrReport("Widget.set_value", widgetId, GrugWidgetKind.SLIDER);
        if (widget != null) widget.setValue(value);
    }

    public static void Widget_set_visible(long widgetId, boolean visible) {
        GrugWidget widget = widgetOrReport("Widget.set_visible", widgetId);
        if (widget != null) widget.setVisible(visible);
    }

    public static String Widget_text(long widgetId) {
        GrugWidget widget = textWidgetOrReport("Widget.text", widgetId);
        return widget == null ? "" : widget.text();
    }

    public static double Widget_value(long widgetId) {
        GrugWidget widget = widgetOrReport("Widget.value", widgetId, GrugWidgetKind.SLIDER);
        return widget == null ? 0.0 : widget.value();
    }

    public static double ListRowResponse_index(long responseId) {
        GrugListRowResponse response = listRowResponseOrReport("ListRowResponse.index", responseId);
        return response == null ? 0.0 : response.index();
    }

    public static void ListRowResponse_set_text(long responseId, String text) {
        GrugListRowResponse response =
                listRowResponseOrReport("ListRowResponse.set_text", responseId);
        if (response != null) response.setText(text);
    }

    public static void ListRowResponse_set_text_colour(long responseId, long colourId) {
        GrugListRowResponse response =
                listRowResponseOrReport("ListRowResponse.set_text_colour", responseId);
        if (response == null) return;
        Integer rgb =
                withEntity(
                        "ListRowResponse.set_text_colour",
                        "color",
                        colourId,
                        object -> ((Color) object).getRGB(),
                        null);
        if (rgb != null) response.setTextColour(rgb);
    }

    public static long ListRowResponse_widget(long responseId) {
        GrugListRowResponse response =
                listRowResponseOrReport("ListRowResponse.widget", responseId);
        if (response == null) return 0;
        GrugWidget widget = response.widget();
        return widget == null ? 0 : widget.entityId();
    }

    /** The screen {@code screenId} names, or null after reporting an id that no longer resolves. */
    private static GrugOwnedScreen screenOrReport(String method, long screenId) {
        return withEntity(method, "screen", screenId, object -> (GrugOwnedScreen) object, null);
    }

    /** Answers a declaration's widget id, or reports why it was refused. */
    private static long declaredWidget(String method, GrugOwnedScreen.Declared answer) {
        if (answer.problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + answer.problem);
            return 0;
        }
        return answer.widget.entityId();
    }

    /**
     * The widget {@code widgetId} names, or null after reporting an id that no longer resolves,
     * which is what a handle saved from a screen whose open time ended holds.
     *
     * <p>Such an id is dropped by the screen's own end rather than collected, so it is reported as
     * what it is: a widget of a screen that closed, not an object the collector took while the
     * script still held it.
     */
    private static GrugWidget widgetOrReport(String method, long widgetId) {
        String dropped = GrugOwnedScreens.droppedWidgetName(widgetId);
        if (dropped != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": The widget \""
                            + dropped
                            + "\" id "
                            + widgetId
                            + " no longer resolves, because its screen closed or a later"
                            + " screen_init declared the widget no longer.");
            return null;
        }
        return withEntity(method, "widget", widgetId, object -> (GrugWidget) object, null);
    }

    /**
     * The widget {@code widgetId} names when it has {@code kind}, or null after reporting an id
     * that no longer resolves or a widget of another kind.
     */
    private static GrugWidget widgetOrReport(String method, long widgetId, GrugWidgetKind kind) {
        GrugWidget widget = widgetOrReport(method, widgetId);
        if (widget == null) return null;
        if (!widget.is(kind)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": This widget is a "
                            + widget.kind().description()
                            + ", and this call is only for a "
                            + kind.description()
                            + ".");
            return null;
        }
        return widget;
    }

    /** The widget whose text a call reads or writes, refusing a list, which has none of its own. */
    private static GrugWidget textWidgetOrReport(String method, long widgetId) {
        GrugWidget widget = widgetOrReport(method, widgetId);
        if (widget == null) return null;
        if (widget.is(GrugWidgetKind.LIST)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": This widget is a list, and a list has no text of its own: its rows"
                            + " are answered through screen_list_row.");
            return null;
        }
        return widget;
    }

    /**
     * Whether the corner and the size are all finite, after reporting one that is not. A script can
     * compute NaN or an infinity, and a widget placed at one would never be drawn where the mod
     * meant, so it is refused where the call is made rather than silently misdrawn.
     */
    private static boolean requireRectangle(
            String method, double x, double y, double width, double height) {
        if (Double.isFinite(x)
                && Double.isFinite(y)
                && Double.isFinite(width)
                && Double.isFinite(height)) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The position and the size have to be finite numbers, and x, y, width"
                        + " and height were "
                        + x
                        + ", "
                        + y
                        + ", "
                        + width
                        + " and "
                        + height
                        + ".");
        return false;
    }

    /** The same rule for a widget moved without changing its size. */
    private static boolean requirePoint(String method, double x, double y) {
        if (Double.isFinite(x) && Double.isFinite(y)) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The position has to be a finite number in both directions, and x and y"
                        + " were "
                        + x
                        + " and "
                        + y
                        + ".");
        return false;
    }

    /** Whether a list's row height is usable, after reporting one that is not. */
    private static boolean requireRowHeight(String method, double rowHeight) {
        if (Double.isFinite(rowHeight) && rowHeight > 0.0) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The row height has to be a positive finite number, and was "
                        + rowHeight
                        + ".");
        return false;
    }

    /** Why {@code value} is not a whole number a list can count or index, or null when it is. */
    private static String wholeNumberProblem(double value, String what) {
        if (value < 0 || value > Integer.MAX_VALUE || value != Math.floor(value)) {
            return "The "
                    + what
                    + " has to be a whole number from 0 to "
                    + Integer.MAX_VALUE
                    + ", and was "
                    + value
                    + ".";
        }
        return null;
    }

    private static GrugScreenInitContext requireScreenInitContext(String method, long contextId) {
        if (!requireContext(method, "screen_init", contextId, GrugOwnedScreens.initContext())) {
            return null;
        }
        return GrugOwnedScreens.initContext();
    }

    private static GrugScreenWidgetContext requireScreenWidgetContext(
            String method, long contextId) {
        if (!requireContext(
                method, "screen_widget_changed", contextId, GrugOwnedScreens.widgetContext())) {
            return null;
        }
        return GrugOwnedScreens.widgetContext();
    }

    private static GrugListRowResponse listRowResponseOrReport(String method, long responseId) {
        return withEntity(
                method,
                "list row response",
                responseId,
                object -> (GrugListRowResponse) object,
                null);
    }

    /**
     * A saved number on a block entity that does not save them. Only a grug block entity writes
     * them into its NBT, so a number on a vanilla one would be lost with its chunk without a word.
     */
    private static void reportNotSaving(String hostFunction) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                hostFunction
                        + ": Only a grug block entity saves numbers, and this block entity is not"
                        + " one.");
    }

    /**
     * Text on a block entity that does not save text. Same reason as {@link #reportNotSaving}: only
     * a grug block entity writes it into its NBT.
     */
    private static void reportNotSavingString(String hostFunction) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                hostFunction
                        + ": Only a grug block entity saves text, and this block entity is not"
                        + " one.");
    }

    /**
     * The canonical name of the liquid {@code name} refers to, or null after reporting a name that
     * is no liquid. Every entry that takes a liquid goes through here, so a typo in a script names
     * the call it was made in.
     */
    private static String requireLiquid(String hostFunction, String name) {
        String canonical = GrugLiquids.canonical(name);
        if (canonical == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    hostFunction
                            + ": "
                            + name
                            + " is not a liquid. Water and lava are liquids by their still block"
                            + " name, such as minecraft:water or minecraft:lava, and a mod's"
                            + " liquid only by the name it declares with declare_liquid.");
        }
        return canonical;
    }

    /**
     * Whether {@code amount} is a finite number, after reporting one that is not. A script can
     * compute NaN or an infinity, and both comparisons a tank makes against zero are false for NaN:
     * the amount would reach {@code set_saved_number} as NaN and a full tank's room would be NaN,
     * so no later offer is capped. Refused here, where the other argument checks live, rather than
     * in the tank's script.
     */
    private static boolean requireLiquidAmount(String hostFunction, double amount) {
        if (Double.isFinite(amount)) {
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                hostFunction + ": The amount has to be a finite number, and was " + amount + ".");
        return false;
    }

    /**
     * A saved list on a block entity that does not save lists. Same reason as {@link
     * #reportNotSaving}: only a grug block entity writes them into its NBT.
     */
    private static void reportNotSavingList(String hostFunction) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                hostFunction
                        + ": Only a grug block entity saves lists, and this block entity is not"
                        + " one.");
    }

    /**
     * The block entity a saved-list call is about, or null after reporting that it is not one.
     * Shared by every saved-list host function so the not-a-holder report has one place to live,
     * and a function that calls it can answer its own default.
     */
    private static Object listHolder(String hostFunction, long blockEntityId) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedLists.isHolder(blockEntity)) {
            reportNotSavingList(hostFunction);
            return null;
        }
        return blockEntity;
    }

    /**
     * Why {@code index} is not a record index at all, or null when it is one. An index has to be a
     * whole number, because a list has no record between two of them, and a caller that computed a
     * fraction has a bug worth reporting rather than a record worth rounding to.
     */
    private static String checkIndex(double index) {
        if (index < 0 || index > Integer.MAX_VALUE || index != Math.floor(index)) {
            return "The index has to be a whole number from 0 to "
                    + Integer.MAX_VALUE
                    + ", and was "
                    + index
                    + ".";
        }
        return null;
    }

    /**
     * The record {@code index} names, or null after reporting why it names none. Every saved-list
     * function that reads or writes a record goes through here, so a bad index is refused the same
     * way wherever it is passed.
     */
    private static GrugSavedLists.Record recordOrReport(
            String hostFunction, Object blockEntity, String name, double index) {
        String problem = checkIndex(index);
        if (problem == null) {
            GrugSavedLists.Record record = GrugSavedLists.record(blockEntity, name, (int) index);
            if (record != null) {
                return record;
            }
            problem = "There is no record at index " + (int) index + ".";
        }
        reportRecordProblem(hostFunction, name, problem);
        return null;
    }

    /** Reports a host function call that named a record it could not use, and the list it is in. */
    private static void reportRecordProblem(String hostFunction, String name, String problem) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, hostFunction + ": Saved list \"" + name + "\": " + problem);
    }

    /** The saved-list default for a call that answers a number. */
    private static final Supplier<Double> ZERO = () -> 0.0;

    /** The saved-list default for a call that answers nothing. */
    private static final Supplier<Object> NO_RESULT = () -> null;

    /**
     * The saved-list default for a call that answers an Option[Item], which has to be a new one.
     */
    private static final Supplier<Long> EMPTY_ITEM_OPTION = () -> itemOption(null);

    /**
     * Runs a saved-list call, answering the default after reporting a block entity that saves no
     * lists. One helper for every saved-list host function, so the report and the branch that
     * follows it exist once rather than once per entry.
     */
    private static <T> T withSavedLists(
            String hostFunction,
            long blockEntityId,
            Function<Object, T> call,
            Supplier<T> missing) {
        Object blockEntity = listHolder(hostFunction, blockEntityId);
        return blockEntity == null ? missing.get() : call.apply(blockEntity);
    }

    /**
     * Runs a call on one record of a saved list, answering the default after reporting a block
     * entity that saves no lists, or an index that names no record of the list.
     */
    private static <T> T withSavedRecord(
            String hostFunction,
            long blockEntityId,
            String name,
            double index,
            BiFunction<Object, GrugSavedLists.Record, T> call,
            Supplier<T> missing) {
        return withSavedLists(
                hostFunction,
                blockEntityId,
                blockEntity -> {
                    GrugSavedLists.Record record =
                            recordOrReport(hostFunction, blockEntity, name, index);
                    return record == null ? missing.get() : call.apply(blockEntity, record);
                },
                missing);
    }

    /** The text as an {@code Option[string]}, empty when there is none. */
    private static long stringOption(String value) {
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(value));
    }

    /** The item as an {@code Option[Item]}, empty when there is none. */
    private static long itemOption(Object item) {
        Object handle = item != null ? GrugEntities.addEntity(GrugEntityType.Item, item) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    /**
     * The store of the mod whose script is running, which every block entity, level, server
     * instance and item context of that mod shares.
     */
    private static long runningModStore(String method) {
        String mod = GrugScriptDispatch.runningMod();
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": No mod's script is running, so there is no store.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Store, GrugStore.forMod(mod));
    }

    public static long BlockEntity_get_store(long blockEntityId) {
        if (!GrugSavedNumbers.isHolder(HostFunctionHelpers.resolveBlockEntity(blockEntityId))) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Only a grug block entity has a store");
            return 0;
        }
        return runningModStore("BlockEntity.get_store");
    }

    public static long ItemUseContext_get_store(long contextId) {
        return runningModStore("ItemUseContext.get_store");
    }

    public static long Level_get_store(long levelId) {
        return runningModStore("Level.get_store");
    }

    public static long Server_get_store(long serverId) {
        return runningModStore("Server.get_store");
    }

    /** Test only: what taking {@code stack} out of a crafting result tells the mod's instance. */
    public static void TestTickContext_craft_item(long contextId, long playerId, long stackId) {
        if (!requireTickContext("TestTickContext.craft_item", contextId)) return;
        GrugServerRoots.tell(GrugTestState.currentTestMod, "item_crafted", playerId, stackId);
    }

    /** Test only: what picking {@code stack} up tells the mod's instance. */
    public static void TestTickContext_pick_up_item(long contextId, long playerId, long stackId) {
        if (!requireTickContext("TestTickContext.pick_up_item", contextId)) return;
        GrugServerRoots.tell(GrugTestState.currentTestMod, "item_picked_up", playerId, stackId);
    }

    /** Test only: {@code use_block} on the face the test names rather than the one the eye sees. */
    public static void TestTickContext_use_block_face(
            long contextId, long levelId, double x, double y, double z, double face) {
        if (!requireTickContext("TestTickContext.use_block_face", contextId)) return;
        if (face != Math.floor(face) || !(face >= 0 && face <= 5)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block_face: A face is a whole number from 0 to 5, not "
                            + face
                            + ".");
            return;
        }
        worldChanged();
        GrugUseBlockFace.force((int) face);
        try {
            withEntity(
                    "TestTickContext.use_block_face",
                    "level",
                    levelId,
                    level -> GrugCore.getAdapter().useBlockForTest(level, x, y, z));
        } finally {
            GrugUseBlockFace.force(-1);
        }
    }

    /** Test only: the running test's own mod's rows. */
    public static long TestTickContext_get_store(long contextId) {
        if (!requireTickContext("TestTickContext.get_store", contextId)) return 0;
        String mod = GrugTestState.currentTestMod;
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "get_store: The running test is not one of a mod, so it has no store.");
            return 0;
        }
        return GrugEntities.addEntity(GrugEntityType.Store, GrugStore.forMod(mod));
    }

    private static <T> T withStore(
            String method, long storeId, Function<GrugStore, T> use, T missing) {
        return withEntity(
                method,
                "store",
                storeId,
                store -> {
                    try {
                        return use.apply((GrugStore) store);
                    } catch (GrugStore.Problem problem) {
                        Grug.hostFunctionErrorHappened(Grug.statePtr, problem.getMessage());
                        return missing;
                    }
                },
                missing);
    }

    private static void changeStore(String method, long storeId, Consumer<GrugStore> change) {
        withStore(
                method,
                storeId,
                store -> {
                    change.accept(store);
                    return null;
                },
                null);
    }

    public static double Store_get_number(long storeId, String key) {
        return withStore("Store.get_number", storeId, store -> store.getNumber(key), 0.0);
    }

    public static void Store_set_number(long storeId, String key, double value) {
        changeStore("Store.set_number", storeId, store -> store.setNumber(key, value));
    }

    public static boolean Store_has(long storeId, String key) {
        return withStore("Store.has", storeId, store -> store.has(key), false);
    }

    public static void Store_remove(long storeId, String key) {
        changeStore("Store.remove", storeId, store -> store.remove(key));
    }

    public static double Store_list_size(long storeId, String key) {
        return withStore("Store.list_size", storeId, store -> store.listSize(key), 0.0);
    }

    public static double Store_list_append(long storeId, String key) {
        return withStore("Store.list_append", storeId, store -> store.listAppend(key), 0.0);
    }

    public static void Store_list_remove(long storeId, String key, double index) {
        changeStore("Store.list_remove", storeId, store -> store.listRemove(key, index));
    }

    public static double Store_get_list_number(
            long storeId, String key, double index, String field) {
        return withStore(
                "Store.get_list_number",
                storeId,
                store -> store.getListNumber(key, index, field),
                0.0);
    }

    public static void Store_set_list_number(
            long storeId, String key, double index, String field, double value) {
        changeStore(
                "Store.set_list_number",
                storeId,
                store -> store.setListNumber(key, index, field, value));
    }

    public static String Store_get_list_text(long storeId, String key, double index, String field) {
        return withStore(
                "Store.get_list_text", storeId, store -> store.getListText(key, index, field), "");
    }

    public static void Store_set_list_text(
            long storeId, String key, double index, String field, String text) {
        changeStore(
                "Store.set_list_text",
                storeId,
                store -> store.setListText(key, index, field, text));
    }

    public static void Store_sort_list(long storeId, String key, String field, boolean descending) {
        changeStore("Store.sort_list", storeId, store -> store.sortList(key, field, descending));
    }

    public static long Store_get_list_item(long storeId, String key, double index, String field) {
        return withStore(
                "Store.get_list_item",
                storeId,
                store -> itemOption(store.getListItem(key, index, field)),
                0L);
    }

    public static void Store_set_list_item(
            long storeId, String key, double index, String field, long itemId) {
        withEntity(
                "Store.set_list_item",
                "item",
                itemId,
                item ->
                        changeStore(
                                "Store.set_list_item",
                                storeId,
                                store -> store.setListItem(key, index, field, item)));
    }

    public static void BlockInitContext_set_custom_render(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_custom_render", contextId);
        if (block == null) return;

        // Every loader implements the render hook, so the declaration is unconditional. This
        // line is measured: a block that declares custom rendering reaches it on every loader.
        block.customRender = true;
    }

    public static void BlockInitContext_set_flat_lighting(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_flat_lighting", contextId);
        if (block == null) return;

        if (!block.customRender) {
            // A bounded defect: the block still loads, drawing its model the way every block is
            // lit, and the report names the block and what to call first.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_flat_lighting() needs set_custom_render() or"
                            + " set_frame_render() called before it, since only a block that draws"
                            + " its own geometry can be drawn flat.");
            return;
        }

        if (block.opaqueCube) {
            // The two declarations contradict each other: an opaque cube is shaded per side, and a
            // block drawn flat is lit as if it let light through. A bounded defect: the block
            // keeps the opaque cube it declared.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_flat_lighting() cannot be declared on a block that declared"
                            + " set_opaque_cube(), since an opaque cube is shaded per side.");
            return;
        }

        block.flatLighting = true;
    }

    /**
     * Declares that the block draws every part of its own geometry per frame, from its block
     * entity's render_frame(), and nothing into the chunk's mesh.
     *
     * <p>That is for a machine the reference draws from a block entity renderer rather than from
     * the chunk's geometry, which is where a part that moves every tick and shares a plane with a
     * neighbour's part is drawn at the same precision the reference draws it. The block still has a
     * model of its own, which is what its item form is drawn from, and it is still not a full cube,
     * unless it declared set_opaque_cube, whose cube blocks light and hides faces as a model does.
     */
    public static void BlockInitContext_set_frame_render(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_frame_render", contextId);
        if (block == null) return;

        block.customRender = true;
        block.frameRender = true;
    }

    /**
     * Declares that the block decides for itself when its frame pass runs, from its block entity's
     * {@code render_bounds()}, rather than being culled by the block entity's own block.
     *
     * <p>That is for a mod whose frame pass draws a volume larger than the block: BuildCraft's Land
     * Mark draws a box around a whole marked area and rays 63 blocks long from one mark, and the
     * reference culls each of those on its own extent, so a camera inside a marked area still sees
     * the box even though the mark that draws it stands behind the camera. The game calls {@code
     * render_bounds()} every frame, it declares the volumes through the context it is passed, and
     * {@code render_frame()} runs only when the union of those volumes is in view.
     *
     * <p>It needs a block that draws its own geometry ({@code set_custom_render} or {@code
     * set_frame_render}) first, because a block that draws none has no frame pass to decide about.
     * A block that does not declare this keeps the rendered world's own answer, which is that its
     * block entity is in view exactly when its block is.
     */
    public static void BlockInitContext_set_frame_render_bounds(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_frame_render_bounds", contextId);
        if (block == null) return;

        if (!block.customRender) {
            // A bounded defect: the block still loads and draws as one block, and the report names
            // the block and what to call first.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_frame_render_bounds() needs set_custom_render() or"
                            + " set_frame_render() called before it, since only a block that draws"
                            + " its own geometry can declare the volume its frame pass covers.");
            return;
        }

        block.frameRenderBounds = true;
    }

    public static void BlockInitContext_set_hardness(long contextId, double value) {
        GrugBlockData block = requireBlockInitContext("BlockInitContext.set_hardness", contextId);
        if (block == null) return;

        block.hardness = (float) value;
    }

    /**
     * Sets the block's explosion resistance, in the unit the game's {@code getExplosionResistance}
     * reports it, so one declared number explodes the same on every loader even though a loader
     * stores it differently.
     */
    public static void BlockInitContext_set_explosion_resistance(long contextId, double value) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_explosion_resistance", contextId);
        if (block == null) return;

        // A negative value cannot mean the same block on every loader: the four older loaders
        // report it back as it was given, while 1.20.6's properties clamp it to 0, so the same
        // declaration would be a different block there. NaN fails this comparison too, and a
        // resistance that is not a number cannot be declared. A bounded defect: the block still
        // loads with the resistance its hardness gives it, and the report names it.
        if (!(value >= 0)) {
            GrugModTreeDefect.report(
                    block.id
                            + ": set_explosion_resistance() has to be from 0 up, and the value was "
                            + value
                            + ".");
            return;
        }

        block.explosionResistance = (float) value;
    }

    public static void BlockInitContext_set_inventory_size(long contextId, double size) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_inventory_size", contextId);
        if (block == null) return;

        block.inventorySize = (int) size;
    }

    /**
     * Sets how much light the block emits, as the fraction of the game's 15 light levels that the
     * versions before 1.20.6 store for it, so one declaration is the same light on every loader:
     * 0.5 is the level those versions store, 7, and 1.20.6 takes that level at registration.
     */
    public static void BlockInitContext_set_light(long contextId, double value) {
        GrugBlockData block = requireBlockInitContext("BlockInitContext.set_light", contextId);
        if (block == null) return;

        // A fraction outside 0 to 1 is a light level the game does not have: the four older loaders
        // would store a negative one or one past the brightest, while 1.20.6's properties would
        // take it as the level as it is, so the same declaration would be a different block there.
        // NaN fails this comparison too. A bounded defect: the block still loads, unlit, and the
        // report names it.
        if (!(value >= 0 && value <= 1)) {
            GrugModTreeDefect.report(
                    block.id
                            + ": set_light() has to be a fraction from 0 to 1, and the value was "
                            + value
                            + ".");
            return;
        }

        block.light = (float) value;
    }

    public static void BlockInitContext_set_material(long contextId, String materialName) {
        GrugBlockData block = requireBlockInitContext("BlockInitContext.set_material", contextId);
        if (block == null) return;

        block.material = materialName;
    }

    /**
     * Declares that the block is a still source of {@code liquid}, so {@code Level.get_liquid}
     * names it and {@code Level.is_liquid_source} answers true for it. The name is declared a
     * liquid as {@code declare_liquid} declares it.
     */
    public static void BlockInitContext_set_liquid(long contextId, String liquid) {
        GrugBlockData block = requireBlockInitContext("BlockInitContext.set_liquid", contextId);
        if (block == null) return;

        if (!GrugRecipeTree.isResourceId(liquid)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "BlockInitContext.set_liquid: "
                            + liquid
                            + " is not a resource id. A liquid name is a namespace, a colon and a"
                            + " path, such as buildcraft:oil.");
            return;
        }
        GrugLiquids.declare(liquid);
        block.liquid = GrugLiquids.canonical(liquid);
    }

    /**
     * Declares that the block is a full, opaque cube even though it draws its own geometry: it
     * blocks light and hides the faces of the blocks beside it, the way a block with a model does.
     *
     * <p>A block that draws its own geometry is otherwise not opaque, which is what lets a pipe or
     * a machine be a shape no model JSON can express. A machine whose reference is a plain full
     * cube, such as BuildCraft's pump, declares this so the cube it draws also behaves like one.
     */
    public static void BlockInitContext_set_opaque_cube(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_opaque_cube", contextId);
        if (block == null) return;

        if (!block.customRender) {
            // A bounded defect: a block that draws a model is already as opaque as its model says,
            // so there is nothing for this call to change and the report names what to call first.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_opaque_cube() needs set_custom_render() or"
                            + " set_frame_render() called before it, since a block that draws a"
                            + " model is already as opaque as its model says.");
            return;
        }

        if (block.flatLighting) {
            // set_flat_lighting() refuses an opaque cube too, so whichever call came second is
            // reported and the block keeps the declaration it had.
            GrugModTreeDefect.report(
                    block.id
                            + ": set_opaque_cube() cannot be declared on a block that declared"
                            + " set_flat_lighting(), since an opaque cube is shaded per side.");
            return;
        }

        block.opaqueCube = true;
    }

    public static void BlockInitContext_set_display_tick(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_display_tick", contextId);
        if (block == null) return;

        block.hasDisplayTick = true;
    }

    public static void BlockInitContext_set_drops_nothing(long contextId) {
        GrugBlockData block =
                requireBlockInitContext("BlockInitContext.set_drops_nothing", contextId);
        if (block == null) return;

        block.dropsNothing = true;
    }

    public static void BlockInitContext_set_shape(long contextId) {
        GrugBlockData block = requireBlockInitContext("BlockInitContext.set_shape", contextId);
        if (block == null) return;

        block.hasShape = true;
    }

    public static void BlockInitContext_set_harvest_tool(
            long contextId, String toolClass, double harvestLevel) {
        GrugBlockData block =
                requireLoaderDeclaration("BlockInitContext.set_harvest_tool", contextId);
        if (block == null) return;

        if (!toolClass.equals("pickaxe")
                && !toolClass.equals("axe")
                && !toolClass.equals("shovel")) {
            GrugModTreeDefect.report(
                    block.id
                            + ": set_harvest_tool() takes \"pickaxe\", \"axe\" or \"shovel\", and"
                            + " the tool class was \""
                            + toolClass
                            + "\".");
            return;
        }

        block.harvestTool = toolClass;
        block.harvestLevel = (int) harvestLevel;
    }

    public static void BlockInitContext_set_face_metadata(long contextId) {
        GrugBlockData block =
                requireLoaderDeclaration("BlockInitContext.set_face_metadata", contextId);
        if (block == null) return;

        block.faceMetadata = true;
    }

    public static void BlockInitContext_set_slab(long contextId) {
        GrugBlockData block = requireLoaderDeclaration("BlockInitContext.set_slab", contextId);
        if (block == null) return;

        block.slab = true;
    }

    public static void BlockInitContext_set_stairs(long contextId) {
        GrugBlockData block = requireLoaderDeclaration("BlockInitContext.set_stairs", contextId);
        if (block == null) return;

        block.stairs = true;
    }

    public static void ItemInitContext_set_part_host(long contextId, String block) {
        GrugItemData item = requireItemDeclaration("ItemInitContext.set_part_host", contextId);
        if (item == null) return;

        item.partHost = block;
    }

    public static void ItemInitContext_set_dispenser_use(long contextId) {
        GrugItemData item = requireItemDeclaration("ItemInitContext.set_dispenser_use", contextId);
        if (item == null) return;

        item.dispenserUse = true;
    }

    public static long ItemInitContext_add_listed_stack(long contextId) {
        GrugItemData item = requireItemDeclaration("ItemInitContext.add_listed_stack", contextId);
        if (item == null) return 0L;

        GrugStore bag = new GrugStore();
        item.listedStacks.add(bag);
        return GrugEntities.addEntity(GrugEntityType.Store, bag);
    }

    public static long BlockInitContext_add_listed_stack(long contextId) {
        GrugBlockData block =
                requireLoaderDeclaration("BlockInitContext.add_listed_stack", contextId);
        if (block == null) return 0L;

        GrugStore bag = new GrugStore();
        block.listedStacks.add(bag);
        return GrugEntities.addEntity(GrugEntityType.Store, bag);
    }

    public static void BlockInitContext_set_replaceable(long contextId) {
        GrugBlockData block =
                requireLoaderDeclaration("BlockInitContext.set_replaceable", contextId);
        if (block == null) return;

        block.replaceable = true;
    }

    public static void BlockInitContext_set_untargetable(long contextId) {
        GrugBlockData block =
                requireLoaderDeclaration("BlockInitContext.set_untargetable", contextId);
        if (block == null) return;

        block.untargetable = true;
    }

    private static GrugItemData requireItemDeclaration(String method, long contextId) {
        GrugItemData item = requireItemInitContext(method, contextId);
        if (item == null) return null;

        if (!GrugCore.getAdapter().appliesItemDeclaration(method)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
            return null;
        }
        return item;
    }

    /** Declares how many items one stack of this item holds. */
    public static void ItemInitContext_set_max_stack(long contextId, double size) {
        if (!requireContext(
                "ItemInitContext.set_max_stack",
                "init",
                contextId,
                GrugDeclarations.itemInitContext())) {
            return;
        }
        GrugItemData item = GrugDeclarations.itemInitContext().item;

        // NaN fails the comparisons too. A bounded defect: the item still loads with the size it
        // had, and the report names it.
        if (!(size >= 1 && size <= 64 && size == Math.floor(size))) {
            GrugModTreeDefect.report(
                    item.id
                            + ": set_max_stack() has to be a whole number from 1 to 64, and the"
                            + " value was "
                            + size
                            + ".");
            return;
        }

        item.maxStack = (int) size;
    }

    public static void ItemInitContext_set_durability(long contextId, double uses) {
        GrugItemData item = requireItemInitContext("ItemInitContext.set_durability", contextId);
        if (item == null) return;

        if (!(uses >= 1)) {
            reportItemDefect(item, "set_durability", "the uses have to be at least 1", uses);
            return;
        }
        item.durability = (int) uses;
    }

    public static void ItemInitContext_set_tool(
            long contextId, String toolClass, double harvestLevel, double speed) {
        GrugItemData item = requireItemInitContext("ItemInitContext.set_tool", contextId);
        if (item == null) return;

        if (!TOOL_CLASSES.contains(toolClass)) {
            GrugModTreeDefect.report(
                    item.id + ": set_tool(): \"" + toolClass + "\" is not a tool class.");
            return;
        }
        item.toolClass = toolClass;
        item.harvestLevel = (int) harvestLevel;
        item.toolSpeed = (float) speed;
    }

    public static void ItemInitContext_set_attack_damage(long contextId, double damage) {
        GrugItemData item = requireItemInitContext("ItemInitContext.set_attack_damage", contextId);
        if (item == null) return;

        item.attackDamage = (int) damage;
    }

    private static final List<String> TOOL_CLASSES =
            Arrays.asList("pickaxe", "axe", "shovel", "hoe", "sword");

    private static void reportItemDefect(
            GrugItemData item, String method, String rule, double value) {
        GrugModTreeDefect.report(
                item.id + ": " + method + "(): " + rule + ", and was " + value + ".");
    }

    /** {@link #requireBlockInitContext} for an item's {@code init()}. */
    private static GrugItemData requireItemInitContext(String method, long contextId) {
        if (!requireContext(method, "init", contextId, GrugDeclarations.itemInitContext())) {
            return null;
        }
        return GrugDeclarations.itemInitContext().item;
    }

    /**
     * {@link #requireBlockInitContext} for a declaration that only some loaders apply so far: the
     * others report it, so a block never silently loses what it declared (#2439).
     */
    private static GrugBlockData requireLoaderDeclaration(String method, long contextId) {
        GrugBlockData block = requireBlockInitContext(method, contextId);
        if (block == null) return null;

        if (!GrugCore.getAdapter().appliesBlockDeclaration(method)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
            return null;
        }
        return block;
    }

    /**
     * The block whose {@code init()} {@code contextId} was passed to, or null, after a report, when
     * that call is not the one running now.
     */
    private static GrugBlockData requireBlockInitContext(String method, long contextId) {
        if (!requireContext(method, "init", contextId, GrugDeclarations.initContext())) {
            return null;
        }
        return GrugDeclarations.initContext().block;
    }

    /**
     * The absolute value of a number: negative zero gives 0, NaN stays NaN, and the infinities stay
     * themselves, which is Java's {@code Math.abs}.
     */
    public static double Math_abs(double value) {
        return Math.abs(value);
    }

    /**
     * The angle from the positive X axis to the point {@code (x, y)}: {@code y} comes first, as in
     * Java's {@code Math.atan2}, and the answer is from -pi to pi and keeps the signs of its
     * arguments. From {@code StrictMath} so every platform agrees.
     */
    public static double Math_atan2(double y, double x) {
        return StrictMath.atan2(y, x);
    }

    /** The smallest whole number at or above the given number, the pair of {@link #Math_floor}. */
    public static double Math_ceil(double value) {
        return Math.ceil(value);
    }

    /** The cosine of an angle in radians, from {@code StrictMath} so every platform agrees. */
    public static double Math_cos(double angle) {
        return StrictMath.cos(angle);
    }

    /** The hyperbolic cosine of a number, from {@code StrictMath} so every platform agrees. */
    public static double Math_cosh(double value) {
        return StrictMath.cosh(value);
    }

    /**
     * The largest whole number at or below the given number, which is how a position becomes the
     * block coordinate it is in.
     */
    public static double Math_floor(double value) {
        return Math.floor(value);
    }

    /** The larger of two numbers, NaN propagating and -0.0 losing to 0.0, as in Java. */
    public static double Math_max(double a, double b) {
        return Math.max(a, b);
    }

    /** The smaller of two numbers, NaN propagating and -0.0 winning against 0.0, as in Java. */
    public static double Math_min(double a, double b) {
        return Math.min(a, b);
    }

    /** A number raised to a power, from {@code StrictMath} so every platform agrees. */
    public static double Math_pow(double base, double exponent) {
        return StrictMath.pow(base, exponent);
    }

    /**
     * Java's {@code int ^}: each number is cut to a whole number and its low 32 bits, and NaN and
     * the infinities count as 0.
     */
    public static double Math_xor(double first, double second) {
        return lowBits(first) ^ lowBits(second);
    }

    private static int lowBits(double value) {
        // The remainder of NaN or an infinity is NaN, which casts to 0.
        return (int) (long) (value % 4294967296.0);
    }

    /**
     * What is left of {@code value} after dividing by {@code divisor}, with the sign of {@code
     * value}, which is Java's {@code %} on doubles, C's {@code fmod}, and what BuildCraft's {@code
     * % 20} reads.
     */
    public static double Math_remainder(double value, double divisor) {
        if (divisor == 0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "Math.remainder: The divisor cannot be 0.");
            return 0;
        }
        return value % divisor;
    }

    /** Half a turn in radians, exactly {@code Math.PI}. */
    public static double Math_pi() {
        return Math.PI;
    }

    /** A whole turn in radians, exactly {@code 2 * Math.PI}. */
    public static double Math_tau() {
        return 2 * Math.PI;
    }

    /** The sine of an angle in radians, from {@code StrictMath} so every platform agrees. */
    public static double Math_sin(double angle) {
        return StrictMath.sin(angle);
    }

    /**
     * The sign of a number: 1, -1, or the number itself when it is zero, negative zero or NaN,
     * which is Java's {@code Math.signum}.
     */
    public static double Math_sign(double value) {
        return Math.signum(value);
    }

    /** The hyperbolic sine of a number, from {@code StrictMath} so every platform agrees. */
    public static double Math_sinh(double value) {
        return StrictMath.sinh(value);
    }

    /** The square root of a number, which IEEE 754 defines exactly: a negative gives NaN. */
    public static double Math_sqrt(double value) {
        return Math.sqrt(value);
    }

    /**
     * The same angle in degrees, as one multiplication by 180/pi. {@code StrictMath.toDegrees} is
     * not bit-stable across JVM versions: Java 8 multiplies by 180 and then divides by pi, which
     * rounds twice, while Java 9 and later multiply by 180/pi once. The {@code 1.2.5-forge} loader
     * runs Java 8, so delegating answered by a last bit differently there than on every other
     * loader, on about a quarter of all inputs, and the helix compares that angle against cell
     * boundaries. The entry therefore does the multiply itself: it is the Java 9 form, which is
     * also the reference's own runtime, and the form the smoketest's C host computes, so every
     * loader and the smoketest agree.
     */
    public static double Math_to_degrees(double radians) {
        return radians * (180.0 / StrictMath.PI);
    }

    /**
     * The text of a number: a whole number as an integer with no decimal point or exponent, other
     * numbers as Java's shortest text that reads back as the same double, in no locale.
     */
    public static String String_from_number(double value) {
        return numberText(value);
    }

    /** What {@link #String_from_number} answers, split out so a unit test can reach every case. */
    static String numberText(double value) {
        if (Double.isFinite(value) && value == Math.rint(value)) {
            return new java.math.BigDecimal(value).toBigInteger().toString();
        }
        return GrugJavaNumbers.doubleText(value);
    }

    /** The sign of Java's {@code String.compareTo}: -1, 0 or 1. */
    public static double String_compare(String first, String second) {
        return Integer.signum(first.compareTo(second));
    }

    public static String String_lowercase(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    /** The two texts joined, the first then the second. */
    public static String String_concat(String first, String second) {
        return first + second;
    }

    /** The language a mod's language files are read from when the client names none. */
    static final String DEFAULT_LANGUAGE = "en_us";

    /**
     * Where a mod's language files live, relative to its own directory: the path the game's
     * resource side reads, so a screen's text and the game's own text for a key come from one file.
     */
    static final String LANGUAGE_DIRECTORY = "assets/grug/lang";

    /**
     * One mod's language texts for one language, with en_us beside them so a key the selected
     * language lacks falls back to it. Read once per mod, language and version of the files,
     * because a screen asks for its labels on every frame and a file read and parse per label would
     * show up in the frame time.
     *
     * <p>The version is what {@link #langFileStamp} reads from the files this pair came from, so a
     * rewritten file answers its new text on the next call without a restart, and a pair that has
     * not changed is kept.
     */
    private static final class Translations {
        private final String stamp;
        private final Map<String, String> selected;
        private final Map<String, String> fallback;

        Translations(String stamp, Map<String, String> selected, Map<String, String> fallback) {
            this.stamp = stamp;
            this.selected = selected;
            this.fallback = fallback;
        }

        /** The text of {@code key}, or null when neither file has it. */
        String find(String key) {
            String text = selected == null ? null : selected.get(key);
            if (text == null && fallback != null) {
                text = fallback.get(key);
            }
            return text;
        }
    }

    /**
     * The parsed language files, by mod and language. Only a complete read is kept: a file that
     * does not parse is reported on every call that needs it, the way {@code File.read_text} reads
     * and reports on every call, and a later fix of the file is then seen without a restart.
     *
     * <p>An entry is not stale either, because it remembers the version of the files it came from
     * and a call whose files have changed reads them again: a player who edits a language file sees
     * the new text on the next call. Keeping the version in the entry rather than in the key means
     * an edit replaces the entry instead of leaving the old one beside it. The files are the mod's
     * shipped asset files, which no writable copy overrides.
     */
    private static final Map<String, Translations> translations = new HashMap<>();

    /**
     * The text the calling mod's language file gives for {@code key}, in the language the client
     * runs, with en_us as the fallback and the key itself when neither has it.
     *
     * <p>The mod is the one whose overlay, screen or test script is running: the key names no
     * resource literal, so there is nothing else for the host to read it from. A call made outside
     * such a script is refused, because no mod's language file can be named then. Only that mod's
     * own file is read, so another mod's key answers the key itself.
     */
    public static String String_translate(String key) {
        return translate("String.translate", key, null);
    }

    /**
     * {@link #String_translate} with the text's one {@code %s} replaced by {@code value} once, the
     * way {@code String.format} fills the reference's placeholders. The value goes in as it is, so
     * a {@code %} it holds is not read as a format.
     */
    public static String String_translate_with(String key, String value) {
        return translate("String.translate_with", key, value);
    }

    private static String translate(String method, String key, String value) {
        String mod = GrugScriptDispatch.runningMod();
        if (mod == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": no overlay, screen or test script of a mod is running, so there is"
                            + " no mod whose language file could answer "
                            + "\""
                            + key
                            + "\".");
            return key;
        }
        String text = translationsFor(method, mod).find(key);
        if (text == null) {
            text = key;
        }
        if (value == null) {
            return text;
        }
        int at = text.indexOf("%s");
        if (at < 0) {
            return text;
        }
        return text.substring(0, at) + value + text.substring(at + 2);
    }

    /**
     * The language tables of {@code mod}, reading them the first time this language is asked.
     *
     * <p>Both files follow one contract: a file this host cannot read, whether because its path is
     * refused, it is not a regular file, its bytes are not UTF-8 or its JSON does not parse,
     * contributes no texts, is reported on every call, and the other file still answers. Nothing is
     * kept for a pair of which either file cannot be read, so a fix is seen without a restart.
     */
    private static Translations translationsFor(String method, String mod) {
        String language = GrugCore.getAdapter().languageCode();
        if (language == null || language.isEmpty()) {
            language = DEFAULT_LANGUAGE;
        }
        language = language.toLowerCase(Locale.ROOT);
        String problem = languageCodeProblem(language);
        if (problem != null) {
            // The code names no file this host will build, so it is refused rather than read and
            // the pair is not cached, exactly as a file that cannot be read is.
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return new Translations("", null, null);
        }
        boolean fallback = !language.equals(DEFAULT_LANGUAGE);
        String cacheKey = mod + "\n" + language;
        // A null stamp means the cache cannot tell this file's changes, so the cache is skipped and
        // the read below reports why, once per call.
        String stamp = langFileStamp(mod, language);
        if (stamp != null && fallback) {
            String fallbackStamp = langFileStamp(mod, DEFAULT_LANGUAGE);
            stamp = fallbackStamp == null ? null : stamp + "\n" + fallbackStamp;
        }
        if (stamp != null) {
            synchronized (translations) {
                Translations cached = translations.get(cacheKey);
                if (cached != null && cached.stamp.equals(stamp)) {
                    return cached;
                }
            }
        }
        LangFile selected = readLangFile(method, mod, language);
        LangFile fallbackFile = fallback ? readLangFile(method, mod, DEFAULT_LANGUAGE) : selected;
        Translations made =
                new Translations(stamp == null ? "" : stamp, selected.texts, fallbackFile.texts);
        if (stamp == null || selected.broken || fallbackFile.broken) {
            return made;
        }
        synchronized (translations) {
            translations.put(cacheKey, made);
        }
        return made;
    }

    /**
     * Why {@code language} is not a code this host will build a language file name from, or null
     * when it is one. Only lowercase letters, digits and underscore are accepted, so a code that
     * holds a path separator, a dot, a backslash or an absolute path is refused rather than read,
     * the way {@code File.open} refuses a path outside the mod's own directory, and so is a name
     * Windows keeps for a device, through the same check {@link GrugModData} makes.
     */
    static String languageCodeProblem(String language) {
        for (int i = 0; i < language.length(); i++) {
            char c = language.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_')) {
                return "the loader's language code \""
                        + language
                        + "\" is not a file name: it may hold only lowercase letters, digits and"
                        + " underscore, so it names no language file.";
            }
        }
        if (GrugModData.isReserved(language)) {
            return "the loader's language code \""
                    + language
                    + "\" is a device name Windows keeps for itself, so it names no language"
                    + " file.";
        }
        return null;
    }

    /**
     * The file a mod's language texts for {@code language} are read from, proven to stay inside the
     * mod's own directory: {@link GrugModData#resolve} walks every component below the mods
     * directory and refuses a symbolic link or junction at any of them, the same walk {@code
     * File.open} makes, so a link cannot point the read at another mod's file or outside the tree.
     */
    private static Path langFile(String mod, String language) throws IOException {
        File modsDir = GrugCore.getAdapter().getGrugModsDirectory();
        Path anchor = modsDir.toPath();
        Path root = anchor.toAbsolutePath().normalize().resolve(mod);
        return GrugModData.resolve(
                anchor, root, LANGUAGE_DIRECTORY + "/" + language + ".json", false);
    }

    /**
     * The version of one of a mod's language files, as the cache above compares it: the path a read
     * would take and its size and modification time, or a fixed marker when no file is there.
     *
     * <p>A stat is what a screen pays per label instead of a read, which is why the read is cached
     * at all. The size is in the stamp beside the time because it is the one change a timestamp of
     * coarse granularity can miss, as on a filesystem that writes whole seconds.
     *
     * <p>Null means the cache cannot tell this file's changes, because its path is refused or it
     * cannot be statted or is not a regular file: the caller then reads it, so the reason is
     * reported once, and keeps nothing in the cache.
     */
    private static String langFileStamp(String mod, String language) {
        try {
            Path file = langFile(mod, language);
            BasicFileAttributes attributes =
                    Files.readAttributes(
                            file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attributes.isRegularFile()) {
                return null;
            }
            return file
                    + " "
                    + attributes.size()
                    + " "
                    + attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS);
        } catch (NoSuchFileException e) {
            return "absent";
        } catch (IllegalArgumentException | IOException e) {
            return null;
        }
    }

    /** One language file's texts: an absent file is empty, and an unreadable one is marked. */
    private static final class LangFile {
        private static final LangFile MISSING = new LangFile(null, false);

        private final Map<String, String> texts;
        private final boolean broken;

        LangFile(Map<String, String> texts, boolean broken) {
            this.texts = texts;
            this.broken = broken;
        }
    }

    /** The texts of one of a mod's language files, or an empty one when it is absent. */
    private static LangFile readLangFile(String method, String mod, String language) {
        String path = LANGUAGE_DIRECTORY + "/" + language + ".json";
        String text;
        try {
            Path file = langFile(mod, language);
            // The stamp the caller compared was read a moment before this, so this stat is made
            // again here rather than assumed to still hold.
            BasicFileAttributes attributes =
                    Files.readAttributes(
                            file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!attributes.isRegularFile()) {
                throw new IllegalArgumentException(
                        "The path \"" + path + "\" names a directory, not a file.");
            }
            // The same strict UTF-8 read File.read_text makes, so bytes that are not UTF-8 are
            // reported rather than replaced with a substitute character.
            text = GrugModData.text(file, path);
        } catch (NoSuchFileException e) {
            return LangFile.MISSING;
        } catch (IllegalArgumentException | IOException e) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + e.getMessage());
            return new LangFile(null, true);
        }
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr,
                        method
                                + ": the mod's language file \""
                                + path
                                + "\" is not a JSON object of texts.");
                return new LangFile(null, true);
            }
            Map<String, String> texts = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : parsed.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                    texts.put(entry.getKey(), value.getAsString());
                }
            }
            return new LangFile(texts, false);
        } catch (RuntimeException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method
                            + ": the mod's language file \""
                            + path
                            + "\" is not JSON text: "
                            + e.getMessage());
            return new LangFile(null, true);
        }
    }

    /**
     * The one character whose Unicode code point the number is, as text, which is how a mod turns
     * the key code it was given into the character it types.
     */
    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static String String_from_character(double code) {
        String problem = characterProblem(code);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "String.from_character: " + problem);
            return "";
        }
        return new String(Character.toChars((int) code));
    }

    /** Why from_character refuses this code, or null when it is a Unicode code point. */
    static String characterProblem(double code) {
        boolean surrogate = code >= Character.MIN_SURROGATE && code <= Character.MAX_SURROGATE;
        if (!(code >= 1 && code <= Character.MAX_CODE_POINT)
                || code != Math.floor(code)
                || surrogate) {
            return "The code has to be a whole number from 1 to "
                    + Character.MAX_CODE_POINT
                    + " that is not a surrogate, and was "
                    + code
                    + ".";
        }
        return null;
    }

    /** How many characters the text has, counting a character outside the basic plane once. */
    public static double String_length(String text) {
        return text.codePointCount(0, text.length());
    }

    /** The whole number the text writes, or an empty Option when it does not write one. */
    public static long String_to_integer(String text) {
        Double value = null;
        try {
            value = (double) Integer.parseInt(text);
        } catch (NumberFormatException e) {
            // Not a whole number, which is what the empty Option says.
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(value));
    }

    /** The number the text writes, or an empty Option when it does not write one. */
    public static long String_to_number(String text) {
        Double value = null;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            // Not a number, which is what the empty Option says.
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(value));
    }

    /**
     * The float the text writes, widened to a number, or an empty Option when it writes none. It is
     * {@code Float.parseFloat} and not {@code String_to_number} narrowed, because the two round a
     * text with more digits than a float holds differently.
     */
    public static long String_to_float(String text) {
        Double value = null;
        try {
            value = (double) Float.parseFloat(text);
        } catch (NumberFormatException e) {
            // Not a float, which is what the empty Option says.
        }
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(value));
    }

    /** Whether the texts are equal, ignoring the case of each character, as Java compares them. */
    public static boolean String_equals_ignore_case(String text, String other) {
        return text.equalsIgnoreCase(other);
    }

    /** The text without the characters at its ends that are U+0020 or below. */
    public static String String_trim(String text) {
        return text.trim();
    }

    /** Where the needle first appears in the text, counted in characters, or -1. */
    public static double String_index_of(String text, String needle) {
        int at = text.indexOf(needle);
        return at < 0 ? -1 : text.codePointCount(0, at);
    }

    /** Java's own text for the float the number becomes. */
    public static String String_from_float(double value) {
        return GrugJavaNumbers.floatText(value);
    }

    /** Java's own text for the number, as a 64-bit value. */
    public static String String_from_double(double value) {
        return GrugJavaNumbers.doubleText(value);
    }

    /**
     * The characters of the text from start up to but not including end, counted from 0 in the
     * characters String.length counts.
     */
    @GrugGenerated("reports an argument refusal through the VM, which a unit test has no game for")
    public static String String_substring(String text, double start, double end) {
        String problem = substringProblem(text, start, end);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "String.substring: " + problem);
            return "";
        }
        int from = text.offsetByCodePoints(0, (int) start);
        int to = text.offsetByCodePoints(from, (int) end - (int) start);
        return text.substring(from, to);
    }

    /** Why substring refuses this range of the text, or null when it is a range inside it. */
    static String substringProblem(String text, double start, double end) {
        int length = text.codePointCount(0, text.length());
        if (!(start >= 0 && end >= start && end <= length)
                || start != Math.floor(start)
                || end != Math.floor(end)) {
            return "The range has to be whole numbers with 0 <= start <= end <= "
                    + length
                    + ", the length of the text, and was "
                    + start
                    + " to "
                    + end
                    + ".";
        }
        return null;
    }

    // Orientation (#2439), saved with the block entity.

    private static Object orientedEntity(String method, long blockEntityId) {
        Object blockEntity = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
        if (!GrugSavedNumbers.isHolder(blockEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "BlockEntity." + method + ": Only a grug block entity has an orientation.");
            return null;
        }
        return blockEntity;
    }

    private static void saveOrientation(Object blockEntity, double saved) {
        worldChanged();
        GrugSavedNumbers.set(blockEntity, GrugOrientation.KEY, saved);
        GrugCore.getAdapter().redraw(blockEntity);
    }

    public static double BlockEntity_get_forward(long blockEntityId) {
        Object blockEntity = orientedEntity("get_forward", blockEntityId);
        return blockEntity == null
                ? 0
                : GrugOrientation.forward(GrugSavedNumbers.get(blockEntity, GrugOrientation.KEY));
    }

    public static double BlockEntity_get_up(long blockEntityId) {
        Object blockEntity = orientedEntity("get_up", blockEntityId);
        return blockEntity == null
                ? 0
                : GrugOrientation.up(GrugSavedNumbers.get(blockEntity, GrugOrientation.KEY));
    }

    public static void BlockEntity_set_orientation(long blockEntityId, double forward, double up) {
        String problem = GrugOrientation.problem(forward, up);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "BlockEntity.set_orientation: " + problem);
            return;
        }
        Object blockEntity = orientedEntity("set_orientation", blockEntityId);
        if (blockEntity != null) {
            saveOrientation(blockEntity, GrugOrientation.pack((int) forward, (int) up));
        }
    }

    public static void BlockEntity_orient_to(long blockEntityId, long playerId) {
        Object blockEntity = orientedEntity("orient_to", blockEntityId);
        if (blockEntity == null) return;
        withEntity(
                "BlockEntity.orient_to",
                "player",
                playerId,
                player -> {
                    ModLoaderAdapter adapter = GrugCore.getAdapter();
                    saveOrientation(
                            blockEntity,
                            GrugOrientation.facingPlayer(
                                    adapter.playerYaw(player), adapter.playerPitch(player)));
                });
    }

    public static void BlockEntity_turn(long blockEntityId, double axis) {
        if (!GrugOrientation.isDirection(axis)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "BlockEntity.turn: The axis is a direction from 0 to 5, not " + axis + ".");
            return;
        }
        Object blockEntity = orientedEntity("turn", blockEntityId);
        if (blockEntity == null) return;
        double saved = GrugSavedNumbers.get(blockEntity, GrugOrientation.KEY);
        saveOrientation(
                blockEntity,
                GrugOrientation.pack(
                        GrugOrientation.turned(GrugOrientation.forward(saved), (int) axis),
                        GrugOrientation.turned(GrugOrientation.up(saved), (int) axis)));
    }

    public static void RenderContext_draw_oriented_model(
            long contextId, String modelPath, double forward, double up) {
        String problem = GrugOrientation.problem(forward, up);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "RenderContext.draw_oriented_model: " + problem);
            return;
        }
        int[] turns = GrugOrientation.quarterTurns((int) forward, (int) up);
        RenderContext_draw_model(
                contextId, modelPath, turns[0] * 90, turns[1] * 90, turns[2] * 90, 0, 0, 0);
    }

    public static void RenderFrameContext_draw_oriented_model(
            long contextId, String modelPath, double forward, double up, double spin) {
        String method = "RenderFrameContext.draw_oriented_model";
        if (!requireContext(method, contextId)) return;
        String problem = GrugOrientation.problem(forward, up);
        if (problem == null) {
            problem =
                    GrugRenderPass.recordOrientedFrameModel(
                            GrugCore.getAdapter().getGrugModsDirectory(),
                            modelPath,
                            spin,
                            GrugOrientation.quarterTurns((int) forward, (int) up));
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
        }
    }

    public static void RenderFrameContext_draw_turned_model(
            long contextId,
            String modelPath,
            double xDegrees,
            double yDegrees,
            double zDegrees,
            double dx,
            double dy,
            double dz) {
        String method = "RenderFrameContext.draw_turned_model";
        if (!requireContext(method, contextId)) return;
        String problem =
                GrugRenderPass.recordTurnedFrameModel(
                        GrugCore.getAdapter().getGrugModsDirectory(),
                        modelPath,
                        xDegrees,
                        yDegrees,
                        zDegrees,
                        dx,
                        dy,
                        dz);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
        }
    }

    // What the players are told (#2439).

    public static void Level_play_sound(
            long levelId, double x, double y, double z, String sound, double volume, double pitch) {
        String problem = soundNameProblem(sound);
        if (problem == null && !(Double.isFinite(volume) && Double.isFinite(pitch))) {
            problem = "The volume and pitch have to be finite.";
        }
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, "Level.play_sound: " + problem);
            return;
        }
        GrugHeard.sound(sound);
        withWorld(
                "Level.play_sound",
                "level",
                levelId,
                (access, level) -> {
                    if (!access.playSound(
                            level,
                            x,
                            y,
                            z,
                            sound.substring(sound.indexOf(':') + 1),
                            (float) volume,
                            (float) pitch)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "Level.play_sound is not implemented on this loader yet (#2439).");
                    }
                    return null;
                },
                null);
    }

    public static void Player_send_message(long playerId, String text) {
        GrugHeard.chat(text);
        withAccess(
                "Player.send_message",
                "player",
                playerId,
                (access, player) -> {
                    if (!access.sendMessage(player, text)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "Player.send_message is not implemented on this loader yet"
                                        + " (#2439).");
                    }
                    return null;
                },
                null);
    }

    public static double TestTickContext_heard_sounds(long contextId, String name) {
        if (!requireTickContext("TestTickContext.heard_sounds", contextId)) return 0;
        return GrugHeard.sounds(name);
    }

    public static double TestTickContext_heard_chat(long contextId, String line) {
        if (!requireTickContext("TestTickContext.heard_chat", contextId)) return 0;
        return GrugHeard.chats(line);
    }

    public static void TestTickContext_set_sneaking(
            long contextId, long playerId, boolean sneaking) {
        if (!requireTickContext("TestTickContext.set_sneaking", contextId)) return;
        withEntity(
                "TestTickContext.set_sneaking",
                "player",
                playerId,
                player -> GrugTestState.forcedSneaking = sneaking);
    }

    public static void TestTickContext_use_held_item(long contextId, long playerId) {
        if (!requireTickContext("TestTickContext.use_held_item", contextId)) return;
        worldChanged();
        withAccess(
                "TestTickContext.use_held_item",
                "player",
                playerId,
                (access, player) -> {
                    if (!access.useHeldItem(player)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "TestTickContext.use_held_item: The held item has no use to run.");
                    }
                    return null;
                },
                null);
    }

    // Stacks in records and copies (#2439).

    public static boolean ItemStack_matches(long stackId, long otherId) {
        return withStacks(
                "ItemStack.matches",
                "item stack",
                stackId,
                (stacks, stack) ->
                        withStack(
                                "ItemStack.matches",
                                otherId,
                                other -> sameStack(stacks, stack, other),
                                false),
                false);
    }

    /** The game's copy of a stack carries its data id, so a copy gets rows of its own. */
    private static Object unshareData(GrugStacks stacks, Object copy) {
        String id = stacks.dataId(copy);
        if (id != null) stacks.setDataId(copy, GrugStore.newBag(GrugStore.forBag(id)));
        return copy;
    }

    /**
     * Whether two stacks a record keeps are equal by value, which no record's loader differs on.
     */
    static boolean sameKeptStack(Object stack, Object other) {
        GrugStacks stacks = stacks("ItemStack.matches");
        return stacks != null
                && GrugCore.getAdapter().getStackCount(stack)
                        == GrugCore.getAdapter().getStackCount(other)
                && sameStack(stacks, stack, other);
    }

    private static boolean sameStack(GrugStacks stacks, Object stack, Object other) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        return adapter.getStackItem(stack) == adapter.getStackItem(other)
                && adapter.getStackDamage(stack) == adapter.getStackDamage(other)
                && Objects.equals(stacks.customName(stack), stacks.customName(other))
                && GrugStore.sameData(stacks.dataId(stack), stacks.dataId(other));
    }

    public static long ItemStack_with_count(long stackId, double count) {
        if (!(count >= 1 && count <= Integer.MAX_VALUE && count == Math.floor(count))) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "ItemStack.with_count: The count has to be a whole number from 1, and was "
                            + count
                            + ".");
            return 0;
        }
        return withStacks(
                "ItemStack.with_count",
                "item stack",
                stackId,
                (stacks, stack) -> {
                    Object copy = stacks.withCount(stack, (int) count);
                    if (copy == null) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                "ItemStack.with_count is not implemented on this loader yet"
                                        + " (#2439).");
                        return 0L;
                    }
                    unshareData(stacks, copy);
                    return GrugEntities.addEntity(GrugEntityType.ItemStack, copy);
                },
                0L);
    }

    public static long Store_get_list_stack(long storeId, String key, double index, String field) {
        return withStore(
                "Store.get_list_stack",
                storeId,
                store -> {
                    Object stack = store.getListStack(key, index, field);
                    GrugStacks stacks = stacks("Store.get_list_stack");
                    return stackOption(
                            stack == null || stacks == null
                                    ? null
                                    : unshareData(stacks, stacks.copyStack(stack)));
                },
                0L);
    }

    public static void Store_set_list_stack(
            long storeId, String key, double index, String field, long stackId) {
        withStacks(
                "Store.set_list_stack",
                "item stack",
                stackId,
                (stacks, stack) -> {
                    changeStore(
                            "Store.set_list_stack",
                            storeId,
                            store ->
                                    store.setListStack(
                                            key,
                                            index,
                                            field,
                                            unshareData(stacks, stacks.copyStack(stack))));
                    return null;
                },
                null);
    }

    public static double Level_get_light(long levelId, double x, double y, double z) {
        return withWorld(
                "Level.get_light",
                "level",
                levelId,
                (access, level) -> (double) access.light(level, x, y, z),
                0.0);
    }

    public static double Level_get_light_opacity(long levelId, double x, double y, double z) {
        return withWorld(
                "Level.get_light_opacity",
                "level",
                levelId,
                (access, level) -> (double) access.lightOpacity(level, x, y, z),
                0.0);
    }

    public static boolean Level_is_raining_at(long levelId, double x, double y, double z) {
        return withWorld(
                "Level.is_raining_at",
                "level",
                levelId,
                (access, level) -> access.rainingAt(level, x, y, z),
                false);
    }

    public static double Level_count_entities_in_chunk(long levelId, double x, double z) {
        return withWorld(
                "Level.count_entities_in_chunk",
                "level",
                levelId,
                (access, level) -> (double) access.entityCountInChunk(level, x, z),
                0.0);
    }

    public static void Level_damage_entities(
            long levelId, double x, double y, double z, double radius, double amount) {
        changeWorld(
                "Level.damage_entities",
                "level",
                levelId,
                (access, level) -> access.damageEntities(level, x, y, z, radius, amount));
    }

    public static void Level_prime_tnt(long levelId, double x, double y, double z, double fuse) {
        changeWorld(
                "Level.prime_tnt",
                "level",
                levelId,
                (access, level) -> {
                    if (!access.primeTnt(level, x, y, z, (int) fuse)) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr, "Level.prime_tnt: the block is not minecraft:tnt");
                    }
                });
    }

    public static long Server_get_level(long serverId, String dimension) {
        ModLoaderAdapter adapter = GrugCore.getAdapter();
        Object level = adapter.getLevel();
        boolean loaded = level != null && dimension.equals(adapter.levelDimension(level));
        Object handle = loaded ? GrugEntities.addEntity(GrugEntityType.Level, level) : null;
        return GrugEntities.addEntity(GrugEntityType.Option, new GrugOption(handle));
    }

    public static double Player_get_held_slot(long playerId) {
        return withStacks(
                "Player.get_held_slot",
                "player",
                playerId,
                (stacks, player) -> (double) stacks.heldSlot(player),
                0.0);
    }

    public static void Player_set_inventory_stack(long playerId, double slot, long stackId) {
        worldChanged();
        withStacks(
                "Player.set_inventory_stack",
                "player",
                playerId,
                (stacks, player) ->
                        withStack(
                                "Player.set_inventory_stack",
                                stackId,
                                stack -> {
                                    if (inventorySlot("Player.set_inventory_stack", slot)) {
                                        stacks.setInventoryStack(player, (int) slot, stack);
                                    }
                                    return null;
                                },
                                null),
                null);
    }

    public static String item_block(long itemId, double damage) {
        return withWorld(
                "item_block",
                "item",
                itemId,
                (access, item) -> access.itemBlock(item, (int) damage),
                "");
    }

    public static double item_max_damage(long itemId) {
        return withStacks(
                "item_max_damage",
                "item",
                itemId,
                (stacks, item) -> (double) stacks.maxDamage(item),
                0.0);
    }

    /** No ore dictionary before Forge's: an item matches itself at its damage alone. */
    public static boolean ore_matches(
            long itemId, double damage, long otherId, double otherDamage) {
        return withEntity(
                "ore_matches",
                "item",
                itemId,
                item ->
                        withEntity(
                                "ore_matches",
                                "item",
                                otherId,
                                other -> item == other && damage == otherDamage,
                                false),
                false);
    }

    public static void ItemStack_clear_custom_name(long stackId) {
        worldChanged();
        withStacks(
                "ItemStack.clear_custom_name",
                "item stack",
                stackId,
                (stacks, stack) -> {
                    stacks.setCustomName(stack, null);
                    return null;
                },
                null);
    }

    public static long BlockEntity_get_saved_list_stack(
            long blockEntityId, String name, double index) {
        return withSavedRecord(
                "get_saved_list_stack",
                blockEntityId,
                name,
                index,
                (blockEntity, record) -> {
                    GrugStacks stacks = stacks("BlockEntity.get_saved_list_stack");
                    Object stack = record.stack();
                    return stackOption(
                            stack == null || stacks == null ? null : stacks.copyStack(stack));
                },
                () -> stackOption(null));
    }

    public static void BlockEntity_set_saved_list_stack(
            long blockEntityId, String name, double index, long stackId) {
        worldChanged();
        withSavedRecord(
                "set_saved_list_stack",
                blockEntityId,
                name,
                index,
                (blockEntity, record) ->
                        withStacks(
                                "BlockEntity.set_saved_list_stack",
                                "item stack",
                                stackId,
                                (stacks, stack) -> {
                                    GrugSavedLists.setStack(
                                            blockEntity, record, stacks.copyStack(stack));
                                    return null;
                                },
                                null),
                NO_RESULT);
    }

    public static double BlockEntity_get_viewer_count(long blockEntityId) {
        return (double)
                GrugCore.getAdapter()
                        .viewerCount(HostFunctionHelpers.resolveBlockEntity(blockEntityId));
    }

    public static long RenderContext_get_viewer(long contextId) {
        if (!requireContext("RenderContext.get_viewer", contextId)) return 0;
        GrugRenderPass.askViewer();
        return entityOption(GrugEntityType.Player, GrugCore.getAdapter().meshViewer());
    }

    public static void RenderFrameContext_draw_flat_item(
            long contextId,
            long itemId,
            double damage,
            double face,
            double u,
            double v,
            double size) {
        String method = "RenderFrameContext.draw_flat_item";
        if (!requireFaceDraw(method, contextId, face, u, v, size)) return;
        if (!(damage >= 0 && damage <= Integer.MAX_VALUE && damage == Math.floor(damage))) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": The damage has to be a whole number from 0 up.");
            return;
        }
        withEntity(
                method,
                "item",
                itemId,
                item ->
                        GrugRenderPass.recordFace(
                                GrugFaceDraw.icon(item, (int) damage, (int) face, u, v, size)));
    }

    public static void RenderFrameContext_draw_text(
            long contextId,
            String text,
            double face,
            double u,
            double v,
            double height,
            long colorId) {
        String method = "RenderFrameContext.draw_text";
        if (!requireFaceDraw(method, contextId, face, u, v, height)) return;
        withEntity(
                method,
                "color",
                colorId,
                color ->
                        GrugRenderPass.recordFace(
                                GrugFaceDraw.line(
                                        text, ((Color) color).getRGB(), (int) face, u, v, height)));
    }

    private static boolean requireFaceDraw(
            String method, long contextId, double face, double u, double v, double size) {
        if (!requireContext(method, contextId)) return false;
        if (!GrugCore.getAdapter().drawsFaceOverlays()) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + " is not implemented on this loader yet (#2439).");
            return false;
        }
        String problem = GrugFaceDraw.problem(face, u, v, size);
        if (problem != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, method + ": " + problem);
            return false;
        }
        return true;
    }

    private static <T> T itemView(String method, long contextId, Class<T> kind) {
        if (!requireContext(method, "item view", contextId, GrugItemViews.context())) return null;
        Object view = GrugItemViews.context();
        return kind.isInstance(view) ? kind.cast(view) : null;
    }

    public static void ItemTooltipContext_add_line(long contextId, String line) {
        GrugItemViews.Tooltip tooltip =
                itemView("ItemTooltipContext.add_line", contextId, GrugItemViews.Tooltip.class);
        if (tooltip != null) tooltip.lines.add(line);
    }

    public static void ItemTooltipContext_append_name(long contextId, String text) {
        GrugItemViews.Tooltip tooltip =
                itemView("ItemTooltipContext.append_name", contextId, GrugItemViews.Tooltip.class);
        if (tooltip != null) tooltip.nameSuffix.append(text);
    }

    public static void ItemTooltipContext_set_bar(long contextId, double fraction) {
        String method = "ItemTooltipContext.set_bar";
        GrugItemViews.Tooltip tooltip = itemView(method, contextId, GrugItemViews.Tooltip.class);
        if (tooltip == null) return;
        if (!(fraction >= 0 && fraction <= 1)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    method + ": The fraction has to be from 0 to 1, and " + fraction + " is not.");
            return;
        }
        tooltip.bar = fraction;
    }

    public static String ItemTooltipContext_get_item_name(
            long contextId, long itemId, double damage) {
        String method = "ItemTooltipContext.get_item_name";
        if (itemView(method, contextId, GrugItemViews.Tooltip.class) == null) return "";
        return withEntity(
                method,
                "item",
                itemId,
                item -> {
                    String name = GrugCore.getAdapter().itemDisplayName(item);
                    return name == null ? "" : name;
                },
                "");
    }

    public static void ItemIconContext_add_layer(long contextId, String texture, long colorId) {
        String method = "ItemIconContext.add_layer";
        GrugItemViews.Icon icon = itemView(method, contextId, GrugItemViews.Icon.class);
        if (icon == null) return;
        File file =
                GrugResourceIndex.assetsPath(GrugCore.getAdapter().getGrugModsDirectory(), texture);
        if (file == null || !file.isFile() || !texture.endsWith(".png")) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": There is no texture at " + texture + ".");
            return;
        }
        withEntity(
                method,
                "color",
                colorId,
                color ->
                        icon.layers.add(
                                String.format(
                                        "%s#%06x", texture, ((Color) color).getRGB() & 0xFFFFFF)),
                false);
    }

    public static void ItemIconContext_add_item_layer(long contextId, long itemId, double damage) {
        String method = "ItemIconContext.add_item_layer";
        GrugItemViews.Icon icon = itemView(method, contextId, GrugItemViews.Icon.class);
        if (icon == null) return;
        withEntity(
                method,
                "item",
                itemId,
                item -> icon.layers.add(GrugCore.getAdapter().itemName(item) + "#" + (long) damage),
                false);
    }

    public static void ItemIconContext_add_block_box(
            long contextId,
            long itemId,
            double damage,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ) {
        String method = "ItemIconContext.add_block_box";
        GrugItemViews.Icon icon = itemView(method, contextId, GrugItemViews.Icon.class);
        if (icon == null) return;
        if (!(minX <= maxX && minY <= maxY && minZ <= maxZ)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": the box's corners are the wrong way round.");
            return;
        }
        withEntity(
                method,
                "item",
                itemId,
                item -> {
                    StringBuilder line = new StringBuilder(GrugCore.getAdapter().itemName(item));
                    line.append('#').append((long) damage).append(" box");
                    for (double side : new double[] {minX, minY, minZ, maxX, maxY, maxZ}) {
                        line.append(' ').append(GrugItemViews.number(side));
                    }
                    return icon.layers.add(line.toString());
                },
                false);
    }

    public static boolean ItemIconContext_is_shift_down(long contextId) {
        String method = "ItemIconContext.is_shift_down";
        if (itemView(method, contextId, GrugItemViews.Icon.class) == null) return false;
        return GrugShiftKey.down();
    }

    public static String TestTickContext_item_tooltip(long contextId, long stackId) {
        String method = "TestTickContext.item_tooltip";
        if (!requireTickContext(method, contextId)) return "";
        return withStack(
                method,
                stackId,
                stack -> String.join("\n", GrugItemViews.tooltip(stack).lines),
                "");
    }

    public static String TestTickContext_item_name_suffix(long contextId, long stackId) {
        String method = "TestTickContext.item_name_suffix";
        if (!requireTickContext(method, contextId)) return "";
        return withStack(
                method, stackId, stack -> GrugItemViews.tooltip(stack).nameSuffix.toString(), "");
    }

    public static double TestTickContext_item_bar(long contextId, long stackId) {
        String method = "TestTickContext.item_bar";
        if (!requireTickContext(method, contextId)) return -1;
        return withStack(method, stackId, stack -> GrugItemViews.tooltip(stack).bar, -1.0);
    }

    public static String TestTickContext_item_icon(long contextId, long stackId) {
        String method = "TestTickContext.item_icon";
        if (!requireTickContext(method, contextId)) return "";
        return withStack(
                method, stackId, stack -> String.join("\n", GrugItemViews.icon(stack).layers), "");
    }

    private static boolean slotIndexFits(String method, double index) {
        if (index >= 0 && index < 128 && index == Math.floor(index)) return true;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                method
                        + ": The slot has to be a whole number from 0 to 127, and was "
                        + String_from_number(index)
                        + ".");
        return false;
    }

    private static void addBoundSlot(
            String method, GrugGuiBuilder builder, GrugGuiBuilder.BoundSlotDef slot) {
        if (layoutSlotFits(method, builder.boundSlots.size(), "bound slots")) {
            builder.boundSlots.add(slot);
        }
    }

    public static void GUI_add_item_slot(long guiId, String key, double index, double x, double y) {
        String method = "GUI.add_item_slot";
        withEntity(
                method,
                "GUI",
                guiId,
                gui -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!slotIndexFits(method, index)) return;
                    for (GrugGuiBuilder.BoundSlotDef def : builder.boundSlots) {
                        if (def.kind == GrugGuiBuilder.BoundSlotDef.ITEM && def.index == index) {
                            Grug.hostFunctionErrorHappened(
                                    Grug.statePtr,
                                    method
                                            + ": the screen already has an item slot "
                                            + String_from_number(index)
                                            + ".");
                            return;
                        }
                    }
                    addBoundSlot(
                            method,
                            builder,
                            new GrugGuiBuilder.BoundSlotDef(
                                    GrugGuiBuilder.BoundSlotDef.ITEM,
                                    null,
                                    key,
                                    (int) index,
                                    null,
                                    null,
                                    (int) x,
                                    (int) y));
                });
    }

    public static void GUI_add_stack_slot(
            long guiId, long stackId, String key, double record, double x, double y) {
        String method = "GUI.add_stack_slot";
        long bag = ItemStack_get_data(stackId);
        if (bag == 0) return;
        withEntities(
                method,
                "GUI",
                guiId,
                "store",
                bag,
                (gui, store) -> {
                    if (!slotIndexFits(method, record)) return;
                    addBoundSlot(
                            method,
                            (GrugGuiBuilder) gui,
                            new GrugGuiBuilder.BoundSlotDef(
                                    GrugGuiBuilder.BoundSlotDef.STACK,
                                    store,
                                    key,
                                    (int) record,
                                    null,
                                    null,
                                    (int) x,
                                    (int) y));
                });
    }

    public static void GUI_add_stack_filter(long guiId, long itemId) {
        withEntities(
                "GUI.add_stack_filter",
                "GUI",
                guiId,
                "item",
                itemId,
                (gui, item) ->
                        ((GrugGuiBuilder) gui)
                                .stackFilters.add(GrugCore.getAdapter().canonicalItem(item)));
    }

    public static void GUI_add_filtered_block_slot(
            long guiId, long blockEntityId, double slot, double x, double y, long acceptsId) {
        String method = "GUI.add_filtered_block_slot";
        withEntities(
                method,
                "GUI",
                guiId,
                "item",
                acceptsId,
                (gui, accepts) -> {
                    Object be = HostFunctionHelpers.resolveBlockEntity(blockEntityId);
                    int size = (int) GrugCore.getAdapter().getInventorySize(be);
                    if (!(slot >= 0 && slot < size && slot == Math.floor(slot))) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method
                                        + ": the block entity has no slot "
                                        + String_from_number(slot)
                                        + ".");
                        return;
                    }
                    addBoundSlot(
                            method,
                            (GrugGuiBuilder) gui,
                            new GrugGuiBuilder.BoundSlotDef(
                                    GrugGuiBuilder.BoundSlotDef.BLOCK,
                                    null,
                                    "",
                                    (int) slot,
                                    be,
                                    GrugCore.getAdapter().canonicalItem(accepts),
                                    (int) x,
                                    (int) y));
                });
    }

    public static void GUI_open_item(long guiId, long playerId, long stackId) {
        String method = "GUI.open_item";
        long bag = ItemStack_get_data(stackId);
        if (bag == 0) return;
        withEntities(
                method,
                "GUI",
                guiId,
                "player",
                playerId,
                (gui, player) -> {
                    GrugGuiBuilder builder = (GrugGuiBuilder) gui;
                    if (!builder.slots.isEmpty() || !builder.craftingGrids.isEmpty()) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method
                                        + ": An item screen has no block entity, so it cannot bind"
                                        + " machine slots or a crafting grid.");
                        return;
                    }
                    if (!builder.widgets.views.isEmpty() && !builder.widgets.fit) {
                        Grug.hostFunctionErrorHappened(
                                Grug.statePtr,
                                method
                                        + ": An item view needs a GUI sized with"
                                        + " set_terminal_size.");
                        return;
                    }
                    Object store = GrugEntities.entityData.get(bag).object;
                    for (GrugGuiBuilder.BoundSlotDef slot : builder.boundSlots) {
                        if (slot.kind == GrugGuiBuilder.BoundSlotDef.ITEM) slot.store = store;
                    }
                    withStack(
                            method,
                            stackId,
                            stack -> {
                                builder.itemStack = stack;
                                if (!builder.widgets.fit) builder.resolveBottomEdge();
                                GrugCore.getAdapter().openItemGui(player, builder);
                                return true;
                            },
                            false);
                });
    }

    private static GrugBreakSpeed.Context breakSpeedContext(String method, long contextId) {
        GrugObject object = GrugEntities.entityData.get(contextId);
        if (object == null || !(object.object instanceof GrugBreakSpeed.Context)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": the break speed context is no longer valid.");
            return null;
        }
        return (GrugBreakSpeed.Context) object.object;
    }

    public static double BreakSpeedContext_get_harvest_level(long contextId) {
        GrugBreakSpeed.Context context =
                breakSpeedContext("BreakSpeedContext.get_harvest_level", contextId);
        return context == null ? -1 : context.harvestLevel;
    }

    public static double BreakSpeedContext_get_speed(long contextId) {
        GrugBreakSpeed.Context context =
                breakSpeedContext("BreakSpeedContext.get_speed", contextId);
        return context == null ? 0 : context.speed;
    }

    public static void BreakSpeedContext_set_speed(long contextId, double speed) {
        GrugBreakSpeed.Context context =
                breakSpeedContext("BreakSpeedContext.set_speed", contextId);
        if (context == null) return;
        if (!(speed >= 0)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "BreakSpeedContext.set_speed: the speed has to be at least 0, and was "
                            + String_from_number(speed)
                            + ".");
            return;
        }
        context.speed = speed;
    }

    public static double TestTickContext_break_speed(
            long contextId, long levelId, double x, double y, double z, double speed) {
        String method = "TestTickContext.break_speed";
        if (!requireTickContext(method, contextId)) return 0;
        double[] result = {speed};
        withEntity(
                method,
                "level",
                levelId,
                level ->
                        result[0] =
                                GrugCore.getAdapter()
                                        .breakSpeed(level, (int) x, (int) y, (int) z, speed));
        return result[0];
    }

    public static void TestTickContext_generate_chunk(
            long contextId, double chunkX, double chunkZ) {
        String method = "TestTickContext.generate_chunk";
        if (!requireTickContext(method, contextId)) return;
        Object level = GrugCore.getAdapter().getLevel();
        if (addLevel(method, level) == 0) return;
        worldChanged();
        GrugServerRoots.generateChunk(level, (int) chunkX, (int) chunkZ);
    }

    private static GrugHarvestDrops.Context harvestContext(String method, long contextId) {
        GrugObject object = GrugEntities.entityData.get(contextId);
        if (object == null || !(object.object instanceof GrugHarvestDrops.Context)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, method + ": the harvest context is no longer valid.");
            return null;
        }
        return (GrugHarvestDrops.Context) object.object;
    }

    public static void HarvestContext_drop(long contextId, long stackId) {
        String method = "HarvestContext.drop";
        GrugHarvestDrops.Context context = harvestContext(method, contextId);
        if (context == null) return;
        withStack(method, stackId, stack -> context.drops.add(stack), false);
    }

    /** No loader that implements {@code harvest} has experience: Alpha has none to drop. */
    public static void HarvestContext_drop_experience(long contextId, double amount) {
        harvestContext("HarvestContext.drop_experience", contextId);
    }

    /** Alpha has no enchantments, so no tool has Fortune or Silk Touch. */
    public static double HarvestContext_fortune(long contextId) {
        harvestContext("HarvestContext.fortune", contextId);
        return 0;
    }

    public static boolean HarvestContext_silk_touch(long contextId) {
        harvestContext("HarvestContext.silk_touch", contextId);
        return false;
    }
}
