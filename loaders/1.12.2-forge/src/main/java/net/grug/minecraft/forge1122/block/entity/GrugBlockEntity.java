package net.grug.minecraft.forge1122.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1122.block.GrugBlock;
import net.grug.minecraft.forge1122.block.GrugChunkGeometry;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityHolder;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.grug.minecraft.grug.GrugObject;
import net.grug.minecraft.grug.GrugPower;
import net.grug.minecraft.grug.GrugSavedLists;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tile entity behind every {@link GrugBlock}: a grug-scripted tick hook and the saved data its
 * script keeps (#3168). It follows the 1.7.10 layer's. The rest of the inventory, the client's copy
 * over the network and the render hooks land with the stages that test them.
 */
public class GrugBlockEntity extends TileEntity
        implements IInventory,
                ITickable,
                GrugSavedNumbers.Holder,
                GrugSavedStrings.Holder,
                GrugSavedLists.Holder,
                GrugPower.Holder,
                GrugEntityHolder {
    private long entityHandle = 0;
    private long tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean initStarted = false;

    /**
     * The host entities this block entity's member scope created, rooted here so they live exactly
     * as long as the block entity and are freed with it.
     */
    /** Marks an update packet that asks the client to build the block's mesh again. */
    public static final String REDRAW_TAG = "GrugRedraw";

    public final List<GrugObject> childEntities = new ArrayList<GrugObject>();

    /**
     * The slots a script keeps items in, made when first asked for, once the block that says how
     * many there are is in the world.
     */
    private NonNullList<ItemStack> slots = null;

    /** The crafting result the script last asked for, which is not one of the slots. */
    private ItemStack result = ItemStack.EMPTY;

    private NonNullList<ItemStack> slots() {
        if (slots == null) {
            if (world == null) return NonNullList.create();
            Block block = world.getBlockState(pos).getBlock();
            int size = block instanceof GrugBlock ? ((GrugBlock) block).getInventorySize() : 0;
            slots = NonNullList.withSize(size, ItemStack.EMPTY);
        }
        return slots;
    }

    private boolean hasSlot(int slot) {
        return slot >= 0 && slot < slots().size();
    }

    @Override
    public int getSizeInventory() {
        return slots().size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : slots()) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return hasSlot(slot) ? slots().get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        if (!hasSlot(slot) || slots().get(slot).isEmpty()) return ItemStack.EMPTY;

        ItemStack removed = slots().get(slot).splitStack(amount);
        markDirty();
        initGrug();
        if (entityHandle != 0 && exports("item_extracted")) {
            ExportFns.BlockEntity_item_extracted(entityHandle, slot, amount);
        }
        return removed;
    }

    @Override
    public ItemStack removeStackFromSlot(int slot) {
        if (!hasSlot(slot)) return ItemStack.EMPTY;
        return slots().set(slot, ItemStack.EMPTY);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (!hasSlot(slot)) {
            // The caller has usually taken the stack from its source already, so dropping the
            // write silently would destroy it.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Grug block entity write: slot "
                            + slot
                            + " is outside the inventory of "
                            + getSizeInventory()
                            + " slots.");
            return;
        }
        if (stack.getCount() > getInventoryStackLimit()) {
            stack.setCount(getInventoryStackLimit());
        }
        slots().set(slot, stack);
        markDirty();
        initGrug();
        if (entityHandle != 0 && exports("item_inserted")) {
            ExportFns.BlockEntity_item_inserted(entityHandle, slot, stack.getCount());
        }
    }

    private boolean exports(String name) {
        return Grug.getExportFnId("BlockEntity", name) != Grug.INVALID_GRUG_EXPORT_FN_ID;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public boolean isUsableByPlayer(EntityPlayer player) {
        return world.getTileEntity(pos) == this
                && player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D)
                        <= 64.0D;
    }

    @Override
    public void openInventory(EntityPlayer player) {}

    @Override
    public void closeInventory(EntityPlayer player) {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
    }

    @Override
    public int getField(int id) {
        return 0;
    }

    @Override
    public void setField(int id, int value) {}

    @Override
    public int getFieldCount() {
        return 0;
    }

    @Override
    public void clear() {
        slots().clear();
    }

    @Override
    public String getName() {
        return "Grug Inventory";
    }

    @Override
    public boolean hasCustomName() {
        return false;
    }

    /** The cached crafting result, or an empty stack. */
    public ItemStack getResultStack() {
        return result;
    }

    public void setResultStack(ItemStack stack) {
        result = stack;
        markDirty();
    }

    /** The one-slot view of the crafting result that a GUI's result slot reads. */
    private final IInventory resultInventory =
            new InventoryBasic("Crafting Result", false, 1) {
                @Override
                public ItemStack getStackInSlot(int slot) {
                    return result;
                }

                @Override
                public ItemStack decrStackSize(int slot, int amount) {
                    ItemStack removed = result.splitStack(amount);
                    GrugBlockEntity.this.markDirty();
                    return removed;
                }

                @Override
                public ItemStack removeStackFromSlot(int slot) {
                    ItemStack removed = result;
                    result = ItemStack.EMPTY;
                    return removed;
                }

                @Override
                public void setInventorySlotContents(int slot, ItemStack stack) {
                    setResultStack(stack);
                }

                @Override
                public boolean isEmpty() {
                    return result.isEmpty();
                }
            };

    public IInventory getResultInventory() {
        return resultInventory;
    }

    /** A player, or a script standing in for one, took from the crafting result. */
    public void notifyOutputTaken(int amount) {
        initGrug();
        if (entityHandle != 0 && exports("output_taken")) {
            ExportFns.BlockEntity_output_taken(entityHandle, amount);
        }
    }

    /** A neighbouring block changed, so the script can look again instead of polling. */
    public void notifyNeighborChanged() {
        initGrug();

        if (entityHandle != 0
                && Grug.getExportFnId("BlockEntity", "on_neighbor_change")
                        != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            ExportFns.BlockEntity_on_neighbor_change(entityHandle);
        }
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

    /** What the last chunk compile drew here, which a compile that may not run a script keeps. */
    public volatile GrugGeometry lastDrawn;

    @GrugGenerated("entity setup guards: the world and block are not controllable in tests")
    private long createGrugEntity() {
        if (world == null) return 0;

        Block block = world.getBlockState(pos).getBlock();
        if (!(block instanceof GrugBlock)) return 0;

        long fileId = ((GrugBlock) block).getEntityFileId();
        if (fileId == Grug.INVALID_GRUG_FILE_ID) return 0;

        return GrugEntities.createEntityWithOwner(fileId, childEntities, this);
    }

    /**
     * Called once the placed tile is in its chunk's map, so the grug entity is created then rather
     * than on the first {@code update()}, a tick later, and an {@code init} that looks the tile up
     * finds it.
     */
    public void onRegistered() {
        initGrug();
    }

    @Override
    public void update() {
        // A client's copy gets its grug entity too, so that init runs for a placed or chunk-loaded
        // block before anything asks for its handle, as 1.7.10's does.
        initGrug();
        // A client's copy does not tick the script: the server's copy does (#1213).
        // TestTickContext.tick_block_entity asks {@link #tick()} directly.
        if (world != null && world.isRemote) {
            return;
        }
        tick();
    }

    /**
     * Runs the script's tick, once per world tick on the side that owns it and once per call from a
     * test.
     */
    public void tick() {
        initGrug();

        if (entityHandle != 0 && tickFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            GrugEntities.callExportFnWithOwner(
                    entityHandle, tickFnId, new ArrayList<GrugObject>(), null);
        }
    }

    /** Marks the block to be drawn again, and on a server sends it to the clients that hold it. */
    public void redraw() {
        if (world != null) {
            world.notifyBlockUpdate(pos, world.getBlockState(pos), world.getBlockState(pos), 3);
        }
    }

    /** This block entity's grug entity handle, or 0 when it has none yet. */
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
     * The tile is leaving the world because its block was removed. {@code initStarted} is cleared
     * so a tile that is set again builds a fresh grug entity.
     */
    @Override
    public void invalidate() {
        super.invalidate();
        teardownGrugEntity();
    }

    /** Forge calls this for every tile of a chunk that unloads, which does not invalidate them. */
    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        teardownGrugEntity();
    }

    private void teardownGrugEntity() {
        initStarted = false;
        tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
        if (entityHandle != 0) {
            Grug.destroyEntity(entityHandle);
            entityHandle = 0;
            GrugEntities.clearRoots(childEntities);
        }
    }

    /**
     * A saved number changed, so the chunk has to be saved with it, and the client's copy of the
     * block entity is sent the data the frame pass reads from it.
     */
    @Override
    public void markSavedNumbersChanged() {
        markDirty();
        GrugSavedDataSync.changed(this);
    }

    /** The energy this block entity holds changed, marked the same way. */
    @Override
    public void markEnergyChanged() {
        markDirty();
        GrugSavedDataSync.changed(this);
    }

    /** What a client is sent with the chunk: everything, since its frame pass reads any of it. */
    @Override
    public NBTTagCompound getUpdateTag() {
        return writeToNBT(new NBTTagCompound());
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() {
        return new SPacketUpdateTileEntity(pos, 0, getUpdateTag());
    }

    /**
     * Marks a joined client's fresh copy as waiting for its data. A client that runs its own server
     * never waits, as on 1.7.10.
     */
    @Override
    public void validate() {
        super.validate();
        GrugSavedDataSync.clientCopyCreated(this, onRemoteServer());
        // The game compiles only the chunks it can see, so the next frame runs the render() of a
        // copy placed out of view. A copy that waits for its data is drawn when that arrives.
        if (onClientWorld()) {
            GrugChunkGeometry.RECEIVED.add(pos);
        }
    }

    @GrugGenerated("the game sets the world before it adds a block entity to it")
    private boolean onClientWorld() {
        return world != null && world.isRemote;
    }

    @GrugGenerated("a client joined to another process's server, which only the dedicated leg has")
    private boolean onRemoteServer() {
        return world != null
                && world.isRemote
                && FMLCommonHandler.instance().getMinecraftServerInstance() == null;
    }

    /** The data a chunk's packet carries for this tile. */
    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        super.handleUpdateTag(tag);
        GrugSavedDataSync.clientCopyReceived(this);
    }

    @Override
    public void onDataPacket(NetworkManager network, SPacketUpdateTileEntity packet) {
        // A chunk built while the copy waited for its first data drew none of the block.
        boolean first = GrugSavedDataSync.awaitingFirstData(this);
        readFromNBT(packet.getNbtCompound());
        GrugSavedDataSync.clientCopyReceived(this);
        // The data replaced what this copy held, a number its own mesh render saved included, so
        // a block that bakes geometry is rebuilt, which saves that number again.
        if (first
                || packet.getNbtCompound().getBoolean(REDRAW_TAG)
                || ((GrugBlock) getBlockType()).drawsChunkGeometry()) {
            world.markBlockRangeForRenderUpdate(pos, pos);
        }
        GrugChunkGeometry.RECEIVED.add(pos);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        readSlots(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        writeSlots(nbt);
        nbt.setDouble("GrugEnergy", GrugPower.stored(this));
        return nbt;
    }

    /**
     * The size is saved beside the stacks, so a loaded inventory does not ask the world for its
     * block: on_break reads its slots when the world already holds air.
     */
    private void writeSlots(NBTTagCompound nbt) {
        NonNullList<ItemStack> saved = slots();
        NBTTagList list = new NBTTagList();
        for (int slot = 0; slot < saved.size(); slot++) {
            if (saved.get(slot).isEmpty()) continue;
            NBTTagCompound item = saved.get(slot).writeToNBT(new NBTTagCompound());
            item.setInteger("Slot", slot);
            list.appendTag(item);
        }
        // A tile with no world to size itself from leaves the size out, so a load sizes it later.
        if (slots != null) {
            nbt.setInteger("GrugInvSize", saved.size());
        }
        nbt.setTag("Items", list);
        if (!result.isEmpty()) {
            nbt.setTag("GrugResult", result.writeToNBT(new NBTTagCompound()));
        }
    }

    private void readSlots(NBTTagCompound nbt) {
        result = new ItemStack(nbt.getCompoundTag("GrugResult"));
        slots = null;
        if (!nbt.hasKey("GrugInvSize")) return;

        slots = NonNullList.withSize(nbt.getInteger("GrugInvSize"), ItemStack.EMPTY);
        NBTTagList list = nbt.getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound item = list.getCompoundTagAt(i);
            int slot = item.getInteger("Slot");
            if (slot >= 0 && slot < slots.size()) slots.set(slot, new ItemStack(item));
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
        NBTTagList list = nbt.getTagList("GrugNumbers", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound number = list.getCompoundTagAt(i);
            numbers.put(number.getString("Name"), number.getDouble("Value"));
        }
        GrugSavedNumbers.replace(this, numbers);
    }

    /**
     * The saved lists, as a list of named lists of records, the same layout the other old loaders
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
        NBTTagList list = nbt.getTagList("GrugStrings", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound string = list.getCompoundTagAt(i);
            strings.put(string.getString("Name"), string.getString("Value"));
        }
        GrugSavedStrings.replace(this, strings);
    }

    private void readSavedLists(NBTTagCompound nbt) {
        Map<String, List<GrugSavedLists.Record>> lists =
                new HashMap<String, List<GrugSavedLists.Record>>();
        NBTTagList listTags = nbt.getTagList("GrugLists", 10);
        for (int i = 0; i < listTags.tagCount(); i++) {
            NBTTagCompound listTag = listTags.getCompoundTagAt(i);
            List<GrugSavedLists.Record> records = new ArrayList<GrugSavedLists.Record>();
            NBTTagList recordTags = listTag.getTagList("Records", 10);
            for (int j = 0; j < recordTags.tagCount(); j++) {
                NBTTagCompound recordTag = recordTags.getCompoundTagAt(j);
                Map<String, Double> numbers = new HashMap<String, Double>();
                NBTTagList numberTags = recordTag.getTagList("Numbers", 10);
                for (int k = 0; k < numberTags.tagCount(); k++) {
                    NBTTagCompound numberTag = numberTags.getCompoundTagAt(k);
                    numbers.put(numberTag.getString("Name"), numberTag.getDouble("Value"));
                }
                Object item = null;
                if (recordTag.hasKey("Item")) {
                    ItemStack stack = new ItemStack(recordTag.getCompoundTag("Item"));
                    if (!stack.isEmpty()) {
                        item = GrugCore.getAdapter().getStackItem(stack);
                    }
                }
                records.add(new GrugSavedLists.Record(numbers, item));
            }
            lists.put(listTag.getString("Name"), records);
        }
        GrugSavedLists.replace(this, lists);
    }

    private long renderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private long frameRenderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private long boundsFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean renderFnIdsResolved = false;

    public long getRenderFnId() {
        resolveRenderFnIds();
        return renderFnId;
    }

    public long getFrameRenderFnId() {
        resolveRenderFnIds();
        return frameRenderFnId;
    }

    public long getBoundsFnId() {
        resolveRenderFnIds();
        return boundsFnId;
    }

    /** These are asked for every frame, so they are looked up once. */
    private void resolveRenderFnIds() {
        if (renderFnIdsResolved) return;
        renderFnId = Grug.getExportFnId("BlockEntity", "render");
        frameRenderFnId = Grug.getExportFnId("BlockEntity", "render_frame");
        boundsFnId = Grug.getExportFnId("BlockEntity", "render_bounds");
        renderFnIdsResolved = true;
    }

    /**
     * Unbounded for a block that declared its own render bounds, so that the frame renderer visits
     * it however far its own block is, and culls the declared volume itself.
     */
    @Override
    public double getMaxRenderDistanceSquared() {
        return declaresRenderBounds() ? Double.MAX_VALUE : super.getMaxRenderDistanceSquared();
    }

    /**
     * A box no frustum culls. {@code INFINITE_EXTENT_AABB} does not do that: a plane with a zero
     * coefficient, as a level camera has, multiplies it by infinity and culls the block entity.
     */
    private static final AxisAlignedBB EVERYWHERE =
            new AxisAlignedBB(-3.0e7, -3.0e7, -3.0e7, 3.0e7, 3.0e7, 3.0e7);

    /** Every other block gets one block of margin, so a frame just past its block is not culled. */
    @Override
    public AxisAlignedBB getRenderBoundingBox() {
        if (declaresRenderBounds()) return EVERYWHERE;
        return new AxisAlignedBB(getPos().add(-1, -1, -1), getPos().add(2, 2, 2));
    }

    private boolean declaresRenderBounds() {
        Block block = getBlockType();
        return block instanceof GrugBlock && ((GrugBlock) block).drawsFrameRenderBounds();
    }
}
