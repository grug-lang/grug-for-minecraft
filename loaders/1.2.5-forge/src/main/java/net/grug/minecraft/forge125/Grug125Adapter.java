package net.grug.minecraft.forge125;

import cpw.mods.fml.common.FMLCommonHandler;

import net.grug.minecraft.core.GrugBlockIdCache;
import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugColumnSky;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugItemStacks;
import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.core.GrugLightSweep;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugOperatorStatus;
import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookAdapter;
import net.grug.minecraft.core.GrugRecipeBookCache;
import net.grug.minecraft.core.GrugRegistryNames;
import net.grug.minecraft.core.GrugRelitSections;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSendBuffer;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge125.block.GrugBlock;
import net.grug.minecraft.forge125.block.GrugBlocks;
import net.grug.minecraft.forge125.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge125.grug.DummyCraftingInventory;
import net.grug.minecraft.forge125.grug.VanillaNames;
import net.grug.minecraft.forge125.item.GrugItem;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdPool;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.src.AnvilChunkLoader;
import net.minecraft.src.AxisAlignedBB;
import net.minecraft.src.Block;
import net.minecraft.src.Chunk;
import net.minecraft.src.ChunkPosition;
import net.minecraft.src.CraftingManager;
import net.minecraft.src.Entity;
import net.minecraft.src.EntityItem;
import net.minecraft.src.EntityList;
import net.minecraft.src.EntityLiving;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.EnumCreatureType;
import net.minecraft.src.EnumSkyBlock;
import net.minecraft.src.GrugBlockDropAccess;
import net.minecraft.src.IChunkLoader;
import net.minecraft.src.IInventory;
import net.minecraft.src.Item;
import net.minecraft.src.ItemStack;
import net.minecraft.src.Material;
import net.minecraft.src.ModLoader;
import net.minecraft.src.MovingObjectPosition;
import net.minecraft.src.NBTTagCompound;
import net.minecraft.src.SpawnerAnimals;
import net.minecraft.src.TileEntity;
import net.minecraft.src.TileEntityBrewingStand;
import net.minecraft.src.TileEntityFurnace;
import net.minecraft.src.Vec3D;
import net.minecraft.src.World;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * The Forge 1.2.5 adapter: translates grug host functions onto the decompiled 1.2.5 API.
 *
 * <p>Every method is glue for one specific game generation and is written against the exact
 * signatures in the 1.2.5 decompile (see {@code net.minecraft.src}). Method-level coverage
 * annotations call out the parts an ordinary test cannot reach.
 */
public abstract class Grug125Adapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {

    /**
     * This loader's directory under {@code loaders/}, which names the screenshot references it
     * produces.
     */
    private static final String LOADER_NAME = "1.2.5-forge";

    private final Grug125Stacks stacks = new Grug125Stacks();
    private final Grug125WorldAccess worldAccess = new Grug125WorldAccess(this);

    @Override
    public GrugStacks stacks() {
        return stacks;
    }

    private final GrugEntityAccess entityAccess = new Grug125EntityAccess();

    @Override
    public GrugEntityAccess entityAccess() {
        return entityAccess;
    }

    @Override
    public GrugWorldAccess worldAccess() {
        return worldAccess;
    }

    /** The id swap_region writes for the name, 0 for air, or -1 for one that resolves nowhere. */
    int swapBlockId(String name) {
        GrugBlocks.init();
        String path = localPath(name);
        return path.equals("air") ? 0 : blockIdOf(name);
    }

    /** Records the block the client now owes, so a settle waits for it (#804). */
    void oweBlock(World world, int x, int y, int z) {
        blockSync.owe(x, y, z, blockName(world.getBlockId(x, y, z)));
    }

    @Override
    public boolean appliesBlockDeclaration(String method) {
        return method.equals("BlockInitContext.set_harvest_tool")
                || method.equals("BlockInitContext.set_face_metadata");
    }

    /**
     * The pace a {@code tick_level} batch runs its world ticks at, given the joined client's
     * connection (#2317).
     */
    private static final GrugSendBuffer SEND_BUFFER = new GrugSendBuffer(System::getenv);

    /** A batch on a process with no joined client, which never waits. */
    private static final IntSupplier NO_QUEUE = () -> 0;

    /**
     * Whether this version of the game ships the dimension {@code number} names. Release 1.2.5 has
     * the overworld, the nether and the end, and no datapack adds another, so a key naming one of
     * the three is the only dimension a test can travel to (#2158). The range test is what the
     * three numbers mean, and it keeps every arm reachable without a test travelling to the end,
     * which has no portal back.
     */
    static boolean shippedDimension(int number) {
        return number >= -1 && number <= 1;
    }

    /**
     * This loader's column of the canonical vanilla block name table, so a mod naming a block gets
     * the same block here as it would on every other loader. It matters more here than elsewhere:
     * 1.2.5 spells most blocks with MCP field names that resolve nowhere else.
     */
    private static final GrugVanillaBlocks.Loader CANONICAL_BLOCKS =
            GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * The game directory, which both sides' FML answers: the client's {@code mcDataDir} and the
     * server's working directory. ModLoader's own {@code getMinecraftInstance()} cannot be asked,
     * because it returns a {@code Minecraft} on the client and an {@code Object} on the server.
     */
    private static File gameDir() {
        return FMLCommonHandler.instance().getMinecraftRootDirectory();
    }

    @Override
    public File getGameDirectory() {
        return gameDir();
    }

    @Override
    public File getGrugModsDirectory() {
        return mod_Grug.getActiveGrugModsDir();
    }

    @Override
    public String getLoaderName() {
        return LOADER_NAME;
    }

    @Override
    public void logInfo(String message) {
        mod_Grug.LOGGER.info(message);
    }

    @Override
    public void logError(String message) {
        // A contained mod err, and the sandbox's own report of it: the JNI layer clears whatever a
        // script threw and the script carries on, so this is where a failed script call surfaces.
        mod_Grug.LOGGER.severe(message);
    }

    // --- GUI & Inventory Methods ---

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        IInventory inv = (IInventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            ItemStack stack = matrix.getStackInSlot(i);
            if (stack != null) {
                matrix.decrStackSize(i, 1);
                applyCraftingReturn((TileEntity) blockEntityObj, matrix, i, stack);
            }
        }
    }

    /** The container takes the emptied slot, or drops on the block when ingredients remain. */
    private static void applyCraftingReturn(
            TileEntity be, DummyCraftingInventory matrix, int slot, ItemStack stack) {
        if (!stack.getItem().hasContainerItem()) return;
        ItemStack back = new ItemStack(stack.getItem().getContainerItem());
        if (matrix.getStackInSlot(slot) == null) {
            matrix.setInventorySlotContents(slot, back);
        } else {
            World world = be.worldObj;
            world.spawnEntityInWorld(
                    new EntityItem(world, be.xCoord + 0.5, be.yCoord + 1, be.zCoord + 0.5, back));
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        IInventory inv = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        int total = 0;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null && stack.getItem() == item && stack.getItemDamage() == (int) damage) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        TileEntity be =
                world.getBlockTileEntity(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        IInventory inv = (IInventory) be;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null) {
                world.spawnEntityInWorld(new EntityItem(world, x, y, z, stack));
                inv.setInventorySlotContents(i, null);
            }
        }
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        IInventory inv = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        int remainingToExtract = (int) amount;
        for (int i = 0; i < inv.getSizeInventory() && remainingToExtract > 0; i++) {
            if (!GrugSlotAccess.isExtractable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getStackInSlot(i);
            if (stack != null && stack.getItem() == item && stack.getItemDamage() == (int) damage) {
                int extractFromSlot = Math.min(stack.stackSize, remainingToExtract);
                inv.decrStackSize(i, extractFromSlot);
                remainingToExtract -= extractFromSlot;
            }
        }
        return amount - remainingToExtract;
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        IInventory inv = (IInventory) blockEntityObj;
        ItemStack removed = inv.decrStackSize((int) slot, (int) amount);
        return removed != null ? removed.stackSize : 0;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        // This loader compiles to Java 8 bytecode, so no pattern matching here.
        if (!(blockEntityObj instanceof GrugBlockEntity)) return null;
        return ((GrugBlockEntity) blockEntityObj).getResultStack();
    }

    @Override
    public Object getStackItem(Object stackObj) {
        return ((ItemStack) stackObj).getItem();
    }

    @Override
    public double getStackDamage(Object stackObj) {
        return ((ItemStack) stackObj).getItemDamage();
    }

    @Override
    public double getStackCount(Object stackObj) {
        return ((ItemStack) stackObj).stackSize;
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
        IInventory inventory = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxStack = item.getItemStackLimit();
        ItemStack stack = inventory.getStackInSlot((int) slot);
        int room;
        if (stack == null) {
            room = maxStack;
        } else if (stack.getItem() == item && stack.getItemDamage() == meta) {
            room = maxStack - stack.stackSize;
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack == null) {
                ItemStack created = new ItemStack(item, add);
                created.setItemDamage(meta);
                inventory.setInventorySlotContents((int) slot, created);
            } else {
                stack.stackSize += add;
            }
        }
        return add;
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        if (blockEntityObj instanceof GrugBlockEntity) {
            GrugBlockEntity gbe = (GrugBlockEntity) blockEntityObj;
            ItemStack removed = gbe.takeResultStack((int) amount);
            if (removed != null) {
                gbe.notifyOutputTaken(removed.stackSize);
                return removed.stackSize;
            }
            return 0;
        }

        // 1.2.5 has no generic result API: a real mod's tile only exposes its own extraction.
        // BuildCraft's TileAutoWorkbench computes the result, so the reference harness calls
        // extractItem(true, false) through reflection.
        return extractReferenceResult(blockEntityObj, amount);
    }

    /**
     * Pulls the computed result out of a reference tile that has no result container, by
     * reflectively calling its own {@code extractItem(boolean, boolean)} (BuildCraft's {@code
     * TileAutoWorkbench.extractItem(true, false)}). Fails loudly if the tile has no such method.
     */
    @GrugGenerated(
            "reference result extraction: the tile that has the method only exists in a reference"
                    + " run, and its success continuation is on the same lines as the lookup")
    private static double extractReferenceResult(Object blockEntityObj, double amount) {
        java.lang.reflect.Method extractItem;
        try {
            extractItem =
                    blockEntityObj
                            .getClass()
                            .getMethod("extractItem", boolean.class, boolean.class);
        } catch (NoSuchMethodException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "take_crafting_result: "
                            + blockEntityObj.getClass().getName()
                            + " has no extractItem(boolean, boolean) method to pull a reference"
                            + " result from.");
            return 0;
        }

        int total = 0;
        int remaining = (int) amount;
        try {
            while (remaining > 0) {
                ItemStack result = (ItemStack) extractItem.invoke(blockEntityObj, true, false);
                if (result == null) break;
                total += result.stackSize;
                remaining -= result.stackSize;
            }
        } catch (ReflectiveOperationException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "take_crafting_result: the reference tile's extractItem threw " + e + ".");
            return 0;
        }
        return total;
    }

    @Override
    public double getInventorySize(Object blockEntityObj) {
        return ((IInventory) blockEntityObj).getSizeInventory();
    }

    @Override
    public double insertItemIntoInventory(
            Object blockEntityObj,
            Object itemObj,
            double damage,
            double amount,
            double fromSide,
            boolean insert) {
        // The caller offers the item to every neighbour that holds a block entity, and a sign or a
        // spawner holds one without being an inventory. The reference only ever casts an io
        // (StackUtil.checkAvailableSlot), so a neighbour that is no inventory takes nothing rather
        // than throwing out of the host call and losing the stack the caller was routing.
        if (!(blockEntityObj instanceof IInventory)) {
            return 0;
        }
        IInventory inventory = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxStack = item.getItemStackLimit();
        int remaining = (int) amount;

        // The reference tests ISidedInventory before it reads the size, and this snapshot's furnace
        // and brewing stand are the two vanilla tiles that implement it: the furnace offers its
        // result slot from a horizontal side, its input slot from above and its fuel slot from
        // below, and the brewing stand offers its ingredient slot from above and its bottle slots
        // from every other side. Every other inventory takes the reference's size arms, which
        // GrugInsertSlots names.
        GrugInsertSlots offered;
        if (blockEntityObj instanceof TileEntityFurnace) {
            offered = GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, (int) fromSide);
        } else if (blockEntityObj instanceof TileEntityBrewingStand) {
            offered =
                    GrugInsertSlots.forTile(
                            GrugInsertSlots.VanillaTile.BREWING_STAND, (int) fromSide);
        } else {
            offered = GrugInsertSlots.forSide(inventory.getSizeInventory(), (int) fromSide);
        }

        // Top up matching stacks first, then fill empty slots, like a player's inventory fills. A
        // block entity that declares a rule only has its insertable slots filled, which for an
        // inventory declaring none is all of them. With insert false the count that would fit is
        // answered and nothing is changed, which is how a caller asks whether the inventory has
        // room.
        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && stack.getItem() == item && stack.getItemDamage() == meta) {
                int room = maxStack - stack.stackSize;
                if (room > 0) {
                    int add = Math.min(room, remaining);
                    if (insert) {
                        stack.stackSize += add;
                    }
                    remaining -= add;
                }
            }
        }

        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            if (inventory.getStackInSlot(i) == null) {
                int add = Math.min(maxStack, remaining);
                if (insert) {
                    ItemStack stack = new ItemStack(item, add);
                    stack.setItemDamage(meta);
                    inventory.setInventorySlotContents(i, stack);
                }
                remaining -= add;
            }
        }

        return amount - remaining;
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        return stack != null ? stack.stackSize : 0;
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        // A stack of size 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model, so
        // it has no damage either.
        return (stack != null && stack.stackSize > 0) ? stack.getItemDamage() : 0;
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        // A stack of size 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model.
        return (stack != null && stack.stackSize > 0) ? stack.getItem() : null;
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        IInventory inv = (IInventory) blockEntityObj;
        ItemStack stack = inv.getStackInSlot((int) slot);
        if (stack != null) {
            if (count <= 0) inv.setInventorySlotContents((int) slot, null);
            else stack.stackSize = (int) count;
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        if (stack != null) {
            stack.setItemDamage((int) damage);
        }
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        IInventory inv = (IInventory) blockEntityObj;
        inv.setInventorySlotContents((int) slot, new ItemStack((Item) itemObj, (int) count));
    }

    @Override
    public void updateRecipeOutput(Object blockEntityObj, double startSlot) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "update_recipe_output: "
                            + blockEntityObj.getClass().getName()
                            + " has no crafting result container.");
            return;
        }
        GrugBlockEntity gbe = (GrugBlockEntity) blockEntityObj;
        IInventory inv = (IInventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        ItemStack result = CraftingManager.getInstance().findMatchingRecipe(matrix);
        gbe.setResultStack(result != null ? result.copy() : null);
    }

    // --- Item Registry Methods ---

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        GrugBlocks.init();

        String raw = (String) resourceLocationObj;
        String path = localPath(raw);

        Object declared = matchDeclared(path);
        if (declared != null) return declared;

        Object vanillaItem = matchVanillaItem(path);
        if (vanillaItem != null) return vanillaItem;

        Object vanillaBlock = matchVanillaBlock(path);
        if (vanillaBlock != null) return vanillaBlock;

        return matchItemName(path);
    }

    /**
     * A reference run's items, by the name the item set for itself, as resolveBlock does for
     * blocks: 1.2.5 predates registry names. BuildCraft names its wrench "wrenchItem", which Item
     * stores as "item.wrenchItem", and a pipe item after its class, "item.PipeItemsWood". An item
     * with no name of its own names its stack instead, which is how ItemEngine's metadata 0 is
     * "tile.engineWood".
     *
     * <p>The comparison itself is {@link GrugRegistryNames#firstItemMatch}: a reference name is
     * only ever set by a mod the counted run does not load, so the match arm has no test here, and
     * the pure rule is unit-tested in every combination instead.
     */
    private Object matchItemName(String path) {
        String itemName = "item." + path;
        String tileName = "tile." + path;
        Object found = null;
        // An indexed loop rather than a for-each: with the array never empty, both sides of this
        // loop's condition run, while a for-each iterator's first hasNext answer is its only one.
        for (int i = 0; i < Item.itemsList.length; i++) {
            Item item = Item.itemsList[i];
            found =
                    GrugRegistryNames.firstItemMatch(
                            found,
                            item,
                            item == null ? null : item.getItemName(),
                            item == null ? null : item.getItemNameIS(new ItemStack(item)),
                            itemName,
                            tileName);
        }
        return found;
    }

    /**
     * The declared registry's answer for the path, item first and then block, or null.
     *
     * <p>A declared entry always carries a file id and the registry is never empty, so the scans
     * and their "no file id" arm are behind the marker; the per-entry name match, the file id
     * lookup and the item/block lookup are measured.
     */
    private Object matchDeclared(String path) {
        Object item = declaredItem(path);
        if (item != null) {
            return item;
        }
        return declaredBlockItem(path);
    }

    /** The declared item the path names, or null when it names none. */
    private static Object declaredItem(String path) {
        Long fileId = declaredItemFileId(path);
        if (fileId == null) {
            return null;
        }
        return itemWithFileId(fileId);
    }

    /** The item of the declared block the path names, or null when it names none. */
    private static Object declaredBlockItem(String path) {
        Long fileId = declaredBlockFileId(path);
        if (fileId == null) {
            return null;
        }
        return itemForBlock(blockWithFileId(fileId));
    }

    @GrugGenerated(
            "declared registry match: an empty registry and a declaration with no file id are not"
                    + " forceable")
    private static Long declaredItemFileId(String path) {
        for (Map.Entry<String, GrugItemData> entry : GrugDeclarations.declaredItems.entrySet()) {
            Long fileId = declaredItemFileIdOf(entry.getKey(), path);
            if (fileId != null) {
                return fileId;
            }
        }
        return null;
    }

    @GrugGenerated(
            "declared registry match: an empty registry and a declaration with no file id are not"
                    + " forceable")
    private static Long declaredBlockFileId(String path) {
        for (Map.Entry<String, GrugBlockData> entry : GrugDeclarations.declaredBlocks.entrySet()) {
            Long fileId = declaredBlockFileIdOf(entry.getKey(), path);
            if (fileId != null) {
                return fileId;
            }
        }
        return null;
    }

    /** The file id a declared item's name maps to, or null when the path names another entry. */
    private static Long declaredItemFileIdOf(String key, String path) {
        return GrugRegistryNames.matches(key, path) ? itemFileId(key) : null;
    }

    /** The file id a declared block's name maps to, or null when the path names another entry. */
    private static Long declaredBlockFileIdOf(String key, String path) {
        return GrugRegistryNames.matches(key, path) ? blockFileId(key) : null;
    }

    /** The file id the declared items gave the name. */
    private static Long itemFileId(String key) {
        return GrugDeclarations.itemDataByFileId.entrySet().stream()
                .filter(e -> e.getValue().id.equals(key))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /** The file id the declared blocks gave the name. */
    private static Long blockFileId(String key) {
        return GrugDeclarations.blockDataByFileId.entrySet().stream()
                .filter(e -> e.getValue().id.equals(key))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    @GrugGenerated("a declaration whose entry is not in the game: registration registers it")
    private static Item itemWithFileId(long fileId) {
        for (Item item : Item.itemsList) {
            Item match = grugItemWithFileId(item, fileId);
            if (match != null) {
                return match;
            }
        }
        return null;
    }

    private static Item grugItemWithFileId(Item item, long fileId) {
        return item instanceof GrugItem && ((GrugItem) item).itemFileId == fileId ? item : null;
    }

    @GrugGenerated("a declaration whose entry is not in the game: registration registers it")
    private static Block blockWithFileId(long fileId) {
        for (Block block : Block.blocksList) {
            Block match = grugBlockWithFileId(block, fileId);
            if (match != null) {
                return match;
            }
        }
        return null;
    }

    private static Block grugBlockWithFileId(Block block, long fileId) {
        return block instanceof GrugBlock && ((GrugBlock) block).blockFileId == fileId
                ? block
                : null;
    }

    @GrugGenerated("a declared block whose item is missing: registration registers both")
    private static Object itemForBlock(Block block) {
        return block == null ? null : Item.itemsList[block.blockID];
    }

    @GrugGenerated("vanilla item lookup: the table only names ids the item table holds")
    private static Object vanillaItemAt(int id) {
        return id >= 0 && id < Item.itemsList.length ? Item.itemsList[id] : null;
    }

    private Object matchVanillaItem(String path) {
        return vanillaItemAt(VanillaNames.itemId(path));
    }

    @GrugGenerated(
            "vanilla block lookup: the table only names ids the block table holds, and a block's"
                    + " item sits at its own id")
    private static Object vanillaBlockAt(int id) {
        if (id < 0 || id >= Block.blocksList.length || Block.blocksList[id] == null) {
            return null;
        }
        // Block items live at itemsList[blockID]; Block's constructor registers them there.
        return Item.itemsList[id];
    }

    private Object matchVanillaBlock(String path) {
        // The same name place_block resolves, through the same table, so that a mod looking up a
        // block's item gets the same block it would place.
        return vanillaBlockAt(VanillaNames.blockId(localName(path)));
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new EntityItem((World) levelObj, x, y, z, (ItemStack) itemStackObj);
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        // Every caller hands over an Item: the game keeps a block's own item at
        // Item.itemsList[blockID], so a block never reaches here as a Block.
        ItemStack stack = new ItemStack((Item) itemObj, (int) count);
        stack.setItemDamage((int) damage);
        return stack;
    }

    @Override
    public int maxItemStackCount() {
        // writeToNBT writes Count as one byte, and readFromNBT reads it back as a signed int.
        return Byte.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        // A dead item entity, whose saved item id the game does not have, carries no stack: its
        // damage is 0, not a throw. See GrugItemStacks.
        return GrugItemStacks.numberOrZero(
                ((EntityItem) itemEntityObj).item, stack -> ((ItemStack) stack).getItemDamage());
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return GrugItemStacks.numberOrZero(
                ((EntityItem) itemEntityObj).item, stack -> ((ItemStack) stack).stackSize);
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        return ((EntityItem) itemEntityObj).delayBeforeCanPickup;
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        ((EntityItem) itemEntityObj).delayBeforeCanPickup = ticks;
    }

    @Override
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        for (Entity mob : spawnedMobs) {
            // The mob sweep ran first and took every mob the box held. What is left stands
            // outside it, and goes here wherever it is, so no mob a test spawned with spawn_mob
            // outlives it (#2066).
            removeEntity(world, mob);
        }
        spawnedMobs.clear();
        // The game's own box query, so the filtering is its branches and not ours: the six
        // comparisons this used to make are twelve branch outcomes, and the suite's few items only
        // ever exercise one side of each, which the coverage gate then reports as missed.
        for (Object entity :
                world.getEntitiesWithinAABB(
                        EntityItem.class, AxisAlignedBB.getBoundingBox(x1, y1, z1, x2, y2, z2))) {
            // setDead() alone leaves the entity in the loaded list until the world's own update,
            // which runs after the runner's tick, so a test that queries in the same tick would
            // still see it. removeEntity does the rest of the removal here, the way
            // World.updateEntities does.
            removeEntity(world, (EntityItem) entity);
        }
    }

    /** The mobs {@link #spawnMob} added, which the next room build removes with the items. */
    protected final List<Entity> spawnedMobs = new ArrayList<>();

    /**
     * The game's creature type of a mod-facing category, in {@code GrugMobCap.CATEGORIES} order.
     */
    private static EnumCreatureType creatureType(String category) {
        return EnumCreatureType.values()[GrugMobCap.indexOf(category)];
    }

    /**
     * {@code World.countEntities} of the category's class, which is exactly what {@code
     * SpawnerAnimals.performSpawning} compares with the cap: every loaded entity that is an {@code
     * IMob} for hostile, an {@code EntityAnimal} for passive and an {@code EntityWaterMob} for
     * water.
     */
    @Override
    public int countMobs(Object levelObj, String category) {
        return ((World) levelObj).countEntities(creatureType(category).getCreatureClass());
    }

    /**
     * {@code getMaxNumberOfCreature() * eligibleChunksForSpawning.size() / 256}, the spawner's own
     * bound: its chunk set is every chunk within 8 of a player's chunk.
     */
    @Override
    public int getMobCap(Object levelObj, String category) {
        World world = (World) levelObj;
        // The client's dimension change leaves its previous copy of the player dead in this list:
        // Minecraft.changeWorld adds it twice and Minecraft.respawn removes it once, so a run that
        // travelled has one entry the server's own spawner never sees. A dead player is not a spawn
        // anchor, and counting it widens the overlay's cap by its own 17x17 chunks (#2158).
        int n = world.playerEntities.size();
        int[] xs = new int[n];
        int[] zs = new int[n];
        boolean[] dead = new boolean[n];
        for (int i = 0; i < n; i++) {
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(i);
            xs[i] = (int) Math.floor(player.posX / 16.0D);
            zs[i] = (int) Math.floor(player.posZ / 16.0D);
            dead[i] = player.isDead;
        }
        int chunks = GrugMobCap.eligibleChunks(xs, zs, dead);
        return GrugMobCap.cap(GrugMobCap.indexOf(category), chunks);
    }

    /** Every loaded entity of the kind, in a list that is safe to remove from. */
    protected List<Entity> entitiesOf(World world, String kind) {
        Class<?> type =
                "item".equals(kind) ? EntityItem.class : creatureType(kind).getCreatureClass();
        List<Entity> found = new ArrayList<>();
        for (Object entity : new ArrayList<Object>(world.loadedEntityList)) {
            if (type.isInstance(entity)) {
                found.add((Entity) entity);
            }
        }
        return found;
    }

    /**
     * Removes the entity as {@code World.updateEntities} does for a dead one: dead, out of its
     * chunk and out of the loaded list.
     *
     * <p>A dedicated server overrides this with the game's own full removal, {@code
     * World.removePlayer}, which also clears the entity-ID map and the tracker entry (#3056). The
     * client's {@code World} has no such method, so the base body is all the client can do.
     */
    void removeEntity(World world, Entity entity) {
        entity.setDead();
        removeFromChunkIfAdded(world, entity);
        world.loadedEntityList.remove(entity);
    }

    /**
     * The mobs in the box, with the player left out: a player is the one living entity that is not
     * a mob, and it stands in the very box the test builds its room around.
     */
    protected List<Entity> mobsInBox(
            World world, double x1, double y1, double z1, double x2, double y2, double z2) {
        List<Entity> mobs = new ArrayList<>();
        for (Object entity :
                world.getEntitiesWithinAABB(
                        EntityLiving.class, AxisAlignedBB.getBoundingBox(x1, y1, z1, x2, y2, z2))) {
            if (!(entity instanceof EntityPlayer)) {
                mobs.add((Entity) entity);
            }
        }
        return mobs;
    }

    @Override
    public void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        for (Entity mob : mobsInBox(world, x1, y1, z1, x2, y2, z2)) {
            removeEntity(world, mob);
            spawnedMobs.remove(mob);
        }
    }

    @GrugGenerated(
            "spawn_entity_in_world adds the entity to its chunk at once, so a test cannot make one"
                    + " that is in the loaded list but not yet in a chunk")
    private static void removeFromChunkIfAdded(World world, Entity entity) {
        if (entity.addedToChunk) {
            world.getChunkFromChunkCoords(entity.chunkCoordX, entity.chunkCoordZ)
                    .removeEntity(entity);
        }
    }

    @Override
    public void removeEntities(Object levelObj, String kind) {
        World world = (World) levelObj;
        for (Entity entity : entitiesOf(world, kind)) {
            removeEntity(world, entity);
            spawnedMobs.remove(entity);
        }
    }

    @Override
    public boolean spawnMob(Object levelObj, String id, double x, double y, double z) {
        return spawnMob(levelObj, id, x, y, z, true);
    }

    @Override
    public boolean spawnWorldMob(Object levelObj, String id, double x, double y, double z) {
        return spawnMob(levelObj, id, x, y, z, false);
    }

    /**
     * Creates the mob and adds it to the level, recording it for the room build's item sweep only
     * when {@code track} is set, which is what {@link #spawnWorldMob} leaves off (#2128).
     */
    private boolean spawnMob(
            Object levelObj, String id, double x, double y, double z, boolean track) {
        World world = (World) levelObj;
        Entity entity = EntityList.createEntityByName(id, world);
        if (!(entity instanceof EntityLiving)) {
            return false;
        }
        entity.setLocationAndAngles(x, y, z, 0.0F, 0.0F);
        world.spawnEntityInWorld(entity);
        if (track) {
            spawnedMobs.add(entity);
        }
        return true;
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityItem) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (dx * dx + dy * dy + dz * dz <= radiusSquared) {
                    return item;
                }
            }
        }
        return null;
    }

    @Override
    public Object createResourceLocation(String string) {
        return string;
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        return (String) resourceLocationObj;
    }

    // --- World & Entity Methods ---

    @Override
    public void setEntityDeltaMovement(Object entityObj, double dx, double dy, double dz) {
        Entity entity = (Entity) entityObj;
        entity.motionX = dx;
        entity.motionY = dy;
        entity.motionZ = dz;
    }

    @Override
    public Vec3 getEntityDeltaMovement(Object entityObj) {
        Entity entity = (Entity) entityObj;
        return new Vec3(entity.motionX, entity.motionY, entity.motionZ);
    }

    @Override
    public Vec3 getEntityPosition(Object entityObj) {
        Entity entity = (Entity) entityObj;
        return new Vec3(entity.posX, entity.posY, entity.posZ);
    }

    @Override
    public void spawnEntity(Object levelObj, Object entityObj) {
        ((World) levelObj).spawnEntityInWorld((Entity) entityObj);
    }

    @Override
    public Object getBlockEntity(Object levelObj, double x, double y, double z) {
        return ((World) levelObj)
                .getBlockTileEntity((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /**
     * Whether this client's own chunk map holds a block entity at the position (#2107). The map is
     * read directly because {@code World.getBlockTileEntity} calls the chunk's lazy lookup, which
     * makes and registers a block entity for a block that has none, so the lookup would answer
     * absent for the stale tile this read exists to see.
     */
    @GrugGenerated(
            "client tile: a client process with no level answers false, which no CI client run"
                    + " is, so that guard cannot be forced; the annotation excludes the whole"
                    + " method, so the absent-chunk answer beside it is excluded too")
    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        Object levelObj = clientLevel();
        if (levelObj == null) {
            return false;
        }
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        Chunk chunk = world.getChunkFromChunkCoords(posX >> 4, posZ >> 4);
        return chunk != null
                && chunk.chunkTileEntityMap.get(new ChunkPosition(posX & 15, posY, posZ & 15))
                        != null;
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        int blockId = world.getBlockId(posX, posY, posZ);
        if (blockId <= 0) return;

        // The game's own break indexes the table the same way, without a null check: a positive id
        // the world holds always names a block.
        Block block = Block.blocksList[blockId];
        int metadata = world.getBlockMetadata(posX, posY, posZ);

        // PlayerControllerSP's own order: the write removes the block, which runs its removal and
        // its on_break, and the harvest that drops what it yields comes after.
        world.setBlockWithNotify(posX, posY, posZ, 0);
        block.dropBlockAsItem(world, posX, posY, posZ, metadata, 0);
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        GrugBlocks.init();

        World world = (World) levelObj;
        String path = localPath(blockName);

        // air is the one name resolveBlock cannot answer, because this version has no air block to
        // resolve: air is the absence of one, block id 0. Placing it is how a test removes a block,
        // so it skips the lookup and is placed like any other block.
        int blockId = 0;
        if (!path.equals("air")) {
            Block targetBlock = resolveBlock(path);

            if (targetBlock == null) {
                // A name that resolves nowhere is a defect in the mod, not a block to skip: it
                // would leave the mod building against a block it never got, which is the cross
                // loader mismatch the canonical name table exists to remove. The host function
                // error is the report, so there is no second log line.
                Grug.hostFunctionErrorHappened(
                        Grug.statePtr, "place_block: Could not resolve block " + blockName);
                return;
            }
            blockId = targetBlock.blockID;
        }

        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        if (GrugLightBatch.isOpen()) {
            // The same write setBlockWithNotify makes, minus the relight: the batch relights at its
            // end. A write that changes nothing records nothing and is not relit, which is the
            // whole-room case the one-by-one build relit for no change. The neighbour notification
            // stays per block, so block states and dropped items come out the same. See
            // ModLoaderAdapter#beginBatch.
            writeBatched(world, posX, posY, posZ, blockId);
        } else {
            world.setBlockWithNotify(posX, posY, posZ, blockId);
        }

        // A placement that reports false because the block was already there is not a failure,
        // so the block's presence is the check rather than the return value. A y outside the
        // 256-block world height is refused, and a position in a chunk the client has not
        // received swallows the write too. A write the game accepts and does not leave in place
        // is reported the same way: the caller asked for a block that is not there afterwards.
        // See #151.
        if (world.getBlockId(posX, posY, posZ) != blockId) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "place_block: the game did not put "
                            + blockName
                            + " at "
                            + posX
                            + ", "
                            + posY
                            + ", "
                            + posZ
                            + ". A y outside this version's world height is refused, and a"
                            + " position in a chunk the client has not received is discarded.");
            return;
        }
        if (blockId == Block.chest.blockID) {
            refreshChestFacing(world, posX, posY, posZ);
        }
        // The client learns of the block from a packet it has not read yet, so the settle wait has
        // to ask the client's own copy rather than trust the frames that passed. See #804.
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    /**
     * Makes a chest's block entity read the facing its block now holds.
     *
     * <p>{@code Chunk.setBlockIDWithMetadata} runs {@code BlockChest.onBlockAdded}, which turns the
     * chest to face away from a solid neighbour, and only afterwards stores the metadata the call
     * was made with (0) into the new block entity's cache. {@code TileEntityChestRenderer} draws
     * from that cache, and its own {@code unifyAdjacentChests} cannot repair it, because the world
     * already holds the facing and a write that changes nothing does not reset the cache. A chest
     * placed here therefore drew facing 0 in the single-process run while a joined client, which is
     * sent the block with its facing, drew the real one: the south chest of {@code
     * wooden_pipe_corner} showed its latch on the dedicated leg and not in the flat golden (#1096).
     * A player's placement avoids this, because {@code onBlockPlacedBy} writes the facing after the
     * block entity exists. Resetting the cache makes the run draw what the block holds.
     */
    private static void refreshChestFacing(World world, int x, int y, int z) {
        world.getBlockTileEntity(x, y, z).updateContainingBlockInfo();
    }

    /**
     * Starts a batch of placements whose light the batch settles once, over the box the writes
     * changed. See {@link GrugLightBatch} and {@link #endBatch}.
     */
    @Override
    public void beginBatch(Object levelObj) {
        GrugLightBatch.begin();
    }

    /**
     * Settles the box the batch changed with the same sweep {@link #relightRoom} runs, instead of
     * relighting each changed position on its own.
     *
     * <p>A room built over untouched terrain changes tens of thousands of cells, and 1.2.5's
     * per-position relight floods the neighbourhood of every one of them, which is the minutes this
     * batch exists to remove (#1956). A sweep reaches the one field the blocks define, since each
     * cell is recomputed from neighbours the sweep has already settled, and every cell it writes
     * goes through the version's {@code setLightValue}, which marks that cell's section and the
     * sections beside it for a rebuild itself. The rebuild record {@link #relightRoom} keeps is
     * what the client needs for that field too.
     *
     * <p>The flag goes down before anything else runs, because the sweep relights through the write
     * path a still-open batch would defer. A batch that changed nothing settles nothing, which is
     * the whole-room case the one-at-a-time build relit for no change.
     */
    @Override
    public void endBatch(Object levelObj) {
        GrugLightBatch.end();
        if (!GrugLightBatch.touched()) {
            return;
        }
        relightRoom(
                levelObj,
                GrugLightBatch.minX(),
                GrugLightBatch.minY(),
                GrugLightBatch.minZ(),
                GrugLightBatch.maxX(),
                GrugLightBatch.maxY(),
                GrugLightBatch.maxZ());
    }

    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        World world = (World) levelObj;
        relitSections.record(minX, minY, minZ, maxX, maxY, maxZ);
        relightSweep(world, minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Recomputes both light fields of the box from the blocks that define them, which a second call
     * on the settled box changes in no cell.
     *
     * <p>The cell is recomputed from the blocks and the light its neighbours hold, rather than
     * through {@code World.updateAllLightTypes}: that call is this version's incremental engine,
     * and it floods the neighbourhood of the cell it is given one level at a time, so sweeping a
     * room built over untouched terrain through it recomputed the whole room over and over, which
     * is the minutes #1956 measured. See {@link GrugLightSweep}.
     */
    static void relightSweep(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugLightSweep.sweep(new WorldLight(world, true), minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * The same sweep, reading sky exposure from the column's blocks instead of the chunk's height
     * map.
     *
     * <p>A joined client's chunk can hold a height map that does not describe the room it now
     * holds: a block change at the top layer of the chunk's highest section can leave the map one
     * layer below the ceiling that was placed there, and then {@code canBlockSeeTheSky} reports the
     * sealed room as open and the sweep writes sky light into it. The client-only run's own server
     * computes the field from its own map, so the joined client has to match it from the blocks
     * themselves. Only the joined client uses this; the server's map is the authoritative one and
     * keeps the cheaper read. See #2453.
     */
    @GrugGenerated(
            "only a joined client reads sky exposure from the blocks, and the gate does not read"
                    + " the multiplayer client's coverage; its 1.2.5 dedicated leg runs this"
                    + " (#2453)")
    static void relightSweepFromBlocks(
            World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        WorldLight light = new WorldLight(world, false);
        GrugLightSweep.sweep(light, minX, minY, minZ, maxX, maxY, maxZ);
        int reach = GrugLightSweep.REACH;
        light.repairHeightMap(minX - reach, minZ - reach, maxX + reach, maxZ + reach);
    }

    /**
     * This version's blocks and light storage, as {@link GrugLightSweep} reads and writes them.
     *
     * <p>Both fields are this version's own: the sky starts at 15 where the column is open to it, a
     * block emits what its light table says, and a cell takes one level from its neighbours for
     * every level of its opacity (at least one, and above the highest level it blocks the light
     * whole). The engine applies the same rule to a cell, so the field the sweep ends at is the one
     * the engine converges to, only without its queue.
     *
     * <p>A cell outside the world has no blocks, and this version's reads answer for it: the sky is
     * 15 above the top and 0 below it, and the block field is 0. The sweep writes only the cells
     * inside the box it is given, grown by the fifteen blocks a change can move light through,
     * clipped to the world's own height.
     */
    static final class WorldLight implements GrugLightSweep.Field {
        /**
         * One past the last layer this version's world can hold a block in. Above it the column is
         * open, which is where the sweep's sky field starts at 15. {@link #topY()} is the block
         * layer just below it, and that is what the column's sky start is scanned from.
         */
        private static final int WORLD_TOP = 256;

        private final World world;

        /**
         * Whether the chunk's height map may be read, which the server's is and a joined client's
         * may not be. See {@link #relightSweepFromBlocks}.
         */
        private final boolean trustHeightMap;

        /**
         * The y each column's sky starts at when the blocks are read, computed once per sweep. The
         * sweep asks every cell of a column and the blocks it reads do not change while it runs.
         */
        private final Map<Long, Integer> columnSkyStart = new HashMap<Long, Integer>();

        WorldLight(World world, boolean trustHeightMap) {
            this.world = world;
            this.trustHeightMap = trustHeightMap;
        }

        @Override
        public int opacity(int x, int y, int z) {
            // The chunk answers with this table and nothing else, and the server jar has no
            // {@code World.getBlockLightOpacity} to ask: that method is the client's alone, so a
            // dedicated server threw NoSuchMethodError the first time a room's light was swept
            // there (#1956). The table is the same one both jars' light engines read.
            return Block.lightOpacity[this.world.getBlockId(x, y, z)];
        }

        @Override
        public int emission(int x, int y, int z) {
            // The same table, for the same reason as the opacity above: {@code
            // Block.getLightValue(IBlockAccess, int, int, int)} is the client jar's, and its
            // default
            // is this table read at the block's id (#1956).
            return Block.lightValue[this.world.getBlockId(x, y, z)];
        }

        @Override
        @GrugGenerated(
                "the block-derived arm is a joined client's alone, and the gate does not read the"
                        + " multiplayer client's coverage (#2453)")
        public boolean seesSky(int x, int y, int z) {
            if (this.trustHeightMap) {
                return this.world.canBlockSeeTheSky(x, y, z);
            }
            // A cell sees the sky when no block at or above it is opaque, which is the field a
            // height map holds. Reading the column is what keeps a joined client's sweep equal to
            // the server's when its map is stale. See relightSweepFromBlocks.
            return y >= this.columnSkyStart(x, z);
        }

        /**
         * The y a column's sky starts at, which is one above its topmost opaque block, and the same
         * answer {@code generateSkylightMap} writes into the height map.
         *
         * <p>The rule lives in {@link GrugColumnSky}, which both this sweep's sky field and the
         * height map repair read, so a column's top and the y its sky starts at are one answer: the
         * sweep used to start an all-air column at the world top, which the game's map reads as
         * open at every height, and its own scan read one layer below the top while the repair read
         * two, so a block in the top layer left the two disagreeing (#3054).
         */
        @GrugGenerated(
                "only a joined client's block-derived sky reads a column, and the gate does not"
                        + " read the multiplayer client's coverage (#2453)")
        private int columnSkyStart(int x, int z) {
            Long key = Long.valueOf(((long) x << 32) | (z & 0xffffffffL));
            Integer cached = this.columnSkyStart.get(key);
            if (cached != null) {
                return cached.intValue();
            }
            int start = GrugColumnSky.start(topY(), new Column(this.world, x, z));
            this.columnSkyStart.put(key, Integer.valueOf(start));
            return start;
        }

        /**
         * One column's blocks, as {@link GrugColumnSky} reads them, so the shared rule walks a
         * column a layer at a time and stops at its highest block.
         *
         * <p>A class of its own rather than a lambda in {@code columnSkyStart} because only a
         * joined client's sweep reads a column, so this arm is excluded from the coverage gate by a
         * class-level marker, which a lambda's synthetic method cannot carry (#2453).
         */
        @GrugGenerated(
                "only a joined client's block-derived sky reads a column, and the gate does not"
                        + " read the multiplayer client's coverage (#2453)")
        private static final class Column implements GrugColumnSky.Blocks {
            private final World world;

            private final int x;

            private final int z;

            Column(World world, int x, int z) {
                this.world = world;
                this.x = x;
                this.z = z;
            }

            @Override
            public int opacity(int y) {
                return Block.lightOpacity[this.world.getBlockId(this.x, y, this.z)];
            }
        }

        /**
         * Writes each column's sky start into the chunk's height map, which is the cache this
         * version's own light engine recomputes the sky from.
         *
         * <p>A joined client's map can be one layer below the ceiling it holds (#2453), and the
         * engine's light check near the player, which this version runs on a random cell every
         * tick, would then put the sky back into the room a sweep just darkened: the sweep's write
         * was undone before the frame that draws it. The sweep reads each column's start from the
         * blocks, and the repair stores that same answer, computed once by {@code columnSkyStart},
         * so the field the engine reaches equals the one the sweep left instead of undoing it. Only
         * the joined client repairs the map; the server's own map is the authoritative one.
         */
        @GrugGenerated(
                "only a joined client repairs the height map, and the gate does not read the"
                        + " multiplayer client's coverage (#2453)")
        private void repairHeightMap(int minX, int minZ, int maxX, int maxZ) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    if (!this.world.checkChunksExist(x, 0, z, x, 0, z)) {
                        continue;
                    }
                    Chunk chunk = this.world.getChunkFromChunkCoords(x >> 4, z >> 4);
                    chunk.heightMap[(z & 15) << 4 | (x & 15)] = this.columnSkyStart(x, z);
                }
            }
        }

        @Override
        public int sky(int x, int y, int z) {
            return this.world.getSavedLightValue(EnumSkyBlock.Sky, x, y, z);
        }

        @Override
        public int block(int x, int y, int z) {
            return this.world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
        }

        @Override
        @GrugGenerated(
                "1.2.5's chunk write settles this version's sky column as it stores a block"
                        + " (Chunk.setBlockIDWithMetadata calls relightBlock), so a box a batch"
                        + " swept already holds the sky the sweep computes and this store never"
                        + " runs. A test cannot sweep a box of its own: a batch's box is the"
                        + " runner's room, whose closed cells the write path already set to 0 and"
                        + " whose open air is already 15. The sweep's Field needs the method, and"
                        + " room_sky_light pins the field it leaves (#1956).")
        public void setSky(int x, int y, int z, int value) {
            this.world.setLightValue(EnumSkyBlock.Sky, x, y, z, value);
        }

        @Override
        public void setBlock(int x, int y, int z, int value) {
            this.world.setLightValue(EnumSkyBlock.Block, x, y, z, value);
        }

        @Override
        public int topY() {
            return WORLD_TOP - 1;
        }
    }

    /**
     * One block write of an open batch: the chunk's own set, without the relight the batch does at
     * its end, and the neighbour notification the one-by-one build would have made.
     *
     * <p>A position outside the world is refused, which is why the bounds are checked here rather
     * than trusted: the write reaches the chunk directly, and a coordinate outside the world would
     * name a chunk that does not exist.
     */
    @GrugGenerated("out of the world: the room a batch builds is around the player")
    private void writeBatched(World world, int x, int y, int z, int blockId) {
        if (x >= -30000000 && z >= -30000000 && x < 30000000 && z < 30000000 && y >= 0 && y < 256) {
            writeBatchBlock(world, x, y, z, blockId);
        }
    }

    /** The write of one block of a batch, at a position the bounds check has accepted. */
    private void writeBatchBlock(World world, int x, int y, int z, int blockId) {
        boolean changed =
                world.getChunkFromChunkCoords(x >> 4, z >> 4)
                        .setBlockID(x & 15, y, z & 15, blockId);
        GrugLightBatch.wrote(changed, x, y, z);
        if (changed) {
            world.notifyBlockChange(x, y, z, blockId);
        }
    }

    /**
     * The name without its namespace, which is the form this loader's own resolution takes: 1.2.5
     * predates registry names, and a mod may write a name with or without the namespace.
     */
    private static String localPath(String name) {
        return name.contains(":") ? name.split(":", 2)[1] : name;
    }

    /**
     * The name this loader spells a canonical block name with.
     *
     * <p>Most blocks are spelled the same on every loader, so the table usually answers nothing and
     * the name a mod wrote is what this loader wants. Where Minecraft renamed the block, the table
     * says what 1.2.5 called it, as the word-ordered key {@link VanillaNames} resolves by.
     */
    private static String localName(String canonicalName) {
        return CANONICAL_BLOCKS.localName(canonicalName);
    }

    /**
     * The canonical name for a name this loader's own naming produced, so a mod comparing a {@code
     * get_block} answer to a literal gets the same string on every loader. A block the table does
     * not cover keeps this loader's own spelling, which is right for a mod block or a vanilla block
     * newer than the audit.
     */
    private static String canonicalName(String localName) {
        return CANONICAL_BLOCKS.canonicalName(localName);
    }

    /**
     * The block a name resolves to, or null if nothing answers it.
     *
     * <p>Three registries in the order a reference run needs them, with the scans behind the marker
     * and the per-entry name matches measured. The reference scan itself only runs in a reference
     * run, so it stays behind the marker whole.
     */
    private Block resolveBlock(String path) {
        // 1. A declared grug block.
        Block declared = declaredBlock(path);
        if (declared != null) {
            return declared;
        }

        // 2. A vanilla block from the generated name table, under the name this loader spells the
        // canonical name with. A grug block keeps its own name, so the table only ever sees a
        // vanilla one: step 1 has already looked for it under the name the script wrote.
        Block vanilla = vanillaBlock(path);
        if (vanilla != null) {
            return vanilla;
        }

        // 3. A reference run places the real mod's block, by the name the block set for itself.
        return referenceBlock(path);
    }

    private static Block declaredBlock(String path) {
        Long fileId = declaredBlockFileId(path);
        if (fileId == null) {
            return null;
        }
        return blockWithFileId(fileId);
    }

    private static Block vanillaBlock(String path) {
        return vanillaBlockInTable(VanillaNames.blockId(localName(path)));
    }

    @GrugGenerated("vanilla block lookup: the table only names ids the block table holds")
    private static Block vanillaBlockInTable(int id) {
        if (id >= 0 && id < Block.blocksList.length) {
            return Block.blocksList[id];
        }
        return null;
    }

    /**
     * A reference run's blocks, by the name the block set for itself: 1.2.5 predates block registry
     * names. BuildCraft calls {@code setBlockName("autoWorkbenchBlock")}, and Block stores that as
     * "tile.autoWorkbenchBlock". A block may have no name of its own but an item that names it,
     * which is how BuildCraft's BlockEngine is reachable: ItemEngine names metadata 0
     * tile.engineWood.
     */
    @GrugGenerated(
            "reference-only fallback: only a reference mod names a block, so no grug test reaches"
                    + " this scan")
    private static Block referenceBlock(String path) {
        String blockName = "tile." + path;
        for (Block block : Block.blocksList) {
            if (block == null) {
                continue;
            }
            Item item = Item.itemsList[block.blockID];
            String itemName = item == null ? null : item.getItemNameIS(new ItemStack(block));
            if (blockName.equals(block.getBlockName()) || blockName.equals(itemName)) {
                return block;
            }
        }
        return null;
    }

    @Override
    public long getWorldTime(Object levelObj) {
        return ((World) levelObj).getWorldTime();
    }

    /**
     * The save's name, which a dedicated server and a singleplayer world both store. A client
     * joined to another server has no way to learn it, so its own world is named {@code MpServer}
     * and this call answers that: see {@link ModLoaderAdapter#levelName}.
     *
     * <p>The name is read from the world info's NBT because the server's {@code WorldInfo} has no
     * name getter: only the client jar's class has one, so calling it would abort at run time on
     * the dedicated server, and a call the server jar lacks would do the same on the client. The
     * NBT entry is the one both jars write to {@code level.dat}. A world info that holds no name
     * yet, such as a server world before its first save, answers the game's own default save name
     * rather than throwing.
     */
    @Override
    public String levelName(Object levelObj) {
        return GrugLevelKey.name(
                "", ((World) levelObj).getWorldInfo().getNBTTagCompound().getString("LevelName"));
    }

    /** The dimension as a path segment, from the provider's own type number (#1757). */
    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).worldProvider.worldType);
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        World world = (World) levelObj;
        world.setWorldTime(time);
        // The sky light that is drawn is the stored light less skylightSubtracted, which the world
        // refreshes at the end of its next tick: a capture meshed before that tick would carry the
        // old hour's value.
        world.skylightSubtracted = world.calculateSkylightSubtracted(1.0F);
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
    public void explode(Object levelObj, double x, double y, double z, double power) {
        ((World) levelObj).createExplosion(null, x, y, z, (float) power);
    }

    @Override
    public Vec3 playerPosition(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.boundingBox.minY, player.posZ);
    }

    @Override
    public double playerYaw(Object playerObj) {
        return ((EntityPlayer) playerObj).rotationYaw;
    }

    @Override
    public double playerPitch(Object playerObj) {
        return ((EntityPlayer) playerObj).rotationPitch;
    }

    @Override
    public void setPlayerRotationForTest(double yaw, double pitch) {
        EntityPlayer player = (EntityPlayer) testPlayer();
        player.rotationYaw = (float) yaw;
        player.rotationPitch = (float) pitch;
        player.prevRotationYaw = (float) yaw;
        player.prevRotationPitch = (float) pitch;
    }

    @Override
    public boolean placedSupportedForTest() {
        return true;
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        return (stack != null) ? stack.getItem() : null;
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        net.minecraft.src.InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        inventory.setInventorySlotContents(
                inventory.currentItem, itemObj == null ? null : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        // The hand holds the stack, because replace_held_item reads its count before shrinking it.
        ((EntityPlayer) playerObj).inventory.getCurrentItem().stackSize = count;
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        net.minecraft.src.InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            inventory.setInventorySlotContents(slot, null);
        }
        inventory.currentItem = 0;
    }

    @Override
    public void healOf(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        // heal adds its argument and clamps at the maximum, so asking for the maximum fills it.
        player.heal(player.getMaxHealth());
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        net.minecraft.src.InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        int count = 0;
        // The slot walk, not mainInventory, because the worn armor is in the four slots after it.
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == itemObj) count += stack.stackSize;
        }
        return count;
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        return stack == null ? 0.0 : stack.stackSize;
    }

    /** The items this loader lists, in item id order, built once because the list never changes. */
    private List<Item> itemsByIdCache = null;

    private List<Item> itemsById() {
        if (itemsByIdCache == null) {
            List<Item> items = new ArrayList<>();
            for (int id = 0; id < Item.itemsList.length; id++) {
                Item item = Item.itemsList[id];
                if (item != null) {
                    items.add(item);
                }
            }
            itemsByIdCache = items;
        }
        return itemsByIdCache;
    }

    @Override
    public int itemCount() {
        return itemsById().size();
    }

    @Override
    @GrugGenerated(
            "the out-of-range guard: the host function checks the range first, so a run"
                    + " never reaches this arm")
    public Object itemByIndex(int index) {
        List<Item> items = itemsById();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    /**
     * The item's own name, which is this version's name for it: 1.2.5 predates registry keys, and
     * an item calls itself {@code item.wrenchItem} or, as a block's item, {@code tile.engineWood}.
     * Both sides of a give compute it with this method, so the names match even though the two item
     * lists can index the same item differently.
     */
    @Override
    @GrugGenerated(
            "the joined-client give (#1099): only the multiplayer job launches a client joined to a"
                    + " server, and the server that applies its give, so a run the coverage"
                    + " gate counts never names an item and gives it to its own player")
    public String itemName(Object itemObj) {
        return ((Item) itemObj).getItemName();
    }

    @Override
    @GrugGenerated("asks the game which item is a grug mod's: a unit test has no game")
    public String itemModId(Object itemObj) {
        Item item = (Item) itemObj;
        if (item instanceof GrugItem) {
            return "grug";
        }
        int id = item.shiftedIndex;
        if (id < Block.blocksList.length && Block.blocksList[id] instanceof GrugBlock) {
            return "grug";
        }
        return null;
    }

    @Override
    @GrugGenerated("asks the game for an item's own name: a unit test has no game")
    public String itemDisplayName(Object itemObj) {
        return ((Item) itemObj).getItemDisplayName(new ItemStack((Item) itemObj));
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return ((Item) itemObj).getItemStackLimit();
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        // The furnace's own table is the reference engine's plus a blaze rod and the fuels a mod
        // added, and the furnace reads the damage the item carries.
        return TileEntityFurnace.getItemBurnTime(new ItemStack((Item) itemObj, 1, damage));
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        return ((Item) itemObj).getContainerItem();
    }

    /**
     * What this loader's singleplayer answers, which is the whole answer here: Beta has no
     * integrated server and no operator list, so the one player is the owner of their world and
     * counts as an operator until a script removes that (#1331). The dedicated server's adapter
     * overrides all three with the server's own list.
     */
    protected final GrugOperatorStatus operatorStatus = new GrugOperatorStatus();

    @Override
    public boolean isOperator(Object playerObj) {
        return operatorStatus.isOperator(true, false);
    }

    @Override
    public void makeOperator(Object playerObj) {
        operatorStatus.granted();
    }

    @Override
    public void removeOperator(Object playerObj) {
        operatorStatus.revoked();
    }

    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        giveItemToPlayer((EntityPlayer) playerObj, (Item) itemObj, count);
    }

    /**
     * Adds the stack to the player's inventory, dropping whatever does not fit at their feet. 1.2.5
     * has no give command and its singleplayer client is the server, so the inventory write is the
     * give.
     */
    @GrugGenerated("the null-player arm: a run gives to the player it just cleared")
    private void giveItemToPlayer(EntityPlayer player, Item item, int count) {
        if (player == null) return;
        ItemStack stack = new ItemStack(item, count);
        // 1.2.5 returns true as soon as any part of the stack fits, and leaves the rest in
        // stack.stackSize. The return value does not say whether all of it fit, so the remainder is
        // dropped whatever the add answered, as the reference does.
        player.inventory.addItemStackToInventory(stack);
        if (stack.stackSize > 0) {
            player.dropPlayerItem(stack);
        }
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.isBlockIndirectlyGettingPowered(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    @Override
    public String getBlock(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return blockName(
                world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
    }

    @Override
    public BlockDrop getBlockDrop(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        // A block read loads the chunk it names, and this call must not change the world to answer.
        // A position outside the world's height names no block without touching a chunk, so it
        // keeps the empty answer every loader gives it, and only a position inside the world whose
        // chunk is absent is refused. The question is the interface's own chunkExists through
        // Grug125ChunkReceived, which names no client class: this runs on the dedicated server,
        // whose jar has no ChunkProviderClient, so the client's emptiness arm lives in
        // Grug125ClientChunkReceived instead (#2031).
        if (!isOutOfHeightLimit(world, posY)
                && !Grug125ChunkReceived.received(world.getChunkProvider(), posX >> 4, posZ >> 4)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(posX >> 4, posZ >> 4));
            return null;
        }
        Block block = GrugLinkArms.tableEntry(Block.blocksList, world.getBlockId(posX, posY, posZ));
        if (block == null) {
            return null;
        }
        int metadata = world.getBlockMetadata(posX, posY, posZ);

        // BuildCraftBlockUtil.getItemStackFromBlock's three calls, in its order: the item id first
        // and the quantity second, each drawing the world's random where the block's own drop does,
        // and the damage last. getBlockDropped draws the quantity first and one item id per unit,
        // which is not the reference's order or its one stack, so it is not used.
        //
        // The reference's quantity call is Forge's quantityDropped(meta, fortune, random), which
        // ignores the metadata and answers quantityDroppedWithBonus(fortune, random). That overload
        // is added to the development classes by a Forge source patch and has no obfuscated name,
        // so the dedicated runtime this loader builds from the vanilla server jar does not carry it
        // and the literal call answered a NoSuchMethodError there. The vanilla method is the same
        // call for every block whose drop path is vanilla's or a grug block's, and no block a grug
        // run loads overrides the Forge overload alone.
        int itemId = block.idDropped(metadata, world.rand, 0);
        int count = block.quantityDroppedWithBonus(0, world.rand);
        int damage = GrugBlockDropAccess.damageDropped(block, metadata);
        return dropOrNothing(itemId, count, damage);
    }

    /**
     * The reference's guards: an id of 0 or a count of 0 leaves nothing. Both are reachable, so
     * neither is excluded; the item lookup they guard is {@link #newDrop}.
     */
    private static BlockDrop dropOrNothing(int itemId, int count, int damage) {
        if (itemId <= 0 || count <= 0) {
            return null;
        }
        return newDrop(itemId, count, damage);
    }

    /**
     * The item-table lookup: a drop path always names an id the item table holds, so its null arm
     * cannot be forced, and that is all this method is.
     */
    @GrugGenerated(
            "the item-table lookup: a drop path always names an id the item table holds, so the"
                    + " null arm cannot be forced")
    private static BlockDrop newDrop(int itemId, int count, int damage) {
        Object item = vanillaItemAt(itemId);
        return item == null ? null : new BlockDrop(item, count, damage);
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        // This version's still and flowing liquid blocks share their material, so the material is
        // what names the liquid and the block id cannot tell a flowing water from a still one
        // without naming an id (#1626).
        //
        // The material comes from the table entry, not from World.getBlockMaterial, which
        // dereferences the entry with no null check. A world whose mod set dropped a block gives an
        // id with no entry, and the quarry now asks for a liquid in every cell of its box, so the
        // game would throw out of the host call instead of answering that the cell holds no liquid
        // (#1943).
        int id = world.getBlockId(posX, posY, posZ);
        // The bounds and the null guard live in GrugLinkArms.tableEntry, whose unit test
        // covers every index the table can be asked for, so the coverage gate sees them.
        Block block = GrugLinkArms.tableEntry(Block.blocksList, id);
        if (block == null) {
            return null;
        }
        if (block instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) block).blockFileId);
        }
        Material material = block.blockMaterial;
        if (material == Material.water) {
            return "minecraft:water";
        }
        if (material == Material.lava) {
            return "minecraft:lava";
        }
        return null;
    }

    /**
     * Answers with {@code TilePump.isPumpableLiquid}'s rule (#2035): the block is a liquid by
     * {@link #getLiquid}'s definition, and its metadata is 0.
     *
     * <p>This version keeps a source block's metadata at 0 and gives a liquid that only flows its
     * decay, 1 to 8, so a spread or falling liquid answers false. The metadata is also 0 for the
     * tick between a neighbour change turning a still block into this version's flowing one and
     * that block flowing or settling, and the reference answers that tick the same way, because its
     * rule is the metadata and not the block id. A block of any id whose material is water's or
     * lava's and whose metadata is 0 is a source, which is the same liquid definition {@link
     * #getLiquid} uses rather than a second one.
     */
    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        Block block = GrugLinkArms.tableEntry(Block.blocksList, world.getBlockId(posX, posY, posZ));
        if (block == null) {
            return false;
        }
        if (block instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) block).blockFileId) != null;
        }
        Material material = block.blockMaterial;
        if (material != Material.water && material != Material.lava) {
            return false;
        }
        return world.getBlockMetadata(posX, posY, posZ) == 0;
    }

    /**
     * The name a block id is answered with: air, a grug block's declared name, or the name table's
     * spelling mapped to the canonical one.
     *
     * <p>An id outside the tables, a grug block whose file has no declaration and an id the table
     * does not name are broken state rather than an answer a run reaches, so they carry the
     * annotation instead of a test.
     */
    static String blockName(int id) {
        if (id == 0) {
            return "minecraft:air";
        }
        String declared = declaredBlockName(id);
        if (declared != null) {
            return declared;
        }
        // Mapped through the canonical table so a mod sees the same name it would on any other
        // loader, rather than 1.2.5's MCP field name, which resolves nowhere else.
        return namedBlock(VanillaNames.blockName(id));
    }

    @GrugGenerated(
            "block names: an id outside the tables and a grug block with no data cannot be forced"
                    + " from a headless test")
    private static String declaredBlockName(int id) {
        if (id > 0 && id < Block.blocksList.length) {
            Block block = Block.blocksList[id];
            if (block instanceof GrugBlock) {
                GrugBlockData data =
                        GrugDeclarations.blockDataByFileId.get(((GrugBlock) block).blockFileId);
                if (data != null) {
                    return data.id;
                }
            }
        }
        return null;
    }

    @GrugGenerated(
            "block names: an id the table does not name cannot be forced from a headless test")
    private static String namedBlock(String name) {
        return name == null ? "minecraft:unknown" : canonicalName(name);
    }

    /**
     * The ids the room check resolved, so the two names a room is built from are resolved once for
     * the whole room rather than once per cell. The check runs on every tick of a test that waits
     * for the room it built to settle, so a per-cell resolution was seconds per tick (#1956).
     */
    private final GrugBlockIdCache roomBlockIds = new GrugBlockIdCache();

    @Override
    public boolean isBlock(Object levelObj, double x, double y, double z, String blockName) {
        World world = (World) levelObj;
        return world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                == roomBlockIds.idOf(blockName, this::blockIdOf);
    }

    /**
     * The id {@link #placeBlock} would put down for the name, or -1 for one that resolves nowhere.
     *
     * <p>The room check this answers only asks with the names it builds the room from, which always
     * resolve, so the -1 arm has no test that can reach it.
     */
    @GrugGenerated("an unknown name: the room check only asks with stone and torch, which resolve")
    private int blockIdOf(String blockName) {
        Block block = resolveBlock(localPath(blockName));
        return block == null ? -1 : block.blockID;
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) == 0;
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        return y < 0 || y >= ((World) levelObj).getHeight();
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj)
                .getSavedLightValue(
                        EnumSkyBlock.Block,
                        (int) Math.floor(x),
                        (int) Math.floor(y),
                        (int) Math.floor(z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj)
                .getSavedLightValue(
                        EnumSkyBlock.Sky,
                        (int) Math.floor(x),
                        (int) Math.floor(y),
                        (int) Math.floor(z));
    }

    /**
     * The game's own spawner test for the monster category, {@code
     * SpawnerAnimals.canCreatureTypeSpawnAtLocation}: the block below accepts a creature ({@code
     * Block.canCreatureSpawn}) and is not bedrock, and the space is not a normal cube and not a
     * liquid, and the space above is not a normal cube. It is public here, so it is called rather
     * than repeated.
     */
    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        return SpawnerAnimals.canCreatureTypeSpawnAtLocation(
                EnumCreatureType.monster,
                (World) levelObj,
                (int) Math.floor(x),
                (int) Math.floor(y),
                (int) Math.floor(z));
    }

    @Override
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        int count = 0;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityItem) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (dx * dx + dy * dy + dz * dz <= radiusSquared) {
                    count++;
                }
            }
        }
        return count;
    }

    /**
     * {@link #countItemEntities} narrowed to the item entities that carry {@code itemObj}, whatever
     * their damage, so a test that knows which item a block was moving can tell that item's drop
     * from any other item entity in reach (#1692).
     */
    @Override
    public double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        int count = 0;
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityItem) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (item.item.getItem() == itemObj
                        && dx * dx + dy * dy + dz * dz <= radiusSquared) {
                    count++;
                }
            }
        }
        return count;
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        int changedId = world.getBlockId(bx, by, bz);

        // The world's own notification, which a server delivers and a client only turns into a
        // rerender of the block. The game skips the neighbour hooks on a client, but the grug block
        // entity runs there too, so a remote client delivers them itself.
        world.notifyBlockChange(bx, by, bz, changedId);
        notifyNeighborsOnClient(world, bx, by, bz, changedId);
    }

    /**
     * Delivers the neighbour hook to the six neighbours on a client whose world is remote, where
     * {@link World#notifyBlockChange} skips it.
     *
     * <p>The run's world is the client's own, never remote, so no test can reach this. It stays for
     * a client connected to a server, where the tile entities of the mod's blocks run too.
     */
    @GrugGenerated("a remote world: the run's singleplayer world is never remote")
    private static void notifyNeighborsOnClient(
            World world, int bx, int by, int bz, int changedId) {
        if (!world.isRemote) {
            return;
        }

        int[][] offsets = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        for (int[] offset : offsets) {
            int nx = bx + offset[0];
            int ny = by + offset[1];
            int nz = bz + offset[2];
            int id = world.getBlockId(nx, ny, nz);
            if (id > 0 && id < Block.blocksList.length && Block.blocksList[id] != null) {
                Block.blocksList[id].onNeighborBlockChange(world, nx, ny, nz, changedId);
            }
        }
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((TileEntity) blockEntityObj).worldObj;
    }

    /**
     * The sections the last room relight swept, in blocks, for the read that asks whether this
     * server can verify a section against its joined client (#1240).
     *
     * <p>1.2.5's incremental light engine leaves the client's copy of those sections at a field
     * that depends on the changes it saw, while the server's {@link #relightRoom} sweeps its own
     * copy until it reaches the one stable field the blocks define, so the two copies are not
     * expected to agree there. {@link GrugRelitSections} holds the box and the section comparison,
     * because a unit test can cover every arm of it and a client-only run cannot.
     */
    final GrugRelitSections relitSections = new GrugRelitSections();

    /**
     * This client's own copy of the light of the section the position falls in, read one block at a
     * time (#1240). The dedicated server asks its joined client for this, because its own world is
     * the copy it simulates rather than the one the client's frame pass bakes the room from.
     *
     * <p>Excluded from coverage because only the dispatch-only multiplayer job reads a joined
     * client's section: a client-only run of this loader shares one world, so its light answer is
     * the true default and never asks this.
     */
    @GrugGenerated(
            "client light: only the dispatch-only multiplayer job reads a joined client's section")
    @Override
    public long clientLightFingerprint(double x, double y, double z) {
        Object level = clientLevel();
        if (level == null) {
            return -1;
        }
        return GrugLightSync.lightFingerprint(
                ((int) Math.floor(x)) >> 4,
                ((int) Math.floor(y)) >> 4,
                ((int) Math.floor(z)) >> 4,
                new ClientBlockLight((World) level));
    }

    /**
     * The section reader {@link #clientLightFingerprint} passes to the fold, as a class rather than
     * a lambda so the exclusion above covers its body too: JaCoCo drops an annotated method and an
     * annotated class, not the synthetic method a lambda inside one compiles to.
     */
    @GrugGenerated(
            "client light: only the dispatch-only multiplayer job reads a joined client's section")
    private static final class ClientBlockLight implements GrugLightSync.BlockLight {
        private final World world;

        ClientBlockLight(World world) {
            this.world = world;
        }

        @Override
        public int levelAt(int x, int y, int z) {
            return world.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
        }
    }

    @Override
    @GrugGenerated("no player: the run has no tests to build a room for until someone has joined")
    public void buildTestBox(int radius) {
        EntityPlayer player = (EntityPlayer) testPlayer();
        if (player == null) return;
        buildBoxAt(player, radius);
    }

    private void buildBoxAt(EntityPlayer player, int radius) {
        // posY is the eye reference on a client and the feet on a dedicated server, so the feet
        // come from the collision box, as they do for isWorldReady. Built around the eye on a
        // server, the room sits 1.62 blocks too low and its ceiling lands directly above the
        // origin, so a declined click has no air to place the held block into (#1090).
        GrugTestBox.build(
                this, getLevel(), player.posX, player.boundingBox.minY, player.posZ, radius, false);
    }

    @Override
    @GrugGenerated("no player: the run has no tests to sweep after until someone has joined")
    public void sweepTestItems() {
        EntityPlayer player = (EntityPlayer) testPlayer();
        if (player == null) return;
        sweepItemsAt(player);
    }

    private void sweepItemsAt(EntityPlayer player) {
        GrugTestBox.sweepItems(this, getLevel(), player.posX, player.boundingBox.minY, player.posZ);
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        // TileEntity.writeToNBT looks the class up in the mapping ModLoader fills on registration.
        GrugBlocks.init();

        TileEntity be = (TileEntity) blockEntityObj;
        NBTTagCompound nbt = new NBTTagCompound();
        be.writeToNBT(nbt);
        be.readFromNBT(nbt);
    }

    /** The name the test block registers under. No mod ships it. */
    private static final String HIGH_BLOCK_ID = "grug:zz_high_block_round_trip";

    /** How long the round trip waits for its chunk save to reach the region file. */
    private static final long SAVE_TIMEOUT_NANOS = 5_000_000_000L;

    /** How long one wait for the chunk save turns the game thread loose. */
    private static final long SAVE_POLL_MILLIS = 5L;

    /**
     * The block the test takes the high id under, with none of grug's wiring.
     *
     * <p>It is not a {@link GrugBlock} on purpose: replacing any block in 1.2.5 calls the replaced
     * block's {@code onBlockRemoval}, and a grug block's does that with the block's file id, so a
     * test block would hand grug-rs an id no compiled file owns and abort the whole game (#123) the
     * moment the test puts the cell back. What the test proves is a property of the id tables and
     * of the save format, not of the wiring, so the block is the plain kind every other mod
     * registers, through {@code ModLoader.registerBlock}.
     */
    private static final class HighBlockRoundTripBlock extends Block {
        private HighBlockRoundTripBlock(int id) {
            super(id, 0, Material.rock);
        }
    }

    @GrugGenerated(
            "test-only round trip: its failure arms need a game that refuses the write, an"
                    + " unwritable save, an exhausted id pool or a corrupted read-back, none of"
                    + " which a run can force; the grug test asserts the id it answers")
    long highBlockRoundTrip(World world) {
        if (world == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: There is no level to test in yet.");
            return -1L;
        }

        Vec3 origin = getTestOrigin();
        if (origin == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: There is no test player to measure the"
                            + " origin from yet.");
            return -1L;
        }
        BlockPos block = originBlock(origin);
        int ox = block.x();
        int oy = block.y();
        int oz = block.z();

        // Every low id the pack's other mods left free is taken now, the overrun #509 hit.
        List<Integer> standIns = takeStandIns();

        // The pool registration takes ids from, with the low range used up: only a search that
        // continues above 255 has a free id to hand out.
        GrugIdPool pool = GrugBlocks.blockIdPool();
        if (pool.remaining() < 1) {
            releaseStandIns(standIns);
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: every id from "
                            + GrugBlocks.START_BLOCK_ID
                            + " to "
                            + GrugBlocks.LAST_BLOCK_ID
                            + " is used and the block-id search found no free id above it, so a"
                            + " grug block that overruns the low range gets no id at all.");
            return -1L;
        }
        int highId = pool.take();

        registerRoundTripBlock(highId);
        int before = placeRoundTripBlock(world, ox, oy, oz, highId);
        if (world.getBlockId(ox, oy, oz) != highId) {
            releaseStandIns(standIns);
            restoreRoundTripBlock(world, ox, oy, oz, before);
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: the game did not put the test block at "
                            + ox
                            + ", "
                            + oy
                            + ", "
                            + oz
                            + ".");
            return -1L;
        }

        Chunk loaded;
        try {
            loaded = saveAndLoad(world, ox, oz);
        } catch (IOException e) {
            releaseStandIns(standIns);
            restoreRoundTripBlock(world, ox, oy, oz, before);
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "TestTickContext.high_block_round_trip: " + e);
            return -1L;
        }
        if (loaded == null) {
            releaseStandIns(standIns);
            restoreRoundTripBlock(world, ox, oy, oz, before);
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: the chunk's save and load came back"
                            + " with no chunk.");
            return -1L;
        }

        int readBack = readBackId(loaded, ox, oy, oz);
        if (readBack != highId) {
            releaseStandIns(standIns);
            restoreRoundTripBlock(world, ox, oy, oz, before);
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.high_block_round_trip: block id "
                            + highId
                            + " came back "
                            + readBack
                            + " after the chunk's save and load; an id above "
                            + GrugBlocks.LAST_BLOCK_ID
                            + " did not survive the save's 12-bit form.");
            return -1L;
        }

        // The cell and the tables the way the test found them; the block stays registered, the way
        // a block of the pack's would be, with its item at the same slot.
        restoreRoundTripBlock(world, ox, oy, oz, before);
        releaseStandIns(standIns);
        return highId;
    }

    /** The block position the test origin names, floored the way every block position is. */
    private BlockPos originBlock(Vec3 origin) {
        return new BlockPos(
                (int) Math.floor(origin.x()),
                (int) Math.floor(origin.y()),
                (int) Math.floor(origin.z()));
    }

    /**
     * Takes every low id the pack's other mods left free, as stand-in items.
     *
     * <p>The stand-ins are items only, because a block's id and its item's sit in the same slot of
     * the two tables the search looks at, and an item is the smaller of the two to set aside.
     */
    private static List<Integer> takeStandIns() {
        List<Integer> standIns = new ArrayList<>();
        for (int id = GrugBlocks.START_BLOCK_ID; id <= GrugBlocks.LAST_BLOCK_ID; id++) {
            standInFor(id, standIns);
        }
        return standIns;
    }

    private static void standInFor(int id, List<Integer> standIns) {
        if (standInNeeded(id)) {
            addStandIn(id, standIns);
        }
    }

    @GrugGenerated("stand-ins: a low id that already holds an item is not one a run leaves free")
    private static boolean standInNeeded(int id) {
        return Block.blocksList[id] == null && Item.itemsList[id] == null;
    }

    /** Sets an item aside at a free low id, so the pool cannot hand that id out. */
    private static void addStandIn(int id, List<Integer> standIns) {
        Item.itemsList[id] =
                new GrugItem(
                        id - 256, Grug.INVALID_GRUG_FILE_ID, new GrugItemData("grug:stand_in"));
        standIns.add(id);
    }

    private static void registerRoundTripBlock(int highId) {
        Block block = new HighBlockRoundTripBlock(highId);
        block.setBlockName(HIGH_BLOCK_ID);
        ModLoader.registerBlock(block);
    }

    /** Puts the test block down and answers the id the cell held before it. */
    private static int placeRoundTripBlock(World world, int x, int y, int z, int highId) {
        int before = world.getBlockId(x, y, z);
        world.setBlockWithNotify(x, y, z, highId);
        return before;
    }

    private static void restoreRoundTripBlock(World world, int x, int y, int z, int before) {
        world.setBlockWithNotify(x, y, z, before);
    }

    private static Chunk saveAndLoad(World world, int ox, int oz) throws IOException {
        Chunk chunk = world.getChunkFromBlockCoords(ox, oz);

        // The chunk is saved into a directory of the test's own, empty until this save writes it.
        // 1.2.5's AnvilChunkLoader.saveChunk only queues the chunk's NBT on the game's file IO
        // thread, which takes the entry off its queue before it compresses and writes it, so the
        // region file holds the chunk only once that write lands. In the world's own save
        // directory that is still not enough to read the save back: the world autosaves every 40
        // ticks (World.tick), and each autosave saves up to two modified loaded chunks
        // (ChunkProviderLoadOrGenerate.saveChunks), so a capture of this very chunk made before
        // the test placed the block can be queued behind the other chunk of that autosave and
        // written after this save's, putting the chunk back the way it was before the block.
        // ThreadedFileIOBase.waitForFinish drains the queue, which only settles that the last write
        // of the chunk is in the file, not that the last write is this save's. That is how the
        // round trip once read block id 386 back as 0 (#1188) and as 130 (#1206), 130 being the low
        // id of a grug block an earlier test had left in the cell.
        //
        // A directory of the test's own has no other writer, and nothing in it to read until this
        // save's own bytes have reached it, so waiting for the read to answer waits for the save.
        File directory = Files.createTempDirectory("grug-high-block-round-trip").toFile();
        try {
            new AnvilChunkLoader(directory).saveChunk(world, chunk);

            // A loader of its own for the read: while an entry is still queued, the saving
            // loader's loadChunk answers that queued NBT rather than the file, so a read through it
            // could pass without the file holding anything.
            IChunkLoader reader = new AnvilChunkLoader(directory);
            return awaitSavedChunk(reader, world, ox >> 4, oz >> 4);
        } finally {
            deleteSaveDirectory(directory);
        }
    }

    /**
     * The chunk as the save's region file holds it, once the queued write has reached it.
     *
     * <p>Nothing is in the file until the file IO thread has written the chunk, so any answer at
     * all is the write having landed: wait for it instead of reading the first answer, which is
     * what raced the write before.
     */
    private static Chunk awaitSavedChunk(IChunkLoader reader, World world, int cx, int cz)
            throws IOException {
        long deadline = System.nanoTime() + SAVE_TIMEOUT_NANOS;
        while (true) {
            Chunk loaded = reader.loadChunk(world, cx, cz);
            if (loaded != null) {
                return loaded;
            }
            pauseForSave(deadline);
        }
    }

    /**
     * Waits for the next ask, and ends the round trip if the save has not reached its file by the
     * deadline or the wait is interrupted.
     *
     * <p>Both arms are what keeps a stopped file IO thread or a shutdown from hanging the test
     * indefinitely; each fails the test instead. The save reaches its file within milliseconds of a
     * run, so neither is reachable in one, and a run does not interrupt its own save.
     */
    @GrugGenerated(
            "wait arms: the save reaches its file within milliseconds of a run, so the deadline is"
                    + " never reached, and a run does not interrupt its own save")
    private static void pauseForSave(long deadline) throws IOException {
        if (System.nanoTime() >= deadline) {
            throw new IOException(
                    "the test chunk's save did not reach its file within "
                            + (SAVE_TIMEOUT_NANOS / 1_000_000_000L)
                            + " seconds");
        }
        try {
            Thread.sleep(SAVE_POLL_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(
                    "interrupted while the test chunk's save was reaching its file", e);
        }
    }

    /** Removes the test's own save directory: its region file, or the directory if none came. */
    private static void deleteSaveDirectory(File directory) {
        File[] children = directory.listFiles();
        if (children != null) {
            for (File child : children) {
                deleteSaveDirectory(child);
            }
        }
        // A directory left behind would sit in the system's temporary directory and hold nothing
        // the world reads, so a failed delete is not worth the round trip's answer.
        directory.delete();
    }

    private static int readBackId(Chunk loaded, int ox, int oy, int oz) {
        // The id the loaded chunk's own storage holds, not the one the world's still does: that is
        // the id the save format carried.
        return loaded.getBlockID(ox & 15, oy, oz & 15);
    }

    /** Puts back the ids the stand-in items took, which the pack's other mods had left free. */
    private static void releaseStandIns(List<Integer> standIns) {
        for (Integer id : standIns) {
            Item.itemsList[id] = null;
        }
        standIns.clear();
    }

    private final GrugBlockEntityNbtAccess blockEntityNbt = new GrugBlockEntityNbtAccess();

    @Override
    public GrugBlockEntityNbt.Access blockEntityNbt() {
        return blockEntityNbt;
    }

    @Override
    public double maxGameSpeed() {
        return CLIENT_TICKS_PER_FRAME;
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).updateEntity();
    }

    /**
     * Runs the world's own tick the given number of times, at the point of the call.
     *
     * <p>This version splits one game tick in two calls, in this order: {@code
     * World.updateEntities}, which ticks the entities and the tile entities the block entities of a
     * mod are, then {@code World.tick}, which ticks the weather, the spawner, the chunk unload, the
     * world time, the scheduled updates, the random block ticks and the villages. A test's tick
     * runs from FML's pre-world-tick hook, so the advance happens before the game's own world tick
     * for that tick and two test ticks stay one world tick further apart than the count. See #753
     * and #780.
     */
    @GrugGenerated(
            "which process holds a level: this version has one world, the client's own, so the"
                    + " check that it is a world has no other side a test could reach")
    @Override
    public int tickLevel(Object levelObj, int ticks) {
        if (!(levelObj instanceof World)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.tick_level: Only a level has a tick this process can run, and"
                            + " this is not one.");
            return 0;
        }
        return advanceLevelTicks((World) levelObj, queuedBytes(), ticks);
    }

    /**
     * What the joined client's connection still holds unwritten, which a dedicated server's adapter
     * answers from its own connection. A client has no joined client, so it answers 0 and its
     * batches never wait.
     */
    protected IntSupplier queuedBytes() {
        return NO_QUEUE;
    }

    /**
     * The advance itself: one world tick, in the order this version's own game tick runs it, which
     * is {@code Minecraft.runTick}'s two calls, answering how many ticks it ran.
     *
     * <p>No test can see the order inside one advance: the test's own tick observes the state after
     * every tick it asked for, and grug has no way to schedule a block update that comes due at a
     * chosen tick of the advance, so the order is checked against the client's own game tick that
     * this method follows, not by a test.
     *
     * <p>#2317: a batch queues block updates for the joined client faster than it applies them, and
     * the game closes a connection that passes 1 MiB, so the batch waits for the client and answers
     * what it ran, as a1's {@code GrugServerRun.advance} does (#1802). The dedicated server's
     * adapter hands in its own connection's backlog; a client hands in 0, so a batch there never
     * waits.
     */
    private static int advanceLevelTicks(World world, IntSupplier queuedBytes, int ticks) {
        return SEND_BUFFER.advance(
                queuedBytes,
                ticks,
                () -> {
                    world.updateEntities();
                    // The client sets the spawn flags from its difficulty before every world tick,
                    // so the advance does the same rather than leave a flag a difficulty change
                    // made stale.
                    applySpawnFlags(world);
                    world.tick();
                });
    }

    /**
     * Sets the world's spawn flags from its difficulty, as the client does before every world tick.
     *
     * <p>A run keeps the difficulty its save has, so the other side of the flag cannot be reached.
     */
    private static void applySpawnFlags(World world) {
        world.setAllowedSpawnTypes(GrugWorldReady.spawnsAllowed(world.difficultySetting), true);
    }

    @Override
    public void redraw(Object blockEntityObj) {
        TileEntity be = (TileEntity) blockEntityObj;
        // The world tells its renderers that the block changed, which marks the chunk around it for
        // compiling again, the same as a block being placed there.
        be.worldObj.markBlockNeedsUpdate(be.xCoord, be.yCoord, be.zCoord);
        // A dedicated server's client draws its own copy of the world, so it is sent the block
        // update that builds that copy's mesh again; on a client this has no transport and does
        // nothing, the local mark above being the whole rebuild.
        GrugSavedDataSync.redrawn(be);
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        TileEntity be = (TileEntity) blockEntityObj;
        return new BlockPos(be.xCoord, be.yCoord, be.zCoord);
    }

    // --- Test / Screenshot Methods ---

    @Override
    public boolean isWorldReady(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        Object level = getLevel();

        // posY is the eye reference in this version, so the feet come from the collision box.
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(level, x, y, z),
                player.posX,
                player.boundingBox.minY,
                player.posZ);
    }

    @Override
    public void forgetSettledFrames() {
        renderSettle.reset();
    }

    /**
     * The client's frames, and whether the last one had work in it. See {@link
     * #frameHadPendingWork}.
     */
    final GrugRenderSettle renderSettle = new GrugRenderSettle();

    /**
     * The client's copy of the blocks a test has placed, for the frame hook to sample. See #804.
     */
    final GrugBlockSync blockSync = new GrugBlockSync();

    @Override
    public boolean registersModRecipes() {
        // GrugRecipeParser reads the mods' data/<namespace>/recipes tree in modsLoaded and hands
        // each recipe to ModLoader.addRecipe or addShapelessRecipe.
        return true;
    }

    /**
     * The recipe screen's index, built the first time a recipe call asks for it and kept for the
     * run. 1.2.5 registers its recipes once, in the crafting, furnace recipe and burn tables, so
     * there is no manager whose change would make the index stale.
     */
    private final GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(this, Grug125RecipeIndex::build);
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.posY, player.posZ);
    }

    boolean testPlayerSnapped = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    /** Saves where the player was and snaps them to their own block's centre. */
    void snapPlayer(EntityPlayer player) {
        savedX = player.posX;
        savedY = player.posY;
        savedZ = player.posZ;
        savedYaw = player.rotationYaw;
        savedPitch = player.rotationPitch;
        testPlayerSnapped = true;

        // Snap the player to the centre of their own block and level the view, so every loader
        // frames a fixture identically. The snap stays within the player's own block, so it is a
        // move within a chunk the client has already lit; a teleport into a chunk it has not lit
        // crashes this generation of the game. The runner restores the saved position when the
        // test ends.
        player.setPositionAndRotation(
                GrugTestPlayerSnap.blockCentre(savedX),
                savedY,
                GrugTestPlayerSnap.blockCentre(savedZ),
                0.0F,
                0.0F);
        GrugTestPlayerPin.hold(
                GrugTestPlayerSnap.blockCentre(savedX),
                GrugTestOrigin.feetOfEye(savedY),
                GrugTestPlayerSnap.blockCentre(savedZ));
    }

    /**
     * Puts the player back on the pose the snap, or the last {@code set_player_position}, gave
     * them, once per client tick at its head. Whatever moved them since, a crowd of mobs pushing or
     * hitting them, would otherwise move the camera a capture is drawn from (#1580). The velocity
     * goes too, because the game moves the player by the velocity the previous tick ended with.
     *
     * <p>The height is the feet the pose names: the height the snap found, or the feet a test's
     * move carried. This version's {@code posY} is the eye, so the feet are lifted by the game's
     * eye height before they are written (#2415).
     */
    @GrugGenerated(
            "the no-player arm: a tick that runs before the world has a player is not reached in"
                    + " this loader's counted runs")
    public static void holdPlayerForTest(EntityPlayer player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        if (Double.isNaN(pose.y)) {
            holdColumnForTest(player, pose);
            return;
        }
        player.setPosition(pose.x, GrugTestOrigin.clientEye(pose.y), pose.z);
        player.prevPosX = pose.x;
        player.prevPosZ = pose.z;
        player.lastTickPosX = pose.x;
        player.lastTickPosZ = pose.z;
        player.motionX = 0.0;
        player.motionY = 0.0;
        player.motionZ = 0.0;
    }

    /**
     * The joined client's hold, on x and z alone (#3298). It writes the position only when
     * something moved the player, and leaves the height to the client's own physics.
     */
    @GrugGenerated("a mob has to push the player at the right moment for the write to be needed")
    private static void holdColumnForTest(EntityPlayer player, GrugTestPlayerPin.Pose pose) {
        if (player.posX != pose.x || player.posZ != pose.z) {
            player.setPosition(pose.x, player.posY, pose.z);
            player.prevPosX = pose.x;
            player.prevPosZ = pose.z;
            player.lastTickPosX = pose.x;
            player.lastTickPosZ = pose.z;
        }
        player.motionX = 0.0;
        player.motionZ = 0.0;
    }

    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    void restorePlayerIfPresent(EntityPlayer player) {
        if (player == null) return;
        restorePlayer(player);
    }

    /** Puts the saved position back on the player. */
    private void restorePlayer(EntityPlayer player) {
        player.setPositionAndRotation(savedX, savedY, savedZ, savedYaw, savedPitch);
    }

    /** The id of the block at a world position, floored the way every block position is. */
    static int blockIdAt(World world, double x, double y, double z) {
        return world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    @GrugGenerated("block resolution: an id outside the tables cannot be forced")
    static Block blockAt(int blockId) {
        return (blockId >= 0 && blockId < Block.blocksList.length)
                ? Block.blocksList[blockId]
                : null;
    }

    @GrugGenerated("a shape the overlay left non-cubic cannot be forced: the overlay resets it")
    static boolean fullCube(Block block) {
        return block.minX == 0.0
                && block.minY == 0.0
                && block.minZ == 0.0
                && block.maxX == 1.0
                && block.maxY == 1.0
                && block.maxZ == 1.0;
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its collision boxes")
    @SuppressWarnings("rawtypes")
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
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = blockAt(world, blockX, blockY, blockZ);
        if (block == null) {
            return false;
        }

        AxisAlignedBB area =
                AxisAlignedBB.getBoundingBox(
                        blockX + minX,
                        blockY + minY,
                        blockZ + minZ,
                        blockX + maxX,
                        blockY + maxY,
                        blockZ + maxZ);
        ArrayList boxes = new ArrayList();
        block.getCollidingBoundingBoxes(world, blockX, blockY, blockZ, area, boxes);
        return !boxes.isEmpty();
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its selection box")
    public boolean blockSelectionContains(
            Object levelObj,
            double x,
            double y,
            double z,
            double pointX,
            double pointY,
            double pointZ) {
        // A server's Block has no selection box: it belongs to the client's outline.
        if (refuseWithoutAClient("TestTickContext.block_selection")) return false;
        World world = (World) levelObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = blockAt(world, blockX, blockY, blockZ);
        if (block == null) {
            return false;
        }

        // The game itself asks this after the block's state has set its bounds, which is what
        // RenderGlobal relies on before it draws the outline.
        block.setBlockBoundsBasedOnState(world, blockX, blockY, blockZ);
        AxisAlignedBB box = block.getSelectedBoundingBoxFromPool(world, blockX, blockY, blockZ);
        if (box == null) {
            return false;
        }

        double px = blockX + pointX;
        double py = blockY + pointY;
        double pz = blockZ + pointZ;
        return px >= box.minX
                && px <= box.maxX
                && py >= box.minY
                && py <= box.maxY
                && pz >= box.minZ
                && pz <= box.maxZ;
    }

    @Override
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        // The three numbers after the position are the particle's colour, so zero gives the game's
        // red.
        ((World) levelObj).spawnParticle("reddust", x, y, z, 0, 0, 0);
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its display tick")
    public void displayTickForTest(Object levelObj, double x, double y, double z, long seed) {
        World world = (World) levelObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = blockAt(world, blockX, blockY, blockZ);
        if (block != null) {
            if (getSide() != GrugSide.CLIENT && block instanceof GrugBlock) {
                // A dedicated server's Block has no randomDisplayTick (the client calls it), so
                // run the script's display tick directly with the same stream. The particles are
                // recorded in core and the server draws none (#1040).
                GrugDisplayTicks.run(
                        ((GrugBlock) block).blockFileId,
                        world,
                        blockX,
                        blockY,
                        blockZ,
                        new java.util.Random(seed)::nextFloat);
            } else if (getSide() == GrugSide.CLIENT) {
                block.randomDisplayTick(world, blockX, blockY, blockZ, new java.util.Random(seed));
            }
        }
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its ray trace")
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
        World world = (World) levelObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = blockAt(world, blockX, blockY, blockZ);
        if (block == null) {
            return false;
        }

        // The same call this version's World.rayTraceBlocks makes for the first block its ray
        // reaches, so a click and this answer clip against the same box.
        MovingObjectPosition hit =
                block.collisionRayTrace(
                        world,
                        blockX,
                        blockY,
                        blockZ,
                        Vec3D.createVector(blockX + startX, blockY + startY, blockZ + startZ),
                        Vec3D.createVector(blockX + endX, blockY + endY, blockZ + endZ));
        return hit != null && hit.blockX == blockX && hit.blockY == blockY && hit.blockZ == blockZ;
    }

    /**
     * The block at a position, or null for air or an id nothing was registered for.
     *
     * <p>The only callers are the three test helpers above, and an id past the table cannot come
     * from a world, so the gate does not measure this lookup.
     */
    @GrugGenerated("test helper: the block lookup the three test helpers above share")
    static Block blockAt(World world, int x, int y, int z) {
        int blockId = world.getBlockId(x, y, z);
        if (blockId <= 0 || blockId >= Block.blocksList.length) {
            return null;
        }
        return Block.blocksList[blockId];
    }
}
