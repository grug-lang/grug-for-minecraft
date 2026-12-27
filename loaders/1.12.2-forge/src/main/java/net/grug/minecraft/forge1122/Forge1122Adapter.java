package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The 1.12.2 Forge adapter (#3168), and the base of {@link Forge1122ClientAdapter}. What a boot and
 * the few tests the legs run need is implemented: the level and its clock, the fixed start the room
 * is built around, the block reads and writes, the block entity, the entity sweeps and the
 * server-side defaults. Every other call throws, because the loader does not render yet and a guess
 * at the game-facing behaviour would be untested. Each one lands with the port or the test that
 * reads it.
 */
public class Forge1122Adapter implements ModLoaderAdapter {
    private static final String LOADER_NAME = "1.12.2-forge";

    /** 1.12.2's NBT, for the test-only block entity edits a test asks for. */
    private final GrugBlockEntityNbtAccess1122 blockEntityNbt = new GrugBlockEntityNbtAccess1122();

    /** The block names this loader's column of the canonical table holds. */
    private static final GrugVanillaBlocks.Loader BLOCKS = GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * Where a server-only run builds and stands: the test save's own player, as feet, the same
     * point the 1.7.10 leg uses. No client joins, so there is no player object to read it from.
     */
    private static final double START_X = 37.5;

    private static final double START_FEET_Y = 70.0;
    private static final double START_Z = 24.5;

    private static net.minecraft.util.math.BlockPos at(double x, double y, double z) {
        return new net.minecraft.util.math.BlockPos(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /** The overworld, or null before the server has loaded it. */
    private static World overworld() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server == null || server.worlds.length == 0) {
            return null;
        }
        return server.worlds[0];
    }

    /**
     * The block a canonical name asks for, or null for a name the registry does not hold. A name
     * the table does not cover keeps the namespace a mod wrote, so a mod's own block resolves too.
     */
    private static Block resolveBlock(String blockName) {
        String local = BLOCKS.localName(blockName);
        return Block.getBlockFromName(local.contains(":") ? local : "minecraft:" + local);
    }

    private static UnsupportedOperationException unimplemented(String call) {
        return new UnsupportedOperationException(
                "the 1.12.2 adapter is a skeleton: " + call + " lands with the code that needs it");
    }

    /** Removes an entity at once, without its death drops. */
    private static void remove(World world, Entity entity) {
        world.removeEntityDangerously(entity);
    }

    @Override
    public Vec3 getTestOrigin() {
        return GrugTestOrigin.of(GrugTestOrigin.eyeOfFeet(START_X, START_FEET_Y, START_Z));
    }

    @Override
    public boolean isBlock(Object levelObj, double x, double y, double z, String blockName) {
        Block block = resolveBlock(blockName);
        return block != null && ((World) levelObj).getBlockState(at(x, y, z)).getBlock() == block;
    }

    @Override
    public File getGameDirectory() {
        return net.minecraftforge.fml.common.Loader.instance().getConfigDir().getParentFile();
    }

    @Override
    public File getGrugModsDirectory() {
        return GrugModsDirectory.resolve(getGameDirectory(), GrugModLoader.development());
    }

    @Override
    public String getLoaderName() {
        return LOADER_NAME;
    }

    @Override
    public GrugSide getSide() {
        return FMLCommonHandler.instance().getSide() == Side.CLIENT
                ? GrugSide.CLIENT
                : GrugSide.DEDICATED_SERVER;
    }

    @Override
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        throw unimplemented("openGui");
    }

    @Override
    public void logInfo(String message) {
        GrugModLoader.LOGGER.info("{}", message);
    }

    @Override
    public void logError(String message) {
        GrugModLoader.LOGGER.error("{}", message);
    }

    @Override
    public void setEntityDeltaMovement(Object entityObj, double dx, double dy, double dz) {
        throw unimplemented("setEntityDeltaMovement");
    }

    @Override
    public Vec3 getEntityDeltaMovement(Object entityObj) {
        throw unimplemented("getEntityDeltaMovement");
    }

    @Override
    public Vec3 getEntityPosition(Object entityObj) {
        throw unimplemented("getEntityPosition");
    }

    @Override
    public void spawnEntity(Object levelObj, Object entityObj) {
        throw unimplemented("spawnEntity");
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        throw unimplemented("consumeCraftingIngredients");
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        throw unimplemented("countItemInInventory");
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        throw unimplemented("dropInventory");
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        throw unimplemented("extractItemFromInventory");
    }

    @Override
    public Object getBlockEntity(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).getTileEntity(at(x, y, z));
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((TileEntity) blockEntityObj).getWorld();
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        net.minecraft.util.math.BlockPos pos = ((TileEntity) blockEntityObj).getPos();
        return new BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public double getInventorySize(Object blockEntityObj) {
        throw unimplemented("getInventorySize");
    }

    @Override
    public double insertItemIntoInventory(
            Object blockEntityObj,
            Object itemObj,
            double damage,
            double amount,
            double fromSide,
            boolean insert) {
        throw unimplemented("insertItemIntoInventory");
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        return ((GrugBlockEntity) blockEntityObj).getSlot((int) slot).getCount();
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        throw unimplemented("getItemDamageInSlot");
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        throw unimplemented("getItemInSlot");
    }

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        // Some items are spelled differently here than a mod writes them, as their blocks are.
        String local = BLOCKS.localName(resourceLocationObj.toString());
        return Item.REGISTRY.getObject(
                new ResourceLocation(local.contains(":") ? local : "minecraft:" + local));
    }

    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        throw unimplemented("giveItemCountToPlayer");
    }

    @Override
    public boolean isOperator(Object playerObj) {
        throw unimplemented("isOperator");
    }

    @Override
    public void makeOperator(Object playerObj) {
        throw unimplemented("makeOperator");
    }

    @Override
    public void removeOperator(Object playerObj) {
        throw unimplemented("removeOperator");
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        throw unimplemented("createItemEntity");
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        return new ItemStack((Item) itemObj, (int) count, (int) damage);
    }

    @Override
    public int maxItemStackCount() {
        throw unimplemented("maxItemStackCount");
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        throw unimplemented("getItemEntityDamage");
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        throw unimplemented("getItemEntityCount");
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        throw unimplemented("getItemEntityPickupDelay");
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        throw unimplemented("setItemEntityPickupDelay");
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        throw unimplemented("findItemEntity");
    }

    @Override
    public Object createResourceLocation(String string) {
        return new ResourceLocation(string);
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        throw unimplemented("resourceLocationName");
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        throw unimplemented("setItemCountInSlot");
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        throw unimplemented("setItemDamageInSlot");
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        ItemStack stack = new ItemStack((Item) itemObj, (int) count);
        if (!((GrugBlockEntity) blockEntityObj).setSlot((int) slot, stack)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "set_item_in_slot: The block has no slot " + (int) slot);
        }
    }

    @Override
    public void updateRecipeOutput(Object blockEntityObj, double startSlot) {
        throw unimplemented("updateRecipeOutput");
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        Block block = resolveBlock(blockName);
        if (block == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "place_block: Could not resolve block " + blockName);
            return;
        }
        // Flag 3 notifies the neighbours and sends the change to clients.
        World world = (World) levelObj;
        world.setBlockState(at(x, y, z), block.getDefaultState(), 3);
        // A client's world skips the block's added hook, so the tile is initialized here.
        TileEntity tile = world.getTileEntity(at(x, y, z));
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    @Override
    public void explode(Object levelObj, double x, double y, double z, double power) {
        throw unimplemented("explode");
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        throw unimplemented("getHeldItem");
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        throw unimplemented("setHeldItem");
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        throw unimplemented("setHeldItemCount");
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        throw unimplemented("hasNeighborSignal");
    }

    @Override
    public long getWorldTime(Object levelObj) {
        // getWorldTime is the day time the sky follows, which wraps and can stand still. This one
        // only counts up, which is what a test measuring a duration reads.
        return ((World) levelObj).getTotalWorldTime();
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        throw unimplemented("setWorldTime");
    }

    @Override
    public int nextRandomInt(Object levelObj, int bound) {
        throw unimplemented("nextRandomInt");
    }

    @Override
    public double nextRandomFloat(Object levelObj) {
        throw unimplemented("nextRandomFloat");
    }

    @Override
    public double nextRandomGaussian(Object levelObj) {
        throw unimplemented("nextRandomGaussian");
    }

    @Override
    public String getBlock(Object levelObj, double x, double y, double z) {
        Block block = ((World) levelObj).getBlockState(at(x, y, z)).getBlock();
        ResourceLocation name = block.getRegistryName();
        if (!"minecraft".equals(name.getNamespace())) {
            return name.toString();
        }
        return BLOCKS.canonicalName(name.getPath());
    }

    @Override
    public BlockDrop getBlockDrop(Object levelObj, double x, double y, double z) {
        throw unimplemented("getBlockDrop");
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        throw unimplemented("getLiquid");
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isAirBlock(at(x, y, z));
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        throw unimplemented("getBlockLight");
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        throw unimplemented("getSkyLight");
    }

    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        throw unimplemented("isHostileSpawnSpace");
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        throw unimplemented("isOutOfHeightLimit");
    }

    @Override
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        for (EntityItem item :
                world.getEntitiesWithinAABB(
                        EntityItem.class, new AxisAlignedBB(x1, y1, z1, x2, y2, z2))) {
            remove(world, item);
        }
    }

    @Override
    public void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        // A player is not an EntityLiving, so the test player is never in the list.
        for (EntityLiving mob :
                world.getEntitiesWithinAABB(
                        EntityLiving.class, new AxisAlignedBB(x1, y1, z1, x2, y2, z2))) {
            remove(world, mob);
        }
    }

    @Override
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        throw unimplemented("countItemEntities");
    }

    @Override
    public double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj) {
        throw unimplemented("countItemEntitiesOf");
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        net.minecraft.block.Block block = world.getBlockState(pos).getBlock();
        // World.neighborChanged does nothing in a client world, which is where a test's blocks
        // are, so each neighbour is told directly.
        for (net.minecraft.util.EnumFacing side : net.minecraft.util.EnumFacing.values()) {
            net.minecraft.util.math.BlockPos neighbor = pos.offset(side);
            world.getBlockState(neighbor).neighborChanged(world, neighbor, block, pos);
        }
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        throw unimplemented("takeItemFromSlot");
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        throw unimplemented("takeCraftingResult");
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        throw unimplemented("getResultStack");
    }

    @Override
    public double getStackCount(Object stackObj) {
        return ((ItemStack) stackObj).getCount();
    }

    @Override
    public long getGrugEntityHandle(Object blockEntityObj) {
        if (blockEntityObj instanceof GrugBlockEntity) {
            return ((GrugBlockEntity) blockEntityObj).getGrugEntityHandle();
        }
        return 0;
    }

    @Override
    public double insertItemIntoSlot(
            Object blockEntityObj,
            double slot,
            Object itemObj,
            double damage,
            double amount,
            boolean commit) {
        throw unimplemented("insertItemIntoSlot");
    }

    @Override
    public Object getStackItem(Object stackObj) {
        return ((ItemStack) stackObj).getItem();
    }

    @Override
    public double getStackDamage(Object stackObj) {
        return ((ItemStack) stackObj).getMetadata();
    }

    @Override
    public Object getLevel() {
        return overworld();
    }

    /** None: nobody has joined the server this suite runs on. */
    @Override
    public Object testPlayer() {
        return null;
    }

    @Override
    public Vec3 testPlayerEye(Object player) {
        throw unimplemented("testPlayerEye");
    }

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

    /** A dedicated server draws no frame, so none is counted. */
    @Override
    public void onFrameRendered() {}

    /** A dedicated server draws no frame, so there is nothing to forget. */
    @Override
    public void forgetSettledFrames() {}

    @Override
    public boolean registersModRecipes() {
        throw unimplemented("registersModRecipes");
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        throw unimplemented("roundTripNbt");
    }

    @Override
    public GrugBlockEntityNbt.Access blockEntityNbt() {
        return blockEntityNbt;
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).tick();
    }

    @Override
    public void redraw(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).redraw();
        GrugSavedDataSync.redrawn(blockEntityObj);
    }

    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        throw unimplemented("clientBlockEntityPresent");
    }

    @Override
    public void snapPlayerForTestOnClient() {
        throw unimplemented("snapPlayerForTestOnClient");
    }

    @Override
    public void healOf(Object playerObj) {
        throw unimplemented("healOf");
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        throw unimplemented("clearInventoryOf");
    }

    /** No player has moved, so there is nothing to put back. */
    @Override
    public void restorePlayerAfterTest() {}

    /** A dedicated server has no screen of its own to close. */
    @Override
    public void closeOpenScreenForTest() {}

    @Override
    public boolean isScreenOpenForTest() {
        throw unimplemented("isScreenOpenForTest");
    }

    @Override
    public boolean placedSupportedForTest() {
        throw unimplemented("placedSupportedForTest");
    }

    @Override
    public boolean hasSound(String path) {
        throw unimplemented("hasSound");
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        throw unimplemented("playUiSound");
    }

    @Override
    public void buildTestBox(int radius) {
        GrugTestBox.build(this, getLevel(), START_X, START_FEET_Y, START_Z, radius, false);
    }

    @Override
    public void sweepTestItems() {
        GrugTestBox.sweepItems(this, getLevel(), START_X, START_FEET_Y, START_Z);
    }

    @Override
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        throw unimplemented("useBlockForTest");
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        ((World) levelObj).destroyBlock(at(x, y, z), true);
    }

    @Override
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        throw unimplemented("miningCrackForTest");
    }

    @Override
    public boolean blockCollisionIntersects(
            Object levelObj,
            double x,
            double y,
            double z,
            double minX,
            double minY,
            double minZ,
            double maxX,
            double maxY,
            double maxZ) {
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        AxisAlignedBB area = new AxisAlignedBB(minX, minY, minZ, maxX, maxY, maxZ).offset(pos);
        List<AxisAlignedBB> boxes = new ArrayList<AxisAlignedBB>();
        world.getBlockState(pos).addCollisionBoxToList(world, pos, area, boxes, null, false);
        return !boxes.isEmpty();
    }

    @Override
    public boolean blockSelectionContains(
            Object levelObj,
            double x,
            double y,
            double z,
            double pointX,
            double pointY,
            double pointZ) {
        throw unimplemented("blockSelectionContains");
    }

    @Override
    public boolean blockRayTraceHits(
            Object levelObj,
            double x,
            double y,
            double z,
            double startX,
            double startY,
            double startZ,
            double endX,
            double endY,
            double endZ) {
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        RayTraceResult hit =
                ((World) levelObj)
                        .rayTraceBlocks(
                                new Vec3d(pos).add(startX, startY, startZ),
                                new Vec3d(pos).add(endX, endY, endZ),
                                false,
                                false,
                                false);
        return hit != null && pos.equals(hit.getBlockPos());
    }

    @Override
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        ((World) levelObj).spawnParticle(EnumParticleTypes.REDSTONE, x, y, z, 0.0, 0.0, 0.0);
    }

    @Override
    public void displayTickForTest(Object levelObj, double x, double y, double z, long seed) {
        throw unimplemented("displayTickForTest");
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        throw unimplemented("captureScreenshot");
    }
}
