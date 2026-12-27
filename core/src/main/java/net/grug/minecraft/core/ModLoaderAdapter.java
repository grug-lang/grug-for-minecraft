package net.grug.minecraft.core;

import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugOverlay;
import net.grug.minecraft.grug.GrugOwnedScreen;
import net.grug.minecraft.grug.GrugWorldOverlay;
import net.grug.minecraft.grug.Vec3;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Collections;
import java.util.List;

public interface ModLoaderAdapter {
    // --- TODO: Give this section a title, like the other sections below

    File getGameDirectory();

    /** The directory the loaded grug mods live in, which is what the screenshot tree is under. */
    File getGrugModsDirectory();

    /**
     * The name of this loader's directory under the repository's {@code loaders/}, which is what a
     * screenshot reference this loader produces is named after.
     *
     * <p>Every adapter already names itself for the canonical block table, so this is that same
     * name rather than a second one to keep in step. The reference validator checks every reference
     * name against the loader directory names, so a renamed loader or a misspelled reference is
     * caught instead of leaving an orphaned PNG.
     */
    String getLoaderName();

    /**
     * Which process this is: the client, or a dedicated server.
     *
     * <p>A loader knows without asking, because the game told it. A loader that has no dedicated
     * server at all still answers {@link GrugSide#CLIENT}, and its adapter then has nothing on the
     * server side to disagree with.
     */
    GrugSide getSide();

    /**
     * The code of the language the player's client runs, in the game's own spelling and lowercase
     * as the resource files name it ({@code en_us}, {@code zh_cn}), which is what a mod's language
     * file is named after.
     *
     * <p>A dedicated server, and a loader that cannot name its client's language, answers {@code
     * en_us}, which is the language the game itself loads first and falls back to. Reading the
     * selected code from the client is the loader's own job, so a name this interface does not know
     * is impossible.
     */
    default String languageCode() {
        return "en_us";
    }

    /**
     * Refuses a call that needs a client when this process is a dedicated server, and says whether
     * it refused.
     *
     * <p>This is what the client-only functions are made of: a camera to put somewhere, a window to
     * look through it in, a frame to read back from, a local player whose right-click the game will
     * route, and the player the test bands are measured from. A dedicated server has none of those,
     * so letting one through raises something from inside the game's client classes rather than
     * saying what is wrong.
     *
     * <p>It lives here, on the interface, rather than in {@code HostFunctions} because that is
     * where "which functions need a client" belongs, and because every loader's implementations of
     * those four functions are already outside the coverage gate for being GL glue. A branch in
     * {@code HostFunctions} would have had to be excluded instead, which would have taken the
     * delegation that surrounds it out of measurement with it.
     *
     * <p>A core test reaches both answers through a stand-in adapter that says which side it is on,
     * so the whole method is counted by the core test job without a game: {@code
     * HostFunctionsOnADedicatedServerWithNothingJoinedTest}. Every loader's game run also exercises
     * the client answer, where {@code TestTickContext.use_block}, {@code
     * TestTickContext.mining_crack} and {@code Screenshot.equals} ask it. See #169 and #188.
     *
     * <p>A refusal is a host function error rather than a fatal: it names the function, it fails
     * the test that called it, and the game keeps running, which is what a mod's mistake deserves.
     */
    default boolean refuseWithoutAClient(String function) {
        GrugSide side = getSide();
        if (side == GrugSide.CLIENT) return false;

        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                function
                        + ": This needs a client, and grug is running on "
                        + side.description()
                        + ".");
        return true;
    }

    /**
     * Whether this loader's dedicated server forwards a test's client-only calls (so far {@code
     * Screenshot.capture}) to the joined client of the player who started the run, over the
     * test-control channel (#1040, option A). The server then runs the {@code forwarded_} tests,
     * plain {@code tick} tests that mix world changes with those calls. False unless the loader has
     * the channel.
     */
    default boolean forwardsClientCalls() {
        return false;
    }

    /**
     * The mining crack and mod file calls this loader's dedicated server forwards to the joined
     * client (#1040), or null where the process has the client's own state to ask: a client, and a
     * server that forwards nothing. A forwarding server returns the same object every time.
     */
    default GrugClientTestCalls.Forwarded forwardedClientTestCalls() {
        return null;
    }

    /**
     * Whether the box the game targets and outlines for a block exists only in this loader's client
     * class, so a dedicated server has to ask the joined client for {@code
     * TestTickContext.block_selection} (#1441). True for 1.2.5, whose server-side {@code Block} has
     * neither of the two methods the selection box comes from; the other versions' servers answer
     * the question themselves, from the block class both sides share.
     */
    default boolean blockSelectionIsClientOnly() {
        return false;
    }

    /**
     * Places one of {@code stack} in the empty or replaceable cell at ({@code x}, {@code y}, {@code
     * z}) as a player clicking {@code face} would (#2439), answering whether one was used up.
     */
    @GrugGenerated("the default of a loader that cannot place yet; no test reaches it")
    default boolean placeItem(
            Object levelObj, double x, double y, double z, int face, Object stackObj) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "Level.place_item is not implemented on this loader yet (#2439).");
        return false;
    }

    /** Draws Level.add_bolt (#2439). */
    @GrugGenerated("the default of a loader that cannot draw it yet; no test reaches it")
    default void addBolt(Object levelObj, double[] from, double[] to, int rgb) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "Level.add_bolt is not implemented on this loader yet (#2439).");
    }

    /** Draws Level.add_glow_particle (#2439). */
    @GrugGenerated("the default of a loader that cannot draw it yet; no test reaches it")
    default void addGlowParticle(
            Object levelObj,
            String texture,
            double[] at,
            double[] velocity,
            int rgb,
            float size,
            float endSize,
            int ticks) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "Level.add_glow_particle is not implemented on this loader yet (#2439).");
    }

    void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj);

    /** The speed the block there leaves the test's player mining at, from {@code speed}. */
    default double breakSpeed(Object level, int x, int y, int z, double speed) {
        net.grug.minecraft.grug.Grug.hostFunctionErrorHappened(
                net.grug.minecraft.grug.Grug.statePtr,
                "TestTickContext.break_speed is not implemented on this loader yet (#2439).");
        return speed;
    }

    /** Shows the screen {@code GUI.open_item} built for the stack it names. */
    default void openItemGui(Object playerObj, Object guiBuilderObj) {
        net.grug.minecraft.grug.Grug.hostFunctionErrorHappened(
                net.grug.minecraft.grug.Grug.statePtr,
                "GUI.open_item is not implemented on this loader yet (#2439).");
    }

    // --- Logging Abstraction --- TODO: Give this section a better title

    void logInfo(String message);

    void logError(String message);

    // --- Game Functions Abstraction --- TODO: Give this section a better title

    // TODO: Sort the below methods into entities, classes and host fns, and sort
    // each alphabetically

    void setEntityDeltaMovement(Object entityObj, double dx, double dy, double dz);

    Vec3 getEntityDeltaMovement(Object entityObj);

    /**
     * Where the entity's own origin is in the world, which for an item entity is the point its
     * quarter-block box is centred on.
     *
     * <p>A test reads this where the level's item queries cannot answer: a query takes the box, so
     * it finds an item whose own position is up to half that box away from the point asked about.
     */
    Vec3 getEntityPosition(Object entityObj);

    void spawnEntity(Object levelObj, Object entityObj);

    void consumeCraftingIngredients(Object blockEntityObj, double startSlot);

    double countItemInInventory(Object blockEntityObj, Object itemObj, double damage);

    void dropInventory(Object levelObj, double x, double y, double z);

    double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount);

    Object getBlockEntity(Object levelObj, double x, double y, double z);

    Object getBlockEntityLevel(Object blockEntityObj);

    BlockPos getBlockPosOfBlockEntity(Object blockEntityObj);

    double getInventorySize(Object blockEntityObj);

    double insertItemIntoInventory(
            Object blockEntityObj,
            Object itemObj,
            double damage,
            double amount,
            double fromSide,
            boolean insert);

    double getItemCountInSlot(Object blockEntityObj, double slot);

    double getItemDamageInSlot(Object blockEntityObj, double slot);

    Object getItemInSlot(Object blockEntityObj, double slot);

    Object getItemFromRegistry(Object resourceLocationObj);

    /**
     * How many items this loader lists for {@code item_count}, or -1 when it has no item list to
     * enumerate with.
     *
     * <p>-1 is reported by the host function rather than answered as 0, so a mod that asks on a
     * loader with no item list hears that the loader has none instead of drawing an empty list and
     * saying nothing. Every loader in this repository answers it; a new loader that cannot
     * enumerate items keeps this default, which the overlay's deviations name in the mod's {@code
     * about.json}.
     */
    @GrugGenerated("no item list: a new loader that cannot enumerate items keeps this default")
    default int itemCount() {
        return -1;
    }

    /**
     * The item at index, in the order {@link #itemCount} enumerates, or null when the index is out
     * of range. The host function checks the range first, so a null here is a defect rather than a
     * mod's mistake.
     */
    @GrugGenerated("no item list: a new loader that cannot enumerate items keeps this default")
    default Object itemByIndex(int index) {
        return null;
    }

    /**
     * How many items the list a player sees holds, which a loader may make shorter than {@link
     * #itemCount} by what that player may use (#892); the answer for {@code item_count}. The give
     * lookup on the server keeps using {@link #itemCount}, the whole registry, so a give by name
     * does not depend on whose client drew the list.
     */
    default int listedItemCount() {
        return itemCount();
    }

    /** The item at index in the list {@link #listedItemCount} counts, for {@code item_at}. */
    default Object listedItemByIndex(int index) {
        return itemByIndex(index);
    }

    /**
     * The index of an item in the list {@link #listedItemCount} counts, or -1 when that list does
     * not hold it, for {@code item_list_index}.
     *
     * <p>An item a host call answers with is rooted for the call that made it only, so a mod that
     * asks about the same item again later keeps this index and resolves it with {@code item_at}.
     * Every loader builds its own index over its list and overrides this search, which is only the
     * fallback for one that does not.
     */
    @GrugGenerated("every loader builds its own index over its list; only a new one searches here")
    default int itemListIndex(Object itemObj) {
        int count = listedItemCount();
        for (int index = 0; index < count; index++) {
            if (java.util.Objects.equals(itemObj, listedItemByIndex(index))) {
                return index;
            }
        }
        return -1;
    }

    /**
     * The name a give carries to identify this item, or null when this loader cannot name it.
     *
     * <p>A client joined to a server that drives a run names the item to the server this way, and
     * the server compares the name with its own names to find its own item (#1099). The name is
     * whatever this loader identifies an item by: the registry key where the version has one, and
     * the item's own name where it does not. Both processes compute it with this same method from
     * the same game and mods, so a matching name is the same item even when the two item lists
     * index it differently. A version whose names are not unique, such as 1.2.5's music discs,
     * needs more than the name, which the give adds from the item's place among the items of that
     * name (see {@code GrugGiveCalls}). A loader that cannot name an item answers null, and its
     * give from a joined client is reported rather than given as some other item.
     */
    @GrugGenerated("no item names: a loader that cannot enumerate items names none")
    default String itemName(Object itemObj) {
        return null;
    }

    /**
     * The name the game shows for the item, in the language it runs in, which the item list's
     * search reads (#865). A loader that has no name for the item, or no item list, answers null
     * and the search reads the item's own {@link #itemName} instead.
     */
    @GrugGenerated("no item names: a loader that cannot enumerate items names none")
    default String itemDisplayName(Object itemObj) {
        return null;
    }

    /**
     * The mod id the item belongs to when {@link #itemName} cannot say, or null to read it from
     * that name. A version with no registry key names a grug mod's items without a namespace, so
     * its adapter answers {@code grug}, the namespace every other loader gives them (#865).
     */
    @GrugGenerated("no namespace to add: only a version with no registry key answers")
    default String itemModId(Object itemObj) {
        return null;
    }

    /**
     * The lines the game's own item tooltip shows, the first being the item's name, each with the
     * game's legacy formatting codes ({@code §}) where the version has them. A loader with no item
     * names, or no tooltip of its own, answers the one plain name {@link #itemDisplayName} gives,
     * or nothing when that is null (#870). A version whose tooltip carries more for the item
     * itself, such as 1.20.6's attack damage and a goat horn's instrument, answers those lines too,
     * as its own tooltip does, and the advanced details while the game's advanced tooltips are on.
     * A stack built from the item carries no lore or enchantment, so a loader never adds those. The
     * list is never null and holds no null line; a version with nothing to answer returns an empty
     * list.
     */
    default List<String> itemTooltipLines(Object itemObj) {
        String name = itemDisplayName(itemObj);
        if (name == null || name.isEmpty()) {
            return Collections.emptyList();
        }
        return Collections.singletonList(name);
    }

    /**
     * The tags the item is in, which the item list's {@code $} search reads (#865). A tag is a
     * resource location ({@code namespace:path}) where the version has them, and the search reads
     * only its path, as the reference does. A version that predates tags, 1.2.5 and Alpha and both
     * Beta loaders, answers an empty list, which is that version having no such grouping rather
     * than an item outside every group. The list is never null and holds no null entry.
     */
    default List<String> itemTagIds(Object itemObj) {
        return Collections.emptyList();
    }

    /**
     * The name the game shows for the item's mod, which the hover tooltip's mod line reads (#870):
     * the loader's own mod list names it where the version has one, and the mod id with its first
     * letter upper-cased stands in where it has none, which is the reference's fallback ({@code
     * ModIdHelper.getFormattedModNameForModId}).
     */
    default String itemModName(Object itemObj) {
        String modId = itemModId(itemObj);
        if (modId == null) {
            modId = GrugItemSearch.modIdOf(itemName(itemObj));
        }
        return capitalizeModId(modId);
    }

    /**
     * The reference's {@code StringUtils.capitalize} fallback for a mod id with no display name.
     */
    static String capitalizeModId(String modId) {
        if (modId == null || modId.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(modId.charAt(0)) + modId.substring(1);
    }

    /**
     * The largest stack the item can come in, which the overlay's give and a test that checks a
     * full stack need. A loader with no item list answers 0.
     */
    @GrugGenerated("no item list: a loader that cannot enumerate items cannot be asked about one")
    default int getItemMaxStack(Object itemObj) {
        return 0;
    }

    /**
     * The ticks the item burns for in the game's own furnace, which is the fuel value the version
     * answers for it with the given damage: 0 for an item that is no fuel. A machine that burns the
     * fuel a furnace would reads this rather than keeping its own table, so a version's own fuels
     * and a Java mod's added fuels are the game's answers (#2429).
     */
    @GrugGenerated("no furnace: a loader without one answers that nothing burns")
    default int getItemBurnTime(Object itemObj, int damage) {
        return 0;
    }

    /**
     * The item left behind when the item is consumed as an ingredient, the way a lava bucket leaves
     * an empty one, or null when the item leaves nothing (#2429).
     */
    @GrugGenerated("no crafting remainder: a loader without one leaves nothing")
    default Object getItemContainerItem(Object itemObj) {
        return null;
    }

    /**
     * Gives {@code count} of the item to the player, the way the game gives a player an item: into
     * their inventory, and dropped at their feet if it is full. {@code give_item} gives one and
     * {@code give_item_stack} the item's full stack, and a give forwarded from a client joined to a
     * dedicated server carries the count the client computed, so those two are one call here
     * (#1099).
     *
     * <p>It has no default on purpose: every loader in this repository gives, and one that cannot
     * would rather fail to compile than drop the item silently.
     */
    void giveItemCountToPlayer(Object playerObj, Object itemObj, int count);

    /**
     * Asks the server this client is joined to to give the player {@code count} of the item named
     * {@code itemName} (#882), and answers whether it did. The server applies the give to that
     * player only if they are an operator, as the reference JEI's server half does, and tells the
     * player when it refuses.
     *
     * <p>True means the request was sent, so the caller must not write the client's own copy of the
     * player, which the server's next inventory sync would overwrite. False means this process is
     * not a client joined to a server that gives this way: a singleplayer world, a dedicated
     * server, or a loader whose own request is still to come, which keeps the older paths.
     */
    default boolean askServerToGive(String itemName, int count) {
        return false;
    }

    /**
     * Whether the player is an operator, decided where the player is held: a dedicated server reads
     * its own operator list, and a singleplayer world counts its owner as an operator (see {@link
     * GrugOperatorStatus}). A client joined to a server cannot know, so the host functions never
     * ask a joined client (see {@link GrugOperatorCalls}).
     *
     * <p>Like {@link #giveItemCountToPlayer}, these three have no default on purpose: every loader
     * in this repository has an operator concept, and one that cannot would rather fail to compile
     * than answer for a player it knows nothing about (#1331).
     */
    boolean isOperator(Object playerObj);

    /** Makes the player an operator, the way the game's own operator command does. */
    void makeOperator(Object playerObj);

    /** Removes the player's operator status, the way the game's own deop command does. */
    void removeOperator(Object playerObj);

    Object createItemEntity(Object levelObj, double x, double y, double z, Object itemStackObj);

    /** The loader's primed blocks, or null while it has none (#2439). */
    @GrugGenerated("the default arm: a loader without them reports each call")
    default GrugPrimedBlocks primedBlocks() {
        return null;
    }

    /** The loader's AE2 player and entity operations, or null while it has none (#2439). */
    @GrugGenerated("the default arm: a loader without them reports each call")
    default GrugEntityAccess entityAccess() {
        return null;
    }

    /** The loader's AE2 world operations, or null while it has none (#2439). */
    @GrugGenerated("the default arm: a loader without world operations reports each call")
    default GrugWorldAccess worldAccess() {
        return null;
    }

    /** The loader's whole-stack operations, or null while it has none (#2439). */
    @GrugGenerated("the default arm: a loader without stack operations reports each call")
    default GrugStacks stacks() {
        return null;
    }

    Object createItemStack(Object itemObj, double damage, double count);

    /**
     * The largest count an item stack this loader saves keeps.
     *
     * <p>1.2.5, both b1.7.3 loaders and Alpha write the stack count as one NBT byte, so a stack
     * beyond 127 comes back as a different count on the next load. 1.20.6 writes an int. {@code
     * item_stack} refuses a count above this rather than make a stack whose save would corrupt it.
     */
    int maxItemStackCount();

    double getItemEntityDamage(Object itemEntityObj);

    double getItemEntityCount(Object itemEntityObj);

    /** The ticks left before a player can pick the item entity up. */
    double getItemEntityPickupDelay(Object itemEntityObj);

    /** Sets the ticks left before a player can pick the item entity up. */
    void setItemEntityPickupDelay(Object itemEntityObj, int ticks);

    Object findItemEntity(Object levelObj, double x, double y, double z, double radius);

    Object createResourceLocation(String string);

    /**
     * The name a resource location was created with, in {@code namespace:path} form.
     *
     * <p>Only the host's own error messages read it, to name a resource that resolved to nothing
     * instead of reporting an id no mod can look up.
     */
    String resourceLocationName(Object resourceLocationObj);

    void setItemCountInSlot(Object blockEntityObj, double slot, double count);

    void setItemDamageInSlot(Object blockEntityObj, double slot, double damage);

    void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count);

    void updateRecipeOutput(Object blockEntityObj, double startSlot);

    void placeBlock(Object levelObj, double x, double y, double z, String blockName);

    /**
     * Starts a batch of {@link #placeBlock} calls that {@link #endBatch} closes, so a loader that
     * relights the world for every block can relight once at the end of the batch instead. The
     * blocks a batch leaves behind, their metadata and the neighbours it notifies are the ones the
     * same calls make one at a time.
     *
     * <p>A write that changes nothing is not relit at all. One at a time such a write relights the
     * position with the world already as it is, which recomputes light that is already correct
     * (1.2.5 does it even though its write returns false), so a loader may drop it; the room build
     * is mostly such writes, which is where the saving comes from. A loader whose placement is
     * already cheap keeps this a no-op.
     */
    default void beginBatch(Object levelObj) {}

    /** Ends the batch {@link #beginBatch} started, doing the relight it postponed. */
    default void endBatch(Object levelObj) {}

    /**
     * Brings the sky and block light of a room the build has just put up, and the block around it,
     * to the one field its blocks define, whatever order the changes that led here came in. Called
     * once the room's blocks are all in place, with the corners of the box to settle, both
     * inclusive.
     *
     * <p>A loader whose light is a pure function of the blocks keeps this a no-op. One that lights
     * incrementally (1.2.5, b1.7.3) recomputes the box from the blocks that define it, because the
     * light it ends with otherwise depends on the radii the room was built at before, and because
     * its engine drops an update over more than 32768 cells and leaves a room built where the sky
     * was open at the sky's 15 (#1368). {@link GrugLightSweep} is that recompute, and it needs no
     * limit on the box's size. See #961 and #1956.
     */
    default void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {}

    /**
     * Creates an explosion of the given power at the given coordinates, which are not floored. The
     * caller has already rejected a non-finite coordinate and a negative power.
     */
    void explode(Object levelObj, double x, double y, double z, double power);

    /**
     * The item in the player's selected hotbar slot, or null for an empty hand. The stack's count
     * and damage are not part of the answer.
     */
    Object getHeldItem(Object playerObj);

    /**
     * Puts one of the item in the player's selected hotbar slot, or empties it for a null item. A
     * test reaches it through {@code TestTickContext.set_held_item}, and a block's {@code use()}
     * through {@code BlockUseContext.replace_held_item} when the stack it used up was the last one.
     */
    void setHeldItem(Object playerObj, Object itemObj);

    /**
     * How many items the player's main hand holds, which a block's {@code use()} reads to tell a
     * stack of several from the last one. A loader that cannot answer keeps the default, which
     * reports the call rather than pretending the hand holds one item.
     */
    @GrugGenerated("the default arm: every loader implements the count for replace_held_item")
    default double getHeldCount(Object playerObj) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "BlockUseContext.replace_held_item and TestTickContext.get_held_count: This loader"
                        + " cannot count the held stack yet.");
        return 0.0;
    }

    /**
     * How many of the item the player's inventory holds across every slot, the hand's included,
     * which {@code TestTickContext.count_inventory_item} asks. A loader that runs no test keeps the
     * default, which reports the call.
     */
    @GrugGenerated("the default arm: every loader that runs tests implements the count")
    default double countInventoryItem(Object playerObj, Object itemObj) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.count_inventory_item: This loader cannot count an inventory yet.");
        return 0.0;
    }

    /**
     * Leaves the player's main hand holding {@code count} of the item it already holds. The stack
     * is there: a block's {@code use()} reaches this only for a hand {@link #getHeldCount} said
     * holds several, and a loader whose {@link #setHeldItem} syncs the inventory has to sync this
     * the same way, or a client that was not told shows the old count.
     */
    void setHeldItemCount(Object playerObj, int count);

    boolean hasNeighborSignal(Object levelObj, double x, double y, double z);

    /**
     * The counter that keeps counting up, which every script measuring a duration reads: {@code
     * Level.getGameTime()} on 1.20.6, and the one world clock of Alpha, Beta and 1.2.5 ({@code
     * World.getWorldTime()}, {@code World.getTime()} or the {@code ticks} field), which no daylight
     * rule stops. The day time the sky follows is a different counter on 1.20.6, and it stops while
     * the daylight cycle is off: {@link #getDayTime} reads it. See #1762.
     */
    long getWorldTime(Object levelObj);

    /**
     * Sets the world's time to {@code time} ticks, the way {@code /time set} does, so {@link
     * #getWorldTime} reads it back at once and the sky is where the clock says from the next tick
     * on. Where a version has two counters, it sets both: on 1.20.6 that is the day time, which
     * moves the sky, and the level data's game time, which makes the read-back hold. Alpha, Beta
     * and 1.2.5 have one clock, which the darkness they light what they draw with follows.
     */
    void setWorldTime(Object levelObj, long time);

    /**
     * Test only: the day time, the clock the sky follows, which on 1.20.6 is the counter that stops
     * while the daylight cycle is off. Alpha, Beta and 1.2.5 keep this default answer of -1: they
     * have one clock that serves both roles and no second one to read. -1 is a documented no-op and
     * not an err, so a test that reads it knows there is no separate day time there and does not
     * assert on it. See #1762.
     */
    default double getDayTime(Object levelObj) {
        return -1;
    }

    /**
     * Test only: turns the level's daylight cycle on or off, and answers whether this loader has
     * the rule, so a test can prove that {@link #getWorldTime} keeps counting while {@link
     * #getDayTime} stands still. False is a documented no-op and not an err, like {@link
     * #setGameSpeed}'s answer: a test that reads false knows the rule is not there to turn off and
     * skips that arm rather than passing without it. 1.20.6 implements it; Alpha, Beta and 1.2.5
     * have no such rule and keep this default. See #1762.
     */
    default boolean setDaylightCycle(Object levelObj, boolean on) {
        return false;
    }

    /**
     * Test only: the hour the client's own copy of the world holds, which is the clock that copy's
     * frame pass draws from: {@link #getDayTime} on 1.20.6, where the copy is a separate object
     * from the simulated world, and the one world clock of Alpha, Beta and 1.2.5, where the two
     * sides share the world. A dedicated server answers -1, because it holds only the simulated
     * copy and does not ask the joined client for this one; a test that gets -1 knows the client's
     * copy is not in its process and does not assert on it, as a test does when {@link #getDayTime}
     * has no separate day time to read.
     *
     * <p>A test that sets an hour and then captures a sky-lit room needs this read where its pixels
     * cannot answer: 1.20.6's capture pins the lightmap to noon, so the hour the client holds is
     * invisible in a golden there even though it moves the sky every other loader bakes into a
     * mesh. See #2111.
     */
    default double clientDayTime() {
        if (getSide() != GrugSide.CLIENT) return -1;
        Object level = clientLevel();
        double day = getDayTime(level);
        return day >= 0 ? day : getWorldTime(level);
    }

    /**
     * The level's own random's next whole number below {@code bound}, which is {@code
     * World.random.nextInt(bound)} in BuildCraft 2.2.14. It is the same random the game draws from
     * for everything else, so a mod that uses it changes what the game does on that seed exactly as
     * the reference does.
     */
    int nextRandomInt(Object levelObj, int bound);

    /** The level's own random's next float from 0 up to but not including 1. */
    double nextRandomFloat(Object levelObj);

    /** The level's own random's next Gaussian, with mean 0 and standard deviation 1. */
    double nextRandomGaussian(Object levelObj);

    String getBlock(Object levelObj, double x, double y, double z);

    /**
     * What breaking the block at the position would leave, or null when it leaves nothing: the
     * first item its drop path answers, how many, and the item's damage.
     *
     * <p>It is BuildCraft 2.2.14's {@code BuildCraftBlockUtil.getItemStackFromBlock}, read while
     * the block is still there: the block's own drop path with no tool, no player and no
     * harvestability check. The call draws the level's own random in the order that path draws it,
     * which is the item id first and the quantity second on the four loaders before 1.20.6, and the
     * loot table's rolls on 1.20.6. Air, a position outside the world's height, and a block whose
     * drop path answers nothing all answer null, and a level whose chunks are not loaded reads as
     * air.
     */
    BlockDrop getBlockDrop(Object levelObj, double x, double y, double z);

    /**
     * The still liquid's canonical name for what fills the space at the position, either {@code
     * minecraft:water} or {@code minecraft:lava}, or null when the space holds no liquid. This
     * version's still and flowing liquids answer alike, because a flowing liquid is the same liquid
     * and the versions before 1.20.6 have no canonical block name for the flowing one (#1626).
     */
    String getLiquid(Object levelObj, double x, double y, double z);

    /**
     * Whether the space at the position holds the still form of the liquid it holds, a source
     * rather than a flowing block: the question {@link #getLiquid} cannot answer, because it names
     * a flowing liquid by its still name too (#1626).
     *
     * <p>The four loaders before 1.20.6 have a separate flowing block and each answers this from
     * its own block. 1.20.6 keeps one block per liquid and answers it from the fluid state's source
     * flag. A loader that has not implemented it answers false rather than guessing.
     */
    default boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        return false;
    }

    boolean isAir(Object levelObj, double x, double y, double z);

    /**
     * The block light, 0 to 15, stored for the space at the position: the light the blocks give it,
     * without the sky's (#1255).
     */
    int getBlockLight(Object levelObj, double x, double y, double z);

    /**
     * The sky light, 0 to 15, stored for the space at the position, as it is at full day: the time
     * of day and the weather do not change it (#1255).
     */
    int getSkyLight(Object levelObj, double x, double y, double z);

    /**
     * The most block light a hostile mob's spawn allows in the level: 7 before 1.20.6, and the
     * dimension's own {@code monster_spawn_block_light_limit} there, which is 0 in the overworld
     * (#1255).
     */
    default int getHostileBlockLightLimit(Object levelObj) {
        return 7;
    }

    /**
     * Whether the game's own spawner accepts the space at the position as one a hostile mob may
     * stand in, ignoring light: the block below is solid, and the space and the one above it are
     * not solid and the space is not liquid (#1255).
     */
    boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z);

    /**
     * Whether the level's own height limit puts the y coordinate outside the world, so the scan
     * skips the position (#1255). Every loader answers from its own level, so a version without a
     * height limit answers that no y is outside it.
     */
    boolean isOutOfHeightLimit(Object levelObj, int y);

    /**
     * The number of living entities in the level that the game's spawner counts toward the cap of
     * the category, one of {@code GrugMobCap.CATEGORIES} (#1252).
     */
    @GrugGenerated("no mob count: a loader that has not added it keeps this default")
    default int countMobs(Object levelObj, String category) {
        throw Grug.fatal("Level.count_mobs is not supported on this loader");
    }

    /**
     * The height in GUI pixels at the top of the frame that the game's own HUD text uses, which the
     * overlay's top-left text starts below: Alpha always draws its version line there.
     */
    default double hudTopInset() {
        return 0.0;
    }

    /**
     * Whether this version of the game has the category, one of {@code GrugMobCap.CATEGORIES}: the
     * three of them everywhere but Alpha, which has no water mob and so no cap for it (#1252).
     * False for a name that is not a category.
     */
    default boolean hasMobCategory(String category) {
        return GrugMobCap.indexOf(category) >= 0;
    }

    /**
     * The cap of the category as the game's spawner computes it for the level's players right now
     * (#1252).
     */
    @GrugGenerated("no mob cap: a loader that has not added it keeps this default")
    default int getMobCap(Object levelObj, String category) {
        throw Grug.fatal("Level.get_mob_cap is not supported on this loader");
    }

    /**
     * Test only: moves the player to the feet position, which is how a test stands somewhere other
     * than the room's middle. False when the chunk there is not loaded on this side, because a
     * teleport into a chunk the client has not received crashes the game, so the caller reports it
     * and the test waits and moves in steps. The runner puts the player back when the test ends.
     */
    @GrugGenerated("no teleport: a loader that has not added it keeps this default")
    default boolean setPlayerPositionForTest(double x, double y, double z) {
        throw Grug.fatal("TestTickContext.set_player_position is not supported on this loader");
    }

    /**
     * Test only: turns the player to look the way {@code yaw} and {@code pitch} say, in degrees and
     * with the signs {@code Player.yaw} and {@code Player.pitch} answer, so a test can place a
     * block and check the orientation the reference derives from the player's view. The runner puts
     * the view back when the test ends.
     */
    @GrugGenerated("no turn: a loader that has not added it keeps this default")
    default void setPlayerRotationForTest(double yaw, double pitch) {
        throw Grug.fatal("TestTickContext.set_player_rotation is not supported on this loader");
    }

    /**
     * Test only: moves the test player into the dimension {@code dimension} names, which is the key
     * {@link #levelDimension} answers, and answers whether the player is in it afterwards (#2158).
     *
     * <p>False is a documented no-op and not an err when this version of the game has no such
     * dimension, and never because a host cannot carry the player: every host that ships the
     * dimension travels. Alpha has only the overworld and Beta has no end, so a test reads false
     * and skips that arm rather than passing without it, as {@link #setDaylightCycle}'s answer is
     * read. A name that is none of the forms {@code GrugLevelKey} writes is refused before this is
     * asked.
     *
     * <p>This is the game's own dimension travel for the side the test runs on, so a client's level
     * changes and its chunks load, and a dedicated host moves its own copy of the joined player and
     * carries the joined client with it. The player may not keep their coordinates: Release 1.2.5
     * and Beta scale by the nether's 8:1 and pass through a portal.
     */
    @GrugGenerated("no dimension change: a loader that has not added it keeps this default")
    default boolean setDimensionForTest(String dimension) {
        throw Grug.fatal("TestTickContext.set_dimension is not supported on this loader");
    }

    /**
     * The restore's travel back to {@code dimension} after a test ended elsewhere: as {@link
     * #setDimensionForTest(String)}, but a wait that times out names {@code caller} rather than the
     * call a test makes (#2302). Only the first message a run records is kept, so a test's travel
     * names {@code TestTickContext.set_dimension} and the restore names {@code The test runner},
     * and a timeout has to say which call it belongs to.
     *
     * <p>The default is the travel a test asks for, because a loader whose own travel has no wait
     * to name has nothing more to say about it. The loaders whose travel waits on a joined client
     * override this and pass {@code caller} to that wait.
     */
    default boolean setDimensionForTest(String dimension, String caller) {
        return setDimensionForTest(dimension);
    }

    /**
     * Creates a mob by its saved id (the id the game writes in a world save, such as {@code Pig})
     * at the position and adds it to the level, answering whether the id names a mob (#1252).
     */
    @GrugGenerated("no mob spawn: a loader that has not added it keeps this default")
    default boolean spawnMob(Object levelObj, String id, double x, double y, double z) {
        throw Grug.fatal("TestTickContext.spawn_mob is not supported on this loader");
    }

    /**
     * Creates a mob by its saved id at the position and adds it to the level exactly as {@link
     * #spawnMob} does, but leaves it out of the list the room build sweeps with the items, so only
     * that build's own sweep of its area can remove it. A test uses it to tell the area's sweep
     * from the item sweep, and removes it itself when it may outlive the area (#2128).
     */
    @GrugGenerated("every loader implements the entry, so this default body cannot run")
    default boolean spawnWorldMob(Object levelObj, String id, double x, double y, double z) {
        throw Grug.fatal("TestTickContext.spawn_world_mob is not supported on this loader");
    }

    /**
     * Removes every entity of the kind from the whole level, through the same removal {@link
     * #clearItemEntities} uses for the items in a box: a mob category from {@code
     * GrugMobCap.CATEGORIES}, or {@code item} for item entities (#1252).
     */
    @GrugGenerated("no mob removal: a loader that has not added it keeps this default")
    default void removeEntities(Object levelObj, String kind) {
        throw Grug.fatal("TestTickContext.remove_entities is not supported on this loader");
    }

    /**
     * Whether the block at the position is the one {@link #placeBlock} would put there for {@code
     * blockName}, ignoring its state. The room build leaves a room that is already whole in place
     * when every one of its blocks answers true, and rebuilds it otherwise, so a loader whose block
     * placement is expensive (1.2.5 relights the world for each one) answers it, and so does a
     * loader whose room rebuild marks chunks for a frame to draw again, because a test that waits
     * for the world to settle would never see it settle. A loader that cannot read a block keeps
     * the default, which denies every cell and makes every test's room be built from scratch.
     */
    default boolean isBlock(Object levelObj, double x, double y, double z, String blockName) {
        return false;
    }

    /**
     * Removes every item entity inside the box, which is how the items a fixture drops stop the
     * player from picking them up and carrying them into a later capture. The room builder calls it
     * before every test, so an item an earlier test left on the ground is gone before the next one
     * starts. See #254.
     *
     * <p>The mobs {@code spawn_mob} added that the mob sweep did not take are removed here too,
     * wherever they stand, so a mob a test spawned never outlives it (#2066).
     */
    void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2);

    /**
     * Removes every mob inside the box, silently: no death, no loot, and nothing left of it. The
     * room builder calls it beside {@link #clearItemEntities} before every test, because the build
     * takes the ground out from under whatever stands in the area it clears, and a mob that falls
     * or suffocates once the build is over dies a few ticks later and leaves its drop on the room's
     * floor, after the sweep that ran while it was still alive. A bone appeared in the Build
     * Guide's sphere capture that way (#1752). See #254.
     */
    void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2);

    double countItemEntities(Object levelObj, double x, double y, double z, double radius);

    /**
     * {@link #countItemEntities} narrowed to the item entities that carry {@code itemObj}, whatever
     * their damage: the count a test asks for when it knows which item a block was moving, so an
     * item entity of anything else in reach is not mistaken for a drop.
     */
    double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj);

    void notifyNeighbors(Object levelObj, double x, double y, double z);

    double takeItemFromSlot(Object blockEntityObj, double slot, double amount);

    /**
     * Takes part of a block entity's crafting result. Unlike {@link #takeItemFromSlot} this is not
     * an inventory slot: a grug block entity keeps the result in its own holder, and a reference
     * tile computes it on demand.
     */
    double takeCraftingResult(Object blockEntityObj, double amount);

    /**
     * /** The result stack a block entity's crafting result holds right now, or null when it has no
     * result. Not an inventory slot: a grug block entity keeps the result in its own holder, and a
     * reference tile computes it on demand, so only the adapter knows what "no result" is here.
     */
    Object getResultStack(Object blockEntityObj);

    /** How many items a stack holds, for {@link #getResultStack} to read. */
    double getStackCount(Object stackObj);

    /**
     * The grug entity handle of a block entity, or 0 when it is not a grug block entity. The host
     * calls a block entity's exports through it, which is how a pipe asks a neighbour per side and
     * per item.
     */
    long getGrugEntityHandle(Object blockEntityObj);

    /**
     * Puts up to {@code amount} of an item into one inventory slot, as many as the slot has room
     * for, and returns how many went in. The slot is not checked against any declared slot range,
     * because the block entity that named it has already decided. With {@code commit} false it only
     * answers how many would fit and changes nothing.
     */
    double insertItemIntoSlot(
            Object blockEntityObj,
            double slot,
            Object itemObj,
            double damage,
            double amount,
            boolean commit);

    /** The Item in a result stack, for {@link #getResultStack} to read. */
    Object getStackItem(Object stackObj);

    /**
     * The one object {@code equals} compares for an item, on a loader where a name and a stack
     * answer different objects for the same item.
     */
    default Object canonicalItem(Object itemObj) {
        return itemObj;
    }

    /** The damage of a result stack, for {@link #getResultStack} to read. */
    double getStackDamage(Object stackObj);

    /**
     * The level this process's tests build their fixtures in, or null when this side has none yet.
     *
     * <p>A dedicated server answers with its own level, because there is no client to ask. A client
     * answers with whichever world its loader says owns the block: on 1.20.6 a singleplayer
     * client's world is a mirror of the integrated server's, and a fixture has to go into the one
     * that owns it, so that loader prefers the server's answer; the other four hand back the
     * client's own world. Read each adapter's implementation rather than assuming one rule: they
     * differ because the game differs.
     *
     * <p>Null is what a side with no world yet reports, and only StationAPI does that today,
     * because it has no server-side answer until #165.
     */
    Object getLevel();

    /**
     * The world's own name as the game stores it, or the address a client joined when the client
     * does not know the name.
     *
     * <p>On a dedicated server this is the save's name, the directory under {@code saves/}, which
     * its joined client never learns: every client joined to another server answers the address it
     * dialled instead, so the two sides of one world answer differently and a mod must not key
     * shared per-world state on this call. In singleplayer the client has the integrated server, so
     * both sides answer the same name.
     *
     * <p>Every loader answers the address the client dialled when it joined somebody else's server.
     * 1.20.6 reads its current-server record; Alpha, 1.2.5 and b1.7.3 keep no such record, so each
     * records the address its own join screen was given and hands it to {@link
     * net.grug.minecraft.grug.GrugLevelKey#name}, which decides between the address and the save's
     * name. Recording the join itself, rather than the launch address the game keeps, means a later
     * join always replaces an earlier launch. A singleplayer world has no address, so both sides of
     * it answer the save's name, and a world whose name is empty answers {@code world} rather than
     * an empty string.
     */
    @GrugGenerated("no world name: a loader that has not added it keeps this default")
    default String levelName(Object levelObj) {
        throw Grug.fatal("Level.name is not supported on this loader");
    }

    /** One above the highest y a block can be placed at in the level. */
    default int levelBuildHeight(Object level) {
        return 256;
    }

    /**
     * The dimension's key as one path segment, so a mod builds a per-world path without a character
     * its filesystem refuses: {@code overworld}, {@code the_nether}, {@code the_end}, and for any
     * other dimension {@code dimension_} followed by the key itself. On 1.20.6 that is {@code
     * dimension_<namespace>~<path>}, the path with each {@code /} replaced by {@code +}; {@code ~}
     * and {@code +} appear in neither part of a key, so two different dimensions never answer the
     * same string. The versions that number their dimensions answer {@code dimension_<number>},
     * likewise different for each, and Alpha always answers {@code overworld}. A key is stable for
     * one dimension, different for different dimensions, and safe as one path segment, and the two
     * sides of one world agree on it even where they do not agree on {@link #levelName}.
     */
    @GrugGenerated("no dimension key: a loader that has not added it keeps this default")
    default String levelDimension(Object levelObj) {
        throw Grug.fatal("Level.dimension is not supported on this loader");
    }

    /**
     * The client's own copy of the world, which its frame pass draws, or null before one is joined
     * (#1162).
     *
     * <p>{@link #getLevel()} answers the world a fixture has to go into, which in singleplayer is
     * the integrated server's: a block placed there is placed in the world that owns it. A render
     * function reads the client's mirror of that world, and on 1.20.6 the two are not the same
     * object, so a read of a client-owned copy asks here. The four loaders whose {@link
     * #getLevel()} is already the client's own answer with it, and a dedicated server never asks,
     * because it forwards the read to the joined client.
     */
    default Object clientLevel() {
        return getLevel();
    }

    /**
     * The player a test anchors its fixtures to and drives {@link #openGui} with: the local player
     * on a client, or a connected player on a dedicated server. Null when this side has none yet,
     * which on a dedicated server means nobody has joined.
     *
     * <p>It is named {@code testPlayer} rather than {@code getTestPlayer} because it is the role,
     * not a second getter beside {@link #getLevel}: it is the one player every part of the runtime
     * measures from, which is why a loader makes its choice of player here and nowhere else. See
     * #188.
     */
    Object testPlayer();

    /**
     * The dimension key of the level the test player is in, in the form {@link
     * #levelDimension(Object)} answers: {@code overworld}, {@code the_nether}, {@code the_end}, or
     * {@code dimension_} followed by the game's own key.
     *
     * <p>The default reads {@link #clientLevel()}, which is the player's own level on every client,
     * so the 1.20.6 client answers the level it draws rather than the integrated server's overworld
     * that {@link #getLevel()} would. Every dedicated adapter overrides it, because its {@link
     * #getLevel()} is world 0 whatever dimension the player travelled to, and the server player's
     * own level is the only answer that follows a travel. The player is not passed in: {@link
     * #testPlayer()} already chose it, and the caller asks only once that answer is not null, which
     * a player implies the level is loaded too.
     */
    default String testPlayerDimension() {
        return levelDimension(clientLevel());
    }

    /**
     * The eye position of {@code player}, which is the render camera on a client and the same field
     * of the connected player on a dedicated server. It is never asked about null: {@link
     * #getTestOrigin()} answers null for a side with no player instead.
     *
     * <p>The player comes in as an argument rather than being fetched from a singleton of its own,
     * so a loader picks its test player in {@link #testPlayer()} and nowhere else: a server adapter
     * that overrides only {@code testPlayer()} is measured from the player it chose, and {@link
     * #getTestOrigin()} needs no override of its own.
     *
     * <p>It stays per loader because the mappings differ: 1.2.5 and a1.1.2_01 keep the player's
     * position at the eye, while 1.20.6 and b1.7.3 keep it at the feet and add the eye height
     * ({@code getEyeY()} on 1.20.6, and b1.7.3's override below, #1178).
     */
    Vec3 testPlayerEye(Object player);

    /**
     * Whether the client has received the chunks a test setup builds in: the neighbourhood around
     * the player has terrain below the player's feet. A write into a chunk the client has not
     * received lands in a placeholder chunk that the arriving real chunk then replaces, losing the
     * block and its block entity.
     */
    boolean isWorldReady(Object playerObj);

    /**
     * Whether the frame a capture would read is one the client had no work left in. The mesh bakes
     * a face's per-vertex light when its section is rebuilt, and a rebuild can run while a light
     * update is still settling, so a capture taken too early can land a light step away from the
     * reference. A loader answers this from its own frame hook through {@link #onFrameRendered},
     * because a tick is not a frame and the game draws fewer frames than it runs ticks. The answer
     * also waits for the client to hold every block a test has placed, because on 1.20.6 the
     * client's copy arrives in a packet after the server's world already has the edit.
     *
     * <p>The answer describes the world at the moment it is given, not the frame a capture is
     * served by afterwards: a block or light update the server's own simulation sends in between is
     * applied on the client's next tick and uploaded by that frame, so it can be in the capture
     * even though no frame counted here had it. See {@link GrugRenderSettle} and #1154.
     */
    boolean isWorldSettled();

    /**
     * Whether this client's own copy of the world holds the block ids {@code expected} describes,
     * which the server's settle ask sends for the blocks its test placed (#1664). A null
     * expectation is held. The default holds, for a loader whose client shares the server's world
     * or has not wired the check yet.
     */
    default boolean holdsBlockRegion(GrugBlockRegion.Expected expected) {
        return true;
    }

    /**
     * The light of the section a position falls in, in the client's own copy of the world, as
     * {@link GrugLightSync#lightFingerprint}, {@link GrugClientLight#CANNOT_VERIFY} when this
     * adapter holds a section it cannot reproduce, or {@link GrugClientLight#NOT_RECEIVED} when the
     * client was never sent the position's chunk column (#1207, #1242).
     *
     * <p>A loader whose light query answers a level per block uses {@link
     * GrugLightSync#lightFingerprint(int, int, int, GrugLightSync.BlockLight)} instead of handing
     * over a stored layer, so no adapter has to reimplement the game's nibble layout. A loader
     * whose renderer draws a position with the larger of its sky and block light passes the
     * two-field form with both, or a stale sky field compares equal and a capture drawn at full
     * brightness passes the wait (#1695).
     *
     * <p>A fingerprint of the whole section rather than one position's light. On the leg where the
     * client and the server run in one process, the test asks a client's copy it can only read from
     * the server thread: the client publishes a finished section through a volatile field, which
     * this goes through, while a position's {@code getBrightness} reads the light engine's working
     * store, whose update has no such publication and whose two-entry section cache the reading
     * thread can keep, so a position read taken there can report the light from before the change
     * for as long as a test waits. The whole section is also the stronger claim: the capture shows
     * the room, not one block, and two frames that agree can still be a room whose light arrived
     * only in part.
     *
     * <p>A dedicated server answers through {@link GrugControlServer#clientLightFingerprint}: its
     * own copy is the world it simulates, so only the joined client holds the light the pixels are
     * drawn with.
     */
    default long clientLightFingerprint(double x, double y, double z) {
        return GrugClientLight.CANNOT_VERIFY;
    }

    /**
     * Whether the client's copy of the world holds the same light in the section this position
     * falls in as the world a test edits, which is what makes a capture of a room whose light just
     * changed safe to take (#1207).
     *
     * <p>A test waits on this before it captures a room whose light came from a change it made,
     * because a client that has not been told about the change draws the room from the light it had
     * before it, and two frames of that stale room can agree with each other. A capture-only settle
     * cannot tell that room from a settled one. A loader whose own light engine still has work also
     * answers false, so the copies are not compared before the change has been worked out.
     *
     * <p>That gate covers the engine's own propagation queues, the checks waiting in its task list,
     * the batch it has scheduled, and, on 1.20.6, a check the chunk sorter has not handed the
     * engine yet. The last one is the window #1207 used to leave open: a block change's check goes
     * through the sorter before the engine's task list, so a call made between the change and the
     * engine's first sight of it compared two copies that both still held the old light (#3061). A
     * loader whose engine is synchronous has no such queue and needs no read for it.
     *
     * <p>A client-only run compares the world it simulates with its own copy of it: on 1.20.6 the
     * two are separate objects, and on the four older loaders they are one world, so that answer is
     * true once the tick has finished. A dedicated server overrides this and forwards the read to
     * the joined client, whose copy is a second one there. An adapter whose client answers -1 (it
     * cannot verify a section) treats that answer as true rather than as a mismatch, and an adapter
     * that cannot read light at all also answers true, so a loader without an implementation waits
     * no longer than it did before. 1.2.5's incremental engine is history-dependent, so its room
     * sections cannot be reproduced on the client and its server adapter answers cannot-verify for
     * those (#1240).
     */
    default boolean lightApplied(double x, double y, double z) {
        return true;
    }

    /**
     * One completed frame, called from the loader's own frame hook, which records whether that
     * frame still had work in it for {@link #isWorldSettled} to answer with, including whether the
     * client still owed a test's block edit.
     *
     * <p>It runs once per drawn frame on the client, whatever cadence the loader's own render path
     * has, so the answer describes the frame a capture would read rather than the tick it is asked
     * on.
     */
    void onFrameRendered();

    /**
     * Forgets every frame {@link #isWorldSettled} has counted, so the next answer can only be about
     * frames drawn after this call.
     *
     * <p>A loader calls this through {@code GrugModsWatcher.noteLoaderReloadFinished}, because a
     * reload that finishes inside a game tick changes what the next frame draws and says nothing
     * about the frame already in the back buffer. See #324. {@link GrugTestBox} calls it too when a
     * room build writes a block.
     */
    void forgetSettledFrames();

    /**
     * Whether this loader registers the crafting recipes mods ship under {@code
     * data/<namespace>/recipes}.
     *
     * <p>Every loader does, each through its own version's recipe machinery: the Ornithe loaders
     * parse the tree with {@code GrugRecipeTree} and hand the result to {@code CraftingManager},
     * StationAPI hands the files to its recipe registry, 1.20.6 serves the tree to Forge as a pack
     * so the level's own recipe manager loads it, and 1.2.5 parses the tree and calls the game's
     * own {@code ModLoader.addRecipe} and {@code addShapelessRecipe}. A test asserting a shipped
     * recipe asks this before asserting, so a future loader that cannot do it does not fail the run
     * for it.
     */
    boolean registersModRecipes();

    /**
     * Serialises a block entity's NBT and reads it straight back, so tests can cover the save/load
     * paths without the game actually saving and reloading a world.
     */
    void roundTripNbt(Object blockEntityObj);

    /**
     * This version's NBT, for the test-only edits of a block entity's own saved data that {@link
     * GrugBlockEntityNbt} stages and loads.
     */
    GrugBlockEntityNbt.Access blockEntityNbt();

    /**
     * Runs a grug block entity's tick once, as the game would on its next tick, so a test can reach
     * a state that takes thousands of ticks to build without waiting for them. Only legal on a grug
     * block entity; {@code HostFunctions} checks that before calling.
     */
    void tickBlockEntity(Object blockEntityObj);

    /**
     * Test only: runs the level's own tick {@code ticks} times in a row, at the point of the call,
     * with no frame drawn and no client packet read between them, so a test can reach a state that
     * takes the game minutes to build without waiting for those ticks to be drawn.
     *
     * <p>It runs what the game's own tick of that level runs, in this loader's own order, and moves
     * the level's clock one per tick and draws from its random as a real tick does. It does not
     * tick the client, so a test that waits for something drawn or received still waits for a real
     * tick, and it does not shrink the runner's tick budget: a long advance is bounded only by the
     * run timeout.
     *
     * <p>The answer is the number of ticks the advance ran: {@code ticks} where this loader can
     * advance its level, and 0 where it keeps this default, which does nothing. 0 is a documented
     * no-op and not an err, like the -1 {@link #highBlockRoundTrip} answers on a loader without an
     * id above 255: a test that reads 0 knows the advance is not there and falls back to waiting
     * for the game's own ticks, which is what it did before the advance existed. 1.20.6 and 1.2.5
     * implement it; the three older loaders still need their own order, since two of them split one
     * tick into two calls and each version's tick runs a different set of systems. See #753 and
     * #780.
     */
    default int tickLevel(Object levelObj, int ticks) {
        return 0;
    }

    /**
     * Test only: saves the chunk the tests run in through this loader's chunk save format and reads
     * it straight back, with a block whose id is above 255 in it, so the round trip is proven on a
     * real save. Answers the id the block got, which the loader's own block-id search hands out
     * with the ids of its low range taken by the pack's other mods.
     *
     * <p>A loader whose block ids do not reach above 255 keeps this default answer of -1, which is
     * a documented no-op and not an err: there is no such id for it to round trip. See #518.
     */
    default long highBlockRoundTrip() {
        return -1;
    }

    /**
     * How many ticks every loader's client runs for one rendered frame at most. A client draws no
     * more frames when its clock runs faster, so the speed it delivers saturates at about this
     * multiple of real time and a higher number only adds drift.
     */
    double CLIENT_TICKS_PER_FRAME = 10;

    /**
     * The speed the runner runs the game's clock at for every test, as a multiple of the 20 ticks
     * per second it runs at in real time: the loader's own maximum, which is the speed at which its
     * client takes all the ticks it can for a frame. The loader picks it because only the loader
     * knows its cap, and {@code GRUG_CI_MAX_GAME_SPEED} can lower it, to 1 for real time.
     *
     * <p>A loader that cannot speed up its clock keeps this default of 1, which is a documented
     * no-op and not an err: the game runs at the speed it always did, only slower to finish. A
     * dedicated server is such a loader for now: its clock is the server's own tick loop, and no CI
     * run launches one (#163).
     */
    default double maxGameSpeed() {
        return 1;
    }

    /**
     * Sets how fast the game's own clock runs, as a multiple of the 20 ticks per second it runs at
     * in real time, and answers whether this loader did so. {@code 1} puts the real clock back.
     *
     * <p>The clock is the game's and not a mod's: a block entity of a grug mod, of a reference mod
     * and of vanilla all tick faster, so a test that waits for the game (an item travelling along a
     * pipe, an engine's stroke) takes less wall time without a mod knowing. What changes is only
     * how long a test takes, because tests count ticks and wait for conditions, never seconds. The
     * test runner's own ticks are the client's ticks, so on a loader that answers true they speed
     * up with the world. A loader keeps the world's ticks equal to the runner's: where the world
     * ticks from the client they are the same ticks, and where it has a server of its own (1.20.6)
     * the server follows the client's ticks. What a speed-up cannot do is draw more frames: every
     * loader caps the ticks it runs for one frame at {@link #CLIENT_TICKS_PER_FRAME}, so a test
     * that reads a rendered result waits for a condition of the picture and never for a tick count.
     *
     * <p>{@code speed} is {@link #maxGameSpeed()} or lower, which the runner has already checked.
     * The runner puts 1 back when the test ends, whether it passed or failed, and never asks a
     * loader to restore a speed it did not apply.
     */
    default boolean setGameSpeed(double speed) {
        return false;
    }

    /**
     * Test only: saves the world once now, the way the game's own autosave does, so the save
     * indicator can be put at a tick a test knows. The runner calls this for a test whose file name
     * starts with {@link GrugForcedAutosave#PREFIX}, at {@link GrugForcedAutosave#TICK}, and a
     * loader whose game never draws the text during play keeps the no-op default.
     */
    default void requestAutosaveForTest() {}

    /**
     * Test only: whether this loader draws GUI items with the game's fixed-function lighting, so a
     * normalizing capability an earlier draw left on decides how they are shaded. That is what
     * {@link #forceNormalizationForTest()} exists to prove the port pins, so the runner asks it for
     * every marked test and uses the answer to tell a loader that has nothing to force apart from a
     * hook that stopped working: a force that applied nothing fails the marked test only where this
     * answers true (1.20.6 draws items through its own shader path and keeps the default).
     */
    default boolean canForceNormalizationForTest() {
        return false;
    }

    /**
     * Test only: turns on the GL capabilities that normalize normals, the way the game's slime
     * renderer leaves one of them, and answers whether both are on once it did, which is what the
     * runner logs and what a marked test reads. The runner calls this for a test whose file name
     * ends with {@link GrugForcedNormalization#MARKER}, before the test's first tick, and never on
     * a dedicated server, which has no GL context: {@link GrugForcedNormalization#appliesTo}
     * decides that, so a server adapter that extends a client one never runs this. A loader whose
     * item draw sets the state itself keeps the no-op default, which answers false and changes
     * nothing, and {@link #canForceNormalizationForTest()} is what says that false is the right
     * answer rather than a hook that stopped working.
     *
     * <p>An implementation saves what each capability had, so {@link
     * #restoreNormalizationAfterTest()} can put exactly that back. Turning the capability on is not
     * the same as changing it: the slime renderer's own leak is the case the marked test models, so
     * the force can find the capability already on (see #1144).
     *
     * <p>An implementation answers what it found, not a constant: an adapter that reported applying
     * the state while its enables did nothing would leave the marked test green and unproven, and
     * {@link #normalizationEnabledForTest()} is what the runner reads to catch that.
     */
    default boolean forceNormalizationForTest() {
        return false;
    }

    /**
     * Test only: puts back the state {@link #forceNormalizationForTest()} found, in the tick the
     * marked test ends, so the next test's frames and captures are not shaded with a state that one
     * test asked for and a capability the game itself left on stays on. {@link
     * GrugForcedNormalization#capabilitiesToTurnOff} names only the capabilities the force turned
     * on, which is empty for the default force that applied nothing, so it is a no-op there. Called
     * on a client only, like the call that turned it on, and after every force the runner asked
     * for, so a hook that changed a capability before it found out it could not force is put back
     * too.
     *
     * <p>Answers whether the state now matches what the force found, which an implementation reads
     * from the client's GL state right after putting it back. The runner fails the marked test when
     * it does not, so an implementation whose disables did not take cannot shade a later capture
     * (#1144). The default answers {@code !canForceNormalizationForTest()}: a loader whose item
     * draw never inherits the state forced nothing and changed nothing, so it answers true, while a
     * loader that declares it can force but keeps the default leaves the state it asked for on, so
     * it answers false and its marked test fails instead of passing with the state still on.
     */
    default boolean restoreNormalizationAfterTest() {
        return !canForceNormalizationForTest();
    }

    /**
     * Test only: whether the two capabilities that normalize normals are on right now, read from
     * the client's GL state. The runner reads it right after a force that reported applying them,
     * and fails the marked test when they are off, so an adapter that reports a state it did not
     * turn on cannot leave the test green and unproven (#1144). The no-op default answers false:
     * 1.20.6 draws GUI items through its own shader path and never turns it on, and a dedicated
     * server has no GL context.
     */
    default boolean normalizationEnabledForTest() {
        return false;
    }

    /**
     * Has the game build a block's geometry again, so a render function that reads state the world
     * does not know changed, such as a saved number, draws the new state. On a version whose client
     * keeps its own copy of the block entity this also sends that copy the block entity's saved
     * data, since that is what the client's render function reads.
     */
    void redraw(Object blockEntityObj);

    /**
     * The position the test bands are measured from: {@link #testPlayerEye(Object)}, the render
     * camera, plus {@link GrugTestOrigin#LIFT}, which is where the bands already sit in every test.
     * Null when this side has no player, which on a dedicated server means nobody has joined, and
     * {@code TestTickContext.get_origin} reports that null as an error rather than dereferencing
     * it.
     *
     * <p>It is derived from the test player rather than read from a player of its own, so {@link
     * #testPlayer()} is the only place a loader chooses whose position a test builds from. A
     * dedicated server therefore inherits this answer from the client adapter it extends, measured
     * from the connected player that adapter's {@code testPlayer()} returns.
     *
     * <p>It is asked after {@link #snapPlayerForTest}, so the player is already at the centre of
     * their block with a level view when the answer is first captured for a test. That is what
     * makes one origin answer for a test, whatever the test does with a camera. See #609.
     */
    default Vec3 getTestOrigin() {
        Object player = testPlayer();
        return player == null ? null : GrugTestOrigin.of(testPlayerEye(player));
    }

    /**
     * Test only: the position of this side's render camera, which is {@link #testPlayerEye(Object)}
     * of {@link #testPlayer()}, so {@code TestTickContext.camera} and a capture's own eye are one
     * measure.
     *
     * <p>On a client that is its own camera. A dedicated server has none of its own, so each server
     * adapter overrides this to ask the joined client for its camera (#1161), which is what lets a
     * test assert that the client draws from the point the room was built around. Null when this
     * side has no player, which {@code TestTickContext.camera} reports as the reason it cannot
     * answer.
     */
    default Vec3 testCamera() {
        Object player = testPlayer();
        return player == null ? null : testPlayerEye(player);
    }

    /**
     * Test only: the number saved under {@code name} by the joined client's own copy of the block
     * entity at the position (#1162).
     *
     * <p>A client answers from its own copy, {@link #clientLevel()}, and a dedicated server
     * overrides this to ask the client of the player who started the run, as it does for the screen
     * and camera calls, because a server's own copy is the one it simulates and holds the save the
     * moment it is written. The answer is 0 when the copy holds no such block entity or the number
     * was never saved.
     */
    default double savedNumberOnClient(double x, double y, double z, String name) {
        return GrugClientSavedNumbers.read(this, x, y, z, name);
    }

    /**
     * Test only: whether the joined client's own copy of the world holds a block entity at the
     * position, read from the chunk's own block-entity map rather than through the game's lookup
     * (#2107).
     *
     * <p>The game's lookup is not a read: {@code World.getBlockEntity} calls the chunk's {@code
     * getBlockEntityAt}, which makes and registers a block entity for a block that has none when
     * the lazily loaded form above finds the map empty. A block this client was never sent again
     * would therefore answer as present from the lookup itself, so a test of a stale tile has to
     * ask the map. A client answers from its own copy, {@link #clientLevel()}, and a dedicated
     * server overrides this to ask the client of the player who started the run, because a server's
     * own copy is the world it simulates.
     */
    boolean clientBlockEntityPresent(double x, double y, double z);

    /**
     * Test only: whether this client's guard cancelled a StationAPI flattened block-change packet
     * that was applied while its world is gone, which is the state a kick leaves behind when {@code
     * Connection.tick} keeps draining the packets queued after it (#2389, #2422).
     *
     * <p>Only the StationAPI client overrides this, and it does what the crash path does: it takes
     * the handler StationAPI registered for the packet, clears {@code Minecraft.world} for the
     * call, applies the packet to that handler and puts the world back. The answer is whether the
     * guard cancelled the applied packet, not whether a handler is registered, so a handler that
     * tolerated a null world would answer false. False on a loader or a side with no such handler
     * is a documented no-op rather than an err, so a test knows the guard is not in its process. A
     * game-instance lookup that answers a stale world leaves the guard reading a live world, so it
     * does not cancel and the answer is false too; a handler that reads the null world without the
     * guard throws, which the host reports as the test's failure.
     */
    default boolean clientPacketWithoutWorld() {
        return false;
    }

    /**
     * How far this client has applied the tagged saved-data packets of the world it is in now,
     * which a dimension travel's destination wait reads to know the resent data arrived (#2306). A
     * loader that counts them answers the number of distinct positions it applied, and one that
     * tags them answers the highest tag, so the answer only rises as packets arrive and is 0 before
     * any.
     *
     * <p>Only a loader whose travel replaces the client's level overrides this. The answer is 0 on
     * a side with no client world, and 0 again after a respawn replaced the client's world, so a
     * packet the client applied in the level it left cannot satisfy a wait for the new one.
     */
    default long savedDataApplied() {
        return 0L;
    }

    /**
     * Puts the player where every test starts: the centre of the block they stand in, with their
     * yaw and pitch at 0, so a fixture lands in the same place relative to every loader's camera
     * and a test need not set a camera up itself. The player stays in their own block, and so
     * inside the chunk already lit around them, because moving into a chunk that is not lit yet
     * crashes Alpha.
     *
     * <p>The runner calls this before its room build and before the first {@link #getTestOrigin}
     * answer is captured, and calls {@link #restorePlayerAfterTest} when the test ends. Each side
     * snaps the player it has: a client its own local player, and a dedicated server its copy of
     * the joined player, which the room is then built from. A server that skipped its half built
     * the room off the block grid a capture is framed against, which is #1161's 1.20.6 leg. Either
     * side saves what it found first, so the end of the test puts the same player back.
     */
    default void snapPlayerForTest() {
        // If rather than a switch: an enum switch carries a synthetic default branch a test can
        // never take, which the coverage gate then reports as a miss.
        if (getSide() == GrugSide.CLIENT) {
            snapPlayerForTestOnClient();
        } else {
            snapPlayerForTestOnServer();
        }
    }

    /** The client half of {@link #snapPlayerForTest}, which needs a game's own player object. */
    void snapPlayerForTestOnClient();

    /**
     * The server half of {@link #snapPlayerForTest}: moves the server's copy of the test player to
     * the centre of the block in x and z, with yaw and pitch at 0, so the room, the origin and the
     * fixtures land on the same block grid and the same view a client-only run's snapped player
     * puts them on. The height is left alone, as the floor hold owns it, and the player is not
     * moved again after the build.
     *
     * <p>The move goes through the same teleport the server run's floor hold uses, because a
     * server-side write tells no one: without the packet the joined client's camera would stay
     * where it was and the capture would be drawn from a point the room was not built around, from
     * a view the client-only run never had.
     *
     * <p>The loader saves what it found in a {@link GrugTestPlayerSnap.ServerSave} before it moves
     * the player, and {@link #restorePlayerAfterTest} puts those values back. A server that has not
     * been given a player copy leaves the default answer alone, which moves nothing, moves no
     * camera with it and saves nothing to restore.
     */
    default void snapPlayerForTestOnServer() {}

    /**
     * Sends the joined client the block the server's test player stands on and then the player's
     * position, in that order, after a dedicated server built a test's room (#3260).
     *
     * <p>A beta game's connection holds block changes back in a second, slower queue, so the snap's
     * teleport reaches the client before the floor the room put under it. A client that has no
     * floor there falls, and when the block arrives around it the game pushes it sideways off the
     * single block it was to stand on. A loader whose connection keeps one order leaves this empty.
     */
    default void sendTestFloorToClient() {}

    /**
     * Empties the test player's inventory and puts their selected slot back on the first, so a test
     * starts with the hotbar the previous one did not touch, as it starts with a test area the
     * previous one did not touch. Without it an item one test (or one pass of {@code
     * GRUG_CI_REPEATS}) left in a hotbar slot shows in the next capture. A no-op when this side has
     * no player yet. See #930.
     */
    default void resetPlayerInventoryForTest() {
        Object player = testPlayer();
        if (player == null) return;
        clearInventoryOf(player);
    }

    /**
     * Puts the test player's health back to full, so a test starts with the hearts the previous one
     * did not take, as it starts with the hotbar the previous one did not touch. A test hurts the
     * player on purpose or by accident (a fixture that leaves them inside a block, a fall, a mob),
     * and the client that draws the HUD keeps what it was left with: a later capture then shows a
     * heart its golden does not have, which is #1831's 105 pixels.
     *
     * <p>A no-op when this side has no player yet.
     */
    default void resetPlayerHealthForTest() {
        Object player = testPlayer();
        if (player == null) return;
        healOf(player);
    }

    /**
     * Heals the game's own player object to that game's maximum. The loader's half of {@link
     * #resetPlayerHealthForTest}, which needs a player to write to; a game whose healing clamps at
     * the maximum is healed by that number rather than set, so a modified maximum stays the one the
     * HUD draws.
     */
    void healOf(Object playerObj);

    /**
     * How much health this run has put back on the test player since it started, for {@code
     * TestTickContext.healed_health}. A runner that heals the player between ticks counts every
     * point it restores, so a test can prove an action cost the player nothing by reading the
     * number before and after it. A loader whose runner does not heal between ticks answers 0.
     */
    default int healedHealthForTest() {
        return 0;
    }

    /**
     * Marks every achievement the player could earn as already earned and drops the achievement
     * toast the game is showing, before every test starts, so no capture on any loader has the
     * "Taking Inventory" toast in its top-right corner (#1576).
     *
     * <p>The game awards an achievement once per player and draws a toast when it does, and while
     * "Taking Inventory" is unearned it also draws that achievement's hint on every tick. So the
     * first pass of a suite showed a toast that every later pass did not, and a test that opens the
     * inventory could change what the next capture shows. Earned for good, no toast is ever queued
     * and nothing differs between passes. A side with no achievements, or no client, keeps this
     * no-op: Alpha 1.1.2_01 has none, the dedicated servers draw nothing, and 1.20.6 clears its
     * toasts on every client tick of a run.
     */
    default void markAchievementsEarnedForTest() {}

    /**
     * Removes every item the player holds, armour included, and selects the first hotbar slot. The
     * loader's half of {@link #resetPlayerInventoryForTest}, which needs a game's own player.
     */
    void clearInventoryOf(Object playerObj);

    /**
     * Test only: drops the gives the starter's client sent that this server has not applied yet,
     * when the runner resets the state a test starts from (#1144).
     *
     * <p>A give is applied by the drain that follows the call that named it, which can be the next
     * test's first drain: the packet a client sent as a test ended can arrive after that test's
     * last drain. Dropped here, it cannot reach the next test's player, which starts with the
     * inventory the reset just cleared. Only a dedicated server whose {@link #itemName} and give
     * forwarding are live keeps such a queue, so every other side keeps this no-op.
     */
    default void forgetQueuedGivesForTest() {}

    /**
     * Test only: drops the key presses a test queued for the game's own key loop that it never
     * delivered, when the runner resets the state a test starts from (#1926).
     *
     * <p>A press queued in the tick a test ends reaches the game in the next test's first tick,
     * which then sees a key it never pressed. Dropped here, no test inherits another's press. Only
     * an LWJGL 2 loader queues one, so every other side keeps this no-op.
     */
    default void forgetQueuedGameKeysForTest() {}

    /**
     * Test only: clears the lines the client's chat HUD still draws, when the runner resets the
     * state a test starts from (#1940).
     *
     * <p>A chat line's background fades over 200 ticks, and its alpha on the capture's frame is
     * what decides those pixels. A line an earlier test printed, or an error it raised, is still
     * drawn while it fades, at whatever alpha the run's frame rate gave it, so two runs that
     * capture on opposite sides of a fade differ by the line's rectangle. Cleared here, no capture
     * holds another test's line. The run's log keeps every line, but the in-game chat screen does
     * not: on most loaders the game's own clear also drops the history that screen scrolls through,
     * because the version has one list for both. A dedicated server has no chat HUD, so every
     * server side keeps this no-op.
     */
    default void clearChatForTest() {}

    /**
     * Puts the player back where {@link #snapPlayerForTest} found them, and puts their view back to
     * the yaw and pitch it had, so a test's change to the player or the camera does not outlive it.
     * A client restores its own local player; a dedicated server restores its copy of the joined
     * player through the same teleport the snap used, so the joined client's camera goes back with
     * it. Either side restores nothing when its snap did not run. See #393 and #408.
     *
     * <p>The runner puts the player back in the dimension their snap found before it calls this,
     * through {@link #setDimensionForTest}, so an implementation here writes only the position. A
     * client's recorded dimension lives in the runner's box builder, and a dedicated server keeps
     * its own in {@link GrugTestPlayerSnap.ServerSave} and travels back in its restore (#2302).
     */
    void restorePlayerAfterTest();

    /**
     * Closes whatever screen is open, so a test that captures the world is not looking at a panel
     * an earlier test opened and never closed.
     *
     * <p>Tests share one client for the whole run, so an open screen outlives the test that opened
     * it. That is invisible until a later test takes a screenshot and finds the world behind a
     * panel it did not ask for. A dedicated server has no screen of its own to close, so every
     * server forwards the call to the client of the player who started the run (#1094).
     */
    void closeOpenScreenForTest();

    /**
     * Whether a screen is open, for a test that must not capture before the panel it asked for has
     * arrived. {@code TestTickContext.close_screen} leaves no screen open by this answer, even on a
     * loader that displays a placeholder screen for it.
     *
     * <p>On a dedicated server this is the joined client's own screen, which every server asks the
     * client of the player who started the run (#1094).
     */
    boolean isScreenOpenForTest();

    /**
     * Test only: a number that names the screen a test can see, and 0 when there is none, so a
     * caller that remembered the screen's measurements can tell that the screen was replaced by
     * another one while the panel stayed open (#1289). See {@link GrugTestScreens#identityOf}.
     *
     * <p>Every client adapter names its own screen, because a client is the only side that has one;
     * a dedicated server answers the joined client's open-or-closed state. A loader that keeps this
     * default still tells a screen that opened or closed from one that stayed up, but not one
     * screen from another.
     */
    @GrugGenerated(
            "default only: the 1.2.5 dedicated server, which no client adapter extends, uses it")
    default long screenIdentityForTest() {
        return isScreenOpenForTest() ? 1 : 0;
    }

    /**
     * Whether this loader draws overlays on the inventory and container screens at all, which is
     * what {@code Test.overlay_supported} answers.
     *
     * <p>On a dedicated server this is the joined client's own answer, which every server asks the
     * client of the player who started the run (#1099): the loader marks support when it registers
     * the screen hooks, and a server has none.
     */
    default boolean overlaySupportedForTest() {
        return GrugOverlay.overlaySupported();
    }

    /**
     * Whether a frame has drawn the overlay of the mod named {@code mod}, which owns the running
     * test, on the screen open now, which is what {@code TestTickContext.overlay_drawn} answers.
     *
     * <p>On a dedicated server the mark belongs to the joined client's frame pass, so every server
     * asks the client of the player who started the run, naming the mod the client is not itself
     * running a test of (#1099).
     */
    default boolean overlayDrawnForTest(String mod) {
        return GrugOverlay.drawnForTest(mod);
    }

    /**
     * Whether the drawn mark was already clear when the first frame of the screen open now began,
     * which is what {@code TestTickContext.overlay_first_frame_cleared} answers (#1391).
     *
     * <p>A client reads its own record, taken at the moment that frame began, and names the screen
     * open now so a record from an earlier screen cannot answer for a reopened one. A dedicated
     * server forwards the read to the joined client, because the frames are that client's and by
     * the time the server asks, a frame of the new screen may already have set the mark. See {@link
     * GrugOverlay#firstFrameClearedForTest}.
     */
    default boolean overlayFirstFrameClearedForTest(String mod) {
        return GrugOverlay.firstFrameClearedForTest(mod, screenIdentityForTest());
    }

    /**
     * The position of {@code player} as {@code Player.position} answers it: the horizontal centre
     * of the player and the height of their feet, whatever the game stores. The games differ, since
     * 1.2.5 and Beta keep the eye in the position fields and 1.20.6 keeps the feet, so each loader
     * reads the feet from its own bounding box or position.
     */
    @GrugGenerated("no player position: a loader that has not added it keeps this default")
    default Vec3 playerPosition(Object player) {
        throw Grug.fatal("Player.position is not supported on this loader");
    }

    /**
     * The yaw of {@code player} as {@code Player.yaw} answers it: the direction the player faces
     * around the vertical axis, in degrees, in the game's own convention. Every loader keeps this
     * number itself, so each reads its own field or getting method rather than deriving one.
     */
    @GrugGenerated("no player yaw: a loader that has not added it keeps this default")
    default double playerYaw(Object player) {
        throw Grug.fatal("Player.yaw is not supported on this loader");
    }

    /**
     * The pitch of {@code player} as {@code Player.pitch} answers it: how far up or down the player
     * looks, in degrees, positive looking down as every version of the game keeps it.
     */
    @GrugGenerated("no player pitch: a loader that has not added it keeps this default")
    default double playerPitch(Object player) {
        throw Grug.fatal("Player.pitch is not supported on this loader");
    }

    /**
     * Whether this loader calls a block's {@code placed} export when a player places the block,
     * which is what {@code Test.placed_supported} answers. A loader says so only once its own
     * placement path is wired, so a test skips the check where it is not (#1558). Every loader
     * answers true now, so there is no default; a future loader without the hook answers false.
     */
    boolean placedSupportedForTest();

    /**
     * Whether this loader asks an overlay's world key, HUD and world exports, which is what {@code
     * Test.world_overlay_supported} answers. Only a client that registers the hooks says so.
     */
    default boolean worldOverlaySupportedForTest() {
        return GrugWorldOverlay.supported();
    }

    /**
     * Whether a frame has drawn the running test's overlay HUD or world export since the last
     * {@code press_world_key}, which is what {@code TestTickContext.world_overlay_drawn} answers.
     */
    default boolean worldOverlayDrawnForTest() {
        return GrugWorldOverlay.drawnForTest();
    }

    /**
     * Delivers one press of a letter or digit key to the overlays' world_key export, through the
     * path a real press takes while no screen is open.
     */
    @GrugGenerated("default only: the loaders that draw a world overlay drive a synthetic press")
    default void pressWorldKey(int key, boolean ctrl) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.press_world_key: This loader cannot press a key in the world"
                        + " yet.");
    }

    /**
     * Sets the client's GUI scale through the client's own option or scaled-render computation, and
     * answers nothing. A dedicated server has no window and a loader that cannot set it reports the
     * call instead of answering as if the scale had changed.
     */
    default void setGuiScale(int scale) {
        if (refuseWithoutAClient("TestTickContext.set_gui_scale")) return;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.set_gui_scale: This loader cannot set the GUI scale yet.");
    }

    /**
     * Presses and releases a letter or digit key through the client's own key handling, so a
     * binding the game itself polls sees it. A dedicated server has no client to press it on.
     */
    default void pressGameKey(int key) {
        if (refuseWithoutAClient("TestTickContext.press_game_key")) return;
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.press_game_key: This loader cannot press a game key yet.");
    }

    /**
     * Opens the player's own inventory screen, for a test that drives an overlay which only appears
     * there. A loader that cannot open it keeps the default, which reports the call rather than
     * pretending a screen is up.
     */
    @GrugGenerated("default only: every current adapter opens the inventory")
    default void openInventory(Object playerObj) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.open_inventory: This loader cannot open the inventory yet.");
    }

    /**
     * Presses a mouse button at a screen position through the screen's own press path, and answers
     * whether a screen still took it. A loader that cannot drive a press keeps the default, which
     * reports the call rather than answering as if no screen had taken it.
     */
    @GrugGenerated("default only: every current adapter drives a synthetic press")
    default boolean clickScreen(double x, double y, double button) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.click_screen: This loader cannot press on a screen yet.");
        return false;
    }

    /**
     * Presses a key on the open screen through the screen's own key path, and answers whether an
     * overlay took it.
     */
    @GrugGenerated("default only: every current adapter drives a synthetic key press")
    default boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.press_screen_key: This loader cannot press a key yet.");
        return false;
    }

    /**
     * Presses one character with control and alt held together, which is how Windows reports an
     * AltGr press, through the open screen's own key path, and answers whether the screen took it
     * (#1906). The key is the API's own character code, and the character it types is the layout's,
     * so a field types it while a control chord is still left to the screen.
     */
    @GrugGenerated("default only: every current adapter drives a synthetic key press")
    default boolean pressScreenKeyAltgr(int key) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.press_screen_key_altgr: This loader cannot press a key yet.");
        return false;
    }

    /**
     * Releases a mouse button at a screen position through the screen's own release path. It is the
     * release half of {@link #clickScreen}, so a test presses with one button and lets go with
     * another (#1909). A loader that cannot drive a release keeps the default, which reports the
     * call rather than letting go as if no button had been held.
     */
    @GrugGenerated("default only: every current adapter drives a synthetic press")
    default void releaseScreen(double x, double y, double button) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.release_screen: This loader cannot release on a screen yet.");
    }

    /**
     * Rebuilds the open mod screen the way the game does when its window is resized, so the
     * screen's own init runs again against the model (#1914). A loader that cannot rebuild keeps
     * the default, which reports the call.
     */
    @GrugGenerated("default only: every current adapter rebuilds a screen")
    default void rebuildScreen() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.rebuild_screen: This loader cannot rebuild a screen yet.");
    }

    /**
     * Whether this client's keyboard repeat events are enabled now, which a mod screen's own text
     * field turns on while it is open (#1910). A loader without a keyboard, or one whose screens do
     * not enable repeats, answers false.
     */
    @GrugGenerated("default only: a loader without a keyboard has no repeats to report")
    default boolean repeatEventsEnabled() {
        return false;
    }

    /**
     * Turns the mouse wheel at a screen position through the screen's own wheel path, and answers
     * whether an overlay took it. The delta is in wheel notches, positive for up.
     */
    @GrugGenerated("default only: every current adapter drives a synthetic wheel movement")
    default boolean scrollScreen(double x, double y, double delta) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.scroll_screen: This loader cannot scroll a screen yet.");
        return false;
    }

    /**
     * Test only: the width of the open screen in scaled pixels. A loader that cannot answer keeps
     * the default, which reports the call rather than returning a size no screen has.
     */
    @GrugGenerated("default only: every current adapter measures a screen")
    default double screenWidthForTest() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.screen_width: This loader cannot measure a screen yet.");
        return 0.0;
    }

    /** Test only: the x of the open container screen's GUI. */
    @GrugGenerated("default only: every current adapter measures a screen")
    default double guiLeftForTest() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.gui_left: This loader cannot measure a screen yet.");
        return 0.0;
    }

    /** Test only: the width of the open container screen's GUI. */
    @GrugGenerated("default only: every current adapter measures a screen")
    default double guiWidthForTest() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.gui_width: This loader cannot measure a screen yet.");
        return 0.0;
    }

    /** Test only: the y of the open container screen's GUI. */
    @GrugGenerated("default only: every current adapter measures a screen")
    default double guiTopForTest() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "TestTickContext.gui_top: This loader cannot measure a screen yet.");
        return 0.0;
    }

    /** Test only: the height of the open screen in scaled pixels. */
    @GrugGenerated("default only: the loaders that draw a fitted panel override it")
    default double screenHeightForTest() {
        // Silent, because a geometry read asks every measurement at once.
        return 0.0;
    }

    /** Test only: the rows the open screen's fitted panel got, 0 for none. */
    @GrugGenerated("default only: the loaders that draw a fitted panel override it")
    default double terminalRowsForTest() {
        return 0.0;
    }

    /** Test only: the item views of the open screen, as the side that owns their data has them. */
    @GrugGenerated("default only: the loaders that draw item views override it")
    default java.util.List<net.grug.minecraft.grug.GrugItemView> openItemViews() {
        return java.util.Collections.emptyList();
    }

    /** The item an item name names, or null. */
    @GrugGenerated("asks the game's own registry: a unit test has no game")
    default Object itemByName(String name) {
        for (int index = 0; index < listedItemCount(); index++) {
            Object item = listedItemByIndex(index);
            if (name.equals(itemName(item))) {
                return item;
            }
        }
        return null;
    }

    /** Test only: the height of the open container screen's GUI. */
    @GrugGenerated("default only: every current adapter measures a screen")
    default double guiHeightForTest() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.gui_height: This loader cannot measure a screen yet.");
        return 0.0;
    }

    /**
     * Whether this loader can show a screen a mod owns, which is what {@code Screen.new()} and
     * {@code Screen.open()} refuse on the loaders that cannot. A loader that implements {@link
     * #showOwnedScreen} and {@link #hideOwnedScreen} answers true.
     */
    @GrugGenerated("default only: the dedicated server has no client to show a screen on")
    default boolean ownedScreensSupported() {
        return false;
    }

    /**
     * The width, in GUI-scaled pixels, that the game's own font draws {@code text} at, which is
     * what {@code OverlayRenderContext.text_width} measures. A loader whose screen cannot measure
     * text yet keeps the default, which reports the call rather than returning a width no font has.
     */
    @GrugGenerated("default only: the 1.20.6 client measures text")
    default double textWidth(String text) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "OverlayRenderContext.text_width: This loader cannot measure text yet.");
        return 0.0;
    }

    /**
     * Shows {@code screen} as this client's screen, laying its widgets out and asking its {@code
     * screen_init} once the screen has a size.
     *
     * <p>Core has already decided that the screen may open and closed whatever screen was open
     * before, so this only has to hand the screen to the game. A loader without mod-owned screens
     * keeps the default, which reports the call.
     */
    @GrugGenerated("default only: only 1.20.6 draws mod-owned screens")
    default void showOwnedScreen(GrugOwnedScreen screen) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "Screen.open: This loader cannot show a mod's own screen yet.");
    }

    /**
     * Takes a mod's screen away, after core ended its open time and its script heard {@code
     * screen_closed}.
     *
     * <p>The loader must not ask the screen anything more: replacing the game's screen with null,
     * or with whatever it showed before, is all that is left to do.
     */
    @GrugGenerated("default only: only 1.20.6 draws mod-owned screens")
    default void hideOwnedScreen(GrugOwnedScreen screen) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "Screen.close: This loader cannot close a mod's own screen yet.");
    }

    /**
     * The item on the mouse cursor of the screen that is open, or null for an empty cursor. A
     * loader that cannot answer keeps the default, which reports the call rather than answering as
     * if the cursor were empty.
     */
    @GrugGenerated("default only: every current adapter reads the cursor")
    default Object carriedItem() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "OverlayClickContext.carried_item: This loader cannot read the"
                        + " carried item yet.");
        return null;
    }

    /**
     * Test only: puts one of the item on the mouse cursor of the screen that is open, or clears it
     * for a null item. A loader that cannot do it keeps the default, which reports the call.
     */
    @GrugGenerated("default only: every current adapter sets the cursor")
    default void setCarriedItem(Object itemObj) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "TestTickContext.set_carried_item: This loader cannot set the carried item yet.");
    }

    /**
     * Clears the item on the mouse cursor of the screen that is open, which is what the reference
     * does on a left click over its list. A loader that cannot do it keeps the default, which
     * reports the call rather than leaving the item where the script asked for it to be deleted.
     */
    @GrugGenerated("default only: every current adapter deletes the cursor item")
    default void deleteCarriedItem() {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "OverlayClickContext.delete_carried_item: This loader cannot delete the carried"
                        + " item yet.");
    }

    /**
     * Whether the game's own sound table has a sound under {@code path}, the part of a {@code
     * minecraft:} sound name after the colon. On 1.20.6 that is a sound event in the registry, such
     * as {@code ui.button.click}. On Alpha, Beta and 1.2.5 it is a name in the version's own sound
     * pool, such as {@code random.click}, which holds only the sound files the game has loaded: a
     * 1.2.5 run with no resources downloaded has none, and answers false for every name. A name
     * with a variant digit, such as {@code step.grass1}, is not in those pools, which hold {@code
     * step.grass} and pick a variant at random, so it answers false there.
     */
    boolean hasSound(String path);

    /**
     * Plays the game's own sound {@code path} to the player as a sound of the interface rather than
     * of the world, the way a button plays its click: it has no position, so it is heard at the
     * same loudness wherever the player stands. The caller has already checked that {@link
     * #hasSound} is true and that the volume is from 0 to 1 and the pitch from 0.5 to 2. Only
     * 1.20.6 has a server thread apart from the client's, and its adapter hands the play to the
     * client thread that owns the sound engine. Alpha, Beta and 1.2.5 have no integrated server (it
     * came with 1.3), so the single player's world and the GUI run on the one client thread and
     * these adapters play on the calling thread, which is already the sound engine's.
     */
    void playUiSound(String path, double volume, double pitch);

    /**
     * Adds {@code text} to the player's chat as one line of the mod's own, the way the game's own
     * chat shows a message. Only a client has a chat and a player to read it, so a dedicated server
     * keeps this default, which reports the call and adds no line. A client whose adapter overrides
     * it hands the line to the game's chat HUD on the client thread that draws it.
     *
     * <p>The line is local to this client: it is not sent to the server, so no other player sees
     * it, and it is not a game or server message either, so it does not carry the chat's usual
     * sender prefix.
     */
    default void chatSend(String text) {
        if (refuseWithoutAClient("Chat.send")) return;
        // A client has a player by its first tick, so this arm is a client that has not joined a
        // world yet.
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "Chat.send: There is no player to show the line to yet.");
    }

    /**
     * Builds the sealed room the runner puts around the player before every test, and again when a
     * test asks for a different radius through {@code TestTickContext.set_box_radius}. See {@link
     * GrugTestBox} for what the room is and why it exists.
     *
     * <p>The player's feet are the anchor, so the floor replaces the block they stand on and they
     * do not move. An adapter whose player's y is the eye height subtracts it first; one whose
     * player's y is already the feet passes it through. Nothing is built when there is no player,
     * which is the dedicated server before anyone has joined.
     *
     * <p>{@link GrugTestBox} forgets them itself whenever the build it runs writes a block, because
     * that is what dirties the renderer: a build that finds the room whole and clears nothing
     * writes nothing either, and a test that asks for the same room on every tick of a settle wait
     * must not keep pushing the frames it waits for out of reach. See {@code
     * GrugRenderSettle.reset} and #1956.
     */
    void buildTestBox(int radius);

    /**
     * Whether this loader's client holds its own copy of the block light the integrated server
     * computed, which the settle answer has to wait for after a room rebuild. True on a loader
     * whose client is sent the server's light; false where one world's light is both sides' answer,
     * since the two copies cannot disagree there. See #686.
     */
    default boolean separatesClientLight() {
        return false;
    }

    /**
     * Sweeps the dropped items out of the test area around the player, which the runner calls in
     * the tick every test ends so that nothing a test dropped outlives it. See {@link
     * GrugTestBox#sweepItems}.
     */
    void sweepTestItems();

    /**
     * Whether the loader has a resource reload waiting to start or running, which the runner waits
     * out before it starts a test. The reload keeps the client from processing what the server
     * sends while it runs, so a test that starts inside one looks at a client that has not caught
     * up with the test's own first tick. Only 1.20.6 reloads resources on the client at runtime
     * without pausing the game, so every other loader keeps the default. See #328.
     */
    default boolean isLoaderReloading() {
        return false;
    }

    /**
     * Asks a client to leave the test's world and enter it again, which the runner does at a repeat
     * boundary when {@code GRUG_CI_RELOAD_BETWEEN_REPEATS} is set. Answers whether the loader will
     * perform one; a loader that cannot leave and re-enter a world in a test, such as a dedicated
     * server, keeps the default and the runner starts the next pass as it always has.
     *
     * <p>The reload is asynchronous even where the game's own call is synchronous: a loader records
     * the request here and performs it on its next client tick, and {@link #levelReloadPending}
     * stays true until the new world is ready. That keeps the runner from starting a test inside
     * the call that replaced the world. See #2145.
     */
    default boolean reloadLevelForTest() {
        return false;
    }

    /**
     * Whether a reload {@link #reloadLevelForTest} started is still running, or the world it asked
     * for is not ready yet. The runner holds the next pass until this answers false, so a turn that
     * never returns the world is reported rather than started against nothing. See #2145.
     */
    default boolean levelReloadPending() {
        return false;
    }

    /**
     * Whether the client still holds a block entity of an earlier test inside the test area, after
     * the room build cleared the area. Only 1.20.6 has a client that is separate from the server
     * and learns of a change from a packet, so only there can the client be behind the room build,
     * and a rebuild of its stale sections draw a block entity the test never placed. The runner
     * waits this out before a test's first tick, and every other loader keeps the default. See
     * #583.
     */
    default boolean hasStaleTestBlockEntities() {
        return false;
    }

    void useBlockForTest(Object levelObj, double x, double y, double z);

    /**
     * Test only: breaks the block at the given coordinates the way a player whose tool always
     * succeeds does, running the block's own break and leaving whatever its drop rules say in the
     * world.
     *
     * <p>A test needs this because the only break it can drive from grug is placing air, which
     * removes the block without dropping anything, so no test could reach a block's own drop. The
     * game's player-break path removes the block and then drops what it yields; a loader whose
     * break drops before it removes follows the order of its own path. A block that declared {@code
     * set_drops_nothing} leaves nothing, and a block without it leaves its item.
     */
    void breakBlockForTest(Object levelObj, double x, double y, double z);

    /**
     * Whether the game draws the mining crack over the block's own geometry at the given
     * coordinates, and leaves the block's shape a full cube afterwards.
     *
     * <p>A test needs this because it cannot hold the crack on screen: the versions whose overlay
     * follows the local player's own mining clear that state on every tick the attack button is not
     * held, and a test has no way to hold it, so a capture of a mined block would show no crack
     * whatever the hook does. The versions that draw the overlay from an explicit call make one
     * overlay pass for the block at the middle of the break; 1.20.6 asks its baked model for the
     * quads the overlay would draw, which is what the fix there is about.
     *
     * <p>The block is left in place and nothing is damaged. The shape half of the answer is the
     * promise every shape-per-box loader makes: the overlay sets the block's shared shape per box,
     * so a box left behind would reshape every later block of that type in the same chunk compile.
     */
    boolean miningCrackForTest(Object levelObj, double x, double y, double z);

    /**
     * Test only: whether the block at the given position, as the game collides with it, has a
     * collision box that overlaps the given box.
     *
     * <p>The box is in block-local coordinates, 0 to 1 from the block's minimum corner, so a test
     * can put a player-sized box where a player would stand and ask the game's own answer. It goes
     * through the block's collision boxes rather than a grug call, so it answers for any block the
     * loader knows, which is what lets a port ask the same question of its reference.
     */
    boolean blockCollisionIntersects(
            Object levelObj,
            double x,
            double y,
            double z,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ);

    /**
     * Test only: whether the box the game targets and outlines for the block at the given position
     * contains the given point.
     *
     * <p>The point is in block-local coordinates, 0 to 1 from the block's minimum corner. Like
     * {@link #blockCollisionIntersects} it asks the game rather than grug, so it answers for any
     * block, a port's reference included.
     */
    boolean blockSelectionContains(
            Object levelObj,
            double x,
            double y,
            double z,
            double pointX,
            double pointY,
            double pointZ);

    /**
     * Test only: whether the game's own ray trace from one point to another first meets the block
     * at the given position.
     *
     * <p>The two points are in block-local coordinates, like the boxes of {@link
     * #blockCollisionIntersects}, and may lie outside 0 to 1 so a test can start a ray outside the
     * block. Each loader answers through the method its world's own ray trace calls for a block, so
     * this is the path a player's click takes rather than a question the adapter answers itself: a
     * loader that clips against the full cube, or against a shape it left behind on a shared block,
     * misses a ray it should hit and hits one it should miss.
     */
    boolean blockRayTraceHits(
            Object levelObj,
            double x,
            double y,
            double z,
            double startX,
            double startY,
            double startZ,
            double endX,
            double endY,
            double endZ);

    /** Whether the frame pass draws {@link net.grug.minecraft.grug.GrugFaceDraw}s. */
    default boolean drawsFaceOverlays() {
        return false;
    }

    /** The player whose client is building a block's mesh, or null where it is for nobody. */
    default Object meshViewer() {
        return null;
    }

    /** How many players have a screen open over this block entity's inventory. */
    default int viewerCount(Object blockEntity) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "BlockEntity.get_viewer_count is not implemented on this loader yet (#2439).");
        return 0;
    }

    /** Redstone dust of this colour, given as 0xRRGGBB. Plain dust where a loader has no colour. */
    default void addColoredDust(Object level, double x, double y, double z, int rgb) {
        addRedstoneDust(level, x, y, z);
    }

    /**
     * Spawns one redstone dust particle in the client world, as the game's own {@code
     * world.addParticle} does. The game's red is the one a port wants, whatever motion the script
     * passed. A server has no particles, so a loader that is not drawing the world ignores the
     * call. The particle setting the player chose still applies on the games that have one.
     */
    void addRedstoneDust(Object levelObj, double x, double y, double z);

    /**
     * Test only: runs the display tick of the block at the given position, as the game does for a
     * block it samples around the player, with a generator seeded by {@code seed}.
     *
     * <p>It goes through the game's own {@code randomDisplayTick} rather than a grug call, so it
     * answers for any block the loader knows, which is what lets a port's tests ask its reference
     * the same question.
     */
    void displayTickForTest(Object levelObj, double x, double y, double z, long seed);

    /**
     * Reads the rectangle out of the current frame, or returns null after reporting why it could
     * not: a coordinate outside the frame, an empty rectangle, or a frame the loader waited for and
     * never came. Every null is a report, because the host function that asked treats one as an
     * error already made rather than one to make again; a null that is not reported would pass the
     * assertion it was taken for. See #1154.
     *
     * <p>A dedicated server forwards the read to the joined client of the player who started the
     * run, so a test that compares a capture with a reference image works on both sides. Comparing
     * two captures of the same rectangle with each other, which is how a test checks that the game
     * redrew something, goes through the same call; comparing against a reference image instead has
     * to be accepted once per rendering, and the same crop of the same block does not render
     * identically on every version or platform.
     */
    BufferedImage captureScreenshot(double x1, double y1, double x2, double y2);

    /*
     * The recipe index, which the recipe screen's tabs and pages read (the jei port, #867).
     *
     * A recipe is a number: the index of the recipe in its category's own list, which
     * recipeCount(category) bounds. Nothing here hands out a recipe object, because the screen
     * only ever draws one recipe from the numbers it asks for, and a grug script cannot keep a
     * host object past the call that made it anyway.
     */

    /**
     * How many recipe categories this loader can lay out, in the order the recipe screen's tabs
     * use, or 0 when it has no recipe list.
     *
     * <p>The host names only the categories the port has a layout for, so a category this method
     * counts is one the screen can draw. The order is the loader's and stays the same for the run,
     * because a tab's index is what every other call takes.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeCategoryCount() {
        return 0;
    }

    /**
     * The layout kind of a category, as the port names it: {@code crafting}, {@code stonecutting},
     * {@code cooking}, {@code campfire}, {@code smithing}, {@code anvil}, {@code composting},
     * {@code fuel}, {@code brewing} or {@code information}. The category index has already been
     * checked against {@link #recipeCategoryCount}.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default String recipeCategoryKind(int category) {
        return null;
    }

    /**
     * A category's title: the reference's own language key for a category JEI names itself, such as
     * {@code gui.jei.category.craftingTable}, which the recipe screen translates from the mod's
     * language file, or the game's own name for the block a category is named after, which is
     * already text.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default String recipeCategoryName(int category) {
        return null;
    }

    /** How many recipes a category holds, which every other recipe call indexes into. */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeCount(int category) {
        return 0;
    }

    /**
     * How many of the category's recipes the item is part of: the ones that produce it when {@code
     * uses} is false, and the ones that take it when it is true. A recipe counts once however many
     * of its slots hold the item.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeCountFor(int category, Object itemObj, boolean uses) {
        return 0;
    }

    /**
     * The recipe index, in the category's own list, of the {@code index}-th recipe the item is part
     * of, counting only the recipes {@link #recipeCountFor} counts for the same item and {@code
     * uses}. The index is below that count and is already checked by the host.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeIndexFor(int category, Object itemObj, int index, boolean uses) {
        return -1;
    }

    /**
     * How many ingredient slots the recipe has, in the order the layout draws them: the inputs
     * first and then the outputs. An empty cell of a crafting grid is a slot with no items.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeSlotCount(int category, int recipe) {
        return 0;
    }

    /**
     * How many items fit one slot of the recipe: the items the slot's ingredient accepts, or one
     * for an output. A slot with no items, such as an empty cell of a crafting grid, answers 0.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeSlotItemCount(int category, int recipe, int slot) {
        return 0;
    }

    /**
     * The item at one alternative among the items a slot accepts, where the alternative is below
     * {@link #recipeSlotItemCount} and is already checked by the host.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default Object recipeSlotItem(int category, int recipe, int slot, int alternative) {
        return null;
    }

    /**
     * How many of the slot's item one icon shows: the stack size a result is produced at, which the
     * reference draws in the icon's corner, and 1 for an ingredient.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeSlotAmount(int category, int recipe, int slot) {
        return 1;
    }

    /**
     * A number that describes the recipe, named by {@code experience}, {@code cooking_time}, {@code
     * burn_time}, {@code chance}, {@code shapeless} or {@code brewing_steps}, as the recipe
     * screen's own text asks for it. A name the category has no value for answers 0; the host
     * checks the name itself.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default double recipeValue(int category, int recipe, String name) {
        return 0.0;
    }

    /**
     * The reference recipe type a category stands for, as {@link GrugRecipeTypes} names it, or the
     * empty string when the port draws no reference recipe for it.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default String recipeCategoryReference(int category) {
        return "";
    }

    /** How many items the reference registers as a category's catalysts. */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default int recipeCatalystCount(int category) {
        return 0;
    }

    /** The item at one of a category's catalysts. */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default Object recipeCatalystItem(int category, int index) {
        return null;
    }

    /**
     * One recipe, for the transfer's own reads of its input slots. Null when this loader has no
     * recipe book.
     */
    @GrugGenerated("no recipe list: a loader without a recipe manager keeps this default")
    default GrugRecipeBook.Entry recipeEntry(int category, int recipe) {
        return null;
    }

    /*
     * The container screen the recipe screen is open over, and the transfer button it draws (the
     * jei port, #867). A loader names the kind of its screen and its menu with the same names
     * GrugClickAreas uses, so the click areas, the transfer handlers and the port's own layouts
     * cannot drift apart.
     */

    /**
     * The kind of the container screen the player has open, such as {@code crafting} or {@code
     * furnace}, or null when no container screen is open. It is what maps the screen's click areas
     * to the recipe screen, and what tells the transfer button which handler applies.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default String containerScreenKind() {
        return null;
    }

    /**
     * The kind of the menu {@code player} has open, named as {@link #containerScreenKind} names the
     * screen. A server has no screen, so this is how it finds the same handler for the menu the
     * client's press was about. Null when the player has no menu this loader names, or when {@code
     * player} is null.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default String containerMenuKind(Object player) {
        return null;
    }

    /**
     * The slots of {@code player}'s open menu as the transfer reads and changes them, or null when
     * this loader cannot read them. A null player means the side's own player: the client's own
     * copy in singleplayer, the test player on a dedicated server.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default GrugRecipeTransfer.Slots containerSlots(Object player) {
        return null;
    }

    /**
     * Whether this loader can move a recipe into the open menu at all: false when it has no
     * transfer implementation, which the reference shows as the button hidden rather than as an
     * error.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default boolean containerTransferPossible() {
        return false;
    }

    /**
     * Asks the server this client is joined to move the recipe into its own copy of the menu, which
     * only a loader with the control channel can do. False when there is no server to ask, or when
     * it does not speak the channel.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default boolean askServerToTransfer(int category, int recipe, boolean max) {
        return false;
    }

    /**
     * Moves the category's recipe into the open menu, as the reference's transfer button does, and
     * answers whether the move was asked of the side that owns the menu (or made on it). False when
     * nothing was moved.
     */
    @GrugGenerated("no container screen: a loader with no client keeps this default")
    default boolean containerTransfer(int category, int recipe, boolean max) {
        return false;
    }

    /**
     * Whether this loader acts on the block declaration {@code method}, one of those that only some
     * loaders apply so far.
     */
    default boolean appliesItemDeclaration(String method) {
        return false;
    }

    default boolean appliesBlockDeclaration(String method) {
        return false;
    }

    /**
     * The block an item places, or null when it has no block form or this loader cannot draw it
     * with draw_block_box yet.
     */
    default Object blockOfItem(Object item) {
        return null;
    }

    /** Whether this loader draws draw_block_box and draw_decal (#2439). */
    default boolean drawsBlockBoxesAndDecals() {
        return false;
    }
}
