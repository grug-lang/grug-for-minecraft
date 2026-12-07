package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;

import java.awt.image.BufferedImage;
import java.io.File;

/**
 * The 1.7.10 Forge adapter, a skeleton that compiles against the MCP names of 1.7.10 and Forge
 * 10.13.4.1448 (#2438).
 *
 * <p>The calls below are the ones that need no test player, renderer or packet channel, so they are
 * implemented; every other call throws, because the loader does not run yet and a guess at the
 * game-facing behaviour would be untested. Each one lands with the port or the test that reads it,
 * the same way this layer's remaining wiring lands with its development run.
 */
public final class Forge1710Adapter implements ModLoaderAdapter {
    private static final String LOADER_NAME = "1.7.10-forge";

    private static int floor(double value) {
        return (int) Math.floor(value);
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
    public void placeBlock(Object a0, double a1, double a2, double a3, String a4) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: placeBlock lands with the code that needs it");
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

    @Override
    public long getWorldTime(Object levelObj) {
        return ((World) levelObj).getWorldTime();
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        ((World) levelObj).setWorldTime(time);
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
    public String getBlock(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getBlock lands with the code that needs it");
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
            Object a0, double a1, double a2, double a3, double a4, double a5, double a6) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: clearItemEntities lands with the code that needs"
                        + " it");
    }

    @Override
    public void clearMobEntities(
            Object a0, double a1, double a2, double a3, double a4, double a5, double a6) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: clearMobEntities lands with the code that needs"
                        + " it");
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
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: getLevel lands with the code that needs it");
    }

    @Override
    public Object testPlayer() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: testPlayer lands with the code that needs it");
    }

    @Override
    public Vec3 testPlayerEye(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: testPlayerEye lands with the code that needs"
                        + " it");
    }

    @Override
    public boolean isWorldReady(Object a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isWorldReady lands with the code that needs it");
    }

    @Override
    public boolean isWorldSettled() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isWorldSettled lands with the code that needs"
                        + " it");
    }

    @Override
    public void onFrameRendered() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: onFrameRendered lands with the code that needs"
                        + " it");
    }

    @Override
    public void forgetSettledFrames() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: forgetSettledFrames lands with the code that"
                        + " needs it");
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

    @Override
    public void restorePlayerAfterTest() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: restorePlayerAfterTest lands with the code that"
                        + " needs it");
    }

    @Override
    public void closeOpenScreenForTest() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: closeOpenScreenForTest lands with the code that"
                        + " needs it");
    }

    @Override
    public boolean isScreenOpenForTest() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: isScreenOpenForTest lands with the code that"
                        + " needs it");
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
    public void buildTestBox(int a0) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: buildTestBox lands with the code that needs it");
    }

    @Override
    public void sweepTestItems() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: sweepTestItems lands with the code that needs"
                        + " it");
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
