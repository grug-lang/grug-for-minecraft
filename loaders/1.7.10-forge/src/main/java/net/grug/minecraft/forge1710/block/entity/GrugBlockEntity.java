package net.grug.minecraft.forge1710.block.entity;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugPacketParts;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1710.Forge1710Adapter;
import net.grug.minecraft.forge1710.block.GrugBlock;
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
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S35PacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.EnumSkyBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The tile entity behind every {@link GrugBlock}: a grug-scripted inventory and tick hook.
 *
 * <p>1.7.10 instantiates tile entities generically (through {@code TileEntity.createAndLoadEntity}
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
    /** Set in a saved-data packet that asks the client to build the block's mesh again. */
    private static final String REDRAW_TAG = "GrugRedraw";

    /** Set, with the next two, in a packet that carries a part of saved data too large for one. */
    private static final String PART_TAG = "GrugPart";

    private static final String PART_INDEX_TAG = "GrugPartIndex";
    private static final String PART_COUNT_TAG = "GrugPartCount";

    /**
     * {@code S35PacketUpdateTileEntity} writes the length of its compressed NBT as a signed short,
     * so a longer compound reads back as null or garbage (#3184).
     */
    private static final int PACKET_LIMIT = Short.MAX_VALUE;

    /** The most NBT the game reads from a packet, as its {@code NBTSizeTracker} counts it. */
    private static final long NBT_READ_LIMIT = 2097152L;

    /** Leaves room under {@link #PACKET_LIMIT} for what wraps a part, which barely compresses. */
    private static final int PART_SIZE = 30000;

    private long entityHandle = 0;
    private long tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private long renderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean renderFnIdResolved = false;
    private long frameRenderFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean frameRenderFnIdResolved = false;
    private long boundsFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
    private boolean boundsFnIdResolved = false;
    private boolean initStarted = false;

    /** A client's copy: the parts of saved data it has been sent so far. */
    private final GrugPacketParts parts = new GrugPacketParts();

    /** A server's copy: its watchers are owed saved data that no one description packet holds. */
    private boolean oversizedDescriptionDue = false;

    /**
     * The host entities this block entity's member scope created, rooted here so they live exactly
     * as long as the block entity and are freed with it.
     */
    public final List<GrugObject> childEntities = new ArrayList<GrugObject>();

    private ItemStack[] stacks = new ItemStack[0];

    /** The light set by BlockEntity.set_light, which is not saved. */
    private int light;

    /** The signal set by BlockEntity.set_redstone_output, by face, which is not saved. */
    private final int[] redstoneOutput = new int[6];

    /** The name of a block placed from a renamed item, or null. */
    private String customName;

    private boolean sized = false;

    /** The crafting result a recipe lookup caches, apart from the block's own slots. */
    private final InventoryBasic resultInventory = new InventoryBasic("Grug Result", false, 1);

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

    public IInventory getResultInventory() {
        return resultInventory;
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

    private void ensureSized() {
        if (sized) return;
        sized = trySizeInventory();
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

        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof GrugBlock)) return false;

        stacks = new ItemStack[((GrugBlock) block).getInventorySize()];
        return true;
    }

    @GrugGenerated(
            "inventory/entity setup guards: the world and block are not controllable in tests")
    private long createGrugEntity() {
        ensureSized();
        if (worldObj == null) return 0;

        Block block = worldObj.getBlock(xCoord, yCoord, zCoord);
        if (!(block instanceof GrugBlock)) return 0;

        long fileId = ((GrugBlock) block).getEntityFileId();
        if (fileId == Grug.INVALID_GRUG_FILE_ID) return 0;

        return GrugEntities.createEntityWithOwner(fileId, childEntities, this);
    }

    /**
     * Called by {@link GrugBlock#onBlockAdded} once the placed tile is in its chunk's map, so the
     * grug entity is created then rather than on the first {@code updateEntity()}, a tick later.
     *
     * <p>1.7.10 does not run {@code onBlockAdded} on a remote world, so a client's copy is created
     * lazily by its first tick, which is also when the game starts ticking it.
     */
    public void onRegistered() {
        initGrug();
    }

    /**
     * Called when the game puts this tile into a chunk that is in a world, on both sides, which is
     * the moment a joined client's fresh copy is made. This version's chunk packet carries no tile
     * entity data, so that copy holds nothing until the server sends {@link
     * #getDescriptionPacket()}, and the chunk render pass waits for it. A client that runs its own
     * server never waits: that server sends the packet in the tick it sends the chunk, and the room
     * a test builds exists in the client's world alone, where no packet would ever end a wait.
     */
    @Override
    public void validate() {
        super.validate();
        GrugSavedDataSync.clientCopyCreated(this, onRemoteServer());
    }

    @GrugGenerated("a client joined to another process's server: no 1.7.10 leg has one")
    private boolean onRemoteServer() {
        return worldObj != null
                && worldObj.isRemote
                && ((Forge1710Adapter) GrugCore.getAdapter()).joinedRemoteServer();
    }

    /**
     * The packet the game sends a client that starts tracking this tile's chunk, and the one it
     * sends on every block change. It asks for a redraw, because the client may already have built
     * its mesh from the empty copy.
     *
     * <p>The game takes one packet here. Data that needs several is answered with none, and this
     * tile's next tick sends all of them to the watchers.
     */
    @Override
    @GrugGenerated(
            "only a server with a joined client asks for it, which no 1.7.10 leg has; its contents"
                    + " are pinned by this loader's unit test")
    public Packet getDescriptionPacket() {
        List<S35PacketUpdateTileEntity> packets = savedDataPackets(true);
        if (packets.size() > 1) {
            oversizedDescriptionDue = true;
            return null;
        }
        return packets.get(0);
    }

    /**
     * The saved data as the packets for a client's copy, to be sent in order: one, unless the data
     * is too large for it. {@code redraw} also asks the client to build the block's mesh again from
     * it.
     */
    @GrugGenerated(
            "only a server with a joined client sends it, which no 1.7.10 leg has; its contents are"
                    + " pinned by this loader's unit test")
    public List<S35PacketUpdateTileEntity> savedDataPackets(boolean redraw) {
        NBTTagCompound nbt = new NBTTagCompound();
        writeSavedData(nbt);
        nbt.setByte("GrugLight", (byte) light);
        nbt.setBoolean(REDRAW_TAG, redraw);
        byte[] compressed = CompressedStreamTools.compress(nbt);
        List<S35PacketUpdateTileEntity> packets = new ArrayList<S35PacketUpdateTileEntity>();
        if (compressed.length <= PACKET_LIMIT && readable(compressed)) {
            packets.add(packet(nbt));
            return packets;
        }
        List<byte[]> split = GrugPacketParts.split(compressed, PART_SIZE);
        for (int i = 0; i < split.size(); i++) {
            NBTTagCompound part = new NBTTagCompound();
            part.setByteArray(PART_TAG, split.get(i));
            part.setInteger(PART_INDEX_TAG, i);
            part.setInteger(PART_COUNT_TAG, split.size());
            packets.add(packet(part));
        }
        return packets;
    }

    /**
     * Whether the game's packet decoder accepts this compound, which compresses well enough to fit
     * a packet while being larger than the decoder reads. Asking the game's own reader avoids
     * repeating how it counts each tag.
     */
    @GrugGenerated("only a server with a joined client sends it, which no 1.7.10 leg has")
    private static boolean readable(byte[] compressed) {
        try {
            CompressedStreamTools.decompress(compressed, new NBTSizeTracker(NBT_READ_LIMIT));
            return true;
        } catch (RuntimeException tooBig) {
            return false;
        }
    }

    @GrugGenerated("only a server with a joined client sends it, which no 1.7.10 leg has")
    private S35PacketUpdateTileEntity packet(NBTTagCompound nbt) {
        return new S35PacketUpdateTileEntity(xCoord, yCoord, zCoord, 0, nbt);
    }

    /**
     * Forge adds this hook to {@code TileEntity} and its client handler calls it with the packet
     * above. The MCP snapshot this loader compiles against holds the unpatched class, so it carries
     * no {@code @Override}.
     */
    @GrugGenerated("only a joined client receives the packet, which no 1.7.10 leg has")
    public void onDataPacket(NetworkManager connection, S35PacketUpdateTileEntity packet) {
        NBTTagCompound nbt = packet.getNbtCompound();
        if (nbt.hasKey(PART_TAG)) {
            byte[] whole =
                    parts.join(
                            nbt.getInteger(PART_INDEX_TAG),
                            nbt.getInteger(PART_COUNT_TAG),
                            nbt.getByteArray(PART_TAG));
            if (whole == null) {
                return;
            }
            // No size limit: the server is the one that wrote it.
            nbt = CompressedStreamTools.decompress(whole, new NBTSizeTracker(Long.MAX_VALUE));
        }
        readSavedData(nbt);
        if (light != nbt.getByte("GrugLight")) {
            light = nbt.getByte("GrugLight");
            relight();
        }
        if (nbt.getBoolean(REDRAW_TAG)) {
            redraw();
        }
    }

    /**
     * Everything a render pass reads from this block entity. The inventory is not part of it: it
     * has its own window packets.
     */
    private void writeSavedData(NBTTagCompound nbt) {
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        nbt.setDouble("GrugEnergy", GrugPower.stored(this));
    }

    /** Applies what {@link #writeSavedData} wrote to this block entity. */
    public void readSavedData(NBTTagCompound nbt) {
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
        // A copy that was given its data, by a packet or from NBT, is not waiting for it.
        GrugSavedDataSync.clientCopyReceived(this);
    }

    @Override
    public void updateEntity() {
        super.updateEntity();

        if (entityHandle == 0) {
            initGrug();
        }

        // A client joined to a server holds a copy of this block entity that the server keeps
        // current, and the server's copy runs the script. Running it here too moved a pipe's items
        // on the client's copy, which reported a runtime error into the chat line a capture then
        // drew (#1213). TestTickContext.tick_block_entity asks {@link #tick()} directly, so a test
        // whose world is this client copy still drives the script.
        if (worldObj != null && worldObj.isRemote) {
            return;
        }

        sendOversizedDescription();
        tick();
    }

    @GrugGenerated("only a server with a joined client owes one, which no 1.7.10 leg has")
    private void sendOversizedDescription() {
        if (oversizedDescriptionDue) {
            oversizedDescriptionDue = false;
            GrugSavedDataServer1710.broadcast(this, true);
        }
    }

    /**
     * Runs the script's tick, once per world tick on the side that owns it and once per call from a
     * test, which asks directly on the client's copy as it does on every loader.
     */
    public void tick() {
        if (entityHandle == 0) {
            initGrug();
        }

        if (entityHandle != 0 && tickFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            GrugEntities.callExportFnWithOwner(
                    entityHandle, tickFnId, new ArrayList<GrugObject>(), null);
        }
    }

    /** Marks the block's chunk for a re-render, as placing a block there does. */
    public void redraw() {
        if (worldObj != null) {
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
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
     * The id of the {@code render} export, looked up once and remembered, because a chunk compile
     * asks for it per block and the lookup goes through the state lock.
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
     * Unbounded for a block that declared {@code set_frame_render_bounds}, so this version's tile
     * entity renderer visits it however far its own block is (#2453). That renderer's only cull is
     * this distance test, while the volume the block's {@code render_bounds()} declares can be in
     * view with the block far outside it: a camera inside a marked area draws the box from a mark
     * behind it. The frame renderer then tests the declared union against the frustum.
     */
    @Override
    public double getMaxRenderDistanceSquared() {
        Block block = getBlockType();
        if (block instanceof GrugBlock && ((GrugBlock) block).drawsFrameRenderBounds()) {
            return Double.MAX_VALUE;
        }
        return super.getMaxRenderDistanceSquared();
    }

    /**
     * Unbounded for the same blocks, for the frustum test Forge adds in front of a tile entity
     * renderer. Forge's hook is not in the unpatched class this loader compiles against, so the
     * override carries no {@code @Override}, and every other block gets its own cube and one block
     * of margin on every side, so a frame that reaches just past its block is not culled.
     */
    public AxisAlignedBB getRenderBoundingBox() {
        Block block = getBlockType();
        if (block instanceof GrugBlock && ((GrugBlock) block).drawsFrameRenderBounds()) {
            double far = 1.0E30;
            return AxisAlignedBB.getBoundingBox(-far, -far, -far, far, far, far);
        }
        return AxisAlignedBB.getBoundingBox(
                xCoord - 1, yCoord - 1, zCoord - 1, xCoord + 2, yCoord + 2, zCoord + 2);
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

    /**
     * The tile is leaving the world because its block was removed or its chunk was discarded.
     * {@code initStarted} and the tick function are cleared so a tile that is set again builds a
     * fresh grug entity instead of keeping a handle to the one destroyed here.
     */
    @Override
    public void invalidate() {
        super.invalidate();

        teardownGrugEntity();
        tickFnId = Grug.INVALID_GRUG_EXPORT_FN_ID;
        initStarted = false;
    }

    /**
     * Forge adds this hook to {@code TileEntity} and calls it from {@code World.updateEntities} for
     * every tile of a chunk that unloads, but the MCP snapshot this loader compiles against holds
     * the unpatched class, so the override carries no {@code @Override} and cannot call {@code
     * super}. 1.7.10 does not call {@link #invalidate()} for a chunk unload: the tile is dropped
     * from the world's tick list and, with Forge's default dormant chunk cache of zero, collected
     * with the chunk, so the VM entity and every root it holds would leak and a reload would build
     * a second entity for the same block. Destroy the entity here and clear {@code initStarted} so
     * the reloaded tile builds a fresh one.
     */
    public void onChunkUnload() {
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

        markDirty();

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
            // on.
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

        markDirty();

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

    public int getLight() {
        return light;
    }

    public void setLight(int value) {
        if (light != value) {
            light = value;
            relight();
            GrugSavedDataSync.changed(this);
        }
    }

    private void relight() {
        if (worldObj != null) {
            worldObj.updateLightByType(EnumSkyBlock.Block, xCoord, yCoord, zCoord);
            worldObj.markBlockForUpdate(xCoord, yCoord, zCoord);
        }
    }

    public int getRedstoneOutput(int face) {
        return redstoneOutput[face];
    }

    public void setRedstoneOutput(int face, int strength) {
        if (redstoneOutput[face] != strength) {
            redstoneOutput[face] = strength;
            if (worldObj != null) {
                worldObj.notifyBlocksOfNeighborChange(xCoord, yCoord, zCoord, getBlockType());
            }
        }
    }

    public String getCustomName() {
        return customName;
    }

    public void setCustomName(String name) {
        customName = name;
        markDirty();
    }

    @Override
    public String getInventoryName() {
        return "Grug Inventory";
    }

    @Override
    public boolean isCustomInventoryName() {
        return false;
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
        return worldObj.getTileEntity(xCoord, yCoord, zCoord) == this
                && player.getDistanceSq(xCoord + 0.5D, yCoord + 0.5D, zCoord + 0.5D) <= 64.0D;
    }

    @Override
    public void openChest() {}

    @Override
    public void closeChest() {}

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return true;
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

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        readSavedData(nbt);
        customName = nbt.hasKey("GrugCustomName") ? nbt.getString("GrugCustomName") : null;

        // Recover the size from NBT before loading items, so a load does not depend on the world
        // being present (it is not, during a test's NBT round trip).
        if (nbt.hasKey("GrugInvSize")) {
            stacks = new ItemStack[nbt.getInteger("GrugInvSize")];
            sized = true;
        } else {
            ensureSized();
        }

        resultInventory.setInventorySlotContents(
                0,
                nbt.hasKey("GrugResult")
                        ? ItemStack.loadItemStackFromNBT(nbt.getCompoundTag("GrugResult"))
                        : null);

        NBTTagList items = nbt.getTagList("Items", 10);
        for (int i = 0; i < items.tagCount(); i++) {
            NBTTagCompound itemNbt = items.getCompoundTagAt(i);
            int slot = itemNbt.getByte("Slot") & 255;
            if (slot < stacks.length) {
                stacks[slot] = ItemStack.loadItemStackFromNBT(itemNbt);
            }
        }
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        writeSavedData(nbt);
        ensureSized();
        if (customName != null) {
            nbt.setString("GrugCustomName", customName);
        }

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

        ItemStack result = resultInventory.getStackInSlot(0);
        if (result != null) {
            NBTTagCompound resultNbt = new NBTTagCompound();
            result.writeToNBT(resultNbt);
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
