package net.grug.minecraft.forge1710;

import com.mojang.authlib.GameProfile;

import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugItemStacks;
import net.grug.minecraft.core.GrugOperatorStatus;
import net.grug.minecraft.core.GrugPrimedBlocks;
import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookAdapter;
import net.grug.minecraft.core.GrugRecipeBookCache;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.GrugBlocks1710;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1710.client.GrugContainer1710;
import net.grug.minecraft.forge1710.client.GrugEffectParticle1710;
import net.grug.minecraft.forge1710.item.GrugItem1710;
import net.grug.minecraft.forge1710.item.GrugPartPlacement;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugServerRoots;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLever;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBrewingStand;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.ChunkPosition;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.SpawnerAnimals;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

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
public class Forge1710Adapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {
    @Override
    public boolean appliesItemDeclaration(String method) {
        return true;
    }

    private final GrugStacks stacks = new GrugStacks1710();
    private final GrugWorldAccess worldAccess = new GrugWorldAccess1710(this);
    private final GrugEntityAccess entityAccess = new GrugEntityAccess1710();

    @Override
    public GrugEntityAccess entityAccess() {
        return entityAccess;
    }

    @Override
    public boolean appliesBlockDeclaration(String method) {
        return method.equals("BlockInitContext.add_listed_stack")
                || method.equals("BlockInitContext.set_replaceable")
                || method.equals("BlockInitContext.set_untargetable")
                || method.equals("BlockInitContext.set_harvest_tool")
                || method.equals("BlockInitContext.set_face_metadata")
                || method.equals("BlockInitContext.set_slab")
                || method.equals("BlockInitContext.set_stairs");
    }

    /** Built once a run: the game's recipe tables only change while mods load. */
    private final GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(this, GrugRecipeIndex1710::build);
    }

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

    /** 1.7.10's NBT, for the test-only block entity edits a test asks for. */
    private final GrugBlockEntityNbtAccess1710 blockEntityNbt = new GrugBlockEntityNbtAccess1710();

    /** The block names this loader's column of the canonical table holds. */
    static final GrugVanillaBlocks.Loader BLOCKS = GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * Where a server-only run builds and stands: the test save's own player, as feet. This
     * version's server reads a saved player's position as their feet, so the save holds 37.5, 70.0,
     * 24.5: with 1.2.5's eye height there the player spawned 1.62 above the floor and was still
     * falling when the tests started (#3085). The 1.2.5 leg builds around the same point (#1213). A
     * client reads it from its own player.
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
        return blockName(world.getBlock(x, y, z));
    }

    /** The name a block is known by, as a mod reads it back. */
    static String blockName(Block block) {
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

    /** The container takes the emptied slot, or drops on the block when ingredients remain. */
    private static void returnContainer(
            TileEntity be, CraftingGrid matrix, int slot, ItemStack back) {
        if (matrix.getStackInSlot(slot) == null) {
            matrix.setInventorySlotContents(slot, back);
        } else {
            World world = be.getWorld();
            world.spawnEntityInWorld(
                    new EntityItem(world, be.xCoord + 0.5, be.yCoord + 1, be.zCoord + 0.5, back));
        }
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        CraftingGrid matrix = new CraftingGrid((IInventory) blockEntityObj, (int) startSlot);
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            ItemStack stack = matrix.getStackInSlot(i);
            if (stack != null) {
                matrix.decrStackSize(i, 1);
                if (stack.getItem().hasContainerItem()) {
                    returnContainer(
                            (TileEntity) blockEntityObj,
                            matrix,
                            i,
                            new ItemStack(stack.getItem().getContainerItem()));
                }
            }
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        IInventory inventory = (IInventory) blockEntityObj;
        int total = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && matches(stack, itemObj, damage)) {
                total += stack.stackSize;
            }
        }
        return total;
    }

    private static boolean matches(ItemStack stack, Object itemObj, double damage) {
        return stack.getItem() == itemObj && stack.getMetadata() == (int) damage;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        IInventory inventory = (IInventory) world.getTileEntity(floor(x), floor(y), floor(z));
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null) {
                world.spawnEntityInWorld(new EntityItem(world, x, y, z, stack));
                inventory.setInventorySlotContents(i, null);
            }
        }
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        IInventory inventory = (IInventory) blockEntityObj;
        int remaining = (int) amount;
        for (int i = 0; i < inventory.getSizeInventory() && remaining > 0; i++) {
            if (!GrugSlotAccess.isExtractable(blockEntityObj, i)) continue;
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && matches(stack, itemObj, damage)) {
                int taken = Math.min(stack.stackSize, remaining);
                inventory.decrStackSize(i, taken);
                remaining -= taken;
            }
        }
        return amount - remaining;
    }

    @Override
    public Object getBlockEntity(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).getTileEntity(floor(x), floor(y), floor(z));
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((TileEntity) blockEntityObj).getWorld();
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        TileEntity be = (TileEntity) blockEntityObj;
        return new BlockPos(be.xCoord, be.yCoord, be.zCoord);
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
        // A sign or a spawner holds a block entity without being an inventory, and takes nothing.
        if (!(blockEntityObj instanceof IInventory)) {
            return 0;
        }
        IInventory inventory = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxStack = item.getItemStackLimit();
        int remaining = (int) amount;

        // The reference's mapping for the two sided vanilla tiles and its size arms for every other
        // inventory, as on every loader. See GrugInsertSlots.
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
        int end = offered.first() + offered.count();

        // Matching stacks are topped up first, then empty slots are filled. With insert false the
        // count that would fit is answered and nothing changes.
        for (int i = offered.first(); i < end && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            ItemStack stack = inventory.getStackInSlot(i);
            if (stack != null && matches(stack, item, damage) && stack.stackSize < maxStack) {
                int add = Math.min(maxStack - stack.stackSize, remaining);
                if (insert) {
                    stack.stackSize += add;
                    inventory.markDirty();
                }
                remaining -= add;
            }
        }
        for (int i = offered.first(); i < end && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            if (inventory.getStackInSlot(i) == null) {
                int add = Math.min(maxStack, remaining);
                if (insert) {
                    ItemStack stack = new ItemStack(item, add);
                    stack.setMetadata(meta);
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
        // A stack of size 0 is an empty slot, so it has no damage either.
        return stack != null && stack.stackSize > 0 ? stack.getMetadata() : 0;
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        return stack != null && stack.stackSize > 0 ? stack.getItem() : null;
    }

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        // The layer's tiles are only named once their registry is filled, and a lookup of a grug
        // block's item runs before the game has built its own tables.
        GrugBlocks1710.init();

        // A grug: name passes through the canonical table unchanged, so a declared block resolves
        // through the item Forge registered beside it, then through the block itself.
        String name = ((ResourceLocation) resourceLocationObj).toString();
        String local = BLOCKS.localName(name);
        String wanted = local.contains(":") ? local : "minecraft:" + local;
        Object item = Item.itemRegistry.getObject(wanted);
        if (item != null) {
            return item;
        }
        Block block = Block.getBlockFromName(wanted);
        return block == null ? null : Item.getItemFromBlock(block);
    }

    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        EntityPlayer player = (EntityPlayer) playerObj;
        ItemStack stack = new ItemStack((Item) itemObj, count);
        player.inventory.addItemStackToInventory(stack);
        if (stack.stackSize > 0) {
            player.dropPlayerItemWithRandomChoice(stack, false);
        }
    }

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
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new EntityItem((World) levelObj, x, y, z, (ItemStack) itemStackObj);
    }

    @Override
    public GrugWorldAccess worldAccess() {
        return worldAccess;
    }

    /** Records the block the client now owes, so a settle waits for it (#804). */
    void oweBlock(World world, int x, int y, int z) {
        blockSync.owe(x, y, z, blockNameAt(world, x, y, z));
    }

    @Override
    public GrugStacks stacks() {
        return stacks;
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        return TileEntityFurnace.getItemBurnTime(new ItemStack((Item) itemObj, 1, damage));
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        // Every caller hands over an Item: a block's own item is what the game keeps at its id,
        // so a Block never reaches here.
        ItemStack stack = new ItemStack((Item) itemObj, (int) count);
        stack.setMetadata((int) damage);
        return stack;
    }

    @Override
    public int maxItemStackCount() {
        // writeToNBT writes Count as one signed byte.
        return Byte.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        return GrugItemStacks.numberOrZero(
                ((EntityItem) itemEntityObj).getEntityItem(),
                stack -> ((ItemStack) stack).getMetadata());
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return GrugItemStacks.numberOrZero(
                ((EntityItem) itemEntityObj).getEntityItem(),
                stack -> ((ItemStack) stack).stackSize);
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
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        List<EntityItem> found = itemEntitiesNear((World) levelObj, x, y, z, radius);
        return found.isEmpty() ? null : found.get(0);
    }

    @Override
    public Object createResourceLocation(String name) {
        return new ResourceLocation(name);
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        return ((ResourceLocation) resourceLocationObj).toString();
    }

    /** The registry name, which starts with the namespace of the mod that registered the item. */
    @Override
    public String itemName(Object itemObj) {
        return Item.itemRegistry.getNameForObject(itemObj);
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return ((Item) itemObj).getItemStackLimit();
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        IInventory inventory = (IInventory) blockEntityObj;
        ItemStack stack = inventory.getStackInSlot((int) slot);
        if (stack != null) {
            if (count <= 0) inventory.setInventorySlotContents((int) slot, null);
            else stack.stackSize = (int) count;
            inventory.markDirty();
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        IInventory inventory = (IInventory) blockEntityObj;
        ItemStack stack = inventory.getStackInSlot((int) slot);
        if (stack != null) {
            stack.setMetadata((int) damage);
            inventory.markDirty();
        }
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        ((IInventory) blockEntityObj)
                .setInventorySlotContents((int) slot, new ItemStack((Item) itemObj, (int) count));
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
        GrugBlockEntity entity = (GrugBlockEntity) blockEntityObj;
        ItemStack result =
                CraftingManager.getInstance()
                        .findMatchingRecipe(
                                new CraftingGrid(entity, (int) startSlot), entity.getWorld());
        if (result == null) {
            result = computedRecipeResult(entity, (int) startSlot);
        }
        entity.setResultStack(result != null ? result.copy() : null);
    }

    /** A recipe a mod computes, such as a facade or a dyed cable, or null when none matches. */
    static ItemStack computedRecipeResult(IInventory inventory, int startSlot) {
        Object[] cells = new Object[9];
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inventory.getStackInSlot(startSlot + i);
            cells[i] = stack != null && stack.stackSize > 0 ? stack : null;
        }
        return (ItemStack) GrugServerRoots.craftResult(cells);
    }

    /**
     * Runs a server world's tick as the server's own does, the scheduled updates and then the
     * entities, so that a test need not pay a frame for each. FML's world tick events, which drive
     * the test runner, are fired by the server around these two calls, so an advance cannot
     * re-enter it.
     */
    @GrugGenerated(
            "which process holds a level: a test's level is the server's world in every run, and a"
                    + " client's own copy only against another server, which no test reaches")
    @Override
    public int tickLevel(Object levelObj, int ticks) {
        if (!(levelObj instanceof WorldServer)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.tick_level: Only a server level has a tick this process can"
                            + " run, and this is not one.");
            return 0;
        }
        WorldServer world = (WorldServer) levelObj;
        for (int tick = 0; tick < ticks; tick++) {
            world.tick();
            world.updateEntities();
            GrugWorldHooks1710.tickItems(world);
        }
        return ticks;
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
        world.setBlock(bx, by, bz, block, placedMetadata(world, bx, by, bz, block), 3);
        if (world.getBlock(bx, by, bz) != block) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "place_block: the game did not put "
                            + blockName
                            + " at "
                            + bx
                            + ", "
                            + by
                            + ", "
                            + bz
                            + ".");
            return;
        }
        // A block placed through this call is placed by the runner rather than by a player, and a
        // joined client's world is remote, so the game skips the block's own added hook there.
        // Initializing the tile here gives every loader the same moment for a grug block's init,
        // and the server's own added hook has already done it, so this is the second no-op call.
        TileEntity tile = world.getTileEntity(bx, by, bz);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
        // The client's copy is what a settle poll compares a frame against, so a placement records
        // the block the client now owes (#804).
        blockSync.owe(bx, by, bz, blockNameAt(world, bx, by, bz));
    }

    /**
     * Data 0 is a lever hanging from the block above it since this version added ceiling levers,
     * and such a lever drops at its first click with nothing there. A lever placed under open air
     * stands on the block below it, as data 0 does on the earlier versions.
     */
    private static int placedMetadata(World world, int x, int y, int z, Block block) {
        if (!(block instanceof BlockLever) || world.getBlock(x, y + 1, z).isNormalCube()) {
            return 0;
        }
        return block.onBlockPlaced(world, x, y, z, 1, 0.5F, 0.0F, 0.5F, 0);
    }

    @Override
    public void explode(Object levelObj, double x, double y, double z, double power) {
        ((World) levelObj).createExplosion(null, x, y, z, (float) power, true);
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        return stack != null ? stack.getItem() : null;
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        net.minecraft.entity.player.InventoryPlayer inventory =
                ((EntityPlayer) playerObj).inventory;
        inventory.setInventorySlotContents(
                inventory.currentItem, itemObj == null ? null : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        ItemStack stack = ((EntityPlayer) playerObj).inventory.getCurrentItem();
        if (stack != null) {
            stack.stackSize = count;
        }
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
        // 1.7.10's incrementTotalWorldTime assigns its argument despite the name, so this passes
        // the time itself and not the difference the name suggests (#3057).
        world.getWorldInfo().incrementTotalWorldTime(time);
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
            Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = floor(x);
        int posY = floor(y);
        int posZ = floor(z);
        // A block read loads the chunk it names, and this call must not change the world to answer.
        // A position outside the world's height names no block in any chunk, so it keeps the empty
        // answer.
        if (!isOutOfHeightLimit(world, posY) && !chunkReceived(world, posX >> 4, posZ >> 4)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    net.grug.minecraft.grug.BlockDrop.notLoadedMessage(posX >> 4, posZ >> 4));
            return null;
        }
        Block block = world.getBlock(posX, posY, posZ);
        int metadata = world.getBlockMetadata(posX, posY, posZ);
        Item item = block.getItemDropped(metadata, world.rand, 0);
        int count = block.quantityDroppedWithBonus(0, world.rand);
        if (item == null || count <= 0) {
            return null;
        }
        return new net.grug.minecraft.grug.BlockDrop(item, count, block.damageDropped(metadata));
    }

    /**
     * Whether this world holds the chunk. A client's provider answers that every chunk exists and
     * hands out its empty one for a chunk the server never sent.
     */
    private static boolean chunkReceived(World world, int chunkX, int chunkZ) {
        IChunkProvider provider = world.getChunkProvider();
        return provider.chunkExists(chunkX, chunkZ)
                && !(world.isRemote && provider.provideChunk(chunkX, chunkZ).isEmpty());
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        Block block = ((World) levelObj).getBlock(floor(x), floor(y), floor(z));
        if (block instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) block).blockFileId);
        }
        Material material = block.getMaterial();
        if (material == Material.water) {
            return "minecraft:water";
        }
        if (material == Material.lava) {
            return "minecraft:lava";
        }
        return null;
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isAirBlock(floor(x), floor(y), floor(z));
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        // getBlockLightValue is the combined light, sky included: the block channel alone is the
        // saved value.
        return ((World) levelObj)
                .getSavedLightValue(EnumSkyBlock.Block, floor(x), floor(y), floor(z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj)
                .getSavedLightValue(EnumSkyBlock.Sky, floor(x), floor(y), floor(z));
    }

    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        return SpawnerAnimals.canCreatureTypeSpawnAtLocation(
                EnumCreatureType.monster, (World) levelObj, floor(x), floor(y), floor(z));
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        return y < 0 || y >= ((World) levelObj).getHeight();
    }

    @Override
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        for (Entity mob : spawnedMobs) {
            // What the mob sweep left stands outside the box, and goes wherever it is (#2066).
            removeEntity(world, mob);
        }
        spawnedMobs.clear();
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
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        return itemEntitiesNear((World) levelObj, x, y, z, radius).size();
    }

    @Override
    public double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj) {
        int count = 0;
        for (EntityItem entity : itemEntitiesNear((World) levelObj, x, y, z, radius)) {
            if (entity.getEntityItem().getItem() == itemObj) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int bx = floor(x);
        int by = floor(y);
        int bz = floor(z);
        world.notifyBlocksOfNeighborChange(bx, by, bz, world.getBlock(bx, by, bz));
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        IInventory inventory = (IInventory) blockEntityObj;
        ItemStack removed = inventory.decrStackSize((int) slot, (int) amount);
        return removed != null ? removed.stackSize : 0;
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "take_crafting_result: "
                            + blockEntityObj.getClass().getName()
                            + " has no crafting result container.");
            return 0;
        }
        GrugBlockEntity entity = (GrugBlockEntity) blockEntityObj;
        ItemStack removed = entity.takeResultStack((int) amount);
        if (removed == null) {
            return 0;
        }
        entity.notifyOutputTaken(removed.stackSize);
        return removed.stackSize;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) return null;
        return ((GrugBlockEntity) blockEntityObj).getResultStack();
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
        ItemStack stack = inventory.getStackInSlot((int) slot);
        int room;
        if (stack == null) {
            room = item.getItemStackLimit();
        } else if (matches(stack, item, damage)) {
            room = item.getItemStackLimit() - stack.stackSize;
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack == null) {
                ItemStack created = new ItemStack(item, add);
                created.setMetadata((int) damage);
                inventory.setInventorySlotContents((int) slot, created);
            } else {
                stack.stackSize += add;
                inventory.markDirty();
            }
        }
        return add;
    }

    /** The block of an item that places one, so that the two compare equal in a recipe. */
    @Override
    public Object canonicalItem(Object itemObj) {
        if (!(itemObj instanceof Item)) return itemObj;
        Block block = Block.getBlockFromItem((Item) itemObj);
        return block != Blocks.air ? block : itemObj;
    }

    @Override
    public boolean drawsBlockBoxesAndDecals() {
        return true;
    }

    @Override
    public boolean drawsFaceOverlays() {
        return true;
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
        return true;
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        TileEntity entity = (TileEntity) blockEntityObj;
        NBTTagCompound nbt = new NBTTagCompound();
        entity.writeToNBT(nbt);
        entity.readFromNBT(nbt);
    }

    @Override
    public GrugBlockEntityNbt.Access blockEntityNbt() {
        return blockEntityNbt;
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).tick();
    }

    /** Whether this process is a client of another process's server, which a server never is. */
    @GrugGenerated("only the client adapter's override is asked: a server's world is not remote")
    public boolean joinedRemoteServer() {
        return false;
    }

    @Override
    public void redraw(Object blockEntityObj) {
        // The world tells its renderers the block changed, which marks the chunk around it to be
        // compiled again, the same as a block being placed there.
        ((GrugBlockEntity) blockEntityObj).redraw();
        // A server's clients draw their own copies, so they are sent the data and told to build
        // their meshes again; for a client's own copy this sends nothing and the local mark above
        // is all of it.
        GrugSavedDataSync.redrawn((TileEntity) blockEntityObj);
    }

    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugRoomLight1710.sweep((World) levelObj, new int[] {minX, minY, minZ, maxX, maxY, maxZ});
    }

    /** A block entity was replaced by one loaded from NBT. A server has nothing to wait for. */
    public void noteBlockEntityLoaded() {}

    /**
     * Whether this client's own chunk map holds a block entity at the position (#2107). The map is
     * read directly because {@code World.getTileEntity} calls the chunk's lazy lookup, which makes
     * and registers a block entity for a block that has none, so the lookup would answer absent for
     * the stale tile this read exists to see.
     */
    @GrugGenerated(
            "client tile: a client process with no level answers false, which no CI client run"
                    + " is, so that guard cannot be forced")
    @Override
    public boolean clientBlockEntityPresent(double x, double y, double z) {
        Object levelObj = clientLevel();
        if (levelObj == null) {
            return false;
        }
        World world = (World) levelObj;
        int posX = floor(x);
        int posY = floor(y);
        int posZ = floor(z);
        Chunk chunk = world.getChunkFromChunkCoords(posX >> 4, posZ >> 4);
        return chunk != null
                && chunk.chunkTileEntityMap.get(new ChunkPosition(posX & 15, posY, posZ & 15))
                        != null;
    }

    @Override
    public void snapPlayerForTestOnClient() {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: snapPlayerForTestOnClient lands with the code"
                        + " that needs it");
    }

    @Override
    public void healOf(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        player.heal(player.getMaxHealth());
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        net.minecraft.entity.player.InventoryPlayer inventory =
                ((EntityPlayer) playerObj).inventory;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            inventory.setInventorySlotContents(slot, null);
        }
        inventory.currentItem = 0;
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
        // The placement hook lands with the first port whose test reads a block's placed export.
        return false;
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
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = floor(x);
        int posY = floor(y);
        int posZ = floor(z);
        Block block = world.getBlock(posX, posY, posZ);
        if (block == Blocks.air) return;
        int metadata = world.getBlockMetadata(posX, posY, posZ);
        world.setBlockToAir(posX, posY, posZ);
        block.dropBlockAsItem(world, posX, posY, posZ, metadata, 0);
        blockSync.owe(posX, posY, posZ, blockNameAt(world, posX, posY, posZ));
    }

    @Override
    public boolean miningCrackForTest(Object a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: miningCrackForTest lands with the code that"
                        + " needs it");
    }

    @Override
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
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        AxisAlignedBB area =
                AxisAlignedBB.getBoundingBox(
                        blockX + minX,
                        blockY + minY,
                        blockZ + minZ,
                        blockX + maxX,
                        blockY + maxY,
                        blockZ + maxZ);
        ArrayList boxes = new ArrayList();
        world.getBlock(blockX, blockY, blockZ)
                .addCollisionBoxesToList(world, blockX, blockY, blockZ, area, boxes, null);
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
        if (refuseWithoutAClient("TestTickContext.block_selection")) return false;
        World world = (World) levelObj;
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        Block block = world.getBlock(blockX, blockY, blockZ);
        if (block == Blocks.air) return false;
        block.setBlockBoundsBasedOnState(world, blockX, blockY, blockZ);
        AxisAlignedBB box = block.getSelectedBoundingBoxFromPool(world, blockX, blockY, blockZ);
        if (box == null) return false;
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
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        MovingObjectPosition hit =
                world.getBlock(blockX, blockY, blockZ)
                        .collisionRayTrace(
                                world,
                                blockX,
                                blockY,
                                blockZ,
                                net.minecraft.util.Vec3.createVectorHelper(
                                        blockX + startX, blockY + startY, blockZ + startZ),
                                net.minecraft.util.Vec3.createVectorHelper(
                                        blockX + endX, blockY + endY, blockZ + endZ));
        return hit != null && hit.blockX == blockX && hit.blockY == blockY && hit.blockZ == blockZ;
    }

    @Override
    public void addBolt(Object levelObj, double[] from, double[] to, int rgb) {
        if (getSide() != GrugSide.CLIENT || "true".equals(System.getenv("GRUG_CI"))) return;
        drawBolt(levelObj, from, to, rgb);
    }

    @GrugGenerated("a CI client returns before this, so no test reaches the particle")
    private static void drawBolt(Object levelObj, double[] from, double[] to, int rgb) {
        GrugEffectParticle1710.bolt((World) levelObj, from, to, rgb);
    }

    @Override
    public void addGlowParticle(
            Object levelObj,
            String texture,
            double[] at,
            double[] velocity,
            int rgb,
            float size,
            float endSize,
            int ticks) {
        if (getSide() != GrugSide.CLIENT || "true".equals(System.getenv("GRUG_CI"))) return;
        drawGlow(levelObj, texture, at, velocity, rgb, size, endSize, ticks);
    }

    @GrugGenerated("a CI client returns before this, so no test reaches the particle")
    private static void drawGlow(
            Object levelObj,
            String texture,
            double[] at,
            double[] velocity,
            int rgb,
            float size,
            float endSize,
            int ticks) {
        GrugEffectParticle1710.glow(
                (World) levelObj, texture, at, velocity, rgb, size, endSize, ticks);
    }

    /** 1.7.10 reads a redstone particle's motion as its colour, with a red of 0 meaning full. */
    @Override
    public void addColoredDust(Object levelObj, double x, double y, double z, int rgb) {
        ((World) levelObj)
                .spawnParticle(
                        "reddust",
                        x,
                        y,
                        z,
                        Math.max(0.001, ((rgb >> 16) & 0xFF) / 255.0),
                        ((rgb >> 8) & 0xFF) / 255.0,
                        (rgb & 0xFF) / 255.0);
    }

    @Override
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        ((World) levelObj).spawnParticle("reddust", x, y, z, 0, 0, 0);
    }

    @Override
    public void displayTickForTest(Object levelObj, double x, double y, double z, long seed) {
        World world = (World) levelObj;
        int blockX = floor(x);
        int blockY = floor(y);
        int blockZ = floor(z);
        Block block = world.getBlock(blockX, blockY, blockZ);
        if (getSide() != GrugSide.CLIENT && block instanceof GrugBlock) {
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

    @Override
    public BufferedImage captureScreenshot(double a0, double a1, double a2, double a3) {
        throw new UnsupportedOperationException(
                "the 1.7.10 adapter is a skeleton: captureScreenshot lands with the code that needs"
                        + " it");
    }

    /** The operator status a client run answers with: the local player runs its own world. */
    protected final GrugOperatorStatus operatorStatus = new GrugOperatorStatus();

    private static List<EntityItem> itemEntitiesNear(
            World world, double x, double y, double z, double radius) {
        List<EntityItem> found = new ArrayList<EntityItem>();
        for (Object entity : world.loadedEntityList) {
            // A discarded item stays in the list until the world's next tick.
            if (entity instanceof EntityItem && !((EntityItem) entity).isDead) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                    found.add(item);
                }
            }
        }
        return found;
    }

    @Override
    public int itemCount() {
        return itemsByName().size();
    }

    @Override
    public Object itemByIndex(int index) {
        List<Item> items = itemsByName();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    private static List<Item> itemsByName() {
        List<Item> items = new ArrayList<Item>();
        for (Object item : Item.itemRegistry) {
            items.add((Item) item);
        }
        return items;
    }

    @Override
    public String itemModId(Object itemObj) {
        String name = Item.itemRegistry.getNameForObject(itemObj);
        return name != null && name.startsWith("grug:") ? "grug" : null;
    }

    @Override
    public String itemDisplayName(Object itemObj) {
        Item item = (Item) itemObj;
        return item.getItemStackDisplayName(new ItemStack(item));
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        return ((Item) itemObj).getContainerItem();
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        IInventory inventory = ((EntityPlayer) playerObj).inventory;
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (stack != null && stack.getItem() == itemObj) count += stack.stackSize;
        }
        return count;
    }

    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        return getLiquid(levelObj, x, y, z) != null
                && (((World) levelObj).getBlock(floor(x), floor(y), floor(z)) instanceof GrugBlock
                        || ((World) levelObj).getBlockMetadata(floor(x), floor(y), floor(z)) == 0);
    }

    @Override
    public String levelName(Object levelObj) {
        return GrugLevelKey.name("", ((World) levelObj).getWorldInfo().getWorldName());
    }

    private static EnumCreatureType creatureType(String category) {
        // The game's enum holds ambient between the passive and water categories.
        EnumCreatureType[] byCategory = {
            EnumCreatureType.monster, EnumCreatureType.creature, EnumCreatureType.waterCreature
        };
        return byCategory[GrugMobCap.indexOf(category)];
    }

    @Override
    public int countMobs(Object levelObj, String category) {
        return ((World) levelObj).countEntities(creatureType(category).getCreatureClass());
    }

    @Override
    public int getMobCap(Object levelObj, String category) {
        World world = (World) levelObj;
        int n = world.playerEntities.size();
        int[] xs = new int[n];
        int[] zs = new int[n];
        boolean[] dead = new boolean[n];
        for (int i = 0; i < n; i++) {
            EntityPlayer player = (EntityPlayer) world.playerEntities.get(i);
            xs[i] = floor(player.posX / 16.0D);
            zs[i] = floor(player.posZ / 16.0D);
            dead[i] = player.isDead;
        }
        int chunks = GrugMobCap.eligibleChunks(xs, zs, dead);
        // SpawnerAnimals keeps the older divisor of 256 with this version's caps.
        return GrugMobCap.cap(creatureType(category).getMaxNumberOfCreature(), chunks, 256);
    }

    /** The mobs {@link #spawnMob} added, which the next room build removes. */
    private final List<Entity> spawnedMobs = new ArrayList<Entity>();

    @Override
    public boolean spawnMob(Object levelObj, String id, double x, double y, double z) {
        return spawnMob(levelObj, id, x, y, z, true);
    }

    @Override
    public boolean spawnWorldMob(Object levelObj, String id, double x, double y, double z) {
        return spawnMob(levelObj, id, x, y, z, false);
    }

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
    public void removeEntities(Object levelObj, String kind) {
        World world = (World) levelObj;
        Class<?> type =
                "item".equals(kind) ? EntityItem.class : creatureType(kind).getCreatureClass();
        for (Object entity : new ArrayList<Object>(world.loadedEntityList)) {
            if (type.isInstance(entity)) {
                removeEntity(world, (Entity) entity);
                spawnedMobs.remove(entity);
            }
        }
    }

    /** A 3x3 view of nine slots of a block entity's inventory, for the game's recipe matcher. */
    private static final class CraftingGrid extends InventoryCrafting {
        private final IInventory parent;
        private final int startSlot;

        CraftingGrid(IInventory parent, int startSlot) {
            super(null, 3, 3);
            this.parent = parent;
            this.startSlot = startSlot;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot < 9 ? parent.getStackInSlot(startSlot + slot) : null;
        }

        @Override
        public ItemStack getStackInRowAndColumn(int x, int y) {
            return x >= 0 && x < 3 && y >= 0 && y < 3 ? getStackInSlot(x + y * 3) : null;
        }

        @Override
        public ItemStack decrStackSize(int slot, int amount) {
            return parent.decrStackSize(startSlot + slot, amount);
        }

        @Override
        public void setInventorySlotContents(int slot, ItemStack stack) {
            parent.setInventorySlotContents(startSlot + slot, stack);
        }
    }

    @Override
    public Object blockOfItem(Object item) {
        Block block = Block.getBlockFromItem((Item) item);
        return block == null || block == Blocks.air ? null : block;
    }

    @Override
    public int levelBuildHeight(Object level) {
        return ((World) level).getHeight();
    }

    @Override
    public double playerYaw(Object player) {
        return ((EntityPlayer) player).rotationYaw;
    }

    @Override
    public double playerPitch(Object player) {
        return ((EntityPlayer) player).rotationPitch;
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
    public boolean placeItem(
            Object levelObj, double x, double y, double z, int face, Object stackObj) {
        World world = (World) levelObj;
        ItemStack stack = (ItemStack) stackObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block there = world.getBlock(blockX, blockY, blockZ);
        if (stack == null || stack.stackSize <= 0) return false;
        if (!GrugPartPlacement.replaceable(there)) return false;

        // The game places through a player, so a throwaway one holds a copy of one of the stack and
        // clicks the neighbour that the face of the cell touches.
        EntityPlayer placer =
                new EntityPlayer(world, new GameProfile(null, "grug")) {
                    @Override
                    public void addChatMessage(IChatComponent message) {}

                    @Override
                    public boolean canCommandSenderUseCommand(int level, String command) {
                        return false;
                    }

                    @Override
                    public ChunkCoordinates getCommandSenderPosition() {
                        return new ChunkCoordinates();
                    }
                };
        ItemStack held = stack.copy();
        held.stackSize = 1;
        placer.inventory.setInventorySlotContents(placer.inventory.currentItem, held);
        // A part item goes into the cell itself and its host's use export gets the given face.
        if (held.getItem() instanceof GrugItem1710
                && GrugPartPlacement.placeInCell(
                        ((GrugItem1710) held.getItem()).itemFileId,
                        world,
                        placer,
                        blockX,
                        blockY,
                        blockZ,
                        face)) {
            ItemStack left = placer.inventory.getCurrentItem();
            return left == null || left.stackSize <= 0;
        }
        int[][] steps = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        boolean used =
                held.tryPlaceItemIntoWorld(
                        placer,
                        world,
                        blockX - steps[face][0],
                        blockY - steps[face][1],
                        blockZ - steps[face][2],
                        face,
                        0.5F,
                        0.5F,
                        0.5F);
        return used && world.getBlock(blockX, blockY, blockZ) != there;
    }

    @Override
    public double breakSpeed(Object level, int x, int y, int z, double speed) {
        Block block = ((World) level).getBlock(x, y, z);
        return block instanceof GrugBlock
                ? ((GrugBlock) block).grugBreakSpeed((EntityPlayer) testPlayer(), speed)
                : speed;
    }

    @Override
    public int viewerCount(Object blockEntity) {
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null) return 0;
        int count = 0;
        for (Object candidate : server.getConfigurationManager().playerEntityList) {
            Container open = ((EntityPlayer) candidate).openContainer;
            if (open instanceof GrugContainer1710
                    && ((GrugContainer1710) open).blockInventory() == blockEntity) {
                count++;
            }
        }
        return count;
    }

    @Override
    public GrugPrimedBlocks primedBlocks() {
        return new GrugPrimedBlocks1710(this);
    }
}
