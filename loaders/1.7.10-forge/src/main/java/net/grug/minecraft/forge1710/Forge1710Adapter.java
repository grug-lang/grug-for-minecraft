package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import java.awt.image.BufferedImage;
import java.io.File;

/**
 * The 1.7.10 Forge adapter, a skeleton that compiles against the MCP names of 1.7.10 and Forge
 * 10.13.4.1448 (#2438).
 *
 * <p>The calls a dedicated server's suite needs to start, tick one test and build its room are
 * implemented: the level, the fixed start the room is built around, the block reads and writes, the
 * entity sweeps and the server-side defaults. Every other call throws, because the loader does not
 * render or accept a client yet and a guess at the game-facing behaviour would be untested. Each
 * one lands with the port or the test that reads it.
 */
public class Forge1710Adapter implements ModLoaderAdapter {
    private static final String LOADER_NAME = "1.7.10-forge";

    /**
     * The client's frames, and whether the last one had work in it. A dedicated server draws no
     * frame, so nothing ever samples it there.
     */
    final GrugRenderSettle renderSettle = new GrugRenderSettle();

    /**
     * The client's copy of the blocks a test has placed, for the frame hook to sample. A dedicated
     * server records the edits but never draws a frame that would clear them.
     */
    final GrugBlockSync blockSync = new GrugBlockSync();

    /** The block names this loader's column of the canonical table holds. */
    static final GrugVanillaBlocks.Loader BLOCKS = GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * Where a server-only run builds and stands: the test save's own player, as feet. The save's
     * player is at 37.5, 71.62, 24.5 as an eye, which is the feet 70.0, and the 1.2.5 leg builds
     * around the same point (#1213). A client reads the same point from its own player.
     */
    static final double START_X = 37.5;

    static final double START_FEET_Y = 70.0;
    static final double START_Z = 24.5;

    static int floor(double value) {
        return (int) Math.floor(value);
    }

    /** The overworld, or null before the server has loaded it. */
    static World overworld() {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.worldServers == null || server.worldServers.length == 0) {
            return null;
        }
        return server.worldServers[0];
    }

    /**
     * The block a canonical name asks for, or null for a name the registry does not hold. The
     * canonical table answers what this loader spells the block under, and a name it does not cover
     * keeps the namespace a mod wrote, so a mod's own block resolves too.
     */
    static Block resolveBlock(String blockName) {
        String local = BLOCKS.localName(blockName);
        return Block.getBlockFromName(local.contains(":") ? local : "minecraft:" + local);
    }

    /** The name the block at a position is known by, as a mod reads it back. */
    static String blockNameAt(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        String registryName = Block.blockRegistry.getNameForObject(block);
        if (registryName == null) {
            return "minecraft:air";
        }
        if (!registryName.startsWith("minecraft:")) {
            return registryName;
        }
        return BLOCKS.canonicalName(registryName.substring("minecraft:".length()));
    }

    /**
     * Removes an entity through the game's own removal, which marks it dead, takes it out of its
     * chunk and the loaded list, and then calls {@code World.onEntityRemoved}. That last step is
     * what tells the server's world accesses, so the entity-ID map and the entity tracker drop the
     * entity too; a sweep that does the first three by hand leaves both behind (#3056).
     *
     * <p>{@code World.onEntityRemoved} is protected, and the public method that reaches it is
     * {@code removePlayerEntityDangerously}, which is generic over every entity even though the
     * game itself calls it for a player changing dimension.
     */
    static void removeEntity(World world, Entity entity) {
        world.removePlayerEntityDangerously(entity);
    }

    @Override
    public File getGameDirectory() {
        return new File(System.getProperty("user.dir"));
    }

    @Override
    public File getGrugModsDirectory() {
        return GrugModsDirectory.resolve(getGameDirectory(), false);
    }

    @Override
    public String getLoaderName() {
        return LOADER_NAME;
    }

    @Override
    public GrugSide getSide() {
        return cpw.mods.fml.common.FMLCommonHandler.instance().getSide()
                        == cpw.mods.fml.relauncher.Side.CLIENT
                ? GrugSide.CLIENT
                : GrugSide.DEDICATED_SERVER;
    }

    @Override
    public void openGui(Object a0, Object a1, Object a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: openGui lands with the code that needs it");
    }

    @Override
    public void logInfo(String message) {
        cpw.mods.fml.common.FMLLog.info("%s", message);
    }

    @Override
    public void logError(String message) {
        cpw.mods.fml.common.FMLLog.severe("%s", message);
    }

    @Override
    public void setEntityDeltaMovement(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setEntityDeltaMovement lands with the code that"
                        + " needs it");
    }

    @Override
    public Vec3 getEntityDeltaMovement(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getEntityDeltaMovement lands with the code that"
                        + " needs it");
    }

    @Override
    public Vec3 getEntityPosition(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getEntityPosition lands with the code that needs"
                        + " it");
    }

    @Override
    public void spawnEntity(Object a0, Object a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: spawnEntity lands with the code that needs it");
    }

    @Override
    public void consumeCraftingIngredients(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: consumeCraftingIngredients lands with the code"
                        + " that needs it");
    }

    @Override
    public double countItemInInventory(Object a0, Object a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: countItemInInventory lands with the code that"
                        + " needs it");
    }

    @Override
    public void dropInventory(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: dropInventory lands with the code that needs"
                        + " it");
    }

    @Override
    public double extractItemFromInventory(Object a0, Object a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: extractItemFromInventory lands with the code"
                        + " that needs it");
    }

    @Override
    public Object getBlockEntity(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getBlockEntity lands with the code that needs"
                        + " it");
    }

    @Override
    public Object getBlockEntityLevel(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getBlockEntityLevel lands with the code that"
                        + " needs it");
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getBlockPosOfBlockEntity lands with the code"
                        + " that needs it");
    }

    @Override
    public double getInventorySize(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getInventorySize lands with the code that needs"
                        + " it");
    }

    @Override
    public double insertItemIntoInventory(
            Object a0, Object a1, double a2, double a3, double a4, boolean a5) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: insertItemIntoInventory lands with the code that"
                        + " needs it");
    }

    @Override
    public double getItemCountInSlot(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemCountInSlot lands with the code that"
                        + " needs it");
    }

    @Override
    public double getItemDamageInSlot(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemDamageInSlot lands with the code that"
                        + " needs it");
    }

    @Override
    public Object getItemInSlot(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemInSlot lands with the code that needs"
                        + " it");
    }

    @Override
    public Object getItemFromRegistry(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemFromRegistry lands with the code that"
                        + " needs it");
    }

    @Override
    public void giveItemCountToPlayer(Object a0, Object a1, int a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: giveItemCountToPlayer lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean isOperator(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isOperator lands with the code that needs it");
    }

    @Override
    public void makeOperator(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: makeOperator lands with the code that needs it");
    }

    @Override
    public void removeOperator(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: removeOperator lands with the code that needs"
                        + " it");
    }

    @Override
    public Object createItemEntity(Object a0, double a1, double a2, double a3, Object a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: createItemEntity lands with the code that needs"
                        + " it");
    }

    @Override
    public Object createItemStack(Object a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: createItemStack lands with the code that needs"
                        + " it");
    }

    @Override
    public int maxItemStackCount() {
        return 64;
    }

    @Override
    public double getItemEntityDamage(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemEntityDamage lands with the code that"
                        + " needs it");
    }

    @Override
    public double getItemEntityCount(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemEntityCount lands with the code that"
                        + " needs it");
    }

    @Override
    public double getItemEntityPickupDelay(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getItemEntityPickupDelay lands with the code"
                        + " that needs it");
    }

    @Override
    public void setItemEntityPickupDelay(Object a0, int a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setItemEntityPickupDelay lands with the code"
                        + " that needs it");
    }

    @Override
    public Object findItemEntity(Object a0, double a1, double a2, double a3, double a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: findItemEntity lands with the code that needs"
                        + " it");
    }

    @Override
    public Object createResourceLocation(String name) {
        return new ResourceLocation(name);
    }

    @Override
    public String resourceLocationName(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: resourceLocationName lands with the code that"
                        + " needs it");
    }

    @Override
    public void setItemCountInSlot(Object a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setItemCountInSlot lands with the code that"
                        + " needs it");
    }

    @Override
    public void setItemDamageInSlot(Object a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setItemDamageInSlot lands with the code that"
                        + " needs it");
    }

    @Override
    public void setItemInSlot(Object a0, double a1, Object a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setItemInSlot lands with the code that needs"
                        + " it");
    }

    @Override
    public void updateRecipeOutput(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: updateRecipeOutput lands with the code that"
                        + " needs it");
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        Block block = resolveBlock(blockName);
        if (block == null) {
            // A name that resolves nowhere is a defect in the mod, not a block to skip: the host
            // function error is the report, the same as on every other loader.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "place_block: Could not resolve block " + blockName);
            return;
        }
        // Flag 3 is the game's own notify-and-send write, as setBlockWithNotify was before this
        // version: it runs the block's added and neighbour hooks and relights the cell.
        World world = (World) levelObj;
        int bx = floor(x);
        int by = floor(y);
        int bz = floor(z);
        world.setBlock(bx, by, bz, block, 0, 3);
        // The client's copy is what a settle poll compares a frame against, so a placement records
        // the block the client now owes (#804).
        blockSync.owe(bx, by, bz, blockNameAt(world, bx, by, bz));
    }

    @Override
    public void explode(Object a0, double a1, double a2, double a3, double a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: explode lands with the code that needs it");
    }

    @Override
    public Object getHeldItem(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getHeldItem lands with the code that needs it");
    }

    @Override
    public void setHeldItem(Object a0, Object a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setHeldItem lands with the code that needs it");
    }

    @Override
    public void setHeldItemCount(Object a0, int a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: setHeldItemCount lands with the code that needs"
                        + " it");
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isBlockIndirectlyGettingPowered(floor(x), floor(y), floor(z));
    }

    /**
     * The counter that keeps counting up. 1.7.10 has two: {@code getWorldTime} is the day time the
     * sky follows, which stands still while the daylight cycle is off and wraps every 24000 ticks,
     * while {@code getTotalWorldTime} is the clock a test measuring a duration reads. The interface
     * asks for the second one, as 1.20.6's {@code getGameTime} answers there.
     */
    @Override
    public long getWorldTime(Object levelObj) {
        return ((World) levelObj).getTotalWorldTime();
    }

    /**
     * Sets both of this version's clocks, so the read above holds at once and the sky moves to the
     * time asked for on the next tick.
     */
    @Override
    public void setWorldTime(Object levelObj, long time) {
        World world = (World) levelObj;
        world.getWorldInfo().incrementTotalWorldTime(time - world.getTotalWorldTime());
        world.setWorldTime(time);
    }

    /**
     * The dimension as a path segment, from the provider's own type number. 1.7.10 numbers its
     * dimensions, as 1.2.5 does, and the runner snaps the client's dimension before every test so a
     * test that travels ends in the level it started in (#2302).
     */
    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).provider.dimensionId);
    }

    @Override
    public int nextRandomInt(Object levelObj, int bound) {
        return ((World) levelObj).rand.nextInt(bound);
    }

    @Override
    public double nextRandomFloat(Object levelObj) {
        return ((World) levelObj).rand.nextFloat();
    }

    @Override
    public double nextRandomGaussian(Object levelObj) {
        return ((World) levelObj).rand.nextGaussian();
    }

    @Override
    public String getBlock(Object levelObj, double x, double y, double z) {
        return blockNameAt((World) levelObj, floor(x), floor(y), floor(z));
    }

    @Override
    public boolean isBlock(Object levelObj, double x, double y, double z, String blockName) {
        String local = BLOCKS.localName(blockName);
        String wanted = local.contains(":") ? local : "minecraft:" + local;
        String held =
                Block.blockRegistry.getNameForObject(
                        ((World) levelObj).getBlock(floor(x), floor(y), floor(z)));
        return wanted.equals(held);
    }

    @Override
    public net.grug.minecraft.grug.BlockDrop getBlockDrop(
            Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getBlockDrop lands with the code that needs it");
    }

    @Override
    public String getLiquid(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getLiquid lands with the code that needs it");
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isAirBlock(floor(x), floor(y), floor(z));
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).getBlockLightValue(floor(x), floor(y), floor(z));
    }

    @Override
    public int getSkyLight(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getSkyLight lands with the code that needs it");
    }

    @Override
    public boolean isHostileSpawnSpace(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isHostileSpawnSpace lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean isOutOfHeightLimit(Object a0, int a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isOutOfHeightLimit lands with the code that"
                        + " needs it");
    }

    @Override
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        // The game's own box query, so the filtering is its comparisons rather than ours.
        for (Object entity :
                world.getEntitiesWithinAABB(
                        EntityItem.class, AxisAlignedBB.getBoundingBox(x1, y1, z1, x2, y2, z2))) {
            removeEntity(world, (EntityItem) entity);
        }
    }

    @Override
    public void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        // 1.7.10's player is an EntityLivingBase itself rather than an EntityLiving, so the living
        // entities the box query walks are mobs only and the test player is never in the list.
        for (Object entity :
                world.getEntitiesWithinAABB(
                        EntityLiving.class, AxisAlignedBB.getBoundingBox(x1, y1, z1, x2, y2, z2))) {
            removeEntity(world, (EntityLiving) entity);
        }
    }

    @Override
    public double countItemEntities(Object a0, double a1, double a2, double a3, double a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: countItemEntities lands with the code that needs"
                        + " it");
    }

    @Override
    public double countItemEntitiesOf(
            Object a0, double a1, double a2, double a3, double a4, Object a5) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: countItemEntitiesOf lands with the code that"
                        + " needs it");
    }

    @Override
    public void notifyNeighbors(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: notifyNeighbors lands with the code that needs"
                        + " it");
    }

    @Override
    public double takeItemFromSlot(Object a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: takeItemFromSlot lands with the code that needs"
                        + " it");
    }

    @Override
    public double takeCraftingResult(Object a0, double a1) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: takeCraftingResult lands with the code that"
                        + " needs it");
    }

    @Override
    public Object getResultStack(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getResultStack lands with the code that needs"
                        + " it");
    }

    @Override
    public double getStackCount(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getStackCount lands with the code that needs"
                        + " it");
    }

    @Override
    public long getGrugEntityHandle(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getGrugEntityHandle lands with the code that"
                        + " needs it");
    }

    @Override
    public double insertItemIntoSlot(
            Object a0, double a1, Object a2, double a3, double a4, boolean a5) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: insertItemIntoSlot lands with the code that"
                        + " needs it");
    }

    @Override
    public Object getStackItem(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getStackItem lands with the code that needs it");
    }

    @Override
    public double getStackDamage(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getStackDamage lands with the code that needs"
                        + " it");
    }

    @Override
    public Object getLevel() {
        return overworld();
    }

    /**
     * None: nobody has joined the server this suite runs on. The runner starts the run without a
     * client here, and the fixed start below is what its room and origin are measured from.
     */
    @Override
    public Object testPlayer() {
        return null;
    }

    /**
     * The eye the fixed start's feet stand at, for the origin a test reads. A server with no client
     * has no player to ask, and the room is built around the same point, so the two agree.
     */
    @Override
    public Vec3 getTestOrigin() {
        return GrugTestOrigin.of(GrugTestOrigin.eyeOfFeet(START_X, START_FEET_Y, START_Z));
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter has no player yet: testPlayerEye lands with the code that"
                        + " needs it");
    }

    /**
     * Whether the start's neighbourhood has arrived: the probe is the same one every loader asks,
     * and the fixed start is where the save's own player stands.
     */
    @Override
    public boolean isWorldReady(Object playerObj) {
        World world = overworld();
        return world != null
                && GrugWorldReady.isReady(
                        (x, y, z) -> isAir(world, x, y, z), START_X, START_FEET_Y, START_Z);
    }

    /** A dedicated server draws no frame, so there is none to settle. */
    @Override
    public boolean isWorldSettled() {
        return true;
    }

    /** A dedicated server draws no frame, so no frame is counted. */
    @Override
    public void onFrameRendered() {}

    /** A dedicated server draws no frame, so nothing was drawn to forget. */
    @Override
    public void forgetSettledFrames() {
        renderSettle.reset();
    }

    @Override
    public boolean registersModRecipes() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: registersModRecipes lands with the code that"
                        + " needs it");
    }

    @Override
    public void roundTripNbt(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: roundTripNbt lands with the code that needs it");
    }

    @Override
    public GrugBlockEntityNbt.Access blockEntityNbt() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: blockEntityNbt lands with the code that needs"
                        + " it");
    }

    @Override
    public void tickBlockEntity(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: tickBlockEntity lands with the code that needs"
                        + " it");
    }

    @Override
    public void redraw(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: redraw lands with the code that needs it");
    }

    @Override
    public boolean clientBlockEntityPresent(double a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: clientBlockEntityPresent lands with the code"
                        + " that needs it");
    }

    @Override
    public void snapPlayerForTestOnClient() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: snapPlayerForTestOnClient lands with the code"
                        + " that needs it");
    }

    @Override
    public void healOf(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: healOf lands with the code that needs it");
    }

    @Override
    public void clearInventoryOf(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: clearInventoryOf lands with the code that needs"
                        + " it");
    }

    /** No player has moved, so there is nothing to put back. */
    @Override
    public void restorePlayerAfterTest() {}

    /** A dedicated server has no screen of its own to close. */
    @Override
    public void closeOpenScreenForTest() {}

    /** A dedicated server has no screen of its own to be open. */
    @Override
    public boolean isScreenOpenForTest() {
        return false;
    }

    @Override
    public boolean placedSupportedForTest() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: placedSupportedForTest lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean hasSound(String a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: hasSound lands with the code that needs it");
    }

    @Override
    public void playUiSound(String a0, double a1, double a2) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: playUiSound lands with the code that needs it");
    }

    @Override
    public void buildTestBox(int radius) {
        // posY is the eye reference on a client and the feet on a dedicated server, so the feet
        // come from the collision box, as they do for isWorldReady. A server has no player to ask
        // and builds around the fixed start the save's own player stands at.
        EntityPlayer player = (EntityPlayer) testPlayer();
        if (player != null) {
            GrugTestBox.build(
                    this,
                    getLevel(),
                    player.posX,
                    player.boundingBox.minY,
                    player.posZ,
                    radius,
                    false);
            return;
        }
        GrugTestBox.build(this, getLevel(), START_X, START_FEET_Y, START_Z, radius, false);
    }

    @Override
    public void sweepTestItems() {
        EntityPlayer player = (EntityPlayer) testPlayer();
        if (player != null) {
            GrugTestBox.sweepItems(
                    this, getLevel(), player.posX, player.boundingBox.minY, player.posZ);
            return;
        }
        GrugTestBox.sweepItems(this, getLevel(), START_X, START_FEET_Y, START_Z);
    }

    @Override
    public void useBlockForTest(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: useBlockForTest lands with the code that needs"
                        + " it");
    }

    @Override
    public void breakBlockForTest(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: breakBlockForTest lands with the code that needs"
                        + " it");
    }

    @Override
    public boolean miningCrackForTest(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: miningCrackForTest lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean blockCollisionIntersects(
            Object a0,
            double a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            double a7,
            double a8,
            double a9) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: blockCollisionIntersects lands with the code"
                        + " that needs it");
    }

    @Override
    public boolean blockSelectionContains(
            Object a0, double a1, double a2, double a3, double a4, double a5, double a6) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: blockSelectionContains lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean blockRayTraceHits(
            Object a0,
            double a1,
            double a2,
            double a3,
            double a4,
            double a5,
            double a6,
            double a7,
            double a8,
            double a9) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: blockRayTraceHits lands with the code that needs"
                        + " it");
    }

    @Override
    public void addRedstoneDust(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: addRedstoneDust lands with the code that needs"
                        + " it");
    }

    @Override
    public void displayTickForTest(Object a0, double a1, double a2, double a3, long a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: displayTickForTest lands with the code that"
                        + " needs it");
    }

    @Override
    public BufferedImage captureScreenshot(double a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: captureScreenshot lands with the code that needs"
                        + " it");
    }
}
