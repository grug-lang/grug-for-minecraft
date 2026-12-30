package net.grug.minecraft.forge1122;

import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookAdapter;
import net.grug.minecraft.core.GrugRecipeBookCache;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugModsDirectory;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBrewingStand;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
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
public class Forge1122Adapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {

    /** Recipes are registered once at startup, so the index is built once after that. */
    private GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(this, GrugRecipeIndex1122::build);
    }

    /** Drops an index a block's init built before the mods' recipes were registered. */
    public void recipesRegistered() {
        recipeBook = new GrugRecipeBookCache();
    }

    private static final String LOADER_NAME = "1.12.2-forge";

    /** 1.12.2's NBT, for the test-only block entity edits a test asks for. */
    private final GrugBlockEntityNbtAccess1122 blockEntityNbt = new GrugBlockEntityNbtAccess1122();

    /** The block names this loader's column of the canonical table holds. */
    private static final GrugVanillaBlocks.Loader BLOCKS = GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * Where a server-only run builds and stands: the test save's own player, as feet, the same
     * point the 1.7.10 leg uses. No client joins, so there is no player object to read it from.
     */
    static final double START_X = 37.5;

    static final double START_FEET_Y = 70.0;
    static final double START_Z = 24.5;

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

    private static boolean matches(ItemStack stack, Object itemObj, double damage) {
        return !stack.isEmpty()
                && stack.getItem() == itemObj
                && stack.getMetadata() == (int) damage;
    }

    private static List<EntityItem> itemsWithin(
            World world, double x, double y, double z, double radius) {
        List<EntityItem> found = new ArrayList<EntityItem>();
        for (Entity entity : world.loadedEntityList) {
            if (entity instanceof EntityItem
                    && !entity.isDead
                    && entity.getDistanceSq(x, y, z) <= radius * radius) {
                found.add((EntityItem) entity);
            }
        }
        return found;
    }

    /** The 3x3 crafting grid held in the nine slots from {@code start}, as the game reads one. */
    private static InventoryCrafting craftingMatrix(IInventory inventory, int start) {
        InventoryCrafting matrix =
                new InventoryCrafting(
                        new Container() {
                            @Override
                            public boolean canInteractWith(EntityPlayer player) {
                                return false;
                            }
                        },
                        3,
                        3);
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            matrix.setInventorySlotContents(i, inventory.getStackInSlot(start + i).copy());
        }
        return matrix;
    }

    /** The registry name, which starts with the namespace of the mod that registered the item. */
    @Override
    public String itemName(Object itemObj) {
        return String.valueOf(((Item) itemObj).getRegistryName());
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return ((Item) itemObj).getItemStackLimit();
    }

    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).provider.getDimension());
    }

    /** This version keeps a player's position at the feet. */
    @Override
    public Vec3 playerPosition(Object playerObj) {
        EntityPlayer player = (EntityPlayer) playerObj;
        return new Vec3(player.posX, player.posY, player.posZ);
    }

    /** The mobs a test spawned, which the next room build removes wherever they walked to. */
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
        ResourceLocation key = entityKey(id);
        Entity entity = key == null ? null : EntityList.createEntityByIDFromName(key, world);
        if (!(entity instanceof EntityLiving)) {
            return false;
        }
        entity.setLocationAndAngles(x, y, z, 0.0F, 0.0F);
        world.spawnEntity(entity);
        if (track) {
            spawnedMobs.add(entity);
        }
        return true;
    }

    /** A registry name, or the name a mob went by before 1.11, such as "PigZombie". */
    private static ResourceLocation entityKey(String id) {
        if (id.indexOf(':') >= 0) return new ResourceLocation(id);

        for (ResourceLocation key : EntityList.getEntityNameList()) {
            if (id.equals(EntityList.getTranslationName(key))) return key;
        }
        return null;
    }

    private static EnumCreatureType creatureType(String category) {
        // The game's enum holds AMBIENT between the passive and water categories.
        EnumCreatureType[] byCategory = {
            EnumCreatureType.MONSTER, EnumCreatureType.CREATURE, EnumCreatureType.WATER_CREATURE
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
        int players = world.playerEntities.size();
        int[] xs = new int[players];
        int[] zs = new int[players];
        // The spawner skips spectators, and a dead player's copy is skipped as GrugMobCap says.
        boolean[] skipped = new boolean[players];
        for (int i = 0; i < players; i++) {
            EntityPlayer player = world.playerEntities.get(i);
            xs[i] = (int) Math.floor(player.posX / 16.0D);
            zs[i] = (int) Math.floor(player.posZ / 16.0D);
            skipped[i] = player.isDead || player.isSpectator();
        }
        int chunks = GrugMobCap.eligibleChunks(xs, zs, skipped);
        // 289 is 17 squared, the game's MOB_COUNT_DIV.
        return GrugMobCap.cap(creatureType(category).getMaxNumberOfCreature(), chunks, 289);
    }

    @Override
    public void removeEntities(Object levelObj, String kind) {
        World world = (World) levelObj;
        Class<?> type =
                "item".equals(kind) ? EntityItem.class : creatureType(kind).getCreatureClass();
        for (Entity entity : new ArrayList<Entity>(world.loadedEntityList)) {
            // A mob that must persist is one countEntities skips, so it stays.
            boolean persistent =
                    !"item".equals(kind)
                            && entity instanceof EntityLiving
                            && ((EntityLiving) entity).isNoDespawnRequired();
            if (GrugMobCap.counted(persistent, type.isInstance(entity))) {
                remove(world, entity);
                spawnedMobs.remove(entity);
            }
        }
    }

    private static List<Item> itemsInRegistryOrder() {
        List<Item> items = new ArrayList<Item>();
        for (Item item : Item.REGISTRY) {
            // This version registers air as an item, which the older lists do not hold.
            if (item != Items.AIR) items.add(item);
        }
        return items;
    }

    @Override
    public int itemCount() {
        return itemsInRegistryOrder().size();
    }

    @Override
    public Object itemByIndex(int index) {
        List<Item> items = itemsInRegistryOrder();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    @Override
    public String itemModId(Object itemObj) {
        ResourceLocation name = Item.REGISTRY.getNameForObject((Item) itemObj);
        return name != null && "grug".equals(name.getNamespace()) ? "grug" : null;
    }

    @Override
    public String itemDisplayName(Object itemObj) {
        Item item = (Item) itemObj;
        return item.getItemStackDisplayName(new ItemStack(item));
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        return TileEntityFurnace.getItemBurnTime(new ItemStack((Item) itemObj, 1, damage));
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        return ((Item) itemObj).getContainerItem();
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        int count = 0;
        for (int slot = 0; slot < inventory.getSizeInventory(); slot++) {
            ItemStack stack = inventory.getStackInSlot(slot);
            if (!stack.isEmpty() && stack.getItem() == itemObj) count += stack.getCount();
        }
        return count;
    }

    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        if (getLiquid(levelObj, x, y, z) == null) return false;

        IBlockState state = ((World) levelObj).getBlockState(at(x, y, z));
        return state.getBlock() instanceof GrugBlock
                || state.getBlock().getMetaFromState(state) == 0;
    }

    @Override
    public String levelName(Object levelObj) {
        return GrugLevelKey.name("", ((World) levelObj).getWorldInfo().getWorldName());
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
        ((World) levelObj).spawnEntity((Entity) entityObj);
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        IInventory inventory = (IInventory) blockEntityObj;
        InventoryCrafting matrix = craftingMatrix(inventory, (int) startSlot);
        // With no matching recipe, CraftingManager.getRemainingItems hands back the grid's own
        // stacks, which would refill a slot that held one item, so ask for the container items.
        IRecipe recipe =
                CraftingManager.findMatchingRecipe(
                        matrix, ((TileEntity) blockEntityObj).getWorld());
        NonNullList<ItemStack> returned =
                recipe != null
                        ? recipe.getRemainingItems(matrix)
                        : ForgeHooks.defaultRecipeGetRemainingItems(matrix);
        for (int i = 0; i < matrix.getSizeInventory(); i++) {
            int slot = (int) startSlot + i;
            if (!inventory.getStackInSlot(slot).isEmpty()) inventory.decrStackSize(slot, 1);
            ItemStack back = returned.get(i);
            if (back.isEmpty()) continue;
            // The container takes the emptied slot, or drops on the block when ingredients remain.
            if (inventory.getStackInSlot(slot).isEmpty()) {
                inventory.setInventorySlotContents(slot, back);
            } else {
                World world = ((TileEntity) blockEntityObj).getWorld();
                net.minecraft.util.math.BlockPos pos = ((TileEntity) blockEntityObj).getPos();
                world.spawnEntity(
                        new EntityItem(
                                world, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, back));
            }
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        IInventory inventory = (IInventory) blockEntityObj;
        int total = 0;
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (matches(stack, itemObj, damage)) total += stack.getCount();
        }
        return total;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        IInventory inventory = (IInventory) world.getTileEntity(at(x, y, z));
        for (int i = 0; i < inventory.getSizeInventory(); i++) {
            ItemStack stack = inventory.removeStackFromSlot(i);
            if (!stack.isEmpty()) world.spawnEntity(new EntityItem(world, x, y, z, stack));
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
            if (matches(stack, itemObj, damage)) {
                int taken = Math.min(stack.getCount(), remaining);
                inventory.decrStackSize(i, taken);
                remaining -= taken;
            }
        }
        return amount - remaining;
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
        if (!(blockEntityObj instanceof IInventory)) return 0;
        IInventory inventory = (IInventory) blockEntityObj;
        int remaining = (int) amount;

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

        // Stacks that already hold the item fill first, then empty slots.
        for (boolean empty : new boolean[] {false, true}) {
            for (int i = offered.first(); i < end && remaining > 0; i++) {
                if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
                if (inventory.getStackInSlot(i).isEmpty() != empty) continue;
                remaining -=
                        (int)
                                insertItemIntoSlot(
                                        blockEntityObj, i, itemObj, damage, remaining, insert);
            }
        }
        return amount - remaining;
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        return ((IInventory) blockEntityObj).getStackInSlot((int) slot).getCount();
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        return stack.isEmpty() ? 0 : stack.getMetadata();
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((IInventory) blockEntityObj).getStackInSlot((int) slot);
        return stack.isEmpty() ? null : stack.getItem();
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
        EntityPlayer player = (EntityPlayer) playerObj;
        ItemStack stack = new ItemStack((Item) itemObj, count);
        if (!player.inventory.addItemStackToInventory(stack)) {
            player.dropItem(stack, false);
        }
    }

    @Override
    public boolean isOperator(Object playerObj) {
        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        return player.server.getPlayerList().canSendCommands(player.getGameProfile());
    }

    @Override
    public void makeOperator(Object playerObj) {
        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        player.server.getPlayerList().addOp(player.getGameProfile());
    }

    @Override
    public void removeOperator(Object playerObj) {
        EntityPlayerMP player = (EntityPlayerMP) playerObj;
        player.server.getPlayerList().removeOp(player.getGameProfile());
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new EntityItem((World) levelObj, x, y, z, (ItemStack) itemStackObj);
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        return new ItemStack((Item) itemObj, (int) count, (int) damage);
    }

    @Override
    public int maxItemStackCount() {
        // ItemStack's NBT keeps the count in one byte.
        return Byte.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        return ((EntityItem) itemEntityObj).getItem().getMetadata();
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return ((EntityItem) itemEntityObj).getItem().getCount();
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        try {
            return ObfuscationReflectionHelper.findField(EntityItem.class, "field_145804_b")
                    .getInt(itemEntityObj);
        } catch (IllegalAccessException e) {
            throw Grug.fatal("could not read an item entity's pickup delay", e);
        }
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        ((EntityItem) itemEntityObj).setPickupDelay(ticks);
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        for (EntityItem item : itemsWithin((World) levelObj, x, y, z, radius)) {
            return item;
        }
        return null;
    }

    @Override
    public Object createResourceLocation(String string) {
        return new ResourceLocation(string);
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        return ((ResourceLocation) resourceLocationObj).toString();
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        IInventory inventory = (IInventory) blockEntityObj;
        ItemStack stack = inventory.getStackInSlot((int) slot);
        if (!stack.isEmpty()) {
            stack.setCount(Math.max((int) count, 0));
            inventory.markDirty();
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        IInventory inventory = (IInventory) blockEntityObj;
        ItemStack stack = inventory.getStackInSlot((int) slot);
        if (!stack.isEmpty()) {
            stack.setItemDamage((int) damage);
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
        GrugBlockEntity tile = (GrugBlockEntity) blockEntityObj;
        InventoryCrafting matrix = craftingMatrix(tile, (int) startSlot);
        tile.setResultStack(CraftingManager.findMatchingResult(matrix, tile.getWorld()).copy());
    }

    /**
     * Runs a server world's tick as the server's own does, the scheduled updates and then the
     * entities, so that a test need not pay a frame for each.
     */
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
        }
        return ticks;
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
        // A y outside the world's height is refused. The call answers false for a block that was
        // already there too, so the block's presence is the check (#151).
        if (world.getBlockState(at(x, y, z)).getBlock() != block) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "place_block: the game did not put "
                            + blockName
                            + " at "
                            + at(x, y, z).getX()
                            + ", "
                            + at(x, y, z).getY()
                            + ", "
                            + at(x, y, z).getZ()
                            + ". A y outside this version's world height is refused.");
            return;
        }
        // A client's world skips the block's added hook, so the tile is initialized here.
        TileEntity tile = world.getTileEntity(at(x, y, z));
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    @Override
    public void explode(Object levelObj, double x, double y, double z, double power) {
        ((World) levelObj).createExplosion(null, x, y, z, (float) power, true);
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = ((EntityPlayer) playerObj).getHeldItemMainhand();
        return stack.isEmpty() ? null : stack.getItem();
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        inventory.setInventorySlotContents(
                inventory.currentItem,
                itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        ((EntityPlayer) playerObj).getHeldItemMainhand().setCount(count);
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isBlockPowered(at(x, y, z));
    }

    @Override
    public long getWorldTime(Object levelObj) {
        // getWorldTime is the day time the sky follows, which wraps and can stand still. This one
        // only counts up, which is what a test measuring a duration reads.
        return ((World) levelObj).getTotalWorldTime();
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        World world = (World) levelObj;
        // World.setTotalWorldTime is client-only, so a dedicated server sets it on the world info
        world.getWorldInfo().setWorldTotalTime(time);
        world.setWorldTime(time);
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
        Block block = ((World) levelObj).getBlockState(at(x, y, z)).getBlock();
        ResourceLocation name = block.getRegistryName();
        if (!"minecraft".equals(name.getNamespace())) {
            return name.toString();
        }
        return BLOCKS.canonicalName(name.getPath());
    }

    @Override
    public BlockDrop getBlockDrop(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        if (!isOutOfHeightLimit(world, pos.getY()) && !world.isBlockLoaded(pos, false)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(pos.getX() >> 4, pos.getZ() >> 4));
            return null;
        }
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        Item item = block.getItemDropped(state, world.rand, 0);
        int count = block.quantityDroppedWithBonus(0, world.rand);
        if (item == null || item == Items.AIR || count <= 0) return null;
        return new BlockDrop(item, count, block.damageDropped(state));
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        IBlockState state = ((World) levelObj).getBlockState(at(x, y, z));
        if (state.getBlock() instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) state.getBlock()).blockFileId);
        }
        if (state.getMaterial() == Material.WATER) return "minecraft:water";
        if (state.getMaterial() == Material.LAVA) return "minecraft:lava";
        return null;
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).isAirBlock(at(x, y, z));
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).getLightFor(EnumSkyBlock.BLOCK, at(x, y, z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        return ((World) levelObj).getLightFor(EnumSkyBlock.SKY, at(x, y, z));
    }

    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        return WorldEntitySpawner.canCreatureTypeSpawnAtLocation(
                EntityLiving.SpawnPlacementType.ON_GROUND, (World) levelObj, at(x, y, z));
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        return y < 0 || y >= ((World) levelObj).getHeight();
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
        for (Entity mob : spawnedMobs) {
            // What the mob sweep left stands outside the box, and goes wherever it is (#2066).
            remove(world, mob);
        }
        spawnedMobs.clear();
        // A player is not an EntityLiving, so the test player is never in the list.
        for (EntityLiving mob :
                world.getEntitiesWithinAABB(
                        EntityLiving.class, new AxisAlignedBB(x1, y1, z1, x2, y2, z2))) {
            remove(world, mob);
        }
    }

    @Override
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        return itemsWithin((World) levelObj, x, y, z, radius).size();
    }

    @Override
    public double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj) {
        int count = 0;
        for (EntityItem item : itemsWithin((World) levelObj, x, y, z, radius)) {
            if (item.getItem().getItem() == itemObj) count++;
        }
        return count;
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
        return ((IInventory) blockEntityObj).decrStackSize((int) slot, (int) amount).getCount();
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        if (blockEntityObj instanceof GrugBlockEntity) {
            GrugBlockEntity tile = (GrugBlockEntity) blockEntityObj;
            int removed = tile.getResultStack().splitStack((int) amount).getCount();
            if (removed > 0) tile.notifyOutputTaken(removed);
            return removed;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "take_crafting_result: "
                        + blockEntityObj.getClass().getName()
                        + " has no crafting result container.");
        return 0;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) return null;
        ItemStack stack = ((GrugBlockEntity) blockEntityObj).getResultStack();
        return stack.isEmpty() ? null : stack;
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
        IInventory inventory = (IInventory) blockEntityObj;
        Item item = (Item) itemObj;
        ItemStack stack = inventory.getStackInSlot((int) slot);
        int limit = new ItemStack(item, 1, (int) damage).getMaxStackSize();
        int room = 0;
        if (stack.isEmpty()) {
            room = limit;
        } else if (matches(stack, item, damage)) {
            room = limit - stack.getCount();
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack.isEmpty()) {
                inventory.setInventorySlotContents(
                        (int) slot, new ItemStack(item, add, (int) damage));
            } else {
                stack.grow(add);
                inventory.markDirty();
            }
        }
        return add;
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
        return true;
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        TileEntity tile = (TileEntity) blockEntityObj;
        tile.readFromNBT(tile.writeToNBT(new NBTTagCompound()));
    }

    /** A dedicated server has no client of its own to wait for. */
    void awaitLoaded(TileEntity loaded) {}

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
        EntityPlayer player = (EntityPlayer) playerObj;
        player.heal(player.getMaxHealth());
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        InventoryPlayer inventory = ((EntityPlayer) playerObj).inventory;
        inventory.clear();
        inventory.currentItem = 0;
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
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugRoomLight1122.sweep((World) levelObj, new int[] {minX, minY, minZ, maxX, maxY, maxZ});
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
        refuseWithoutAClient("TestTickContext.mining_crack");
        return false;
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
        if (refuseWithoutAClient("TestTickContext.block_selection")) return false;
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() == Blocks.AIR) return false;
        AxisAlignedBB box = state.getBoundingBox(world, pos);
        return pointX >= box.minX
                && pointX <= box.maxX
                && pointY >= box.minY
                && pointY <= box.maxY
                && pointZ >= box.minZ
                && pointZ <= box.maxZ;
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
        World world = (World) levelObj;
        net.minecraft.util.math.BlockPos pos = at(x, y, z);
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() instanceof GrugBlock) {
            GrugDisplayTicks.run(
                    ((GrugBlock) state.getBlock()).blockFileId,
                    world,
                    pos.getX(),
                    pos.getY(),
                    pos.getZ(),
                    new java.util.Random(seed)::nextFloat);
        }
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        throw unimplemented("captureScreenshot");
    }
}
