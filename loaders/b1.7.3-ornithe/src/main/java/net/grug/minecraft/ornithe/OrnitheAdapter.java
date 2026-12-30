package net.grug.minecraft.ornithe;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.core.GrugBlockIdCache;
import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugForcedNormalization;
import net.grug.minecraft.core.GrugGameKeyQueue;
import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugOperatorStatus;
import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookAdapter;
import net.grug.minecraft.core.GrugRecipeBookCache;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSide;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestCamera;
import net.grug.minecraft.core.GrugTestOrigin;
import net.grug.minecraft.core.GrugTestPlayerMove;
import net.grug.minecraft.core.GrugTestPlayerPin;
import net.grug.minecraft.core.GrugTestPlayerSnap;
import net.grug.minecraft.core.GrugTestScreens;
import net.grug.minecraft.core.GrugUseBlockFace;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugIdPool;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.GrugVanillaIds;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.GrugBlockEntityNbtAccess;
import net.grug.minecraft.ornithe.block.GrugBlocks;
import net.grug.minecraft.ornithe.block.GrugBoxRenderer;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.block.entity.GrugSavedDataPacket;
import net.grug.minecraft.ornithe.client.GrugClientPlayer;
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.grug.minecraft.ornithe.client.GrugScreen;
import net.grug.minecraft.ornithe.client.GrugScreenGeometry;
import net.grug.minecraft.ornithe.inventory.DummyCraftingInventory;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.grug.minecraft.ornithe.mixin.BlockDropInvoker;
import net.grug.minecraft.ornithe.mixin.ItemInHandRendererAccess;
import net.grug.minecraft.ornithe.mixin.SoundEngineAccess;
import net.grug.minecraft.ornithe.mixin.WorldRendererAccess;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ToastGui;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.world.RenderChunk;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobCategory;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.stat.achievement.AchievementStat;
import net.minecraft.stat.achievement.Achievements;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.chunk.storage.AlphaChunkStorage;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.core.api.util.NamespacedIdentifiers;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OrnitheAdapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {

    /** The item of {@code itemObj}, which is a block where the name resolved to one. */
    private static Item asItem(Object itemObj) {
        return itemObj instanceof Block
                ? new ItemStack((Block) itemObj, 1).getItem()
                : (Item) itemObj;
    }

    @Override
    public boolean appliesBlockDeclaration(String method) {
        return method.equals("BlockInitContext.set_harvest_tool")
                || method.equals("BlockInitContext.set_face_metadata");
    }

    /**
     * This loader's directory under {@code loaders/}, which names the screenshot references it
     * produces.
     */
    private static final String LOADER_NAME = "b1.7.3-ornithe";

    /**
     * This client as a player knows it, which the shared client code names when a mod the client
     * needs turns out to be missing (#1113): that code is shared with the Alpha loader, so it
     * cannot name this loader's client itself, just as it cannot name this loader's adapter.
     */
    public static final String CLIENT_NAME = "Beta 1.7.3";

    /**
     * This loader's column of the canonical vanilla block name table, so a mod naming a block gets
     * the same block here as it would on every other loader.
     */
    private static final GrugVanillaBlocks.Loader CANONICAL_BLOCKS =
            GrugVanillaBlocks.forLoader(LOADER_NAME);

    /** Block id to name, populated lazily: a reverse lookup scans every block field. */
    private final Map<Integer, String> blockNamesById = new HashMap<>();

    /**
     * The adapter for whichever process this is. Called from {@code GrugModLoader.init()}, which is
     * shared with the Alpha loader and so cannot name this loader's server adapter itself.
     */
    @GrugGenerated(
            "the choice is which process the game is, which a client run only ever picks one of")
    public static ModLoaderAdapter forCurrentEnvironment() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER
                ? new ServerOrnitheAdapter()
                : new ClientOrnitheAdapter();
    }

    private final GrugStacks stacks = new OrnitheStacksImpl(this);

    private final OrnitheWorldAccessImpl worldAccess = new OrnitheWorldAccessImpl(this);

    private final GrugEntityAccess entityAccess = new OrnitheEntityAccessImpl(this);

    @Override
    public GrugEntityAccess entityAccess() {
        return entityAccess;
    }

    /** Closes a player's screen: this client's own. The dedicated server overrides it. */
    protected void closeScreenOf(Object player) {
        MinecraftInstance.get().openScreen(null);
    }

    @Override
    public GrugStacks stacks() {
        return stacks;
    }

    @Override
    public net.grug.minecraft.core.GrugWorldAccess worldAccess() {
        return worldAccess;
    }

    /** The stack on the player's cursor, or null. */
    ItemStack cursorStackOf(PlayerEntity player) {
        return player.inventory.getCursorItem();
    }

    /** Puts {@code stack} itself on the player's cursor, or clears it for null. */
    void putCursorStack(PlayerEntity player, ItemStack stack) {
        player.inventory.setCursorItem(stack);
    }

    /** The id of the block BlockEntity.swap_in_block names, or -1 for a name nothing answers. */
    int swapBlockId(String name) {
        String path = name.contains(":") ? name.split(":", 2)[1] : name;
        if (path.equals("air")) {
            return 0;
        }
        Block block = resolveBlock(path);
        return block == null ? -1 : block.id;
    }

    /** Owes the joined clients a change this server made to a block. */
    void oweBlock(World world, int x, int y, int z) {
        blockSync.owe(x, y, z, getBlock(world, x, y, z));
    }

    @Override
    public File getGameDirectory() {
        return FabricLoader.getInstance().getGameDir().toFile();
    }

    @Override
    public File getGrugModsDirectory() {
        return GrugModLoader.getActiveGrugModsDir();
    }

    @Override
    public String getLoaderName() {
        return LOADER_NAME;
    }

    @Override
    public GrugSide getSide() {
        return GrugSide.CLIENT;
    }

    @Override
    public void logInfo(String message) {
        GrugModLoader.LOGGER.info(message);
    }

    @Override
    public void logError(String message) {
        // A contained mod err, and the sandbox's own report of it: the JNI layer clears whatever a
        // script threw and the script carries on, so this is where a failed script call surfaces.
        GrugModLoader.LOGGER.error(message);
    }

    // --- GUI & Inventory Methods ---

    @Override
    @GrugGenerated("client GUI glue: the screen and render glue are excluded")
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        // The player and builder types cannot be wrong because of a script, so cast directly.
        PlayerEntity player = (PlayerEntity) playerObj;
        Inventory inventory = (Inventory) blockEntityObj;
        BlockEntity blockEntity = (BlockEntity) blockEntityObj;
        GrugGuiBuilder builder = (GrugGuiBuilder) guiBuilderObj;

        GrugScreen.open(player, inventory, builder, blockEntity.x, blockEntity.y, blockEntity.z);
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        Inventory inv = (Inventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        for (int i = 0; i < matrix.getSize(); i++) {
            ItemStack stack = matrix.getItem(i);
            if (stack != null) {
                matrix.removeItem(i, 1);
                applyRecipeRemainder((BlockEntity) blockEntityObj, matrix, i, stack);
            }
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        Inventory inv = (Inventory) blockEntityObj;
        Item item = asItem(itemObj);
        int total = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == (int) damage)
                total += stack.size;
        }
        return total;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        BlockEntity be =
                world.getBlockEntity((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        Inventory inv = (Inventory) be;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null) {
                world.addEntity(new ItemEntity(world, x, y, z, stack));
                inv.setItem(i, null);
            }
        }
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        Inventory inv = (Inventory) blockEntityObj;
        Item item = asItem(itemObj);
        int remainingToExtract = (int) amount;
        for (int i = 0; i < inv.getSize() && remainingToExtract > 0; i++) {
            if (!GrugSlotAccess.isExtractable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getItem(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == (int) damage) {
                int extractFromSlot = Math.min(stack.size, remainingToExtract);
                inv.removeItem(i, extractFromSlot);
                remainingToExtract -= extractFromSlot;
            }
        }
        return amount - remainingToExtract;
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
        if (!(blockEntityObj instanceof Inventory)) {
            return 0;
        }
        Inventory inv = (Inventory) blockEntityObj;
        Item item = asItem(itemObj);
        int meta = (int) damage;
        int maxSize = new ItemStack(item, 1).getMaxSize();
        int remaining = (int) amount;

        // The reference tests ISidedInventory before it reads the size, so its furnace offers its
        // result slot from a horizontal side, its input slot from above and its fuel slot from
        // below, and its brewing stand offers its ingredient slot from above and its bottle slots
        // from every other side. Beta has no brewing stand, and its furnace is no sided inventory
        // here, but the port follows the reference so a caller sees the same answer on every
        // loader. Every other inventory takes the reference's size arms. GrugInsertSlots names the
        // rule.
        GrugInsertSlots offered;
        if (blockEntityObj instanceof FurnaceBlockEntity) {
            offered = GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, (int) fromSide);
        } else {
            offered = GrugInsertSlots.forSide(inv.getSize(), (int) fromSide);
        }

        // Top up existing stacks first, then use empty slots, like a player's inventory fills. A
        // block entity that declares a rule only has its insertable slots filled, which for an
        // inventory declaring none is all of them. With insert false the count that would fit is
        // answered and nothing is changed, which is how a caller asks whether the inventory has
        // room.
        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getItem(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == meta) {
                int room = maxSize - stack.size;
                if (room > 0) {
                    int add = Math.min(room, remaining);
                    if (insert) {
                        stack.size += add;
                    }
                    remaining -= add;
                }
            }
        }

        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            if (inv.getItem(i) == null) {
                int add = Math.min(maxSize, remaining);
                if (insert) {
                    ItemStack stack = new ItemStack(item, add);
                    stack.setDamage(meta);
                    inv.setItem(i, stack);
                }
                remaining -= add;
            }
        }

        return amount - remaining;
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        Inventory inv = (Inventory) blockEntityObj;
        ItemStack removed = inv.removeItem((int) slot, (int) amount);
        return removed != null ? removed.size : 0;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) return null;
        GrugBlockEntity gbe = (GrugBlockEntity) blockEntityObj;
        return gbe.getResultStack();
    }

    @Override
    public Object getStackItem(Object stackObj) {
        return ((ItemStack) stackObj).getItem();
    }

    @Override
    public double getStackDamage(Object stackObj) {
        return ((ItemStack) stackObj).getDamage();
    }

    @Override
    public double getStackCount(Object stackObj) {
        return ((ItemStack) stackObj).size;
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
        Inventory inv = (Inventory) blockEntityObj;
        Item item = asItem(itemObj);
        int meta = (int) damage;
        int maxSize = new ItemStack(item, 1).getMaxSize();
        ItemStack stack = inv.getItem((int) slot);
        int room;
        if (stack == null) {
            room = maxSize;
        } else if (stack.getItem() == item && stack.getDamage() == meta) {
            room = maxSize - stack.size;
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack == null) {
                ItemStack created = new ItemStack(item, add);
                created.setDamage(meta);
                inv.setItem((int) slot, created);
            } else {
                stack.size += add;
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
                gbe.notifyOutputTaken(removed.size);
                return removed.size;
            }
            return 0;
        }

        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                "take_crafting_result: reference result extraction is not implemented for this"
                        + " loader.");
        return 0;
    }

    @Override
    public double getInventorySize(Object blockEntityObj) {
        return ((Inventory) blockEntityObj).getSize();
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getItem((int) slot);
        return stack != null ? stack.size : 0;
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getItem((int) slot);
        // A stack of size 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model, so
        // it has no damage either.
        return (stack != null && stack.size > 0) ? stack.getDamage() : 0;
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getItem((int) slot);
        // A stack of size 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model.
        return (stack != null && stack.size > 0) ? stack.getItem() : null;
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        Inventory inv = (Inventory) blockEntityObj;
        ItemStack stack = inv.getItem((int) slot);
        if (stack != null) {
            if (count <= 0) inv.setItem((int) slot, null);
            else stack.size = (int) count;
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        ItemStack stack = ((Inventory) blockEntityObj).getItem((int) slot);
        if (stack != null) {
            stack.setDamage((int) damage);
        }
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        Inventory inv = (Inventory) blockEntityObj;
        // item() resolves a name with no matching Item to the block of that name, so a block can
        // arrive
        // here as well as an item.
        ItemStack stack =
                itemObj instanceof Item
                        ? new ItemStack((Item) itemObj, (int) count)
                        : new ItemStack((Block) itemObj, (int) count);
        inv.setItem((int) slot, stack);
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
        Inventory inv = (Inventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        ItemStack result = CraftingManager.getInstance().getResult(matrix);
        gbe.setResultStack(result != null ? result.copy() : null);
    }

    // --- World & Entity Methods ---

    @Override
    public void setEntityDeltaMovement(Object entityObj, double dx, double dy, double dz) {
        Entity entity = (Entity) entityObj;
        entity.velocityX = dx;
        entity.velocityY = dy;
        entity.velocityZ = dz;
    }

    @Override
    public Vec3 getEntityDeltaMovement(Object entityObj) {
        Entity entity = (Entity) entityObj;
        return new Vec3(entity.velocityX, entity.velocityY, entity.velocityZ);
    }

    @Override
    public Vec3 getEntityPosition(Object entityObj) {
        Entity entity = (Entity) entityObj;
        return new Vec3(entity.x, entity.y, entity.z);
    }

    @Override
    public void spawnEntity(Object levelObj, Object entityObj) {
        ((World) levelObj).addEntity((Entity) entityObj);
    }

    @Override
    public Object getBlockEntity(Object levelObj, double x, double y, double z) {
        return ((World) levelObj)
                .getBlockEntity((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /**
     * Whether this client's own chunk map holds a block entity at the position (#2107). The map is
     * read directly because {@code World.getBlockEntity} calls the chunk's lazy lookup, which makes
     * and registers a block entity for a block that has none, so the lookup would answer absent for
     * the stale tile this read exists to see.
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
        WorldChunk chunk = world.getChunkAt(posX >> 4, posZ >> 4);
        if (chunk == null) {
            return false;
        }
        net.minecraft.util.math.BlockPos key =
                new net.minecraft.util.math.BlockPos(posX & 15, posY, posZ & 15);
        return chunk.blockEntities.get(key) != null;
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        Block block = blockAt(world, posX, posY, posZ);
        if (block == null) return;
        int metadata = world.getBlockMetadata(posX, posY, posZ);

        // SurvivalInteractionManager's own order: the mining removes the block, which runs its
        // on_break, and afterMinedByPlayer drops what it yields after that.
        world.setBlock(posX, posY, posZ, 0);
        block.dropItems(world, posX, posY, posZ, metadata);
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    /**
     * Places a block and reports it when the game did not put it there.
     *
     * <p>The write can fail without anything going wrong visibly. This version's world is 128
     * blocks tall and {@code World.setBlock} returns false without writing for y at or above that,
     * and a chunk the client has not received swallows the write too. Both used to surface much
     * later as a fixture that had no block entity, which names the symptom rather than the cause.
     * Reading the block back is what turns the silent drop into an err naming the position that was
     * refused.
     *
     * <p>A write the game accepts and does not leave in place is reported the same way: the caller
     * asked for a block that is not there afterwards. See #151.
     */
    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        World world = (World) levelObj;
        String path = blockName.contains(":") ? blockName.split(":", 2)[1] : blockName;

        // air is the one name resolveBlock cannot answer, because this version has no air block to
        // resolve: air is the absence of one, block id 0. Placing it is how a test removes a block,
        // so it skips the lookup and is placed like any other block.
        int blockId = 0;
        if (!path.equals("air")) {
            // The canonical name table already answers under the name this loader spells a block
            // with, so resolveBlock is the whole lookup. See #58.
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
            blockId = targetBlock.id;
        }

        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        // setBlock is the engine's notifying write: after the chunk write it tells the world's
        // listeners and updates the six neighbours, which is what makes pumped water reflow and
        // queues the change for a joined client. setBlockQuietly alone did neither.
        //
        // The write answers whether it changed the block, which is what the open batch accumulates:
        // a write that changes nothing needs no light recomputed, and the batch's settle covers
        // the cells its writes did change. See GrugLightBatch and beginBatch below.
        GrugLightBatch.wrote(world.setBlock(posX, posY, posZ, blockId), posX, posY, posZ);

        // A placement that reports false because the block was already there is not a failure,
        // so the block's presence is the check rather than the return value.
        if (world.getBlock(posX, posY, posZ) != blockId) {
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
        // The notifying write told the world's listeners, which queues the change for a joined
        // client and marks a client's own chunk for compiling again. See #1078.
        // The client and the server share this loader's world, so the block is there, but the
        // settle wait still has to be told that a frame has to see it. See #804.
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    /**
     * Brings the room's sky and block light to the one field its blocks define, and rebuilds the
     * sections whose baked brightness that changed. Only a client reaches this method: {@link
     * ServerOrnitheAdapter#relightRoom} overrides it to settle the light alone, which is what keeps
     * a server from loading the client's rebuild, {@link OrnitheRoomRemeshClient}.
     *
     * <p>A write's light update carries the cell's brightness to the cells around it, and each
     * update starts from the field the earlier writes left, so the field a room ends with depends
     * on the order the writes were made, and that order differs between runs and between this
     * client and a server: the same room has held a wall one or two levels darker in one run than
     * in the next, which is the scatter of #1580. The sweep is what makes the field a function of
     * the blocks alone, and the rebuild is what makes the mesh a function of that field. See {@link
     * OrnitheRoomLight}.
     */
    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        OrnitheRoomLight.settle((World) levelObj, minX, minY, minZ, maxX, maxY, maxZ);
        OrnitheRoomRemeshClient.remesh(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * Starts a batch whose light this version's mixin defers, and whose changed cells the
     * placements accumulate. See {@link GrugLightBatch} and {@code WorldBatchLightMixin}.
     *
     * <p>Without the batch every write queues its own light update, and a room built over untouched
     * terrain queues so many that the engine's flood does not finish inside one call (#1956).
     */
    @Override
    public void beginBatch(Object levelObj) {
        GrugLightBatch.begin();
    }

    /**
     * Settles the box the batch changed, which is the clear's area as well as the room's: the same
     * sweep {@link #relightRoom} runs, over the cells the writes actually changed.
     *
     * <p>The flag has to be down first, because the sweep queues light through the method the mixin
     * makes a no-op while a batch is open. A batch that changed nothing settles nothing, which is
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

    /**
     * The name this loader spells a canonical block name with, which is what {@link #resolveBlock}
     * has to be given.
     *
     * <p>Most blocks are spelled the same on every loader, so the table usually answers nothing and
     * the name a mod wrote is what this loader wants. Where Minecraft renamed the block, the table
     * says what this loader calls it now.
     */
    private static String localName(String canonicalName) {
        return CANONICAL_BLOCKS.localName(canonicalName);
    }

    @Override
    public long getWorldTime(Object levelObj) {
        return ((World) levelObj).getTime();
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        World world = (World) levelObj;
        world.setTime(time);
        // The darkness is a field the world refreshes on its own tick, so a capture before that
        // tick would draw with the old hour's value: this refreshes it at once, as buildTestBox
        // does.
        world.initAmbientDarkness();
    }

    @Override
    public int nextRandomInt(Object levelObj, int bound) {
        return ((World) levelObj).random.nextInt(bound);
    }

    @Override
    public double nextRandomFloat(Object levelObj) {
        return ((World) levelObj).random.nextFloat();
    }

    @Override
    public double nextRandomGaussian(Object levelObj) {
        return ((World) levelObj).random.nextGaussian();
    }

    @Override
    public void explode(Object levelObj, double x, double y, double z, double power) {
        ((World) levelObj).explode(null, x, y, z, (float) power);
    }

    @Override
    public Vec3 playerPosition(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        return new Vec3(player.x, player.shape.minY, player.z);
    }

    @Override
    public double playerYaw(Object playerObj) {
        return ((PlayerEntity) playerObj).yaw;
    }

    @Override
    public double playerPitch(Object playerObj) {
        return ((PlayerEntity) playerObj).pitch;
    }

    @Override
    public void setPlayerRotationForTest(double yaw, double pitch) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        player.yaw = (float) yaw;
        player.pitch = (float) pitch;
        player.lastYaw = (float) yaw;
        player.lastPitch = (float) pitch;
    }

    @Override
    public boolean placedSupportedForTest() {
        return true;
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = ((PlayerEntity) playerObj).inventory.getSelectedItem();
        return (stack != null) ? stack.getItem() : null;
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        ItemStack stack = itemObj == null ? null : stackOf(itemObj, 1);
        player.inventory.setItem(player.inventory.selectedSlot, stack);
    }

    // item() resolves a name with no matching Item to the block of that name, so a block can arrive
    // wherever an item does.
    private static ItemStack stackOf(Object itemObj, int count) {
        return itemObj instanceof Item
                ? new ItemStack((Item) itemObj, count)
                : new ItemStack((Block) itemObj, count);
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        Inventory inventory = ((PlayerEntity) playerObj).inventory;
        Item item = stackOf(itemObj, 1).getItem();
        int count = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack != null && stack.getItem() == item) count += stack.size;
        }
        return count;
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        // The hand holds the stack, because replace_held_item reads its count before shrinking it.
        ((PlayerEntity) playerObj).inventory.getSelectedItem().size = count;
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Inventory inventory = player.inventory;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, null);
        }
        player.inventory.selectedSlot = 0;
    }

    @Override
    public void healOf(Object playerObj) {
        // Beta 1.7.3 has no maximum to ask for: 20 is the health the HUD draws as ten hearts, and
        // heal clamps to whatever maximum the player has.
        ((PlayerEntity) playerObj).heal(20);
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = ((PlayerEntity) playerObj).inventory.getSelectedItem();
        return stack == null ? 0.0 : stack.size;
    }

    /**
     * The items this loader lists, in item id order, built once because the list never changes.
     * Item id 0 is OSL's air block item: OSL gives the air block id 0, and the game gives every
     * block a block item at the block's id. No item list offers air (1.20.6 skips Items.AIR), so
     * the list starts at the first real item.
     */
    private List<Item> itemsByIdCache = null;

    private List<Item> itemsById() {
        if (itemsByIdCache == null) {
            List<Item> items = new ArrayList<>();
            for (int id = 1; id < Item.BY_ID.length; id++) {
                Item item = Item.BY_ID[id];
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
     * The item's translation key, which is this version's name for it: Beta predates registry keys,
     * and the item's own name is what the item list and the name lookup here already match on. Both
     * sides of a give compute it with this method, so the names match even though the two item
     * lists can index the same item differently.
     */
    @Override
    @GrugGenerated(
            "the joined-client give (#1099): only the multiplayer job launches a client joined to a"
                    + " server, and the server that applies its give, so a run the coverage"
                    + " gate counts never names an item and gives it to its own player")
    public String itemName(Object itemObj) {
        if (itemObj instanceof Block) {
            // getItemFromRegistry answers the block itself when no item carries its name, so a
            // block is named through the item the game keeps for it, as any other item is.
            Item blockItem = itemForBlock((Block) itemObj);
            return blockItem == null ? null : blockItem.getTranslationKey();
        }
        return asItem(itemObj).getTranslationKey();
    }

    /** The item the game keeps for a block at {@code block.id}, or null where the game has none. */
    @GrugGenerated(
            "the out-of-range guard: the game keeps every block id inside Item.BY_ID, so a run"
                    + " only ever reaches the array's own null entry")
    private static Item itemForBlock(Block block) {
        int blockId = block.id;
        return blockId >= 0 && blockId < Item.BY_ID.length ? Item.BY_ID[blockId] : null;
    }

    @Override
    @GrugGenerated("asks the game which item is a grug mod's: a unit test has no game")
    public String itemModId(Object itemObj) {
        if (itemObj instanceof Block) {
            // The block getItemFromRegistry answers where no item carries its name belongs to the
            // grug mod when grug declared it, and to the game otherwise.
            return itemObj instanceof GrugBlock ? "grug" : null;
        }
        Item item = asItem(itemObj);
        if (item instanceof GrugItem) {
            return "grug";
        }
        int id = item.id;
        if (id < Block.BY_ID.length && Block.BY_ID[id] instanceof GrugBlock) {
            return "grug";
        }
        return null;
    }

    @Override
    @GrugGenerated("asks the game for an item's own name: a unit test has no game")
    public String itemDisplayName(Object itemObj) {
        if (itemObj instanceof Block) {
            // The default tooltip answers this name, and a block handle reaches it here, so it is
            // named through the item the game keeps for it.
            Item blockItem = itemForBlock((Block) itemObj);
            return blockItem == null ? null : blockItem.getDisplayName();
        }
        return asItem(itemObj).getDisplayName();
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return asItem(itemObj).getMaxStackSize();
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        if (itemObj instanceof Block) {
            // getItemFromRegistry answers the block itself when no item carries its name, and a
            // block is not an item here, so it is not a fuel either.
            return 0;
        }
        return FurnaceFuel.of(new ItemStack((Item) itemObj, 1, damage));
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        if (itemObj instanceof Block) {
            // getItemFromRegistry answers the block itself when no item carries its name, and a
            // block is not an item here, so it leaves no item behind.
            return null;
        }
        return asItem(itemObj).getRecipeRemainder();
    }

    /**
     * The furnace's own fuel value for a stack, which Beta names {@code getFuelTime} in development
     * and {@code m_22435140} at runtime. The method is private, so it is found among the class's
     * declared methods by its one {@code ItemStack} parameter and its int answer, which holds
     * whatever name the running game carries (#2429).
     */
    private static final class FurnaceFuel {
        private static final Method METHOD = method();

        @GrugGenerated(
                "FurnaceBlockEntity has exactly one (ItemStack)int method, so the fatal cannot"
                        + " fire")
        private static Method method() {
            for (Method method : FurnaceBlockEntity.class.getDeclaredMethods()) {
                if (method.getReturnType() == int.class
                        && method.getParameterCount() == 1
                        && method.getParameterTypes()[0] == ItemStack.class) {
                    method.setAccessible(true);
                    return method;
                }
            }
            throw Grug.fatal("FurnaceBlockEntity has no (ItemStack)int method");
        }

        @GrugGenerated("reflection: the method is accessible, so its catch cannot fire")
        static int of(ItemStack stack) {
            try {
                return (Integer) METHOD.invoke(new FurnaceBlockEntity(), stack);
            } catch (ReflectiveOperationException e) {
                throw Grug.fatal("FurnaceBlockEntity's fuel lookup failed", e);
            }
        }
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
        giveItemToPlayer((PlayerEntity) playerObj, itemObj, count);
    }

    /**
     * Adds the stack to the player's inventory, dropping whatever does not fit at their feet. Beta
     * has no give command and its client is the server in singleplayer, so the inventory write is
     * the give.
     */
    @GrugGenerated("the null-player arm: a run gives to the player it just cleared")
    private void giveItemToPlayer(PlayerEntity player, Object item, int count) {
        if (player == null) return;
        ItemStack stack = stackOf(item, count);
        // Beta's addItem returns true as soon as any part of the stack fits, and leaves the rest in
        // stack.size. The return value does not say whether all of it fit, so the remainder is
        // dropped whatever the add answered, as the reference does.
        player.inventory.addItem(stack);
        if (stack.size > 0) {
            player.dropItem(stack, false);
        }
    }

    @Override
    @GrugGenerated("the no-player arm: a run reads the cursor of the player it just cleared")
    public Object carriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return null;
        ItemStack stack = player.inventory.getCursorItem();
        return stack == null ? null : stack.getItem();
    }

    @Override
    @GrugGenerated("the no-player arm: a run sets the cursor of the player it just cleared")
    public void setCarriedItem(Object itemObj) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.setCursorItem(itemObj == null ? null : new ItemStack(asItem(itemObj)));
    }

    @Override
    @GrugGenerated("the no-player arm: a run clears the cursor of the player it just cleared")
    public void deleteCarriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.setCursorItem(null);
    }

    @Override
    public boolean hasSound(String path) {
        SoundEngineAccess engine = (SoundEngineAccess) MinecraftInstance.get().soundEngine;
        return engine.grug$sounds().getRandom(path) != null;
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        MinecraftInstance.get().soundEngine.play(path, (float) volume, (float) pitch);
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.hasNeighborSignal(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    public String getBlock(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return blockName(
                world.getBlock((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
    }

    @Override
    public BlockDrop getBlockDrop(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        // A block read loads the chunk it names, and this call must not change the world to answer.
        // A position outside this version's 128-high world names no block without touching a
        // chunk, so it keeps the empty answer every loader gives it, and only a position inside the
        // world whose chunk is absent is refused.
        if (!isOutOfHeightLimit(world, posY)
                && !world.getChunkSource().hasChunk(posX >> 4, posZ >> 4)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(posX >> 4, posZ >> 4));
            return null;
        }
        Block block = blockAt(world, posX, posY, posZ);
        if (block == null) {
            return null;
        }
        int metadata = world.getBlockMetadata(posX, posY, posZ);

        // BuildCraftBlockUtil.getItemStackFromBlock's order: the item id first and the quantity
        // second, each drawing the world's random where the block's own drop does, then the
        // damage. dropItems draws the quantity first and one item id per unit, which is neither
        // the reference's order nor its one stack, so it is not used.
        int itemId = block.getDropItem(metadata, world.random);
        int count = block.getBaseDropCount(world.random);
        int damage = ((BlockDropInvoker) (Object) block).grug$getDropItemMetadata(metadata);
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
        Item item = GrugLinkArms.tableEntry(Item.BY_ID, itemId);
        return item == null ? null : new BlockDrop(item, count, damage);
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        // This version's still and flowing liquid blocks share their material, so the material is
        // what names the liquid and the block id cannot tell a flowing water from a still one
        // without naming an id (#1626).
        //
        // The material comes from the table entry, not from World.getMaterial, which dereferences
        // the entry with no null check. A world whose mod set dropped a block gives an id with no
        // entry, and the quarry now asks for a liquid in every cell of its box, so the game would
        // throw out of the host call instead of answering that the cell holds no liquid (#1943).
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        int id = world.getBlock(posX, posY, posZ);
        // The bounds and the null guard live in GrugLinkArms.tableEntry, whose unit test
        // covers every index the table can be asked for, so the coverage gate sees them.
        Block block = GrugLinkArms.tableEntry(Block.BY_ID, id);
        if (block == null) {
            return null;
        }
        if (block instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) block).blockFileId);
        }
        Material material = block.material;
        if (material == Material.WATER) {
            return "minecraft:water";
        }
        if (material == Material.LAVA) {
            return "minecraft:lava";
        }
        return null;
    }

    /**
     * Answers with {@code TilePump.isPumpableLiquid}'s rule (#2035): the block is a liquid by
     * {@link #getLiquid}'s definition, and its metadata is 0.
     *
     * <p>Beta keeps a source block's metadata at 0 while a liquid that only flows carries its decay
     * there, so a spread or falling liquid answers false. Converting a flowing block back into a
     * source keeps its metadata, as this version's {@code FlowingLiquidBlock} does, so a still
     * block that never settled to 0 answers false too, which is the reference's own answer for the
     * same metadata on 1.2.5. A block of any id whose material is water's or lava's and whose
     * metadata is 0 is a source, which is the same liquid definition {@link #getLiquid} uses rather
     * than a second one.
     */
    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        Block block = GrugLinkArms.tableEntry(Block.BY_ID, world.getBlock(posX, posY, posZ));
        if (block == null) {
            return false;
        }
        if (block instanceof GrugBlock) {
            return GrugDeclarations.liquidOf(((GrugBlock) block).blockFileId) != null;
        }
        Material material = block.material;
        if (material != Material.WATER && material != Material.LAVA) {
            return false;
        }
        return world.getBlockMetadata(posX, posY, posZ) == 0;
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
     * The ids the room check resolved, so the two names a room is built from are resolved once for
     * the whole room rather than once per cell. The check runs on every tick of a test that waits
     * for the room it built to settle, and resolving a name here scans the mod's declarations and
     * then the game's block fields, which is seconds per tick per cell (#1956).
     */
    private final GrugBlockIdCache roomBlockIds = new GrugBlockIdCache();

    /**
     * Whether the cell holds the block {@link #placeBlock} would put there for the name. The room
     * is left in place when every cell answers true, so the clear writes nothing and the batch has
     * no cell to settle.
     */
    @Override
    public boolean isBlock(Object levelObj, double x, double y, double z, String blockName) {
        World world = (World) levelObj;
        return world.getBlock((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                == roomBlockIds.idOf(blockName, this::blockIdOf);
    }

    /**
     * The id {@link #placeBlock} would put down for the name. The room check this answers only asks
     * with the names it builds the room from, which always resolve, so the -1 arm has no test that
     * can reach it.
     */
    @GrugGenerated("an unknown name: the room check only asks with stone and torch, which resolve")
    private int blockIdOf(String blockName) {
        String path = blockName.contains(":") ? blockName.split(":", 2)[1] : blockName;
        Block block = resolveBlock(path);
        return block == null ? -1 : block.id;
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getBlock((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) == 0;
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        // This version's world is 128 blocks tall and has no limit a world can set.
        return y < 0 || y >= 128;
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getLight(
                LightType.BLOCK, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getLight(
                LightType.SKY, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /**
     * {@code NaturalSpawner.isValidSpawnPos} for a category whose spawnable material is not water,
     * which is every hostile one. It is private, so its test is repeated here from the decompiled
     * 1.7.3 class: a solid block below, no solid block and no liquid in the space, and no solid
     * block above it. The SafeSquares 1.2.0 checker calls exactly this method for {@code
     * SpawnGroup.MONSTER}, so a block that is neither solid nor a liquid (a torch, tall grass, a
     * rail, a snow layer, fire) keeps the space, as that check has it.
     */
    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        return world.isSolidBlock(bx, by - 1, bz)
                && !world.isSolidBlock(bx, by, bz)
                && !world.getMaterial(bx, by, bz).isLiquid()
                && !world.isSolidBlock(bx, by + 1, bz);
    }

    /** The mobs {@link #spawnMob} added, which the next room build removes with the items. */
    protected final java.util.List<Entity> spawnedMobs = new java.util.ArrayList<>();

    /** The game's category of a mod-facing name, in {@code GrugMobCap.CATEGORIES} order. */
    private static MobCategory mobCategory(String category) {
        return MobCategory.values()[GrugMobCap.indexOf(category)];
    }

    /** {@code World.getEntityCount} of the category's class, which is what the spawner counts. */
    @Override
    public int countMobs(Object levelObj, String category) {
        return ((World) levelObj).getEntityCount(mobCategory(category).getType());
    }

    /**
     * {@code getCap() * mobSpawningChunks.size() / 256}, the spawner's own bound: its chunk set is
     * every chunk within 8 of a player's chunk.
     */
    @Override
    public int getMobCap(Object levelObj, String category) {
        World world = (World) levelObj;
        // The client's dimension change leaves its previous copy of the player in this list, no
        // longer alive: Minecraft.setWorld spawns it into the new world and then loadPlayer spawns
        // it a second time, and Minecraft.respawnPlayer removes it once, so a run that travelled
        // has one entry the server's own spawner never sees. A removed player is not a spawn
        // anchor, and counting it widens the overlay's cap by its own 17x17 chunks (#2242). The
        // server's list never holds that copy, so only the joined client's answer changes. This
        // generation marks the copy removed rather than dead, and MobEntity's dead field is
        // protected, so isAlive() is the read.
        int n = world.players.size();
        int[] xs = new int[n];
        int[] zs = new int[n];
        boolean[] dead = new boolean[n];
        for (int i = 0; i < n; i++) {
            PlayerEntity player = (PlayerEntity) world.players.get(i);
            xs[i] = MathHelper.floor(player.x / 16.0);
            zs[i] = MathHelper.floor(player.z / 16.0);
            dead[i] = dead(player);
        }
        return GrugMobCap.cap(
                GrugMobCap.indexOf(category), GrugMobCap.eligibleChunks(xs, zs, dead));
    }

    /**
     * Whether the joined client's level counts this player as dead, which keeps the stale copy a
     * dimension change leaves out of the spawn anchors. {@code Minecraft.setWorld} and {@code
     * loadPlayer} add the player to the new level's list twice and {@code World.removeEntity}
     * removes only one reference, so the removed copy stays in that client's {@code world.players},
     * where the mob cap overlay's HUD pass does read it (#2242, #2243).
     */
    @GrugGenerated(
            "the removed copy stays in the joined client's players list and the mob cap overlay"
                    + " reads it, but a joined client uploads no coverage data")
    private static boolean dead(PlayerEntity player) {
        return !player.isAlive();
    }

    /**
     * Every entity of the category in the world's own list, in a list that is safe to remove from.
     */
    protected List<Entity> entitiesOf(World world, String kind) {
        Class<?> type = "item".equals(kind) ? ItemEntity.class : mobCategory(kind).getType();
        List<Entity> mobs = new ArrayList<>();
        for (Object entity : new ArrayList<Object>(world.entities)) {
            if (type.isInstance(entity)) {
                mobs.add((Entity) entity);
            }
        }
        return mobs;
    }

    /**
     * Removes one entity the way a dead one leaves the world's own update: dead, out of its chunk
     * and out of the loaded list.
     *
     * <p>A dedicated server overrides this with the game's own removal, {@code
     * World.removeEntityNow}, which also reaches {@code World.notifyEntityRemoved} and so clears
     * {@code ServerWorld.entitiesById} and the entity tracker entry (#3056). The client has no such
     * method, and nothing there reads either map.
     */
    protected void removeEntity(World world, Entity entity) {
        entity.remove();
        world.getChunk((int) Math.floor(entity.x), (int) Math.floor(entity.z)).removeEntity(entity);
        world.entities.remove(entity);
    }

    /**
     * Removes the entities the way the item sweep removes items: dead, out of the chunk and the
     * list.
     */
    @Override
    public void removeEntities(Object levelObj, String kind) {
        World world = (World) levelObj;
        for (Entity mob : entitiesOf(world, kind)) {
            removeEntity(world, mob);
            spawnedMobs.remove(mob);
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
        Entity entity = Entities.createSilently(id, world);
        if (!(entity instanceof MobEntity)) {
            return false;
        }
        entity.setPositionAndAngles(x, y, z, 0.0F, 0.0F);
        world.addEntity(entity);
        if (track) {
            spawnedMobs.add(entity);
        }
        return true;
    }

    @Override
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        int count = 0;
        // The game's box query, the same one clear_item_entities removes from, so an item a chunk
        // still holds is counted rather than hidden from the world's own list (#427).
        for (ItemEntity item :
                world.getEntitiesOfType(
                        ItemEntity.class,
                        Box.of(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            if (dx * dx + dy * dy + dz * dz <= radiusSquared) {
                count++;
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
        for (ItemEntity item :
                world.getEntitiesOfType(
                        ItemEntity.class,
                        Box.of(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            if (item.item.getItem() == itemObj && dx * dx + dy * dy + dz * dz <= radiusSquared) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        world.updateNeighbors((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), 0);
    }

    @GrugGenerated(
            "block names: an out-of-range id, a grug block with no data and the reflection fallback"
                    + " all cannot be forced from a headless test")
    String blockName(int id) {
        if (id == 0) {
            return "minecraft:air";
        }

        String cached = blockNamesById.get(id);
        if (cached != null) {
            return cached;
        }

        String name = "minecraft:unknown";
        Block block = (id >= 0 && id < Block.BY_ID.length) ? Block.BY_ID[id] : null;

        if (block instanceof GrugBlock) {
            GrugBlock grugBlock = (GrugBlock) block;
            net.grug.minecraft.grug.GrugBlockData data =
                    GrugDeclarations.blockDataByFileId.get(grugBlock.blockFileId);
            if (data != null) {
                name = data.id;
            }
        } else if (block != null) {
            // Vanilla blocks have no registry on this version, so the name has to come back out of
            // the static fields that resolveBlock searches going the other way. The field name is
            // then mapped through the canonical table so a mod sees the same name it would on any
            // other loader, rather than this loader's own spelling of the block.
            for (Field field : Block.class.getFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        && Block.class.isAssignableFrom(field.getType())) {
                    try {
                        if (field.get(null) == block) {
                            name =
                                    canonicalName(
                                            GrugVanillaNames.of(field).toLowerCase(Locale.ROOT));
                            break;
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        }

        blockNamesById.put(id, name);
        return name;
    }

    @GrugGenerated("block resolution: a no-match fallback cannot be forced")
    private Block resolveBlock(String path) {
        Block targetBlock = null;

        // 1. Try resolving custom Grug blocks
        for (Map.Entry<String, net.grug.minecraft.grug.GrugBlockData> entry :
                GrugDeclarations.declaredBlocks.entrySet()) {
            if (entry.getKey().endsWith(":" + path) || entry.getKey().equals(path)) {
                Long fileId =
                        GrugDeclarations.blockDataByFileId.entrySet().stream()
                                .filter(e -> e.getValue().id.equals(entry.getKey()))
                                .map(Map.Entry::getKey)
                                .findFirst()
                                .orElse(null);

                if (fileId != null) {
                    for (Block block : Block.BY_ID) {
                        if (block instanceof GrugBlock
                                && ((GrugBlock) block).blockFileId == fileId) {
                            targetBlock = block;
                            break;
                        }
                    }
                }
            }
        }

        // 2. Try resolving Vanilla blocks via reflection, under the name this loader spells the
        // canonical name with. A grug block keeps its own name, so the table only ever sees a
        // vanilla one: step 1 has already looked for it under the name the script wrote.
        if (targetBlock == null) {
            String vanillaPath = localName(path);
            for (Field field : Block.class.getFields()) {
                if (Modifier.isStatic(field.getModifiers())
                        && Block.class.isAssignableFrom(field.getType())) {
                    String fieldName = GrugVanillaNames.of(field);
                    if (fieldName.equalsIgnoreCase(vanillaPath)
                            || fieldName
                                    .replace("_", "")
                                    .equalsIgnoreCase(vanillaPath.replace("_", ""))) {
                        try {
                            targetBlock = (Block) field.get(null);
                            break;
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }

        return targetBlock;
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((BlockEntity) blockEntityObj).world;
    }

    @Override
    @GrugGenerated(
            "the round trip's error answers need a missing level or player, an exhausted id pool or"
                + " a corrupted read-back, none of which a run can force; the grug test asserts the"
                + " id it answers")
    public long highBlockRoundTrip() {
        net.minecraft.world.World world = (net.minecraft.world.World) getLevel();
        Vec3 origin = getTestOrigin();
        if (world == null || origin == null) {
            return roundTripError("There is no level and test player to test with yet.");
        }
        int x = (int) Math.floor(origin.x());
        int y = (int) Math.floor(origin.y());
        int z = (int) Math.floor(origin.z());

        // Every low id is taken for the length of the call, so only a search that continues above
        // 255 has an id to hand out. Any item marks an id as taken.
        List<Integer> standIns = new ArrayList<>();
        for (int id = GrugBlocks.START_BLOCK_ID; id <= GrugBlocks.LAST_BLOCK_ID; id++) {
            if (Block.BY_ID[id] == null && Item.BY_ID[id] == null) {
                Item.BY_ID[id] = Item.STICK;
                standIns.add(id);
            }
        }
        try {
            GrugIdPool pool = GrugBlocks.blockIdPool();
            if (pool.remaining() < 1) {
                return roundTripError("the block id search found no free id above 255.");
            }
            int highId = pool.take();
            int before = world.getBlock(x, y, z);
            int beforeMetadata = world.getBlockMetadata(x, y, z);
            // The constructor puts the block into the game's tables, which is all a chunk needs.
            new Block(highId, Material.STONE) {};
            try {
                world.setBlock(x, y, z, highId);
                int placed = world.getBlock(x, y, z);
                int readBack = saveAndLoadBlock(world, x, y, z);
                if (placed != highId || readBack != highId) {
                    return roundTripError(
                            "block id "
                                    + highId
                                    + " was placed as "
                                    + placed
                                    + " and came back "
                                    + readBack
                                    + " after the chunk's save and load.");
                }
                if (!arrowStaysStuck(world, x + 3, y, z, highId)) {
                    return roundTripError(
                            "an arrow stuck in block id "
                                    + highId
                                    + " came loose after its save and load.");
                }
                world.setBlockWithMetadata(x, y, z, before, beforeMetadata);
                if (savedChunk(world, x, y, z).contains("Add")) {
                    return roundTripError(
                            "the chunk still saves high bits after its only block above 255 was"
                                    + " replaced.");
                }
                return highId;
            } catch (IOException e) {
                return roundTripError(e.toString());
            } finally {
                world.setBlockWithMetadata(x, y, z, before, beforeMetadata);
                Block.BY_ID[highId] = null;
            }
        } finally {
            for (int id : standIns) {
                Item.BY_ID[id] = null;
            }
        }
    }

    @GrugGenerated("only reached when the round trip fails, which a passing run cannot force")
    private static long roundTripError(String why) {
        Grug.hostFunctionErrorHappened(
                Grug.statePtr, "TestTickContext.high_block_round_trip: " + why);
        return -1L;
    }

    /**
     * Shoots an arrow down into the block at this cell, saves and loads it, and says whether the
     * loaded arrow is still stuck after a tick. The arrow is never spawned into the level.
     */
    @GrugGenerated(
            "its false answers need a refused placement or a broken arrow save or load, which a"
                    + " passing run cannot force")
    private static boolean arrowStaysStuck(
            net.minecraft.world.World world, int x, int y, int z, int id) {
        int before = world.getBlock(x, y, z);
        int beforeMetadata = world.getBlockMetadata(x, y, z);
        world.setBlock(x, y, z, id);
        try {
            ArrowEntity arrow = new ArrowEntity(world, x + 0.5, y + 1.5, z + 0.5);
            arrow.velocityY = -1.0;
            arrow.tick();
            NbtCompound saved = new NbtCompound();
            arrow.writeNbtWithoutId(saved);
            ArrowEntity loaded = new ArrowEntity(world);
            loaded.readNbt(saved);
            loaded.tick();
            NbtCompound after = new NbtCompound();
            loaded.writeNbtWithoutId(after);
            return GrugExtendedIds.arrowStayedStuck(
                    world.getBlock(x, y, z),
                    id,
                    saved.getByte("inGround"),
                    after.getByte("inGround"));
        } finally {
            world.setBlockWithMetadata(x, y, z, before, beforeMetadata);
        }
    }

    /** The NBT the game's own chunk save writes for the chunk of this cell. */
    private static NbtCompound savedChunk(net.minecraft.world.World world, int x, int y, int z) {
        NbtCompound saved = new NbtCompound();
        AlphaChunkStorage.saveChunkToNbt(world.getChunkAt(x >> 4, z >> 4), world, saved);
        return saved;
    }

    /** The block id the game's own chunk save and load give back for this cell. */
    private static int saveAndLoadBlock(net.minecraft.world.World world, int x, int y, int z)
            throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(savedChunk(world, x, y, z), bytes);
        WorldChunk loaded =
                AlphaChunkStorage.loadChunkFromNbt(
                        world, NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
        loaded.fill();
        return loaded.getBlockAt(x & 15, y, z & 15);
    }

    @Override
    public Object getLevel() {
        return MinecraftInstance.get().world;
    }

    /**
     * The highest tag this client applied to its own copy of the world it is in, which a travel's
     * wait reads to know the destination's resent saved data arrived (#2306). A respawn replaces
     * the client's world, and the record is per world, so the level it left answers nothing for the
     * new one.
     */
    @GrugGenerated(
            "joined client: only the client joined to a dedicated server answers a travel's"
                + " saved-data wait, and that client runs without coverage instrumentation, so no"
                + " CI run counts this method; a client with no world answers 0 as well, which no"
                + " run can force")
    @Override
    public long savedDataApplied() {
        Object level = getLevel();
        return level instanceof World ? GrugSavedDataPacket.applied((World) level) : 0L;
    }

    /**
     * The world's own name, which is the save directory's in singleplayer and on a dedicated
     * server. A client joined to somebody else's server never learns that server's save name and
     * answers the name the game gives its own copy of the world instead, which does not identify
     * the server; see {@link ModLoaderAdapter#levelName}.
     */
    @Override
    public String levelName(Object levelObj) {
        return levelNameOf((World) levelObj);
    }

    /**
     * The save's own name from the world data's NBT, the entry both the client and the dedicated
     * server write. A world whose data holds no name yet answers {@code world} rather than an empty
     * string.
     */
    static String levelNameOf(World world) {
        return GrugLevelKey.name("", world.getData().toNbt().getString("LevelName"));
    }

    @Override
    public int levelBuildHeight(Object level) {
        return 128;
    }

    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).dimension.id);
    }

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
        ClientBlockLight blockLight = new ClientBlockLight((World) level, LightType.BLOCK);
        ClientBlockLight skyLight = new ClientBlockLight((World) level, LightType.SKY);
        return GrugLightSync.lightFingerprint(
                ((int) Math.floor(x)) >> 4,
                ((int) Math.floor(y)) >> 4,
                ((int) Math.floor(z)) >> 4,
                blockLight,
                skyLight);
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
        private final LightType type;

        ClientBlockLight(World world, LightType type) {
            this.world = world;
            this.type = type;
        }

        @Override
        public int levelAt(int x, int y, int z) {
            return world.getLight(type, x, y, z);
        }
    }

    @Override
    public Object testPlayer() {
        return MinecraftInstance.get().player;
    }

    /**
     * Clears an achievement toast's achievement. It lives in a holder class so the client-only
     * {@code ToastGui} is loaded only when a client calls it: the dedicated server's adapter
     * extends this class, and a static field naming a client class fails its boot (#1246).
     */
    private static final class ToastAchievement {
        /**
         * The toast's achievement, the only {@code AchievementStat} field of {@code ToastGui}. The
         * field is private, so it is found by type, which holds whatever names the running game
         * carries. See #1576.
         */
        private static final Field FIELD = field();

        @GrugGenerated("ToastGui has exactly one AchievementStat field, so the fatal cannot fire")
        private static Field field() {
            for (Field field : ToastGui.class.getDeclaredFields()) {
                if (field.getType() == AchievementStat.class) {
                    field.setAccessible(true);
                    return field;
                }
            }
            throw Grug.fatal("ToastGui has no AchievementStat field");
        }

        @GrugGenerated("reflection: the field is accessible, so its catch cannot fire")
        static void drop(ToastGui toast) {
            try {
                FIELD.set(toast, null);
            } catch (IllegalAccessException e) {
                throw Grug.fatal("ToastGui's toast cannot be cleared", e);
            }
        }
    }

    /**
     * Earns every achievement for the player and drops the toast on screen. {@code mobTick} shows
     * the hint for "Taking Inventory" on every tick while it is missing from the stats, and an
     * award shows a toast, so with every achievement in the stats neither is drawn. See #1576.
     */
    @Override
    public void markAchievementsEarnedForTest() {
        Minecraft minecraft = MinecraftInstance.get();
        for (AchievementStat achievement : Achievements.ALL) {
            minecraft.stats.increment(achievement, 1);
        }
        ToastAchievement.drop(minecraft.toast);
    }

    /**
     * The player's feet. The client keeps the eye height in {@code y}, so the feet are the eye
     * offset below it; the dedicated server's player keeps the feet there, which {@link
     * ServerOrnitheAdapter} answers instead (#163).
     */
    protected double feetY(PlayerEntity player) {
        return GrugTestOrigin.feetOfEye(player.y);
    }

    @Override
    @GrugGenerated("no player: the run has no tests to build a room for until someone has joined")
    public void buildTestBox(int radius) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        // Beta lights what it draws with the sky light less the darkness the world's clock gives,
        // so a capture taken at night is a different frame from the golden's. A test that starts at
        // night has the clock moved on to the next noon, the way the a1 server's room build does.
        net.minecraft.world.World clockWorld = (net.minecraft.world.World) getLevel();
        if (clockWorld != null && clockWorld.ambientDarkness != 0) {
            clockWorld.setTime(
                    clockWorld.getTime() - clockWorld.getTime() % 24000L + 24000L + 6000L);
            clockWorld.initAmbientDarkness();
        }
        GrugTestBox.build(
                this,
                getLevel(),
                player.x,
                feetY(player),
                player.z,
                radius,
                keepsFeetBlock(player));
    }

    /**
     * Whether the room build keeps the block the player's feet are in. A client clears it, as every
     * loader did before #1102; only the b1.7.3-ornithe server keeps a collision shape it holds the
     * player on.
     */
    protected boolean keepsFeetBlock(PlayerEntity player) {
        return false;
    }

    @Override
    @GrugGenerated("no player: the run has no tests to sweep after until someone has joined")
    public void sweepTestItems() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        GrugTestBox.sweepItems(this, getLevel(), player.x, feetY(player), player.z);
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        BlockEntity be = (BlockEntity) blockEntityObj;
        NbtCompound nbt = new NbtCompound();
        be.writeNbt(nbt);
        be.readNbt(nbt);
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

    @GrugGenerated(
            "the game's private tick timer: CI sees the scale only as how long a test takes, and"
                    + " a dedicated server, which has no client timer, answers in its own adapter")
    @Override
    public boolean setGameSpeed(double speed) {
        // A dedicated server has no client timer: its clock is its own tick loop.
        if (getSide() != GrugSide.CLIENT) return false;
        return GrugClientHooks.setGameSpeed((float) speed);
    }

    /**
     * Test only: the capabilities {@link #forceNormalizationForTest()} found, so {@link
     * #restoreNormalizationAfterTest()} puts back exactly that rather than turning off a state the
     * game itself left on.
     */
    private boolean normalizeWasOn;

    private boolean rescaleNormalWasOn;

    /**
     * Test only: whether this loader's GUI item draw uses the game's fixed-function lighting, so
     * the normalizing state an earlier draw left on decides how its icons shade. Every version
     * before 1.20.6 does; 1.20.6 draws items through its own shader path and keeps the default, so
     * the runner tells this hook from a hook that stopped working by asking.
     */
    @Override
    public boolean canForceNormalizationForTest() {
        return true;
    }

    /**
     * Test only: turns on the two capabilities that normalize normals, the way the game's slime
     * renderer leaves one of them, so a capture taken after it says whether the overlay's item draw
     * pins them instead of inheriting the state. The runner calls this on a client only, before the
     * marked test's first tick, which {@link GrugForcedNormalization} decides.
     *
     * <p>What each capability had goes into the two fields above before either is turned on,
     * because the force can find one already on: the slime renderer's own leak is the case the
     * marked test models, and a restore that turned it off would drop a state the game itself left
     * on (#1144).
     */
    @Override
    public boolean forceNormalizationForTest() {
        normalizeWasOn = GL11.glIsEnabled(GL11.GL_NORMALIZE);
        rescaleNormalWasOn = GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_NORMALIZE);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        // Both are read, not short-circuited, so the answer is the state the force really set and
        // no branch is left that only a failed enable would take.
        return GL11.glIsEnabled(GL11.GL_NORMALIZE) & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
    }

    /**
     * Test only: puts back what {@link #forceNormalizationForTest()} found in the tick the marked
     * test ends, so only a capability the force turned on is turned off again. Which capabilities
     * those are is {@link GrugForcedNormalization#capabilitiesToTurnOff}, so this loader turns off
     * what it names and carries no branch that only a capability the game leaked would take.
     */
    @Override
    public boolean restoreNormalizationAfterTest() {
        for (int capability :
                GrugForcedNormalization.capabilitiesToTurnOff(
                        normalizeWasOn,
                        rescaleNormalWasOn,
                        GL11.GL_NORMALIZE,
                        GL12.GL_RESCALE_NORMAL)) {
            GL11.glDisable(capability);
        }
        // Read back, not assumed: the answer is the state the disables really left, so a call
        // that did not take fails the marked test instead of shading a later capture.
        return GrugForcedNormalization.matchesFound(
                GL11.glIsEnabled(GL11.GL_NORMALIZE),
                GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL),
                normalizeWasOn,
                rescaleNormalWasOn);
    }

    /**
     * Test only: whether the two capabilities are on right now, which the runner reads right after
     * the force, so an adapter that reports applying a state it did not turn on fails the marked
     * test (#1144).
     */
    @Override
    public boolean normalizationEnabledForTest() {
        return GL11.glIsEnabled(GL11.GL_NORMALIZE) & GL11.glIsEnabled(GL12.GL_RESCALE_NORMAL);
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).tick();
    }

    @Override
    public void redraw(Object blockEntityObj) {
        BlockEntity be = (BlockEntity) blockEntityObj;
        // The world tells its renderers that the block changed, which marks the chunk around it for
        // compiling again, the same as a block being placed there.
        be.world.notifyBlockChanged(be.x, be.y, be.z);
        // A dedicated server's client draws its own copy of the world, so it is sent the block
        // update that builds that copy's mesh again; on a client this has no transport and does
        // nothing, the local mark above being the whole rebuild.
        GrugSavedDataSync.redrawn(be);
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        BlockEntity be = (BlockEntity) blockEntityObj;
        return new BlockPos(be.x, be.y, be.z);
    }

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        String path = ((NamespacedIdentifier) resourceLocationObj).identifier();

        Object translation = matchTranslationKey(path);
        if (translation != null) return translation;

        Object vanillaItem = matchVanillaItem(path);
        if (vanillaItem != null) return vanillaItem;

        return matchVanillaBlock(path);
    }

    @GrugGenerated("translation-key lookup: a no-match fallback cannot be forced")
    private Object matchTranslationKey(String path) {
        // Try Translation Keys
        for (Item item : Item.BY_ID) {
            if (item == null) continue;
            String key = item.getTranslationKey();
            if (key != null) {
                if (key.equals(path)
                        || key.endsWith("." + path)
                        || key.equalsIgnoreCase("item." + path)
                        || key.equalsIgnoreCase("tile." + path)) {
                    return item;
                }
            }
        }
        return null;
    }

    @GrugGenerated("vanilla item reflection: the reflection failure is unreachable")
    private Object matchVanillaItem(String path) {
        // Match Vanilla Items via reflection
        for (Field field : Item.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    && Item.class.isAssignableFrom(field.getType())) {
                String fieldName = GrugVanillaNames.of(field);
                if (GrugVanillaIds.key(fieldName).equals(GrugVanillaIds.key(path))) {
                    try {
                        return field.get(null);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return null;
    }

    @GrugGenerated("vanilla block reflection: the reflection failure is unreachable")
    private Object matchVanillaBlock(String path) {
        // Match Vanilla Blocks via reflection, under the name this loader spells the canonical name
        // with, so a mod looking up a block's item gets the block it would place.
        String vanillaPath = localName(path);
        for (Field field : Block.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    && Block.class.isAssignableFrom(field.getType())) {
                String fieldName = GrugVanillaNames.of(field);
                if (fieldName.equalsIgnoreCase(vanillaPath)
                        || fieldName
                                .replace("_", "")
                                .equalsIgnoreCase(vanillaPath.replace("_", ""))) {
                    try {
                        return field.get(null);
                    } catch (Exception ignored) {
                    }
                }
            }
        }
        return null;
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new ItemEntity((World) levelObj, x, y, z, (ItemStack) itemStackObj);
    }

    /** The container takes the emptied slot, or drops on the block when ingredients remain. */
    private static void applyRecipeRemainder(
            BlockEntity be, DummyCraftingInventory matrix, int slot, ItemStack stack) {
        if (!stack.getItem().hasRecipeRemainder()) return;
        ItemStack back = new ItemStack(stack.getItem().getRecipeRemainder());
        if (matrix.getItem(slot) == null) {
            matrix.setItem(slot, back);
        } else {
            be.world.addEntity(new ItemEntity(be.world, be.x + 0.5, be.y + 1, be.z + 0.5, back));
        }
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        ItemStack stack = itemStack(itemObj);
        stack.size = (int) count;
        stack.setDamage((int) damage);
        return stack;
    }

    @Override
    public int maxItemStackCount() {
        // writeNbt writes Count as one byte, and readNbt reads it back as a signed int.
        return Byte.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).item.getDamage();
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).item.size;
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).pickUpDelay;
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        ((ItemEntity) itemEntityObj).pickUpDelay = ticks;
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
        // ever exercise one side of each, which the coverage gate then reports as missed. It
        // returns a fresh list, so removing from the world's own list while walking it is safe.
        for (ItemEntity item :
                world.getEntitiesOfType(ItemEntity.class, Box.of(x1, y1, z1, x2, y2, z2))) {
            // remove() is the dead flag and the world's list is what count_item_entities and
            // find_item_entity walk, but the box query reads the chunk's own entity lists, so the
            // chunk has to be told too. Without that the item stays in the chunk and a later box
            // query finds it again, which is how a dropped item survived the sweep (#427).
            removeEntity(world, item);
        }
    }

    /**
     * Removes every mob the box holds, silently: no death and no loot. The room build takes the
     * ground out from under whatever stands in the area it clears, so a mob it left alive would
     * fall or suffocate and die a few ticks later, after the item sweep, and its drop would lie on
     * the room's floor for a later capture (#1752).
     */
    @Override
    public void clearMobEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        // The game's own box query, as the item sweep uses, so the filtering is its branches.
        for (MobEntity mob :
                world.getEntitiesOfType(MobEntity.class, Box.of(x1, y1, z1, x2, y2, z2))) {
            // Beta's player is a mob, so the query finds the operator who started the run standing
            // in the room the build is about to clear. Removing them takes the camera and the hand
            // the captures are taken with, and their own entity id, out of the run (#2066).
            if (mob instanceof PlayerEntity) {
                continue;
            }
            removeEntity(world, mob);
            spawnedMobs.remove(mob);
        }
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        // The same game box query as count_item_entities and clear_item_entities, so all three
        // agree on which item entities exist (#427).
        for (ItemEntity item :
                world.getEntitiesOfType(
                        ItemEntity.class,
                        Box.of(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            if (dx * dx + dy * dy + dz * dz <= radiusSquared) {
                return item;
            }
        }
        return null;
    }

    @GrugGenerated("item stack: the block form is not reachable from a grug item")
    private static ItemStack itemStack(Object itemObj) {
        if (itemObj instanceof Item) {
            Item item = asItem(itemObj);
            return new ItemStack(item);
        }
        return new ItemStack((Block) itemObj);
    }

    @Override
    public Object createResourceLocation(String string) {
        if (!string.contains(":")) {
            return NamespacedIdentifiers.from("minecraft", string);
        }
        String[] parts = string.split(":", 2);
        return NamespacedIdentifiers.from(parts[0], parts[1]);
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        NamespacedIdentifier id = (NamespacedIdentifier) resourceLocationObj;
        return id.namespace() + ":" + id.identifier();
    }

    @Override
    public boolean isWorldReady(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Object level = getLevel();

        // y is the eye reference in this version, so the feet come from the collision box.
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(level, x, y, z), player.x, player.shape.minY, player.z);
    }

    @Override
    public boolean isWorldSettled() {
        // What the client owes is the simulated world's current block, not the one the test placed.
        Object simulated = getLevel();
        // The poll asks about the hand and nothing the renderer still owes. The runner runs up to
        // 10 ticks for a frame, so a held item changed on one of them starts a rise no frame has
        // drawn, and the frames counted so far would let a capture read the hand from before it.
        // A visible dirty chunk is the next frame's work, which it drains at its HEAD before
        // drawing, and the frame hook counts the frame that still had one; asking for it here reset
        // the two-idle-frame count on every poll while the world's own simulation kept a chunk
        // dirty, which is #2203's wait that never ended. See #804, #961 and #2203.
        return renderSettle.settledNow(
                handMovedNow(),
                blockSync.settled((x, y, z) -> getBlock(simulated, x, y, z)),
                screenIdentityForTest());
    }

    @Override
    public void forgetSettledFrames() {
        renderSettle.reset();
    }

    @Override
    public void onFrameRendered() {
        // The reader only runs while an edit is owed, and only a placement in a level records one,
        // so there is a world whenever it is asked. A frame drawn before a world exists owes
        // nothing and answers without reading.
        boolean blocksPending =
                blockSync.onFrame((x, y, z) -> getBlock(MinecraftInstance.get().world, x, y, z));
        // A frame drawn from a view the mouse moved is not one a capture may read, and the view is
        // levelled again for the next frame. See GrugTestCamera and #1128. A joined client has no
        // test runner of its own, so its control run owns the view too (#1161). The two flags are
        // combined with a non-short-circuit | so a client run and a joined client both evaluate
        // the control-run answer.
        renderSettle.onFrame(
                GrugTestCamera.frameBusy(
                        frameHadPendingWork(),
                        testPlayerSnapped | GrugClientHooks.isControlRunActive(),
                        testPlayer(),
                        CAMERA_VIEW),
                blocksPending,
                screenIdentityForTest());
    }

    /**
     * This generation's view of the local player: its yaw and pitch, and the pair a frame
     * interpolates from.
     */
    private static final GrugTestCamera.View CAMERA_VIEW =
            new GrugTestCamera.View() {
                @Override
                public float yaw(Object player) {
                    return ((PlayerEntity) player).yaw;
                }

                @Override
                public float pitch(Object player) {
                    return ((PlayerEntity) player).pitch;
                }

                @Override
                public float previousYaw(Object player) {
                    return ((PlayerEntity) player).lastYaw;
                }

                @Override
                public float previousPitch(Object player) {
                    return ((PlayerEntity) player).lastPitch;
                }

                // Beta's hand renderer draws the hand at the camera angles themselves, so this
                // generation has no eased arm for a capture to depend on (#1785).
                @Override
                public float armYaw(Object player) {
                    return 0.0F;
                }

                @Override
                public float armPitch(Object player) {
                    return 0.0F;
                }

                @Override
                public float previousArmYaw(Object player) {
                    return 0.0F;
                }

                @Override
                public float previousArmPitch(Object player) {
                    return 0.0F;
                }

                @Override
                public void level(Object player) {
                    PlayerEntity target = (PlayerEntity) player;
                    target.yaw = 0.0F;
                    target.pitch = 0.0F;
                    target.lastYaw = 0.0F;
                    target.lastPitch = 0.0F;
                }
            };

    /**
     * The client's frames, and whether the last one had work in it. See {@link
     * #frameHadPendingWork}.
     */
    private final GrugRenderSettle renderSettle = new GrugRenderSettle();

    /**
     * The client's copy of the blocks a test has placed, for the frame hook to sample. See #804.
     */
    private final GrugBlockSync blockSync = new GrugBlockSync();

    /**
     * Whether the frame that just finished still had work in it: a rebuild the renderer did not get
     * to, a window that was not yet at the size a capture reads, a frame drawn before the world
     * exists (a hotkey run's title screen), or a first-person hand that was still moving.
     *
     * <p>This runs from the render path, after the frame was drawn, so the renderer's list is what
     * that frame left behind: a chunk still in it and in view was not drawn, and a frame drawn
     * before the run's window resize took effect lays its GUI out elsewhere. Both are sampled per
     * frame rather than per game tick because the game draws fewer frames than it runs ticks, so a
     * tick-based answer can pass while the frame a capture reads is still the older one. See #257.
     *
     * <p>Which of the cases a run reaches depends on the runner's load: a frame that ran out of
     * time needs a runner loaded enough to starve it, and the resize case needs a frame drawn
     * before the window manager caught up. The idle answer stays measured through the caller's
     * outcome: the screenshot tests pass only when this settles on the frame their capture reads.
     */
    @GrugGenerated(
            "settle: a frame that ran out of time or predates the resize, reached by load only")
    private boolean frameHadPendingWork() {
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.width != GrugScreenshots.WIDTH
                || minecraft.height != GrugScreenshots.HEIGHT) {
            return true;
        }
        World world = minecraft.world;
        WorldRenderer worldRenderer = minecraft.worldRenderer;
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (world == null || worldRenderer == null || player == null) {
            return true;
        }
        // Beta drains at most 500 light updates per call, and a room built in the world queues
        // tens of thousands, so one call per frame left the light busy for dozens of frames after
        // every test's setup, and more with every repeat because the backlog was carried over. The
        // frame's meshes are baked from light, so a capture has to wait for the light to be done,
        // and "done" is the queue being empty: this drains it in full here, which makes the answer
        // "the light has no work left" without a time budget or any other tuned value. See #417.
        //
        // This relies on doLightUpdates() returning false only when the queue is
        // empty. It also returns false without draining anything once it is nested 50 calls deep,
        // and that cannot happen here because nothing the drain runs (LightUpdate.run and
        // World.updateLight) calls it again. If a light update ever starts to nest, this would
        // stop short and report the light as settled while updates are still queued, so look here
        // first if captures start to come out lit differently. The engine ends the loop itself if
        // propagation outruns the drain, by clearing the queue once it passes a million updates.
        while (world.doLightUpdates()) {}
        for (Object entry : ((WorldRendererAccess) worldRenderer).grug$dirtyChunks()) {
            // Every chunk the frame's cull kept counts, however far: the force pass the frame hook
            // runs compiles each of them before the next frame draws, so a farther one is one busy
            // frame rather than one the engine leaves until the camera moves. A chunk outside the
            // frustum is drawn by no frame, so it does not count. See #2078 and #2087.
            RenderChunk chunk = (RenderChunk) entry;
            if (GrugRenderSettle.chunkPending(
                    chunk.visible, chunk.squaredDistanceToCenter(player))) {
                return true;
            }
        }
        return handMoved(minecraft);
    }

    /**
     * Whether the hand moved after the frame that finished last, which is the work a settle poll
     * asks about. The rise a held item change starts can finish inside one frame's batch of ticks,
     * so no frame hook may ever see the pair differ; the poll is what holds the answer back until
     * two frames have been drawn after it (#961, #2203).
     *
     * <p>A client with no world or player draws no frame a capture could read, and every frame it
     * did draw was counted busy by {@link #frameHadPendingWork}, so the answer is true for it too.
     * That guard is unreachable from a test's settle wait, which runs in a world with a player.
     */
    @GrugGenerated("the no-world and no-player arms: a settle wait runs in a world with a player")
    private boolean handMovedNow() {
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.world == null || GrugClientPlayer.of(minecraft) == null) {
            return true;
        }
        return handMoved(minecraft);
    }

    /**
     * Whether the client's first-person hand is still easing into place, so the frame it just drew
     * is not one a capture may read.
     *
     * <p>The hand is drawn in the world pass, before the screen is drawn over it, so an open screen
     * shows it behind its panel. Its height eases from 0 to 1 after the held item changes, which
     * the runner does before every test, and the number of frames between that change and a capture
     * varies with how the run's ticks fall, so two runs captured the hand at different points of
     * its rise (#961). A frame whose pair is equal draws the hand at rest, which is the pose every
     * golden was accepted with. Beta's first-person hand has no swing of its own, so the two swing
     * values are 0. See {@link GrugRenderSettle#handMoved}.
     *
     * <p>Its two callers have already returned when the world or the player is missing: the frame
     * hook asks after {@link #frameHadPendingWork} proved both, and the settle poll through {@link
     * #handMovedNow}, so the renderer it reads is the one a client with a world has and it carries
     * no guard of its own.
     */
    private static boolean handMoved(Minecraft minecraft) {
        ItemInHandRendererAccess hand =
                (ItemInHandRendererAccess) minecraft.gameRenderer.itemInHandRenderer;
        return GrugRenderSettle.handMoved(
                hand.grug$handHeight(), hand.grug$lastHandHeight(), 0.0F, 0.0F, 0.0F, 0.0F);
    }

    @Override
    public boolean registersModRecipes() {
        // GrugRecipeHelper registers the mods' data/<namespace>/recipes tree at startup.
        return true;
    }

    /**
     * The recipe screen's index, built the first time a recipe call asks for it and kept for the
     * run. Beta 1.7.3 registers its recipes once, in the crafting and smelting tables and the
     * furnace's burn table, so nothing can make the index stale.
     */
    private final GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(this, OrnitheRecipeIndex::build);
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        return new Vec3(player.x, player.y, player.z);
    }

    private boolean testPlayerSnapped = false;
    private double savedX, savedY, savedZ;
    private float savedYaw, savedPitch;

    /**
     * Moves the local player's feet to the position when the client has that chunk, so a test can
     * stand inside or outside a shape drawn around a point. A teleport into a chunk the client has
     * not received crashes this generation of the game, so it answers false instead.
     *
     * <p>Excluded from coverage because a client run that has a test to move always has a local
     * player and a world, so those two arms of the guard cannot be entered; the unloaded-chunk arm
     * is what {@code set_player_position_unloaded-Test.grug} asks for.
     */
    @Override
    @GrugGenerated(
            "the no-player and no-world arms: a run that moves a player has both; the"
                    + " unreceived-chunk arm is reached only by the multiplayer job")
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        PlayerEntity player = GrugClientPlayer.get();
        Minecraft mc = MinecraftInstance.get();
        boolean hasWorld = mc.world != null;
        boolean loaded =
                hasWorld && mc.world.isChunkLoaded((int) Math.floor(x), 64, (int) Math.floor(z));
        // Only ask for the chunk once it is loaded: a single-player world generates it otherwise.
        boolean empty =
                loaded && mc.world.getChunk((int) Math.floor(x), (int) Math.floor(z)).isEmpty();
        boolean chunkReceived = GrugTestPlayerMove.chunkReceived(loaded, empty);
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, chunkReceived)) {
            return false;
        }
        player.setPositionAndAngles(x, y, z, player.yaw, player.pitch);
        GrugTestPlayerPin.retarget(x, y, z);
        return true;
    }

    /**
     * Test only: moves the run's player into the named dimension through the game's own dimension
     * travel, which is what walking into a portal does (#2158). Beta 1.7.3 numbers its dimensions
     * and ships only the overworld and the nether, and its travel toggles between the two, so the
     * player's number is set to the opposite first and the game's toggle then lands on the target.
     * False for the end or any other key, so a test that reads it skips the arm. The cooldown the
     * game sets before its own travel keeps the arrival portal from pulling the player back while a
     * test works there.
     */
    @Override
    @GrugGenerated(
            "the no-player and no-world arms: a run that switches a player has both, and the"
                    + " travel itself is the game's")
    public boolean setDimensionForTest(String dimension) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        if (parsed == null
                || !parsed.numbered()
                || (parsed.number() != 0 && parsed.number() != -1)) {
            return false;
        }
        Minecraft mc = MinecraftInstance.get();
        PlayerEntity player = GrugClientPlayer.get();
        if (player == null || mc.world == null) {
            return false;
        }
        int target = parsed.number();
        if (player.dimension == target) {
            return true;
        }
        player.dimension = target == 0 ? -1 : 0;
        // The game sets this cooldown to 10 before its own travel. Without it the arrival portal
        // starts its eighty-tick travel countdown on the first tick, closes every screen the test
        // opens and sends the player back, because this travel was not the portal's own. The
        // countdown is refreshed on every tick the player stands in a portal, so it holds for as
        // long as a test's screen work keeps them there.
        player.portalCooldown = 10;
        mc.changeDimension();
        // The travel scaled the position by the nether's 8:1 and put the player through a portal,
        // so the hold moves with them or the next client tick pulls them back to the old place. The
        // arrival's own height goes too, or the hold would lift them back to the floor of the
        // dimension they left.
        GrugTestPlayerPin.retarget(player.x, GrugTestOrigin.feetOfEye(player.y), player.z);
        return player.dimension == target;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void snapPlayerForTestOnClient() {
        PlayerEntity player = GrugClientPlayer.get();
        if (player == null) {
            throw Grug.fatal(
                    "The test runner: there is no local player to snap to their block centre.");
        }

        savedX = player.x;
        savedY = player.y;
        savedZ = player.z;
        savedYaw = player.yaw;
        savedPitch = player.pitch;
        testPlayerSnapped = true;

        // Snap the player to the centre of their own block and level the view, so every loader
        // frames a fixture identically. The snap stays inside the player's own block, and therefore
        // inside the chunk already loaded and lit around them; a teleport into a chunk the client
        // has not lit yet crashes this generation of the game.
        // setPositionAndAngles takes the feet, not this version's eye-height player.y, so passing
        // the feet keeps the player's height. Passing the eye would raise them an eye height,
        // which is what this call used to do. The runner restores the saved position when the test
        // ends.
        player.setPositionAndAngles(
                GrugTestPlayerSnap.blockCentre(savedX),
                GrugTestOrigin.feetOfEye(savedY),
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
     * move carried. This version's {@code y} is the eye, so the feet are lifted by the game's eye
     * height before they are written (#2415).
     */
    @GrugGenerated(
            "the no-player arm: a tick that runs before the world has a player is not reached in"
                    + " this loader's counted runs")
    public static void holdPlayerForTest(PlayerEntity player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        if (Double.isNaN(pose.y)) {
            holdColumnForTest(player, pose);
            return;
        }
        player.setPosition(pose.x, GrugTestOrigin.clientEye(pose.y), pose.z);
        player.prevX = pose.x;
        player.prevZ = pose.z;
        player.lastX = pose.x;
        player.lastZ = pose.z;
        player.velocityX = 0.0;
        player.velocityY = 0.0;
        player.velocityZ = 0.0;
    }

    /**
     * The joined client's hold, on x and z alone (#3298). It writes the position only when
     * something moved the player, and leaves the height to the client's own physics.
     */
    @GrugGenerated("a mob has to push the player at the right moment for the write to be needed")
    private static void holdColumnForTest(PlayerEntity player, GrugTestPlayerPin.Pose pose) {
        if (player.x != pose.x || player.z != pose.z) {
            player.setPosition(pose.x, player.y, pose.z);
            player.prevX = pose.x;
            player.prevZ = pose.z;
            player.lastX = pose.x;
            player.lastZ = pose.z;
        }
        player.velocityX = 0.0;
        player.velocityZ = 0.0;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void restorePlayerAfterTest() {
        // This is the client half; a dedicated server restores its own copy of the joined player
        // in its server adapter. The runner calls this for every test that ends, so a client whose
        // snap never ran must not report an error for those.
        if (!testPlayerSnapped) return;
        testPlayerSnapped = false;
        GrugTestPlayerPin.release();

        PlayerEntity player = GrugClientPlayer.get();
        if (player != null) {
            // The saved y is the eye; the feet are what setPositionAndAngles wants, so the restore
            // puts the player back rather than raising them again.
            player.setPositionAndAngles(
                    savedX, GrugTestOrigin.feetOfEye(savedY), savedZ, savedYaw, savedPitch);
        }
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void closeOpenScreenForTest() {
        MinecraftInstance.get().openScreen(null);
    }

    @Override
    public boolean isScreenOpenForTest() {
        return MinecraftInstance.get().screen != null;
    }

    @Override
    public long screenIdentityForTest() {
        // The screen this loader calls open is the one it names, so a loader's own rule about
        // which screens a test can see is asked here rather than repeated (#1289).
        return isScreenOpenForTest()
                ? GrugTestScreens.identityOf(MinecraftInstance.get().screen)
                : 0;
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void openInventory(Object playerObj) {
        if (refuseWithoutAClient("TestTickContext.open_inventory")) return;
        GrugClientPlayer.openInventory((PlayerEntity) playerObj);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key")) return false;
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key: There is no screen open to press.");
            return false;
        }
        return GrugOverlayHost.pressKey(minecraft.screen, key, ctrl, shift, release);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKeyAltgr(int key) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key_altgr")) return false;
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key_altgr: There is no screen open to press.");
            return false;
        }
        return GrugOverlayHost.pressKeyAltgr(minecraft.screen, key);
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void pressWorldKey(int key, boolean ctrl) {
        if (refuseWithoutAClient("TestTickContext.press_world_key")) return;
        GrugOverlayHost.pressWorldKey(key, ctrl);
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void setGuiScale(int scale) {
        if (refuseWithoutAClient("TestTickContext.set_gui_scale")) return;
        Minecraft minecraft = MinecraftInstance.get();
        // The option's own field, which the video options screen writes and which every Window
        // and the HUD read. Only GameOptions.save writes the options file, and this does not.
        minecraft.options.guiScale = scale;
        if (minecraft.screen == null) return;
        // A fresh Window answers the new GUI size, and the open screen is laid out at it as its
        // own open does.
        Window window = new Window(minecraft.options, minecraft.width, minecraft.height);
        minecraft.screen.init(minecraft, window.getWidth(), window.getHeight());
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void pressGameKey(int key) {
        if (refuseWithoutAClient("TestTickContext.press_game_key")) return;
        // LWJGL 2's event queue has no way to add an event, so one is queued for the game's own
        // key loop, which handles it exactly as a physical press (see GrugGameKeyQueue).
        GrugGameKeyQueue.queue(GrugOverlayHost.keyIndex(key));
    }

    @Override
    public void forgetQueuedGameKeysForTest() {
        // A press this test queued in the tick it ended would be the next test's first event.
        // See #1926.
        GrugGameKeyQueue.forget();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run scrolls while the screen it just opened is up")
    public boolean scrollScreen(double x, double y, double delta) {
        if (refuseWithoutAClient("TestTickContext.scroll_screen")) return false;
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.scroll_screen: There is no screen open to scroll.");
            return false;
        }
        return GrugOverlayHost.scrollThroughScreen(minecraft.screen, (int) x, (int) y, delta);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean clickScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.click_screen")) return false;
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.click_screen: There is no screen open to click.");
            return false;
        }
        if (minecraft.screen instanceof GrugScreenGeometry) {
            return ((GrugScreenGeometry) minecraft.screen)
                    .grug$click((int) x, (int) y, (int) button);
        }
        return false;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run releases while the screen it just opened is up")
    public void releaseScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.release_screen")) return;
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.release_screen: There is no screen open to release on.");
            return;
        }
        if (minecraft.screen instanceof GrugScreenGeometry) {
            ((GrugScreenGeometry) minecraft.screen).grug$release((int) x, (int) y, (int) button);
        }
    }

    @Override
    public void rebuildScreen() {
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen instanceof GrugScreenGeometry) {
            ((GrugScreenGeometry) minecraft.screen).grug$rebuild();
        }
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public boolean repeatEventsEnabled() {
        if (refuseWithoutAClient("Test.repeat_events_enabled")) return false;
        return Keyboard.areRepeatEventsEnabled();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double screenWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.screen_width")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        return minecraft.screen == null ? 0.0 : minecraft.screen.width;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiLeftForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_left")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        if (!(minecraft.screen instanceof GrugScreenGeometry)) return 0.0;
        return ((GrugScreenGeometry) minecraft.screen).grug$guiLeft();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_width")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        if (!(minecraft.screen instanceof GrugScreenGeometry)) return 0.0;
        return ((GrugScreenGeometry) minecraft.screen).grug$guiWidth();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiTopForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_top")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        if (!(minecraft.screen instanceof GrugScreenGeometry)) return 0.0;
        return ((GrugScreenGeometry) minecraft.screen).grug$guiTop();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiHeightForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_height")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        if (!(minecraft.screen instanceof GrugScreenGeometry)) return 0.0;
        return ((GrugScreenGeometry) minecraft.screen).grug$guiHeight();
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.use_block")) return;
        World world = (World) levelObj;
        PlayerEntity player = GrugClientPlayer.get();
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no local player to right-click with.");
            return;
        }

        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);

        // World.getBlock() hands back a block id rather than a Block in this generation.
        int blockId = world.getBlock(blockX, blockY, blockZ);
        Block block = (blockId >= 0 && blockId < Block.BY_ID.length) ? Block.BY_ID[blockId] : null;

        if (block != null) {
            // A click can change the block's state, which a lever does, and the mesh that shows
            // it is built after the frames drawn so far: the two idle frames a placement waits
            // for are what the settle answer needs here too (#2370).
            renderSettle.noteBusy();
            // Go through the client's own right-click, which asks the block's use first and the
            // held
            // item after, so the test drives the same path a real click does and a block that
            // declines leaves the click to the item. The face is the one a ray from the test
            // player's eye to the block's centre enters, which is the face the player sees of it
            // and the face the server path picks from the same eye (#1106).
            MinecraftInstance.get()
                    .interactionManager
                    .useBlock(
                            player,
                            world,
                            player.inventory.getSelectedItem(),
                            blockX,
                            blockY,
                            blockZ,
                            GrugUseBlockFace.face(testPlayerEye(player), blockX, blockY, blockZ));
        } else {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no block at "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + ".");
        }
    }

    @Override
    @GrugGenerated(
            "failure paths a healthy run cannot enter: no local player or client level, no block at"
                    + " the position, or a shape the overlay failed to reset")
    public boolean miningCrackForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.mining_crack")) return false;
        Minecraft minecraft = MinecraftInstance.get();
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: There is no local player to mine with.");
            return false;
        }

        World world = (World) levelObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        int blockId = world.getBlock(blockX, blockY, blockZ);
        Block block = (blockId > 0 && blockId < Block.BY_ID.length) ? Block.BY_ID[blockId] : null;
        if (block == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: There is no block at "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + ".");
            return false;
        }

        // One overlay pass for the block, the way a frame draws it while the player holds the
        // attack button, at the middle of the break. Drawing between frames goes into the buffer
        // the next frame clears, and the state it leaves is the game's own.
        HitResult hit =
                new HitResult(
                        blockX,
                        blockY,
                        blockZ,
                        1,
                        Vec3d.fromPool(blockX + 0.5, blockY + 0.5, blockZ + 0.5));
        GrugBoxRenderer.resetOverlayProbe();
        float previousMiningProgress = minecraft.worldRenderer.miningProgress;
        minecraft.worldRenderer.miningProgress = 0.5F;
        minecraft.worldRenderer.renderMiningProgress(
                player, hit, 0, player.inventory.getSelectedItem(), 0.0F);
        minecraft.worldRenderer.miningProgress = previousMiningProgress;

        // The shape has to be a full cube again, or every later block of this type in the same
        // chunk compile is reshaped by the last box the overlay drew.
        if (block.minX != 0.0
                || block.minY != 0.0
                || block.minZ != 0.0
                || block.maxX != 1.0
                || block.maxY != 1.0
                || block.maxZ != 1.0) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.mining_crack: The overlay left the block at "
                            + blockX
                            + ", "
                            + blockY
                            + ", "
                            + blockZ
                            + " shaped from ("
                            + block.minX
                            + ", "
                            + block.minY
                            + ", "
                            + block.minZ
                            + ") to ("
                            + block.maxX
                            + ", "
                            + block.maxY
                            + ", "
                            + block.maxZ
                            + ") instead of a full cube.");
            return false;
        }

        return GrugBoxRenderer.overlayDrew();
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

        Box area =
                Box.of(
                        blockX + minX,
                        blockY + minY,
                        blockZ + minZ,
                        blockX + maxX,
                        blockY + maxY,
                        blockZ + maxZ);
        ArrayList boxes = new ArrayList();
        block.addCollisions(world, blockX, blockY, blockZ, area, boxes);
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
        World world = (World) levelObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        Block block = blockAt(world, blockX, blockY, blockZ);
        if (block == null) {
            return false;
        }

        // The game itself asks this after the block's state has set its shape, which is what the
        // world relies on before it draws the outline.
        block.updateShape(world, blockX, blockY, blockZ);
        Box box;
        if (block instanceof GrugBlock) {
            // A grug block answers with the outline its own shape declared, which its selectionBox
            // returns on either side.
            box = ((GrugBlock) block).selectionBox(world, blockX, blockY, blockZ);
        } else if (getSide() == GrugSide.CLIENT) {
            // Only a client's Block has getOutlineShape: it is the box the client's renderer draws
            // around the block its player targets.
            box = block.getOutlineShape(world, blockX, blockY, blockZ);
        } else {
            // A dedicated server's Block has no outline method, so it answers with the collision
            // box it does have, the one its entities collide with. A full cube such as stone, which
            // the coverage test asks about, has the same box both ways; a slab or a stair would
            // differ, and this side cannot answer such a block's outline at all.
            box = block.getCollisionShape(world, blockX, blockY, blockZ);
        }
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
    @GrugGenerated(
            "its dedicated-server arm runs only in the multiplayer job, and a CI client drops the"
                    + " particle")
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        // The three numbers after the position are the particle's colour, so zero gives the game's
        // red.
        // A dedicated server draws no particle: its display tick only records them (#1040).
        if (getSide() != GrugSide.CLIENT) return;
        spawnUnlessCiRun((World) levelObj, x, y, z);
    }

    /**
     * Spawns the particle, except in a CI run. This game has no particle setting to turn down, and
     * a particle comes from random numbers the screenshot cannot seed, so a capture with one in it
     * is a different picture on every run. The other loaders' runs set particles to minimal, which
     * drops them the same way.
     */
    @GrugGenerated("the CI run is the only run these paths are measured in, and it drops them")
    private static void spawnUnlessCiRun(World world, double x, double y, double z) {
        if (!"true".equals(System.getenv("GRUG_CI"))) {
            world.addParticle("reddust", x, y, z, 0, 0, 0);
        }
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

        // The same call this version's World.rayTrace makes for the first block its ray reaches,
        // so a click and this answer clip against the same box.
        HitResult hit =
                block.rayTrace(
                        world,
                        blockX,
                        blockY,
                        blockZ,
                        Vec3d.fromPool(blockX + startX, blockY + startY, blockZ + startZ),
                        Vec3d.fromPool(blockX + endX, blockY + endY, blockZ + endZ));
        return hit != null && hit.x == blockX && hit.y == blockY && hit.z == blockZ;
    }

    /**
     * The block at a position, or null for air or an id nothing was registered for.
     *
     * <p>The only callers are the four test helpers above, and an id past the table cannot come
     * from a world, so the gate does not measure this lookup.
     */
    @GrugGenerated("test helper: the block lookup the four test helpers above share")
    private static Block blockAt(World world, int x, int y, int z) {
        int blockId = world.getBlock(x, y, z);
        if (blockId <= 0 || blockId >= Block.BY_ID.length) {
            return null;
        }
        return Block.BY_ID[blockId];
    }

    @Override
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        return captureChecked("Screenshot.capture", x1, y1, x2, y2);
    }

    /**
     * Checks the rectangle and reads it, reporting {@code operation} as the thing that wanted it.
     * Both screenshot entry points share this so a bad coordinate is reported the same way either
     * way; only the name in front of the message differs.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private BufferedImage captureChecked(
            String operation, double x1, double y1, double x2, double y2) {
        // Validate the arguments before touching GL, so a typo'd coordinate is reported as a typo
        // rather than as a mysterious capture failure.
        String bad = checkCoordinate("x1", x1, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y1", y1, GrugScreenshots.HEIGHT);
        if (bad == null) bad = checkCoordinate("x2", x2, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y2", y2, GrugScreenshots.HEIGHT);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, operation + ": " + bad);
            return null;
        }
        // The truncated values rather than the doubles, because they are what the width below is
        // computed from and what the message prints. Comparing the doubles let a rectangle through
        // that truncates to nothing, such as (590, 310, 590.5, 410), and the width then threw from
        // inside a zero-width image rather than being reported as the typo it was.
        int left = (int) x1;
        int top = (int) y1;
        int right = (int) x2;
        int bottom = (int) y2;
        if (right <= left || bottom <= top) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation
                            + ": the rectangle is empty, since ("
                            + right
                            + ","
                            + bottom
                            + ") is not below and right of ("
                            + left
                            + ","
                            + top
                            + ")");
            return null;
        }

        // A defensive safety net rather than the primary sizing mechanism: R forces 1280x720 around
        // a test run. If that ever stops happening, a mismatch here is much easier to diagnose than
        // a screen of subtly wrong pixels.
        Minecraft mc = MinecraftInstance.get();
        if (mc.width != GrugScreenshots.WIDTH || mc.height != GrugScreenshots.HEIGHT) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation
                            + ": the window is "
                            + mc.width
                            + "x"
                            + mc.height
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT);
            return null;
        }

        return captureRectangle(operation, (int) x1, (int) y1, (int) x2, (int) y2, mc.height);
    }

    /** Returns null if the coordinate is in range, or a message naming it if it isn't. */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private static String checkCoordinate(String name, double value, int limit) {
        if (value < 0 || value > limit) {
            return name
                    + " is "
                    + (int) value
                    + ", which is outside the "
                    + GrugScreenshots.WIDTH
                    + "x"
                    + GrugScreenshots.HEIGHT
                    + " frame (0 to "
                    + limit
                    + ")";
        }
        return null;
    }

    /**
     * The forwarded capture of the test-control channel (#1040), taken by a joined client on its
     * own tick with the window already checked against the screenshot size.
     */
    @GrugGenerated("a joined client's forwarded capture, which only the multiplayer job runs")
    public BufferedImage captureForControl(int x1, int y1, int x2, int y2, Minecraft mc) {
        return captureRectangle("Screenshot.capture", x1, y1, x2, y2, mc.height);
    }

    /**
     * Reads back a rectangle of the frame that's currently on screen. Runs from Minecraft.tick(),
     * i.e. after the previous frame was rendered but before this one is drawn, so the frame of
     * interest is whatever was drawn most recently. On LWJGL 2 that is the back buffer, which is
     * also GL's default read buffer.
     *
     * <p>Coordinate convention: the rectangle (x1,y1,x2,y2) is in screen space with the origin at
     * the top left, but GL's origin is the bottom left. A screen row y is therefore GL row
     * height-1-y, which puts the bottom edge of the crop at GL row height-y2. glReadPixels fills
     * the buffer bottom row first, so rows are written into the image in reverse to land the right
     * way up.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private static BufferedImage captureRectangle(
            String operation, int x1, int y1, int x2, int y2, int windowHeight) {
        int width = x2 - x1;
        int height = y2 - y1;
        int glY = windowHeight - y2;

        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);

        try {
            GL11.glReadPixels(x1, glY, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        } catch (RuntimeException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, operation + ": the pixel readback failed unexpectedly: " + e);
            return null;
        }
        int glError = GL11.glGetError();
        if (glError != GL11.GL_NO_ERROR) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation
                            + ": glReadPixels failed with GL error 0x"
                            + Integer.toHexString(glError)
                            + ", so the capture cannot be trusted. A multisampled or otherwise "
                            + "unreadable framebuffer is the usual cause.");
            return null;
        }

        try {
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    int index = (row * width + column) * 4;
                    int r = pixels.get(index) & 0xFF;
                    int g = pixels.get(index + 1) & 0xFF;
                    int b = pixels.get(index + 2) & 0xFF;
                    image.setRGB(column, height - 1 - row, (r << 16) | (g << 8) | b);
                }
            }
            return image;
        } catch (RuntimeException e) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation + ": could not build an image from the readback: " + e);
            return null;
        }
    }
}
