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
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugServerRoots;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.GrugVanillaIds;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.GrugBlockEntityNbtAccess;
import net.grug.minecraft.ornithe.block.GrugBoxRenderer;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.client.GrugClientPlayer;
import net.grug.minecraft.ornithe.client.GrugDustParticle;
import net.grug.minecraft.ornithe.client.GrugEffectParticle;
import net.grug.minecraft.ornithe.client.GrugGuiScale;
import net.grug.minecraft.ornithe.client.GrugOverlayHost;
import net.grug.minecraft.ornithe.client.GrugScreen;
import net.grug.minecraft.ornithe.client.GrugScreenGeometry;
import net.grug.minecraft.ornithe.item.GrugItem;
import net.grug.minecraft.ornithe.item.GrugPartPlacement;
import net.grug.minecraft.ornithe.mixin.ItemInHandRendererAccess;
import net.grug.minecraft.ornithe.mixin.SoundEngineAccess;
import net.grug.minecraft.ornithe.mixin.WorldRendererAccess;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Window;
import net.minecraft.client.render.world.RenderChunk;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.animal.AnimalEntity;
import net.minecraft.entity.mob.monster.Monster;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.core.api.util.NamespacedIdentifiers;
import net.ornithemc.osl.lifecycle.api.client.MinecraftInstance;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class OrnitheAdapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {

    @Override
    public boolean appliesItemDeclaration(String method) {
        return true;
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

    /**
     * This loader's directory under {@code loaders/}, which names the screenshot references it
     * produces.
     */
    private static final String LOADER_NAME = "a1.1.2_01-ornithe";

    /**
     * This client as a player knows it, which the shared client code names when a mod the client
     * needs turns out to be missing (#1113): that code is shared with the Beta loader, so it cannot
     * name this loader's client itself, just as it cannot name this loader's adapter.
     */
    public static final String CLIENT_NAME = "Alpha 1.1.2_01";

    /**
     * This loader's column of the canonical vanilla block name table, so a mod naming a block gets
     * the same block here as it would on every other loader.
     */
    private static final GrugVanillaBlocks.Loader CANONICAL_BLOCKS =
            GrugVanillaBlocks.forLoader(LOADER_NAME);

    /** Block id to name, populated lazily: a reverse lookup scans every block field. */
    private final Map<Integer, String> blockNamesById = new HashMap<>();

    /**
     * The adapter for whichever process this is: the dedicated server's on an Alpha a0.2.1 server,
     * which this layer also loads on (#1021), and the client's everywhere else. Called from the
     * shared {@code GrugModLoader}, which cannot name this loader's adapter itself.
     */
    @GrugGenerated(
            "the server branch runs only on the dedicated server, whose coverage no CI run merges")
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

    /** Puts a line in a player's chat: this client's own. The dedicated server overrides it. */
    protected void sendChatTo(PlayerEntity player, String text) {
        GrugClientHooks.sendChatLine(text);
    }

    /** Closes a player's screen: this client's own. The dedicated server overrides it. */
    protected void closeScreenOf(Object player) {
        MinecraftInstance.get().openScreen(null);
    }

    @Override
    public net.grug.minecraft.core.GrugPrimedBlocks primedBlocks() {
        return new OrnithePrimedBlocks(this);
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
        return player.inventory.cursorItem;
    }

    /** Puts {@code stack} itself on the player's cursor, or clears it for null. */
    void putCursorStack(PlayerEntity player, ItemStack stack) {
        player.inventory.cursorItem = stack;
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

    /**
     * A client here; {@link ServerOrnitheAdapter} answers for the Alpha a0.2.1 dedicated server,
     * which Ornithe numbers apart from the client (server 0.2.1 accepts clients 1.1.0 to 1.1.2_01).
     * See #1021.
     */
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
        // The player and builder types cannot be wrong because of a script, so cast directly. A
        // dedicated server overrides this with its own menu: this path is the client that owns the
        // inventory, which is a singleplayer client (#1098).
        PlayerEntity player = (PlayerEntity) playerObj;
        Inventory inventory = (Inventory) blockEntityObj;
        GrugGuiBuilder builder = (GrugGuiBuilder) guiBuilderObj;
        GrugScreen.open(player, inventory, builder);
    }

    @Override
    public double breakSpeed(Object level, int x, int y, int z, double speed) {
        Block block = Block.BY_ID[((World) level).getBlock(x, y, z)];
        PlayerEntity player = (PlayerEntity) testPlayer();
        return block instanceof GrugBlock
                ? ((GrugBlock) block).grugBreakSpeed(player, speed)
                : speed;
    }

    @Override
    public void openItemGui(Object playerObj, Object guiBuilderObj) {
        GrugScreen.openItem((PlayerEntity) playerObj, (GrugGuiBuilder) guiBuilderObj);
    }

    @Override
    public int viewerCount(Object blockEntity) {
        return getSide() == GrugSide.CLIENT && GrugScreen.isOpenOver(blockEntity) ? 1 : 0;
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        Inventory inv = (Inventory) blockEntityObj;
        // Alpha has no recipe remainders (like the empty bucket from a milk bucket)
        for (int i = 0; i < 9; i++) {
            int slot = (int) startSlot + i;
            if (inv.getItem(slot) != null) {
                GrugInventoryAccess.removeItem(inv, slot, 1);
            }
        }
    }

    /** The item of {@code itemObj}, which is a block where the name resolved to one. */
    static Item asItem(Object itemObj) {
        return itemObj instanceof Block
                ? new ItemStack((Block) itemObj, 1).getItem()
                : (Item) itemObj;
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        Inventory inv = (Inventory) blockEntityObj;
        Item item = asItem(itemObj);
        int total = 0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack != null && stack.getItem() == item && stack.metadata == (int) damage)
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
                GrugInventoryAccess.setItem(inv, i, null);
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
            if (stack != null && stack.getItem() == item && stack.metadata == (int) damage) {
                int extractFromSlot = Math.min(stack.size, remainingToExtract);
                GrugInventoryAccess.removeItem(inv, i, extractFromSlot);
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
        // from every other side. Alpha has no brewing stand, and its furnace is no sided inventory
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
            if (stack != null && stack.getItem() == item && stack.metadata == meta) {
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
                    stack.metadata = meta;
                    GrugInventoryAccess.setItem(inv, i, stack);
                }
                remaining -= add;
            }
        }

        return amount - remaining;
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        Inventory inv = (Inventory) blockEntityObj;
        ItemStack removed = GrugInventoryAccess.removeItem(inv, (int) slot, (int) amount);
        return removed != null ? removed.size : 0;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        if (!(blockEntityObj instanceof GrugBlockEntity)) return null;
        GrugBlockEntity gbe = (GrugBlockEntity) blockEntityObj;
        return gbe.getResultStack();
    }

    /**
     * A block's name answers the Block while a stack of it answers its BlockItem, which Alpha
     * registers under the block's id.
     */
    @Override
    public Object canonicalItem(Object itemObj) {
        if (!(itemObj instanceof Item)) return itemObj;
        int id = ((Item) itemObj).id;
        return id < Block.BY_ID.length && Block.BY_ID[id] != null ? Block.BY_ID[id] : itemObj;
    }

    @Override
    public Object getStackItem(Object stackObj) {
        return ((ItemStack) stackObj).getItem();
    }

    @Override
    public double getStackDamage(Object stackObj) {
        return ((ItemStack) stackObj).metadata;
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
        } else if (stack.getItem() == item && stack.metadata == meta) {
            room = maxSize - stack.size;
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack == null) {
                ItemStack created = new ItemStack(item, add);
                created.metadata = meta;
                GrugInventoryAccess.setItem(inv, (int) slot, created);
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
        return (stack != null && stack.size > 0) ? stack.metadata : 0;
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
            if (count <= 0) GrugInventoryAccess.setItem(inv, (int) slot, null);
            else stack.size = (int) count;
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        ItemStack stack = ((Inventory) blockEntityObj).getItem((int) slot);
        if (stack != null) {
            stack.metadata = (int) damage;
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
        GrugInventoryAccess.setItem(inv, (int) slot, stack);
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
        // Alpha recipes match on item ids only, with -1 for an empty cell
        int[] ids = new int[9];
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem((int) startSlot + i);
            ids[i] = stack != null ? stack.id : -1;
        }
        ItemStack result = CraftingManager.getInstance().getResult(ids);
        if (result == null) {
            result = computedRecipeResult(inv, (int) startSlot);
        }
        gbe.setResultStack(result != null ? result.copy() : null);
    }

    /** A recipe a mod computes, such as a facade or a dyed cable, or null when none matches. */
    static ItemStack computedRecipeResult(Inventory inv, int startSlot) {
        Object[] cells = new Object[9];
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(startSlot + i);
            cells[i] = stack != null && stack.size > 0 ? stack : null;
        }
        return (ItemStack) GrugServerRoots.craftResult(cells);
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
        int metadata = GrugWorldAccess.metadata(world, posX, posY, posZ);

        // SurvivalInteractionManager's own order: the mining removes the block, which runs its
        // on_break, and afterMinedByPlayer drops what it yields after that.
        world.setBlock(posX, posY, posZ, 0);
        block.dropItems(world, posX, posY, posZ, metadata);
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        World world = (World) levelObj;
        String path = blockName.contains(":") ? blockName.split(":", 2)[1] : blockName;

        // air is the one name resolveBlock cannot answer, because this version has no air block to
        // resolve: air is the absence of one, block id 0. Placing it is how a test removes a block,
        // so it skips the lookup and is placed like any other block.
        int blockId = 0;
        Block targetBlock = null;
        if (!path.equals("air")) {
            // The canonical name table already answers under the name this loader spells a block
            // with, so resolveBlock is the whole lookup. See #58.
            targetBlock = resolveBlock(path);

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

        // setBlock routes through WorldChunk.setBlockAt, which already calls the placed block's
        // onAdded, so a block entity is created and registered here without a second call. Calling
        // onAdded again here created a second block entity for the same position, and the first one
        // was orphaned: its grug entity lived on with no block entity to be freed by.
        //
        // setBlock is also the engine's notifying write: after the chunk write it tells the
        // world's listeners and updates the six neighbours, which is what makes pumped water
        // reflow and queues the change for a joined client. setBlockQuietly alone did neither.
        //
        // The write answers whether it changed the block, which is what the open batch accumulates:
        // a write that changes nothing needs no light recomputed, and the batch's settle covers
        // the cells its writes did change. See GrugLightBatch and beginBatch below.
        GrugLightBatch.wrote(world.setBlock(posX, posY, posZ, blockId), posX, posY, posZ);

        // A placement that reports false because the block was already there is not a failure,
        // so the block's presence is the check rather than the return value. Alpha's world is
        // 128 blocks tall and setBlock returns false without writing at or above it, and
        // a chunk the client has not received swallows the write too. A write the game accepts
        // and does not leave in place is reported the same way: the caller asked for a block
        // that is not there afterwards. See #151.
        if (GrugWorldAccess.blockId(world, posX, posY, posZ) != blockId) {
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

    /**
     * The canonical name for a name this loader's own naming produced, so a mod comparing a {@code
     * get_block} answer to a literal gets the same string on every loader. A block the table does
     * not cover keeps this loader's own spelling, which is right for a mod block or a vanilla block
     * newer than the audit.
     */
    private static String canonicalName(String localName) {
        return CANONICAL_BLOCKS.canonicalName(localName);
    }

    @Override
    public long getWorldTime(Object levelObj) {
        return ((World) levelObj).ticks;
    }

    /**
     * The world's own name, which is the save directory's in singleplayer and on a dedicated
     * server. Alpha's joined client names its own world {@code MpServer} whatever the server calls
     * its save, so this call cannot identify a server there; see {@link
     * ModLoaderAdapter#levelName}.
     */
    @Override
    public String levelName(Object levelObj) {
        return GrugLevelKey.name("", ((World) levelObj).saveName);
    }

    /** The one dimension Alpha has; the key is shared with every loader (#1757). */
    @Override
    public int levelBuildHeight(Object level) {
        return 128;
    }

    @Override
    public String levelDimension(Object levelObj) {
        return "overworld";
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        // The field, as ServerOrnitheAdapter.buildTestBox does: the a0.2.1 server jar names
        // World.setTime differently from the development jar. The world's ambient darkness follows
        // the clock on its own tick.
        ((World) levelObj).ticks = time;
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
        return new Vec3(player.x, feetY(player), player.z);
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
        // Alpha 1.1.2_01 has no maximum to ask for: 20 is the health the HUD draws as ten hearts,
        // and heal clamps to whatever maximum the player has.
        ((PlayerEntity) playerObj).heal(20);
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = ((PlayerEntity) playerObj).inventory.getSelectedItem();
        return stack == null ? 0.0 : stack.size;
    }

    /** The items this loader lists, in item id order, built once because the list never changes. */
    private List<Item> itemsByIdCache = null;

    private List<Item> itemsById() {
        if (itemsByIdCache == null) {
            List<Item> items = new ArrayList<>();
            for (int id = 0; id < Item.BY_ID.length; id++) {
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
     * The item's name, which is how a client joined to a server names an item it gives (#882):
     * Alpha has no registry keys, so a grug item or the item of a grug block is named by the id its
     * grug file declares, which both processes compute from the same mods, and a vanilla item by
     * its id, which the game fixes. Both sides of a give compute it with this method, so the names
     * match even where the two item lists index a grug item differently.
     */
    @Override
    @GrugGenerated(
            "the joined-client give (#1099): only the multiplayer job launches a client joined to a"
                    + " server, and the server that applies its give, so a run the coverage"
                    + " gate counts never names an item and gives it to its own player")
    public String itemName(Object itemObj) {
        if (itemObj instanceof Block) {
            // getItemFromRegistry answers the block itself when no vanilla item matches, so a
            // block is named as its own item would be: a grug block by its declared id, a vanilla
            // one by the id the game fixes for it.
            int blockId = ((Block) itemObj).id;
            return itemObj instanceof GrugBlock ? blockName(blockId) : "vanilla:" + blockId;
        }
        Item item = asItem(itemObj);
        if (item instanceof GrugItem) {
            net.grug.minecraft.grug.GrugItemData data =
                    GrugDeclarations.itemDataByFileId.get(((GrugItem) item).itemFileId);
            return data == null ? null : data.id;
        }
        Block block = item.id < Block.BY_ID.length ? Block.BY_ID[item.id] : null;
        if (block instanceof GrugBlock) {
            return blockName(item.id);
        }
        return "vanilla:" + item.id;
    }

    private java.util.Properties modNames;
    private java.util.Properties vanillaNames;

    /**
     * Alpha names no item of its own, so a vanilla item's name comes from the loader's table and a
     * mod's from its language file.
     */
    @Override
    public String itemDisplayName(Object itemObj) {
        String id = itemName(itemObj);
        if (id == null) return null;
        if (id.startsWith("vanilla:")) return vanillaName(id.substring("vanilla:".length()));
        if (modNames == null) {
            modNames = new java.util.Properties();
            byte[] lang =
                    net.grug.minecraft.grug.GrugResourceIndex.mergeLang(
                            getGrugModsDirectory(), "en_us");
            if (lang != null) {
                for (String line :
                        new String(lang, java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                    int equals = line.indexOf('=');
                    if (equals > 0) {
                        modNames.setProperty(line.substring(0, equals), line.substring(equals + 1));
                    }
                }
            }
        }
        String path = id.substring("grug:".length()) + ".name";
        return modNames.getProperty("item.grug." + path, modNames.getProperty("tile.grug." + path));
    }

    private String vanillaName(String numericId) {
        if (vanillaNames == null) {
            vanillaNames = new java.util.Properties();
            try (java.io.InputStream in =
                    OrnitheAdapter.class.getResourceAsStream("/grug_vanilla_en_us.properties")) {
                vanillaNames.load(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            } catch (java.io.IOException e) {
                throw Grug.fatal("Could not read grug_vanilla_en_us.properties: " + e);
            }
        }
        return vanillaNames.getProperty(numericId);
    }

    /**
     * The mod the item belongs to, which the hover tooltip's mod line names (#870): a grug item, or
     * the item of a grug block, is the grug mod's, and a vanilla item answers null so the name's
     * namespace, which is {@code vanilla}, stands in for the game's own mod.
     */
    @Override
    @GrugGenerated("asks the game which item is a grug mod's: a unit test has no game")
    public String itemModId(Object itemObj) {
        if (itemObj instanceof Block) {
            // The block getItemFromRegistry answers where no vanilla item matches belongs to the
            // grug mod when grug declared it, and to the game otherwise.
            return itemObj instanceof GrugBlock ? "grug" : null;
        }
        Item item = asItem(itemObj);
        if (item instanceof GrugItem) {
            return "grug";
        }
        Block block = item.id < Block.BY_ID.length ? Block.BY_ID[item.id] : null;
        return block instanceof GrugBlock ? "grug" : null;
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return asItem(itemObj).getMaxStackSize();
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        if (itemObj instanceof Block) {
            // getItemFromRegistry answers the block itself when no vanilla item matches, and a
            // block is not an item on this version, so it is not a fuel either: the reference's
            // fuel lookup is an item lookup.
            return 0;
        }
        // Alpha's ItemStack keeps its damage in a public field and has no (Item, count, damage)
        // constructor.
        ItemStack stack = new ItemStack((Item) itemObj, 1);
        stack.metadata = damage;
        return FurnaceFuel.of(stack);
    }

    /**
     * The furnace's own fuel value for a stack, which Alpha names {@code getFuelTime} in
     * development and {@code m_22435140} at runtime. The method is private, so it is found among
     * the class's declared methods by its one {@code ItemStack} parameter and its int answer, which
     * holds whatever name the running game carries (#2429). Alpha has no crafting remainder, so
     * there is no container item to read.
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
     * What this loader's singleplayer answers, which is the whole answer here: Alpha has no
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
     * Adds the stack to the player's inventory, dropping whatever does not fit at their feet. Alpha
     * has no give command and its client is the server in singleplayer, so the inventory write is
     * the give.
     */
    @GrugGenerated(
            "the null-player and full-inventory arms: a run gives to the player it just cleared")
    private void giveItemToPlayer(PlayerEntity player, Object item, int count) {
        if (player == null) return;
        ItemStack stack = stackOf(item, count);
        if (!player.inventory.addItem(stack) && stack.size > 0) {
            player.dropItem(stack, false);
        }
    }

    @Override
    @GrugGenerated("the no-player arm: a run reads the cursor of the player it just cleared")
    public Object carriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return null;
        ItemStack stack = player.inventory.cursorItem;
        return stack == null ? null : stack.getItem();
    }

    @Override
    @GrugGenerated("the no-player arm: a run sets the cursor of the player it just cleared")
    public void setCarriedItem(Object itemObj) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.cursorItem = itemObj == null ? null : new ItemStack(asItem(itemObj));
    }

    @Override
    @GrugGenerated("the no-player arm: a run clears the cursor of the player it just cleared")
    public void deleteCarriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.cursorItem = null;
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
                GrugWorldAccess.blockId(
                        world, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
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
        if (!isOutOfHeightLimit(world, posY) && !world.isChunkLoaded(posX, posY, posZ)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(posX >> 4, posZ >> 4));
            return null;
        }
        Block block = blockAt(world, posX, posY, posZ);
        if (block == null) {
            return null;
        }
        int metadata = GrugWorldAccess.metadata(world, posX, posY, posZ);

        // BuildCraftBlockUtil.getItemStackFromBlock's order: the item id first and the quantity
        // second, each drawing the world's random where the block's own drop does. Alpha has no
        // drop damage method (its remaining Block.a(int) is the texture index), so the drop carries
        // no damage. dropItems draws the quantity first and one item id per unit, which is neither
        // the reference's order nor its one stack, so it is not used.
        int itemId = block.getDropItem(metadata, world.random);
        int count = block.getBaseDropCount(world.random);
        if (block instanceof GrugBlock && ((GrugBlock) block).isDoubleSlab(metadata)) {
            count *= 2;
        }
        return dropOrNothing(itemId, count);
    }

    /**
     * The reference's guards: an id of 0 or a count of 0 leaves nothing. Both are reachable, so
     * neither is excluded; the item lookup they guard is {@link #newDrop}.
     */
    private static BlockDrop dropOrNothing(int itemId, int count) {
        if (itemId <= 0 || count <= 0) {
            return null;
        }
        return newDrop(itemId, count);
    }

    /**
     * The item-table lookup: a drop path always names an id the item table holds, so its null arm
     * cannot be forced, and that is all this method is.
     */
    @GrugGenerated(
            "the item-table lookup: a drop path always names an id the item table holds, so the"
                    + " null arm cannot be forced")
    private static BlockDrop newDrop(int itemId, int count) {
        Item item = GrugLinkArms.tableEntry(Item.BY_ID, itemId);
        return item == null ? null : new BlockDrop(item, count, 0);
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
        int id = GrugWorldAccess.blockId(world, posX, posY, posZ);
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
     * <p>Alpha keeps a source block's metadata at 0 while a liquid that only flows carries its
     * decay there, so a spread or falling liquid answers false. Converting a flowing block back
     * into a source keeps its metadata, as this version's {@code FlowingLiquidBlock} does, so a
     * still block that never settled to 0 answers false too, which is the reference's own answer
     * for the same metadata on 1.2.5. A block of any id whose material is water's or lava's and
     * whose metadata is 0 is a source, which is the same liquid definition {@link #getLiquid} uses
     * rather than a second one.
     */
    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        Block block =
                GrugLinkArms.tableEntry(
                        Block.BY_ID, GrugWorldAccess.blockId(world, posX, posY, posZ));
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
        return GrugWorldAccess.metadata(world, posX, posY, posZ) == 0;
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
     * The test {@code NaturalSpawner.run} makes inline for every position it tries, repeated here
     * from the decompiled Alpha 1.1.2_01 class because it has no method of its own: a solid block
     * below, no solid block and no liquid in the space, and no solid block above it. Alpha's
     * spawner has one rule for every mob type, so there is no hostile variant to choose, and the
     * SafeSquares 1.2.0 checker's call has the same rule for the monster group on the versions it
     * targets. A block that is neither solid nor a liquid (a torch, a rail, a snow layer, fire)
     * keeps the space; Alpha has no tall grass, so no such block exists here.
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
        return GrugWorldAccess.blockId(
                        world, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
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
        return GrugWorldAccess.blockId(
                        world, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                == 0;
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
            // A discarded item stays listed until the world's next entity update.
            if (!item.removed && dx * dx + dy * dy + dz * dz <= radiusSquared) {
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
            if (!item.removed
                    && item.item.getItem() == asItem(itemObj)
                    && dx * dx + dy * dy + dz * dz <= radiusSquared) {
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
    public Object getLevel() {
        return MinecraftInstance.get().world;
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
    public boolean drawsFaceOverlays() {
        return true;
    }

    @Override
    public Object meshViewer() {
        return MinecraftInstance.get().player;
    }

    @Override
    public Object testPlayer() {
        return MinecraftInstance.get().player;
    }

    /**
     * The player's feet, which is where a test's room is anchored. This generation's client keeps
     * the eye height in {@code y}, so the feet are one eye below it; the a0.2.1 server's player
     * keeps the feet there instead, which {@link ServerOrnitheAdapter} answers (#1190).
     */
    protected double feetY(PlayerEntity player) {
        return GrugTestOrigin.feetOfEye(player.y);
    }

    @Override
    @GrugGenerated("no player: the run has no tests to build a room for until someone has joined")
    public void buildTestBox(int radius) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        GrugTestBox.build(this, getLevel(), player.x, feetY(player), player.z, radius, false);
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
                    + " a dedicated server, which has no client timer, is never launched")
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

        Object declared = matchDeclared(path);
        if (declared != null) return declared;

        Object vanillaItem = matchVanillaItem(path);
        if (vanillaItem != null) return vanillaItem;

        return matchVanillaBlock(path);
    }

    @GrugGenerated("declared registry match: a no-match fallback cannot be forced per entry")
    private Object matchDeclared(String path) {
        // Match custom grug items first
        for (Map.Entry<String, net.grug.minecraft.grug.GrugItemData> entry :
                GrugDeclarations.declaredItems.entrySet()) {
            if (entry.getKey().endsWith(":" + path) || entry.getKey().equals(path)) {
                Long fileId =
                        GrugDeclarations.itemDataByFileId.entrySet().stream()
                                .filter(e -> e.getValue().id.equals(entry.getKey()))
                                .map(Map.Entry::getKey)
                                .findFirst()
                                .orElse(null);
                if (fileId != null) {
                    for (Item item : Item.BY_ID) {
                        if (item instanceof GrugItem && ((GrugItem) item).itemFileId == fileId) {
                            return item;
                        }
                    }
                }
            }
        }

        // Match custom grug blocks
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
                            return Item.BY_ID[block.id];
                        }
                    }
                }
            }
        }

        return null;
    }

    @GrugGenerated("vanilla item reflection: the reflection failure is unreachable")
    private Object matchVanillaItem(String path) {
        // Match Vanilla Items via reflection. Alpha's clay ball is Item.CLAY.
        String wanted = path.equals("clay_ball") ? "clay" : path;
        for (Field field : Item.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers())
                    && Item.class.isAssignableFrom(field.getType())) {
                String fieldName = GrugVanillaNames.of(field);
                if (GrugVanillaIds.key(fieldName).equals(GrugVanillaIds.key(wanted))) {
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

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        ItemStack stack;
        if (itemObj instanceof Item) {
            Item item = asItem(itemObj);
            stack = new ItemStack(item, (int) count);
        } else {
            stack = new ItemStack((Block) itemObj, (int) count);
        }
        stack.metadata = (int) damage;
        return stack;
    }

    @Override
    public int maxItemStackCount() {
        // writeNbt writes Count as one byte, and readNbt reads it back as a signed int.
        return Byte.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).item.metadata;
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

    /**
     * Alpha's HUD always draws "Minecraft Alpha v1.1.2_01" at the top left, 8 pixels tall at y 2.
     */
    @Override
    public double hudTopInset() {
        return 12.0;
    }

    /** The mobs {@link #spawnMob} added, which the next room build removes with the items. */
    protected final List<Entity> spawnedMobs = new ArrayList<>();

    /**
     * Alpha has no water mobs, so its overlay shows two rows, and the squid the Beta ports count
     * does not exist.
     */
    @Override
    public boolean hasMobCategory(String category) {
        return ModLoaderAdapter.super.hasMobCategory(category) && !"water".equals(category);
    }

    /**
     * The class the game's own spawners count a category by: {@code Monster}, an interface that the
     * monsters and the slime implement, for the one with the 200 cap, and {@code AnimalEntity} for
     * the one with the 15 cap. {@code SurvivalInteractionManager} builds both spawners.
     */
    private static Class<?> mobType(String category) {
        return "hostile".equals(category) ? Monster.class : AnimalEntity.class;
    }

    /** {@code World.getEntityCount} of the category's class, which is what the spawner counts. */
    @Override
    public int countMobs(Object levelObj, String category) {
        return ((World) levelObj).getEntityCount(mobType(category));
    }

    /** The spawners' flat caps: the world spawns a category only while its count is below it. */
    @Override
    public int getMobCap(Object levelObj, String category) {
        return GrugMobCap.alphaCap(category);
    }

    /** Every entity of the kind in the world's own list, in a list that is safe to remove from. */
    protected List<Entity> entitiesOf(World world, String kind) {
        Class<?> type = "item".equals(kind) ? ItemEntity.class : mobType(kind);
        List<Entity> found = new ArrayList<>();
        for (Object entity : new ArrayList<Object>(world.entities)) {
            if (type.isInstance(entity)) {
                found.add((Entity) entity);
            }
        }
        return found;
    }

    /**
     * Removes the entities the way the item sweep removes items: dead, out of the chunk and the
     * list.
     */
    @Override
    public void removeEntities(Object levelObj, String kind) {
        World world = (World) levelObj;
        for (Entity entity : entitiesOf(world, kind)) {
            entity.remove();
            world.getChunk((int) Math.floor(entity.x), (int) Math.floor(entity.z))
                    .removeEntity(entity);
            world.entities.remove(entity);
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

    /** Alpha saves {@code Sheep} where a later version's registry says {@code minecraft:sheep}. */
    private static String savedEntityName(String id) {
        if (!id.startsWith("minecraft:") || id.length() == "minecraft:".length()) {
            return id;
        }
        int start = "minecraft:".length();
        return Character.toUpperCase(id.charAt(start)) + id.substring(start + 1);
    }

    /**
     * Creates the mob and adds it to the level, recording it for the room build's item sweep only
     * when {@code track} is set, which is what {@link #spawnWorldMob} leaves off (#2128).
     */
    private boolean spawnMob(
            Object levelObj, String id, double x, double y, double z, boolean track) {
        World world = (World) levelObj;
        Entity entity = Entities.createSilently(savedEntityName(id), world);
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
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        World world = (World) levelObj;
        for (Entity mob : spawnedMobs) {
            // The mob sweep ran first and took every mob the box held. What is left stands
            // outside it, and goes here wherever it is, so no mob a test spawned with spawn_mob
            // outlives it (#2066).
            mob.remove();
            world.getChunk((int) Math.floor(mob.x), (int) Math.floor(mob.z)).removeEntity(mob);
            world.entities.remove(mob);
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
            // query finds it again, which is how a dropped item survived the sweep and made
            // autocrafting_table_pipe-Test flaky (#427). 1.2.5-forge already removes from the
            // chunk for the same reason.
            item.remove();
            world.getChunk((int) Math.floor(item.x), (int) Math.floor(item.z)).removeEntity(item);
            world.entities.remove(item);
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
            // Alpha's player is a mob, so the query finds the operator who started the run standing
            // in the room the build is about to clear. Removing them takes the camera and the hand
            // the captures are taken with, and their own entity id, out of the run (#2066).
            if (mob instanceof PlayerEntity) {
                continue;
            }
            mob.remove();
            world.getChunk((int) Math.floor(mob.x), (int) Math.floor(mob.z)).removeEntity(mob);
            world.entities.remove(mob);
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

        // The feet, because a room is anchored there and this version's y is the eye.
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(level, x, y, z), player.x, feetY(player), player.z);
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

                // Alpha's hand renderer draws the hand at the camera angles themselves, so this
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

    /** Holds captures back until a redraw this client asked for has been built. */
    public void noteRenderBusy() {
        renderSettle.noteBusy();
    }

    /**
     * The client's copy of the blocks a test has placed, for the frame hook to sample. See #804.
     */
    private final GrugBlockSync blockSync = new GrugBlockSync();

    /**
     * Whether the frame that just finished still had work in it: a rebuild the renderer did not get
     * to, a frame drawn before the world exists (a hotkey run's title screen), or a first-person
     * hand that was still moving.
     *
     * <p>This runs from the render path, after the frame was drawn, so the renderer's list is what
     * that frame left behind: a chunk still in it and in view was not drawn, and the frame a
     * capture would read is therefore not the settled scene. It is sampled per frame rather than
     * per game tick because the game draws fewer frames than it runs ticks, so a tick-based answer
     * can pass while the frame a capture reads is still the older one. See #257.
     *
     * <p>Alpha compiles the chunks it can see within the frame, so the pending case is a frame that
     * ran out of time on a loaded runner, and a CI run loads its world at the title screen before
     * its first frame, so neither case fired in any of this loader's own runs. The idle answer
     * stays measured through the caller's outcome: the screenshot tests pass only when this settles
     * on the frame their capture reads.
     */
    @GrugGenerated("settle: a frame that ran out of time, or was drawn before the world exists")
    private boolean frameHadPendingWork() {
        Minecraft minecraft = MinecraftInstance.get();
        World world = minecraft.world;
        WorldRenderer worldRenderer = minecraft.worldRenderer;
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (world == null || worldRenderer == null || player == null) {
            return true;
        }
        // Alpha drains at most 1000 light updates per call, and a test's room build queues far
        // more, so a frame can be baked from light that is still queued just like on Beta.
        // Draining the queue in full here makes the answer "the light has no work left" without a
        // time budget, as the two Beta loaders do. World.updateLight force-flushes once the queue
        // passes 100,000, so the loop cannot spin forever even if propagation outruns the drain.
        // See #417 and #424.
        //
        // The drain is about the queue and not about the mesh. An update it runs changes the field
        // through the quiet setter, so a section it moved light in keeps the mesh it was baked with
        // until a remesh marks it, and the field it leaves is not the one the blocks define. A test
        // that writes blocks after the room build settled can therefore still capture light it
        // moved; #1825 holds what that costs the a1 capture and the fix it needs here.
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
        return handMoved(minecraft, player);
    }

    /**
     * Whether the hand moved after the frame that finished last, which is the work a settle poll
     * asks about. The rise a held item change starts can finish inside one frame's batch of ticks
     * on this loader, because the height moves at most 0.4 a tick, so no frame hook may ever see
     * the pair differ; the poll is what holds the answer back until two frames have been drawn
     * after it (#961, #2203).
     *
     * <p>A client with no world or player draws no frame a capture could read, and every frame it
     * did draw was counted busy by {@link #frameHadPendingWork}, so the answer is true for it too.
     * That guard is unreachable from a test's settle wait, which runs in a world with a player.
     */
    @GrugGenerated("the no-world and no-player arms: a settle wait runs in a world with a player")
    private boolean handMovedNow() {
        Minecraft minecraft = MinecraftInstance.get();
        PlayerEntity player = GrugClientPlayer.of(minecraft);
        if (minecraft.world == null || player == null) {
            return true;
        }
        return handMoved(minecraft, player);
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
     * golden was accepted with. See {@link GrugRenderSettle#handMoved}.
     *
     * <p>Its two callers have already returned when the world or the player is missing: the frame
     * hook asks after {@link #frameHadPendingWork} proved both, and the settle poll through {@link
     * #handMovedNow}, so the renderer it reads is the one a client with a world has and it carries
     * no guard of its own.
     */
    private static boolean handMoved(Minecraft minecraft, PlayerEntity player) {
        ItemInHandRendererAccess hand =
                (ItemInHandRendererAccess) minecraft.gameRenderer.itemInHandRenderer;
        return GrugRenderSettle.handMoved(
                hand.grug$handHeight(),
                hand.grug$lastHandHeight(),
                0.0F,
                0.0F,
                player.getAttackAnimationProgress(1.0F),
                player.getAttackAnimationProgress(0.0F));
    }

    @Override
    public boolean registersModRecipes() {
        // GrugRecipeHelper registers the mods' data/<namespace>/recipes tree at startup.
        return true;
    }

    /**
     * The recipe screen's index, built the first time a recipe call asks for it and kept for the
     * run. Alpha 1.1.2_01 registers its recipes once, in the crafting list and the furnace's two
     * tables, so nothing can make the index stale. {@link ServerOrnitheAdapter} answers an empty
     * one.
     */
    private final GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(this, OrnitheRecipeIndex::build);
    }

    /**
     * This version's client keeps the eye in {@code y}, so the position is the eye the room's
     * camera is measured from. The a0.2.1 server's player keeps the feet there, so it overrides
     * this to add the eye height above {@link #feetY} (#1190).
     */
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
     * not received crashes Alpha's light update, so it answers false instead.
     *
     * <p>{@code setPositionAndAngles} takes the feet, not this version's eye-height player.y, so
     * the position the API gave passes straight through.
     *
     * <p>Excluded from coverage because a client run that has a test to move always has a local
     * player and a world, so those two arms of the guard cannot be entered; the unloaded-chunk arm
     * is what {@code set_player_position_unloaded-Test.grug} asks for.
     */
    @Override
    @GrugGenerated("the no-player arm: a run that moves a player has one and a world to move it in")
    public boolean setPlayerPositionForTest(double x, double y, double z) {
        PlayerEntity player = GrugClientPlayer.get();
        Minecraft mc = MinecraftInstance.get();
        boolean hasWorld = mc.world != null;
        boolean chunkLoaded =
                hasWorld && mc.world.isChunkLoaded((int) Math.floor(x), 64, (int) Math.floor(z));
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, chunkLoaded)) {
            return false;
        }
        player.setPositionAndAngles(x, y, z, player.yaw, player.pitch);
        GrugTestPlayerPin.retarget(x, y, z);
        return true;
    }

    /**
     * Test only: Alpha 1.1.2_01 predates the nether, which arrived in Alpha 1.2.0, and the game
     * knows no dimension number or provider beyond the world it loaded, so the overworld is the one
     * dimension this player can be asked for and every other key answers false (#2158). False is
     * the documented answer for a dimension this version does not have, so a test that reads it
     * skips the switch rather than pretending to travel.
     */
    @Override
    @GrugGenerated(
            "the null arm: the host refuses a name GrugLevelKey cannot write before this is asked")
    public boolean setDimensionForTest(String dimension) {
        GrugLevelKey.Parsed parsed = GrugLevelKey.parse(dimension);
        if (parsed == null) {
            return false;
        }
        return parsed.numbered() && parsed.number() == 0;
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
        // frames a fixture identically.
        //
        // A fixed far-off coordinate like 10000,100,10000 would let no terrain bleed into the
        // background, but it reliably crashes Alpha: teleporting into a chunk the client has not
        // lit yet makes World.doLightUpdates recurse through World.updateLight and
        // LightUpdate.run until the stack overflows, which killed the test run roughly one time in
        // four. This snap is safe because it stays inside the player's own block, which is inside
        // the chunk already loaded and lit around them.
        //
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
        // Read back, so the pin writes the client's own arithmetic. See #1580.
        GrugTestPlayerPin.hold(
                GrugTestPlayerSnap.blockCentre(savedX),
                GrugTestOrigin.feetOfEye(savedY),
                GrugTestPlayerSnap.blockCentre(savedZ));
    }

    /**
     * Puts the player back on the pose the snap, or the last {@code set_player_position}, gave
     * them, at the head and the tail of each client tick. Whatever moved them since, a crowd of
     * mobs pushing or hitting them, would otherwise move the camera a capture is drawn from
     * (#1580). The velocity goes too, because the game moves the player by the velocity the
     * previous tick ended with.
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
        player.updatePositionAndAngles(
                pose.x, GrugTestOrigin.clientEye(pose.y), pose.z, player.yaw, player.pitch);
        player.velocityX = 0.0;
        player.velocityY = 0.0;
        player.velocityZ = 0.0;
    }

    /**
     * The joined client's hold, on x and z alone (#3294). It writes only when something moved the
     * player, so a player standing still is never set again at a height the floor's rounding could
     * sink them from (#1688).
     */
    @GrugGenerated("a mob has to push the player at the right moment for the write to be needed")
    private static void holdColumnForTest(PlayerEntity player, GrugTestPlayerPin.Pose pose) {
        if (player.x != pose.x || player.z != pose.z) {
            player.updatePositionAndAngles(pose.x, player.y, pose.z, player.yaw, player.pitch);
        }
        player.velocityX = 0.0;
        player.velocityZ = 0.0;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void restorePlayerAfterTest() {
        // A no-op on a side with no client player to snap, which Alpha has no process for. The
        // runner calls this for every test that ends, so it must not report an error for those.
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
        Minecraft minecraft = MinecraftInstance.get();
        // A joined client's cursor is a copy of the one its server holds, and Alpha's inventory
        // screen drops what it holds as it closes, which the server takes as a new item.
        if (minecraft.player != null && minecraft.world.isMultiplayer) {
            minecraft.player.inventory.cursorItem = null;
        }
        minecraft.openScreen(null);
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
        PlayerEntity player = (PlayerEntity) playerObj;
        GrugClientPlayer.openInventory(player);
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
        // This version has no GUI scale option: every Window works the factor out from the
        // framebuffer when it is built, so an override covers the HUD, the world and every screen
        // from one place (see WindowMixin).
        GrugGuiScale.setForced(
                scale, MinecraftInstance.get().width, MinecraftInstance.get().height);
        Minecraft minecraft = MinecraftInstance.get();
        if (minecraft.screen == null) return;
        // A fresh Window answers the new GUI size, and the open screen is laid out at it as its
        // own open does.
        Window window = new Window(minecraft.width, minecraft.height);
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
    public double screenHeightForTest() {
        if (refuseWithoutAClient("TestTickContext.screen_height")) return 0.0;
        Minecraft minecraft = MinecraftInstance.get();
        return minecraft.screen == null ? 0.0 : minecraft.screen.height;
    }

    @Override
    public double terminalRowsForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_terminal_rows")) return 0.0;
        Object screen = MinecraftInstance.get().screen;
        return screen instanceof GrugScreen ? ((GrugScreen) screen).terminalRows() : 0.0;
    }

    @Override
    public List<GrugItemView> openItemViews() {
        if (refuseWithoutAClient("TestTickContext.gui_item_view_item")) {
            return Collections.emptyList();
        }
        Object screen = MinecraftInstance.get().screen;
        return screen instanceof GrugScreen
                ? ((GrugScreen) screen).itemViews()
                : Collections.<GrugItemView>emptyList();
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
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public BufferedImage captureScreenshot(double x1, double y1, double x2, double y2) {
        if (!rectangleIsValid("Screenshot.capture", x1, y1, x2, y2)) return null;
        if (refuseWithoutAClient("Screenshot.capture")) return null;
        return captureChecked("Screenshot.capture", x1, y1, x2, y2);
    }

    /**
     * Reports a rectangle that is out of range or empty and answers false, or answers true. Runs
     * before anything that needs a client, so a dedicated server reports a typo'd coordinate as the
     * typo it is, as the other adapters do, rather than as a refusal.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private boolean rectangleIsValid(String operation, double x1, double y1, double x2, double y2) {
        // Validate the arguments before touching GL, so a typo'd coordinate is reported as a typo
        // rather than as a mysterious capture failure. (1300 instead of 130 is an easy mistake to
        // make while writing a new test, and is the whole reason this lists the offending name.)
        String bad = checkCoordinate("x1", x1, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y1", y1, GrugScreenshots.HEIGHT);
        if (bad == null) bad = checkCoordinate("x2", x2, GrugScreenshots.WIDTH);
        if (bad == null) bad = checkCoordinate("y2", y2, GrugScreenshots.HEIGHT);
        if (bad != null) {
            Grug.hostFunctionErrorHappened(Grug.statePtr, operation + ": " + bad);
            return false;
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
            return false;
        }
        return true;
    }

    /**
     * Checks the rectangle and reads it, reporting {@code operation} as the thing that wanted it.
     *
     * <p>Both screenshot entry points share this so a bad coordinate is reported the same way
     * either way; only the name in front of the message differs, so a test reading the log can tell
     * which call it was.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private BufferedImage captureChecked(
            String operation, double x1, double y1, double x2, double y2) {
        if (!rectangleIsValid(operation, x1, y1, x2, y2)) {
            return null;
        }

        // A defensive safety net rather than the primary sizing mechanism: R forces 1280x720
        // around a test run. If that ever stops happening, a mismatch here is much easier to
        // diagnose than a screen of subtly wrong pixels.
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
     * Reads back a rectangle of the frame that's currently on screen.
     *
     * <p>This runs from Minecraft.tick(), i.e. after the previous frame was rendered but before
     * this one is drawn, so the frame of interest is whatever was drawn most recently. On LWJGL 2
     * that is the <em>back</em> buffer, which is also GL's default read buffer, so no glReadBuffer
     * call is needed. Reading the front buffer instead was tried first and returns solid black
     * here: this stack (LWJGL 2 + Mesa under Xvfb) doesn't leave the rendered frame readable
     * through the front buffer at this point in the loop.
     *
     * <p>Coordinate convention, shared with the M cursor-position readout: the rectangle
     * (x1,y1,x2,y2) is in screen space with the origin at the top left, but GL's origin is the
     * bottom left. A screen row {@code y} is therefore GL row {@code height - 1 - y}, which puts
     * the bottom edge of the crop at GL row {@code height - y2}. glReadPixels then fills the buffer
     * bottom row first, so rows are written into the image in reverse to land the right way up.
     */
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    private static BufferedImage captureRectangle(
            String operation, int x1, int y1, int x2, int y2, int windowHeight) {
        int width = x2 - x1;
        int height = y2 - y1;
        int glY = windowHeight - y2;

        ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4);

        try {
            GL11.glReadBuffer(GL11.GL_BACK);
            GL11.glReadPixels(x1, glY, width, height, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
        } catch (RuntimeException e) {
            // A Java exception escaping into the JNI layer gets described and cleared there, and
            // the script carries on, which would turn a broken capture into a passing test. Report
            // it the way every other problem here is reported, so that the script aborts instead.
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
            // Absolute gets, because glReadPixels leaves the buffer's position wherever it likes
            // (LWJGL rewinds it before the read), so its position and limit can't be relied on
            // afterwards. glReadPixels also fills the buffer bottom row first, hence the reversed
            // row index: the image's row 0 has to be the crop's top row, which is the buffer's
            // last.
            BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    int index = (row * width + column) * 4;
                    int r = pixels.get(index) & 0xFF;
                    int g = pixels.get(index + 1) & 0xFF;
                    int b = pixels.get(index + 2) & 0xFF;
                    // index + 3 is alpha, which the framebuffer may not even have; unused.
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

    @Override
    public void addBolt(Object levelObj, double[] from, double[] to, int rgb) {
        if (getSide() != GrugSide.CLIENT || "true".equals(System.getenv("GRUG_CI"))) return;
        drawBolt(levelObj, from, to, rgb);
    }

    @GrugGenerated("a CI client returns before this, so no test reaches the particle")
    private static void drawBolt(Object levelObj, double[] from, double[] to, int rgb) {
        GrugEffectParticle.bolt((World) levelObj, from, to, rgb);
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
        GrugEffectParticle.glow((World) levelObj, texture, at, velocity, rgb, size, endSize, ticks);
    }

    @Override
    public boolean placeItem(
            Object levelObj, double x, double y, double z, int face, Object stackObj) {
        World world = (World) levelObj;
        ItemStack stack = (ItemStack) stackObj;
        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);
        int before = GrugWorldAccess.blockId(world, blockX, blockY, blockZ);
        Block there = before > 0 && before < Block.BY_ID.length ? Block.BY_ID[before] : null;
        if (stack == null || stack.size <= 0) return false;
        if (there != null && !GrugPartPlacement.replaceable(there)) return false;

        // Alpha places through a player, so a throwaway one holds a copy of one of the stack and
        // clicks the neighbour that the face of the cell touches.
        PlayerEntity placer = new PlayerEntity(world) {};
        ItemStack held = GrugStackData.copy(stack, new ItemStack(stack.id, 1, stack.metadata));
        placer.inventory.setItem(placer.inventory.selectedSlot, held);
        // A part item goes into the cell itself and its host's use export gets the given face.
        if (Item.BY_ID[stack.id] instanceof GrugItem
                && GrugPartPlacement.placeInCell(
                        ((GrugItem) Item.BY_ID[stack.id]).itemFileId,
                        world,
                        placer,
                        blockX,
                        blockY,
                        blockZ,
                        face)) {
            ItemStack left = placer.inventory.getItem(placer.inventory.selectedSlot);
            return left == null || left.size <= 0;
        }
        int[] step = FACE_STEPS[face];
        boolean used =
                held.useOn(
                        placer, world, blockX - step[0], blockY - step[1], blockZ - step[2], face);
        return used && GrugWorldAccess.blockId(world, blockX, blockY, blockZ) != before;
    }

    static final int[][] FACE_STEPS = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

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

        // In Alpha, World.getBlock() hands back a block id rather than a Block.
        int blockId = GrugWorldAccess.blockId(world, blockX, blockY, blockZ);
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
        int blockId = GrugWorldAccess.blockId(world, blockX, blockY, blockZ);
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
    public void addColoredDust(Object levelObj, double x, double y, double z, int rgb) {
        if (getSide() != GrugSide.CLIENT || "true".equals(System.getenv("GRUG_CI"))) return;
        drawDust(levelObj, x, y, z, rgb);
    }

    @GrugGenerated("a CI client returns before this, so no test reaches the particle")
    private static void drawDust(Object levelObj, double x, double y, double z, int rgb) {
        GrugDustParticle.spawn((World) levelObj, x, y, z, rgb);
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
        int blockId = GrugWorldAccess.blockId(world, x, y, z);
        if (blockId <= 0 || blockId >= Block.BY_ID.length) {
            return null;
        }
        return Block.BY_ID[blockId];
    }

    @Override
    public boolean drawsBlockBoxesAndDecals() {
        return true;
    }

    @Override
    public Object blockOfItem(Object item) {
        if (item instanceof Block) return item;
        if (item instanceof Item && ((Item) item).id < Block.BY_ID.length) {
            return Block.BY_ID[((Item) item).id];
        }
        return null;
    }
}
