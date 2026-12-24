package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.Vec3;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.relauncher.Side;

import java.awt.image.BufferedImage;
import java.io.File;

/**
 * The 1.12.2 Forge adapter, a skeleton (#3168). Only what a boot needs is implemented. Every other
 * call throws, because no test runs on this loader yet and a guess at the game-facing behaviour
 * would be untested. Each one lands with the port or the test that reads it.
 */
public final class Forge1122Adapter implements ModLoaderAdapter {
    private static final String LOADER_NAME = "1.12.2-forge";

    private static UnsupportedOperationException unimplemented(String call) {
        return new UnsupportedOperationException(
                "the 1.12.2 adapter is a skeleton: " + call + " lands with the code that needs it");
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
        throw unimplemented("getBlockEntity");
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        throw unimplemented("getBlockEntityLevel");
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        throw unimplemented("getBlockPosOfBlockEntity");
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
        throw unimplemented("getItemCountInSlot");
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
        throw unimplemented("getItemFromRegistry");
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
        throw unimplemented("createItemStack");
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
        throw unimplemented("createResourceLocation");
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
        throw unimplemented("setItemInSlot");
    }

    @Override
    public void updateRecipeOutput(Object blockEntityObj, double startSlot) {
        throw unimplemented("updateRecipeOutput");
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        throw unimplemented("placeBlock");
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
        throw unimplemented("getWorldTime");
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
        throw unimplemented("getBlock");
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
        throw unimplemented("isAir");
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
        throw unimplemented("clearItemEntities");
    }

    @Override
    public void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        throw unimplemented("clearMobEntities");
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
        throw unimplemented("notifyNeighbors");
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
        throw unimplemented("getStackCount");
    }

    @Override
    public long getGrugEntityHandle(Object blockEntityObj) {
        throw unimplemented("getGrugEntityHandle");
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
        throw unimplemented("getStackItem");
    }

    @Override
    public double getStackDamage(Object stackObj) {
        throw unimplemented("getStackDamage");
    }

    @Override
    public Object getLevel() {
        throw unimplemented("getLevel");
    }

    @Override
    public Object testPlayer() {
        throw unimplemented("testPlayer");
    }

    @Override
    public Vec3 testPlayerEye(Object player) {
        throw unimplemented("testPlayerEye");
    }

    @Override
    public boolean isWorldReady(Object playerObj) {
        throw unimplemented("isWorldReady");
    }

    @Override
    public boolean isWorldSettled() {
        throw unimplemented("isWorldSettled");
    }

    @Override
    public void onFrameRendered() {
        throw unimplemented("onFrameRendered");
    }

    @Override
    public void forgetSettledFrames() {
        throw unimplemented("forgetSettledFrames");
    }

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
        throw unimplemented("blockEntityNbt");
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        throw unimplemented("tickBlockEntity");
    }

    @Override
    public void redraw(Object blockEntityObj) {
        throw unimplemented("redraw");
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

    @Override
    public void restorePlayerAfterTest() {
        throw unimplemented("restorePlayerAfterTest");
    }

    @Override
    public void closeOpenScreenForTest() {
        throw unimplemented("closeOpenScreenForTest");
    }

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
        throw unimplemented("buildTestBox");
    }

    @Override
    public void sweepTestItems() {
        throw unimplemented("sweepTestItems");
    }

    @Override
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        throw unimplemented("useBlockForTest");
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        throw unimplemented("breakBlockForTest");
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
        throw unimplemented("blockCollisionIntersects");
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
        throw unimplemented("blockRayTraceHits");
    }

    @Override
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        throw unimplemented("addRedstoneDust");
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
