package net.grug.minecraft.forge125.block.entity;

import net.grug.minecraft.core.GrugBlockOutputs;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge125.block.GrugBlock;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityHolder;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugObject;
import net.grug.minecraft.grug.GrugPower;
import net.grug.minecraft.grug.GrugSavedLists;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.minecraft.src.Block;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.EnumSkyBlock;
import net.minecraft.src.IInventory;
import net.minecraft.src.InventoryBasic;
import net.minecraft.src.ItemStack;
import net.minecraft.src.NBTTagCompound;
import net.minecraft.src.NBTTagList;
import net.minecraft.src.Packet;
import net.minecraft.src.TileEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tile entity behind every {@link GrugBlock}: a grug-scripted inventory and tick hook.
 *
 * <p>1.2.5 instantiates tile entities generically (through {@code TileEntity.createAndLoadEntity}
 * and a registered class mapping), so the real inventory size is not known until the block is in
 * the world. The backing array therefore starts empty and is sized lazily from the block.
 */
public class GrugBlockEntity extends TileEntity
        implements IInventory,
                GrugSavedNumbers.Holder,
                GrugSavedStrings.Holder,
                GrugSavedLists.Holder,
                GrugPower.Holder,
                GrugEntityHolder {
    private long entityHandle = 0;
    private long tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private long renderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean renderFnIdResolved = false;
    private long frameRenderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean frameRenderFnIdResolved = false;
    private long boundsFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean boundsFnIdResolved = false;
    private boolean initStarted = false;

    /**
     * The host entities this block entity's member scope created, rooted here so they live exactly
     * as long as the block entity and are freed with it (the legacy GrugEntity.childEntities idea).
     */
    public final List<GrugObject> childEntities = new ArrayList<>();

    private ItemStack[] stacks = new ItemStack[0];
    private final GrugBlockOutputs outputs = new GrugBlockOutputs();
    private boolean sized = false;

    /**
     * The cached recipe result, in a one-slot container of its own so it never takes an inventory
     * address: {@link #getSizeInventory()} reports only the grid. The adapter's recipe lookup fills
     * it, the GUI result slot renders it, and taking from either path removes from this same slot.
     */
    private final InventoryBasic resultInventory = new InventoryBasic("Crafting Result", 1);

    /** The light, signals and name set on this block (#2439). */
    public GrugBlockOutputs outputs() {
        return outputs;
    }

    public void setLight(int value) {
        if (outputs.setLight(value)) {
            relight();
            GrugSavedDataSync.changed(this);
        }
    }

    private void relight() {
        if (worldObj != null) {
            worldObj.updateLightByType(EnumSkyBlock.Block, xCoord, yCoord, zCoord);
            worldObj.markBlockNeedsUpdate(xCoord, yCoord, zCoord);
        }
    }

    public void setRedstoneOutput(int face, int strength) {
        if (outputs.setRedstone(face, strength) && worldObj != null) {
            worldObj.notifyBlocksOfNeighborChange(
                    xCoord, yCoord, zCoord, worldObj.getBlockId(xCoord, yCoord, zCoord));
        }
    }

    public String getCustomName() {
        return outputs.customName();
    }

    public void setCustomName(String name) {
        outputs.setCustomName(name);
    }

    private void ensureSized() {
        if (sized) return;
        sized = trySizeInventory();
    }

    /** The one-slot container holding the cached crafting result. */
    public IInventory getResultInventory() {
        return resultInventory;
    }

    /** Caches the recipe result, or clears it when {@code stack} is null. */
    public void setResultStack(ItemStack stack) {
        resultInventory.setInventorySlotContents(0, stack);
    }

    /** Removes up to {@code amount} from the cached result and returns what was removed. */
    public ItemStack takeResultStack(int amount) {
        return resultInventory.decrStackSize(0, amount);
    }

    /** The cached result as it stands, or null when there is none. */
    public ItemStack getResultStack() {
        ItemStack stack = resultInventory.getStackInSlot(0);
        return stack != null && stack.stackSize > 0 ? stack : null;
    }

    private void initGrug() {
        if (entityHandle != 0 || initStarted) return;

        initStarted = true;
        entityHandle = createGrugEntity();

        if (entityHandle != 0) {
            tickFnId = Grug.getExportFnId("BlockEntity", "tick");
            long initFnId = Grug.getExportFnId("BlockEntity", "init");
            if (initFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                GrugEntities.callBlockEntityInit(entityHandle, initFnId, childEntities, this);
            }
        }
    }

    @GrugGenerated(
            "inventory/entity setup guards: the world and block are not controllable in tests")
    private boolean trySizeInventory() {
        if (worldObj == null) return false;

        Block block = Block.blocksList[worldObj.getBlockId(xCoord, yCoord, zCoord)];
        if (!(block instanceof GrugBlock)) return false;

        stacks = new ItemStack[((GrugBlock) block).getInventorySize()];
        return true;
    }

    @GrugGenerated(
            "inventory/entity setup guards: the world and block are not controllable in tests")
    private long createGrugEntity() {
        ensureSized();
        if (worldObj == null) return 0;

        Block block = Block.blocksList[worldObj.getBlockId(xCoord, yCoord, zCoord)];
        if (!(block instanceof GrugBlock)) return 0;

        long fileId = ((GrugBlock) block).getEntityFileId();
        if (fileId == Grug.INVALID_GRUG_FILE_ID) return 0;

        return GrugEntities.createEntityWithOwner(fileId, childEntities, this);
    }

    /**
     * Called by {@link GrugBlock#onBlockAdded} once the placed tile is in its chunk's map, which is
     * this loader's closest thing to 1.20.6's {@code onLoad}, so the grug entity is created then
     * rather than on the first {@code updateEntity()}, a tick later.
     *
     * <p>{@code validate()} would be earlier still, but 1.2.5 calls it before it puts the tile in
     * the map. An {@code init} that looks up its own position then finds no tile, and the lookup
     * creates and validates another, which recurses until the stack overflows. A chunk read from
     * disk validates its tiles before the chunk provider even holds the chunk, so such a tile is
     * left to the first {@code updateEntity()}, which is when 1.2.5 starts ticking it anyway.
     */
    public void onRegistered() {
        initGrug();
    }

    /**
     * Called when the game puts this tile into a chunk that is in a world, on both sides, which is
     * the moment a joined client's fresh copy is made. This version's chunk packet carries no tile
     * entity data, so that copy holds nothing until the server's updater sends the packet below.
     * The render path waits for it (#1053). A server's own copy and a singleplayer world hold the
     * data the script wrote, so they never wait.
     */
    @Override
    public void validate() {
        super.validate();
        GrugSavedDataSync.clientCopyCreated(this, worldObj != null && worldObj.isRemote);
    }

    /**
     * The packet the game sends a client that starts tracking this tile's chunk, and the one it
     * sends on every block change (#1053), through the name 1.2.5 gives this method.
     *
     * <p>1.2.5's own tile entity data packet carries three ints and no NBT, so grug's packet is the
     * only one that can carry the saved data. Without it a joined client's copy would stay empty
     * until a script happened to save something, and a custom-rendered block would draw nothing.
     * The redraw flag rebuilds the section, because the client may already have built its mesh from
     * the empty copy.
     *
     * <p>This is declared without {@code @Override} because the game's client classes do not carry
     * the method: only the dedicated server's copy of {@code TileEntity} has it, and a client never
     * calls it. The server build's inheritance pass renames it to the name that copy gives the
     * method.
     */
    public Packet getDescriptionPacket() {
        return new GrugSavedDataPacket(this, true);
    }

    @Override
    public void updateEntity() {
        super.updateEntity();

        if (entityHandle == 0) {
            initGrug();
        }

        // A client joined to a server holds a copy of this block entity that the server's saved
        // data keeps current, and the server's copy runs the script. Running it here too moved the
        // pipe's items on the client's copy, which reported a runtime error into the chat line a
        // capture then drew (#1213).
        if (worldObj != null && worldObj.isRemote) {
            return;
        }

        if (entityHandle != 0 && tickFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            GrugEntities.callExportFnWithOwner(entityHandle, tickFnId, new ArrayList<>(), null);
        }
    }

    /**
     * This block entity's grug entity handle, or 0 when it has none yet.
     *
     * <p>A chunk can be compiled before the block entity has ticked, which is when its geometry is
     * drawn, so the render path inits rather than assuming a tick got there first.
     */
    public long getGrugEntityHandle() {
        initGrug();
        return entityHandle;
    }

    @Override
    public long grugEntityHandle() {
        return getGrugEntityHandle();
    }

    @Override
    public long liveGrugEntityHandle() {
        return entityHandle;
    }

    /**
     * The id of the {@code render} export, looked up once and remembered, because a chunk compile
     * asks for it per block and the lookup goes through the state lock.
     *
     * <p>This is never {@link Grug#INVALID_GRUG_EXPORT_FN_ID}. grug builds its table of export ids
     * from {@code mod_api.json} rather than from the files that are loaded, and this PR adds {@code
     * render} to that table, so the id resolves on every loader whatever any script exports.
     * Whether <em>this</em> block entity's script has one is a different question, and the engine
     * answers it by declining the call without reporting, so it shows up as a pass that drew
     * nothing. See {@link net.grug.minecraft.grug.GrugBlockGeometry}.
     */
    public long getRenderFnId() {
        if (!renderFnIdResolved) {
            renderFnId = Grug.getExportFnId("BlockEntity", "render");
            renderFnIdResolved = true;
        }
        return renderFnId;
    }

    /**
     * The id of the {@code render_frame} export, looked up once and remembered, the same way as
     * {@link #getRenderFnId()}: this is asked for every frame the block is in view.
     *
     * <p>This is never {@link Grug#INVALID_GRUG_EXPORT_FN_ID} either. A block entity whose script
     * has no {@code render_frame} is asked anyway, and the engine declines the call without
     * reporting, so a machine with nothing that moves between frames needs no branch of its own.
     */
    public long getFrameRenderFnId() {
        if (!frameRenderFnIdResolved) {
            frameRenderFnId = Grug.getExportFnId("BlockEntity", "render_frame");
            frameRenderFnIdResolved = true;
        }
        return frameRenderFnId;
    }

    /**
     * The id of the {@code render_bounds} export, looked up once and remembered, because this is
     * asked for every frame the block declares render bounds.
     *
     * <p>A block entity whose script has no {@code render_bounds} is asked anyway, and the engine
     * declines the call without reporting, so it declares no volume and its frame pass draws
     * nothing.
     */
    public long getBoundsFnId() {
        if (!boundsFnIdResolved) {
            boundsFnId = Grug.getExportFnId("BlockEntity", "render_bounds");
            boundsFnIdResolved = true;
        }
        return boundsFnId;
    }

    /**
     * Zero for a block that declared {@code set_frame_render_bounds}, so this version's tile entity
     * renderer visits it however far its own block is (#2453). That renderer's only cull is a
     * 64-block distance test, while the volume the block's {@code render_bounds()} declares can be
     * in view with the block far outside it: a camera inside a marked area draws the box from a
     * mark behind it. The frame renderer then tests the declared union against the frustum.
     */
    @Override
    public double getDistanceFrom(double x, double y, double z) {
        Block block = getBlockType();
        if (block instanceof GrugBlock && ((GrugBlock) block).drawsFrameRenderBounds()) {
            return 0.0D;
        }
        return super.getDistanceFrom(x, y, z);
    }

    /**
     * Called when a neighbouring block changes, so the script can re-evaluate its connections
     * instead of polling every tick.
     */
    public void notifyNeighborChanged() {
        initGrug();

        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "on_neighbor_change");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_on_neighbor_change(entityHandle);
            }
        }
    }

    @Override
    public void invalidate() {
        super.invalidate();

        teardownGrugEntity();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();

        // 1.2.5 does not call invalidate() when a chunk unloads; it calls this instead and keeps
        // the tile, re-adding it on the next load. Destroy the VM entity so it cannot outlive the
        // tile (a stale entity fails to resolve its own handle on the next hot reload), and clear
        // initStarted so updateEntity builds a fresh one once the chunk comes back.
        teardownGrugEntity();
        initStarted = false;
    }

    private void teardownGrugEntity() {
        if (entityHandle != 0) {
            Grug.destroyEntity(entityHandle);
            entityHandle = 0;
            GrugEntities.clearRoots(childEntities);
        }
    }

    // --- Inventory Implementation ---

    @Override
    public int getSizeInventory() {
        ensureSized();
        return stacks.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length) return null;
        return stacks[slot];
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length || stacks[slot] == null) return null;

        ItemStack result;
        if (stacks[slot].stackSize <= amount) {
            result = stacks[slot];
            stacks[slot] = null;
        } else {
            result = stacks[slot].splitStack(amount);
            if (stacks[slot].stackSize == 0) {
                stacks[slot] = null;
            }
        }

        onInventoryChanged();

        initGrug();

        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "item_extracted");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_item_extracted(entityHandle, slot, amount);
            }
        }

        return result;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length) {
            // A write outside the inventory is a bounded defect in the caller, not something to
            // drop silently: the caller has usually taken the stack from its source already, so a
            // no-op here destroys it. The report fails the scope that asked and the game carries
            // on (#1205).
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Grug block entity write: slot "
                            + slot
                            + " is outside the inventory of "
                            + stacks.length
                            + " slots.");
            return;
        }

        stacks[slot] = stack;
        if (stack != null && stack.stackSize > getInventoryStackLimit()) {
            stack.stackSize = getInventoryStackLimit();
        }

        onInventoryChanged();

        initGrug();

        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "item_inserted");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_item_inserted(
                        entityHandle, slot, stack != null ? stack.stackSize : 0);
            }
        }
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length) return null;

        ItemStack stack = stacks[slot];
        stacks[slot] = null;
        return stack;
    }

    public void notifyOutputTaken(int amount) {
        initGrug();

        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "output_taken");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_output_taken(entityHandle, amount);
            }
        }
    }

    @Override
    public String getInvName() {
        return "Grug Inventory";
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
        return withinReach(player);
    }

    @GrugGenerated("container reachability: the game only asks with the GUI open")
    private boolean withinReach(EntityPlayer player) {
        return worldObj.getBlockTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openChest() {}

    @Override
    public void closeChest() {}

    /**
     * A saved number changed, so the chunk has to be saved with it, and the client's copy of the
     * block entity is sent the data the frame pass reads from it. On a dedicated server the script
     * writes this copy, and the client's holds the old numbers until it is told.
     */
    @Override
    public void markSavedNumbersChanged() {
        onInventoryChanged();
        // Only a change the client has not been sent, because a script may save the same value
        // every tick and each send is a packet.
        GrugSavedDataSync.changed(this);
    }

    /**
     * The energy this block entity holds changed, so the chunk has to be saved with it, and the
     * client's copy of the block entity is sent the store a frame pass may read from it.
     */
    @Override
    public void markEnergyChanged() {
        onInventoryChanged();
        GrugSavedDataSync.changed(this);
    }

    /**
     * Everything the frame pass reads from this block entity, written as the NBT the client's copy
     * is sent when a script changes it. The inventory is not part of it: it has its own window
     * packets.
     */
    public void writeSavedData(NBTTagCompound nbt) {
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        nbt.setDouble("GrugEnergy", GrugPower.stored(this));
        nbt.setByte("GrugLight", (byte) outputs.light());
    }

    /** Applies what {@link #writeSavedData} wrote to this block entity. */
    public void readSavedData(NBTTagCompound nbt) {
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
        if (outputs.setLight(nbt.getByte("GrugLight"))) {
            relight();
        }
        // This is the first data a joined client's copy may be waiting for; it may draw now.
        GrugSavedDataSync.clientCopyReceived(this);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        outputs.setCustomName(
                nbt.hasKey("GrugCustomName") ? nbt.getString("GrugCustomName") : null);
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
        // A copy loaded from NBT has its data, so it is not waiting for an update.
        GrugSavedDataSync.clientCopyReceived(this);

        // Recover the size from NBT before loading items, so a load does not depend on the world
        // being present (it is not, during a test's NBT round trip).
        if (nbt.hasKey("GrugInvSize")) {
            stacks = new ItemStack[nbt.getInteger("GrugInvSize")];
            sized = true;
        } else {
            ensureSized();
        }

        NBTTagList items = nbt.getTagList("Items");
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound itemNbt = (NBTTagCompound) items.tagAt(i);
            int slot = itemNbt.getByte("Slot") & 255;
            if (slot < stacks.length) {
                stacks[slot] = ItemStack.loadItemStackFromNBT(itemNbt);
            }
        }

        resultInventory.setInventorySlotContents(
                0,
                nbt.hasKey("GrugResult")
                        ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("GrugResult"))
                        : null);
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if (outputs.customName() != null) {
            nbt.setString("GrugCustomName", outputs.customName());
        }
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        nbt.setDouble("GrugEnergy", GrugPower.stored(this));
        ensureSized();

        // Save the size so readFromNBT does not need the world object.
        nbt.setInteger("GrugInvSize", stacks.length);

        NBTTagList items = new NBTTagList();
        for (int i = 0; i < stacks.length; i++) {
            if (stacks[i] != null) {
                NBTTagCompound itemNbt = new NBTTagCompound();
                itemNbt.setByte("Slot", (byte) i);
                stacks[i].writeToNBT(itemNbt);
                items.appendTag(itemNbt);
            }
        }
        nbt.setTag("Items", items);

        ItemStack resultStack = resultInventory.getStackInSlot(0);
        if (resultStack != null) {
            NBTTagCompound resultNbt = new NBTTagCompound();
            resultStack.writeToNBT(resultNbt);
            nbt.setTag("GrugResult", resultNbt);
        }
    }

    /**
     * The saved numbers, as a list of name and value pairs, the same layout the other old loaders
     * write.
     */
    private void writeSavedNumbers(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, Double> entry : GrugSavedNumbers.snapshot(this).entrySet()) {
            NBTTagCompound number = new NBTTagCompound();
            number.setString("Name", entry.getKey());
            number.setDouble("Value", entry.getValue());
            list.appendTag(number);
        }
        nbt.setTag("GrugNumbers", list);
    }

    private void readSavedNumbers(NBTTagCompound nbt) {
        Map<String, Double> numbers = new HashMap<String, Double>();
        NBTTagList list = nbt.getTagList("GrugNumbers");
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound number = (NBTTagCompound) list.tagAt(i);
            numbers.put(number.getString("Name"), number.getDouble("Value"));
        }
        GrugSavedNumbers.replace(this, numbers);
    }

    /**
     * The saved lists, as a list of named lists of records, the same layout the other loaders
     * write: numbers as name and value pairs, and an item as this version's own stack NBT.
     */
    private void writeSavedLists(NBTTagCompound nbt) {
        NBTTagList lists = new NBTTagList();
        for (Map.Entry<String, List<GrugSavedLists.Record>> entry :
                GrugSavedLists.snapshot(this).entrySet()) {
            NBTTagCompound list = new NBTTagCompound();
            list.setString("Name", entry.getKey());
            NBTTagList records = new NBTTagList();
            for (GrugSavedLists.Record record : entry.getValue()) {
                NBTTagCompound recordTag = new NBTTagCompound();
                NBTTagList numbers = new NBTTagList();
                for (Map.Entry<String, Double> number : record.numbers().entrySet()) {
                    NBTTagCompound numberTag = new NBTTagCompound();
                    numberTag.setString("Name", number.getKey());
                    numberTag.setDouble("Value", number.getValue());
                    numbers.appendTag(numberTag);
                }
                recordTag.setTag("Numbers", numbers);
                if (record.item() != null) {
                    ItemStack stack =
                            (ItemStack) GrugCore.getAdapter().createItemStack(record.item(), 0, 1);
                    recordTag.setTag("Item", stack.writeToNBT(new NBTTagCompound()));
                }
                records.appendTag(recordTag);
            }
            list.setTag("Records", records);
            lists.appendTag(list);
        }
        nbt.setTag("GrugLists", lists);
    }

    /**
     * The saved text, as a list of name and value pairs, the same layout every old loader writes.
     */
    private void writeSavedStrings(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<String, String> entry : GrugSavedStrings.snapshot(this).entrySet()) {
            NBTTagCompound string = new NBTTagCompound();
            string.setString("Name", entry.getKey());
            string.setString("Value", entry.getValue());
            list.appendTag(string);
        }
        nbt.setTag("GrugStrings", list);
    }

    private void readSavedStrings(NBTTagCompound nbt) {
        Map<String, String> strings = new HashMap<String, String>();
        NBTTagList list = nbt.getTagList("GrugStrings");
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound string = (NBTTagCompound) list.tagAt(i);
            strings.put(string.getString("Name"), string.getString("Value"));
        }
        GrugSavedStrings.replace(this, strings);
    }

    private void readSavedLists(NBTTagCompound nbt) {
        Map<String, List<GrugSavedLists.Record>> lists =
                new HashMap<String, List<GrugSavedLists.Record>>();
        NBTTagList listTags = nbt.getTagList("GrugLists");
        for (int i = 0; i < listTags.tagCount(); i++) {
            NBTTagCompound listTag = (NBTTagCompound) listTags.tagAt(i);
            List<GrugSavedLists.Record> records = new ArrayList<GrugSavedLists.Record>();
            NBTTagList recordTags = listTag.getTagList("Records");
            for (int j = 0; j < recordTags.tagCount(); j++) {
                NBTTagCompound recordTag = (NBTTagCompound) recordTags.tagAt(j);
                Map<String, Double> numbers = new HashMap<String, Double>();
                NBTTagList numberTags = recordTag.getTagList("Numbers");
                for (int k = 0; k < numberTags.tagCount(); k++) {
                    NBTTagCompound numberTag = (NBTTagCompound) numberTags.tagAt(k);
                    numbers.put(numberTag.getString("Name"), numberTag.getDouble("Value"));
                }
                Object item = null;
                if (recordTag.hasKey("Item")) {
                    ItemStack stack =
                            ItemStack.loadItemStackFromNBT(recordTag.getCompoundTag("Item"));
                    if (stack != null) {
                        item = GrugCore.getAdapter().getStackItem(stack);
                    }
                }
                records.add(new GrugSavedLists.Record(numbers, item));
            }
            lists.put(listTag.getString("Name"), records);
        }
        GrugSavedLists.replace(this, lists);
    }
}
