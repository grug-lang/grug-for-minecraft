package net.grug.minecraft.stationapi.block.entity;

import net.grug.minecraft.core.GrugBlockOutputs;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugStaleBlockEntity;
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
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.LightType;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class GrugBlockEntity extends BlockEntity
        implements Inventory,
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

    private final GrugBlockOutputs outputs = new GrugBlockOutputs();

    public GrugBlockOutputs outputs() {
        return outputs;
    }

    /** The light the grug block at the position was given, or 0 where there is none. */
    public static int lightAt(World world, int x, int y, int z, int id) {
        if (id <= 0 || !(Block.BLOCKS[id] instanceof GrugBlock)) {
            return 0;
        }
        BlockEntity entity = world.getBlockEntity(x, y, z);
        return entity instanceof GrugBlockEntity grug ? grug.outputs.light() : 0;
    }

    /** Whether the grug block at the position has a redstone output of its own. */
    public static boolean emitsAt(World world, int x, int y, int z) {
        if (!(Block.BLOCKS[world.getBlockId(x, y, z)] instanceof GrugBlock)) {
            return false;
        }
        return world.getBlockEntity(x, y, z) instanceof GrugBlockEntity grug
                && grug.outputs.emits();
    }

    public void setLight(int value) {
        if (outputs.setLight(value)) {
            relight();
        }
    }

    /** Recomputes the light around this block; a block entity still loading has no world. */
    private void relight() {
        if (world != null) {
            world.queueLightUpdate(LightType.BLOCK, x, y, z, x, y, z);
            world.setBlockDirty(x, y, z);
        }
    }

    public void setRedstoneOutput(int face, int strength) {
        if (outputs.setRedstone(face, strength)) {
            markDirty();
            world.notifyNeighbors(x, y, z, world.getBlockId(x, y, z));
        }
    }

    private void readLight(NbtCompound nbt) {
        if (outputs.setLight(nbt.getByte("GrugLight"))) {
            relight();
        }
    }

    /**
     * The entity file the tile last tried to make its grug entity from, including {@link
     * Grug#INVALID_GRUG_FILE_ID} when the block named none, and {@link Grug#INVALID_GRUG_FILE_ID}
     * before anything was attempted. A client joined to a server is told only that a block changed,
     * and this version keeps the tile of the block that was there, so the tile can hold the
     * previous block's script: the render path compares this with the block now at the position.
     */
    private long initedEntityFileId = Grug.INVALID_GRUG_FILE_ID;

    /**
     * The host entities this block entity's member scope created, rooted here so they live exactly
     * as long as the block entity and are freed with it (the legacy GrugEntity.childEntities idea).
     */
    public final List<GrugObject> childEntities = new ArrayList<>();

    // Backing storage for the Inventory interface. Starts unsized because this
    // class is instantiated generically (via reflection during deserialization,
    // see InitListener#registerBlockEntities) before we know which grug block
    // placed it, so the real size is resolved lazily from the GrugBlock once
    // world/x/y/z are available.
    private ItemStack[] stacks = new ItemStack[0];
    private boolean sized = false;

    /**
     * The cached recipe result, in a one-slot container of its own so it never takes an inventory
     * address: {@link #size()} reports only the grid. The adapter's recipe lookup fills it, the GUI
     * result slot renders it, and taking from either path removes from this same slot.
     */
    private final ResultInventory resultInventory = new ResultInventory();

    /**
     * A one-slot container of the holder's own, because the game's SimpleInventory exists only in
     * the client jar and loading it on a dedicated server is a NoClassDefFoundError (#163, #165).
     */
    private static final class ResultInventory implements Inventory {
        private ItemStack stack = null;

        @Override
        public int size() {
            return 1;
        }

        @Override
        public ItemStack getStack(int slot) {
            return slot == 0 ? stack : null;
        }

        @Override
        public ItemStack removeStack(int slot, int amount) {
            if (slot != 0 || stack == null) return null;
            ItemStack result;
            if (stack.count <= amount) {
                result = stack;
                stack = null;
            } else {
                result = stack.split(amount);
                if (stack.count == 0) stack = null;
            }
            return result;
        }

        @Override
        public void setStack(int slot, ItemStack itemStack) {
            if (slot == 0) stack = itemStack;
        }

        @Override
        public String getName() {
            return "Crafting Result";
        }

        @Override
        public int getMaxCountPerStack() {
            return 64;
        }

        @Override
        public void markDirty() {}

        @Override
        public boolean canPlayerUse(PlayerEntity player) {
            return true;
        }
    }

    private void ensureSized() {
        if (sized) return;
        sized = trySizeInventory();
    }

    /** The one-slot container holding the cached crafting result. */
    public Inventory getResultInventory() {
        return resultInventory;
    }

    /** Caches the recipe result, or clears it when {@code stack} is null. */
    public void setResultStack(ItemStack stack) {
        resultInventory.setStack(0, stack);
    }

    /** Removes up to {@code amount} from the cached result and returns what was removed. */
    public ItemStack takeResultStack(int amount) {
        return resultInventory.removeStack(0, amount);
    }

    /** The cached result as it stands, or null when there is none. */
    public ItemStack getResultStack() {
        ItemStack stack = resultInventory.getStack(0);
        return stack != null && stack.count > 0 ? stack : null;
    }

    private void initGrug() {
        if (entityHandle != 0 || initStarted) return;

        initStarted = true;
        // The attempt is recorded even when the block names no entity file, so a tile that stays
        // for the next block is inited from that block rather than keeping this attempt.
        initedEntityFileId = entityFileIdHere();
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
        if (world == null) return false;

        Block block = Block.BLOCKS[world.getBlockId(x, y, z)];
        if (!(block instanceof GrugBlock grugBlock)) return false;

        stacks = new ItemStack[grugBlock.getInventorySize()];
        return true;
    }

    /** The entity file the block at this position names, or INVALID when it names none. */
    @GrugGenerated("a tile outside a world, or under a non-grug block, cannot be forced in tests")
    private long entityFileIdHere() {
        if (world == null) return Grug.INVALID_GRUG_FILE_ID;

        Block block = Block.BLOCKS[world.getBlockId(x, y, z)];
        if (!(block instanceof GrugBlock)) return Grug.INVALID_GRUG_FILE_ID;
        return ((GrugBlock) block).getEntityFileId();
    }

    @GrugGenerated(
            "inventory/entity setup guards: the world and block are not controllable in tests")
    private long createGrugEntity() {
        ensureSized();
        long fileId = entityFileIdHere();
        if (fileId == Grug.INVALID_GRUG_FILE_ID) return 0;
        return GrugEntities.createEntityWithOwner(fileId, childEntities, this);
    }

    /**
     * Called when the game registers this block entity with a world and sets its position, which is
     * the moment 1.20.6's {@code onLoad} names. The grug entity is created here rather than on the
     * first {@code tick()} so a script's one-time setup runs at the same moment on every loader.
     */
    public void onRegistered() {
        // A client joined to a server is told only that a block changed, and this version's chunk
        // packets carry no block entity data, so its copy is made with no saved data in it. The
        // render path waits for the first update, which the server sends from the game's own block
        // entity update hook (#1053). A server's own copy and a singleplayer world hold the data
        // the script wrote, so they never wait.
        GrugSavedDataSync.clientCopyCreated(this, world != null && world.isRemote);
        initGrug();
        // A copy made again for a block this client already received data for starts from it, so
        // it does not wait for an update the server sent to the copy that was dropped (#1354).
        if (world != null && world.isRemote) {
            NbtCompound last =
                    GrugSavedDataPacket.lastReceived(world, x, y, z, world.getBlockId(x, y, z));
            if (last != null) {
                readSavedData(last);
                GrugCore.getAdapter().redraw(this);
            }
        }
    }

    /**
     * Forgets the saved data this client last received for a position, so a block placed there
     * later starts from none even when it is the same block id (#2086). The chunk calls this when
     * the block at the position goes, because a joined client is told only that the block changed
     * and {@link #onRegistered} would otherwise give the next block there the gone one's data.
     */
    public static void forgetReceivedData(World world, int x, int y, int z) {
        GrugSavedDataPacket.forget(world, x, y, z);
    }

    /**
     * The update the game sends a client that starts tracking this block entity's chunk, and the
     * one it sends on every block change (#1053). This version's chunk packet carries no block
     * entity data, so without the data here a joined client's copy would stay empty until a script
     * happened to save something. The redraw flag rebuilds the section, because the client may
     * already have built its mesh from the empty copy.
     *
     * <p>This is declared without {@code @Override} because the game's client classes do not carry
     * the method: only the dedicated server's copy of {@code BlockEntity} has it, and a client
     * never calls it.
     */
    public Packet createUpdatePacket() {
        return new GrugSavedDataPacket(this, true);
    }

    @Override
    public void tick() {
        super.tick();

        if (entityHandle == 0) {
            initGrug();
        }

        // A client joined to a server holds a copy of this block entity that the server's saved
        // data keeps current, and the server's copy runs the script. Running it here too moved the
        // pipe's items on the client's copy, which reported a runtime error into the chat line a
        // capture then drew (#1213).
        if (world != null && world.isRemote) {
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
        dropGrugEntityIfTheBlockChanged();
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
     * Drops the grug entity when the block at this position is not the one it was made for.
     *
     * <p>A client joined to a server is told only that a block changed, and this version keeps the
     * tile: a grug block placed where another grug block was inherits its entity, which has the
     * previous block's members and exports, and the chunk compile then draws that script or, when
     * it has no {@code render}, nothing at all. The entity is dropped here and {@link #initGrug()}
     * makes the right one from the block that is there, or leaves none when that block names no
     * entity file, so nothing of the previous block draws for it.
     */
    @GrugGenerated("a client's kept tile: only a live joined client has one")
    private void dropGrugEntityIfTheBlockChanged() {
        // Nothing has been attempted before the first init, and shouldReinit compares the attempt
        // with the block, so a first render must not drop an entity nothing made.
        if (!initStarted) return;
        if (world == null) return;

        Block block = Block.BLOCKS[world.getBlockId(x, y, z)];
        if (!(block instanceof GrugBlock)) return;

        long blockEntityFileId = ((GrugBlock) block).getEntityFileId();
        if (!GrugStaleBlockEntity.shouldReinit(initedEntityFileId, blockEntityFileId)) return;

        destroyGrugEntity();
    }

    /**
     * The id of the {@code render} export, looked up once and remembered, because a chunk compile
     * asks for it per block and the lookup goes through the state lock.
     *
     * <p>This is never {@link Grug#INVALID_GRUG_EXPORT_FN_ID}. grug builds its table of export ids
     * from {@code mod_api.json} rather than from the files that are loaded, so the id resolves
     * whatever any script exports. Whether <em>this</em> block entity's script has one is a
     * different question, and the engine answers it by declining the call without reporting, so it
     * shows up as a pass that drew nothing. See {@link net.grug.minecraft.grug.GrugBlockGeometry}.
     */
    public long getRenderFnId() {
        if (!renderFnIdResolved) {
            renderFnId = Grug.getExportFnId("BlockEntity", "render");
            renderFnIdResolved = true;
        }
        return renderFnId;
    }

    /**
     * The id of the {@code render_frame} export, looked up once and remembered, because this is
     * asked for every frame the block is in view.
     *
     * <p>A block entity whose script has no {@code render_frame} is asked anyway, and the engine
     * declines the call without reporting, so a machine with nothing that moves between frames
     * needs no branch of its own.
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
     * Zero for a block that declared {@code set_frame_render_bounds}, so this version's block
     * entity renderer visits it however far its own block is (#2453). That renderer's only cull is
     * a 64-block distance test, while the volume the block's {@code render_bounds()} declares can
     * be in view with the block far outside it: a camera inside a marked area draws the box from a
     * mark behind it. The frame renderer then tests the declared union against the frustum.
     */
    @Override
    public double distanceFrom(double x, double y, double z) {
        Block block = getBlock();
        if (block instanceof GrugBlock && ((GrugBlock) block).drawsFrameRenderBounds()) {
            return 0.0;
        }
        return super.distanceFrom(x, y, z);
    }

    @Override
    public void markRemoved() {
        super.markRemoved();
        destroyGrugEntity();
    }

    /**
     * Destroys the grug entity and releases the host entities it rooted. Called from {@code
     * markRemoved} and, so a chunk unload frees the entity and a reload inits it again, from the
     * chunk's own unload. Idempotent, so a block removal that a chunk unload follows is safe.
     */
    public void destroyGrugEntity() {
        if (entityHandle != 0) {
            Grug.destroyEntity(entityHandle);
            entityHandle = 0;
            GrugEntities.clearRoots(childEntities);
        }
        // Reset with the handle, so a tile that is re-inited after a hot reload resolves its render
        // function again rather than answering from a cache the destroyed entity left behind.
        renderFnIdResolved = false;
        // And so a tile a chunk unload removed, which keeps the same Java object, is inited again
        // by onRegistered() when the chunk comes back.
        initStarted = false;
        initedEntityFileId = Grug.INVALID_GRUG_FILE_ID;
    }

    // Inventory

    @Override
    public int size() {
        ensureSized();
        return stacks.length;
    }

    @Override
    public ItemStack getStack(int slot) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length) return null;
        return stacks[slot];
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        ensureSized();
        if (slot < 0 || slot >= stacks.length || stacks[slot] == null) return null;

        ItemStack result;
        if (stacks[slot].count <= amount) {
            result = stacks[slot];
            stacks[slot] = null;
        } else {
            result = stacks[slot].split(amount);
            if (stacks[slot].count == 0) {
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
    public void setStack(int slot, ItemStack stack) {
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
        if (stack != null && stack.count > getMaxCountPerStack()) {
            stack.count = getMaxCountPerStack();
        }

        markDirty();

        initGrug();

        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "item_inserted");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_item_inserted(
                        entityHandle, slot, stack != null ? stack.count : 0);
            }
        }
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
    public String getName() {
        return "Grug Inventory";
    }

    @Override
    public int getMaxCountPerStack() {
        return 64;
    }

    @Override
    public boolean canPlayerUse(PlayerEntity player) {
        return withinReach(player);
    }

    @GrugGenerated("container reachability: the game only asks with the GUI open")
    private boolean withinReach(PlayerEntity player) {
        return world.getBlockEntity(x, y, z) == this
                && player.getSquaredDistance(x + 0.5D, y + 0.5D, z + 0.5D) <= 64D;
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    /**
     * A saved number changed, so the chunk has to be saved with it, and the client's copy of the
     * block entity is sent the data the frame pass reads from it. On a dedicated server the script
     * writes this copy, and the client's holds the old numbers until it is told.
     */
    @Override
    public void markSavedNumbersChanged() {
        markDirty();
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
        markDirty();
        GrugSavedDataSync.changed(this);
    }

    /**
     * Everything the frame pass reads from this block entity, written as the NBT the client's copy
     * is sent when a script changes it. The inventory is not part of it: it has its own window
     * packets.
     */
    public void writeSavedData(NbtCompound nbt) {
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        nbt.putDouble("GrugEnergy", GrugPower.stored(this));
        nbt.putByte("GrugLight", (byte) outputs.light());
    }

    /** Applies what {@link #writeSavedData} wrote to this block entity. */
    public void readSavedData(NbtCompound nbt) {
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
        readLight(nbt);
        // This is the first data a joined client's copy may be waiting for; it may draw now.
        GrugSavedDataSync.clientCopyReceived(this);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        readSavedNumbers(nbt);
        readSavedLists(nbt);
        readSavedStrings(nbt);
        GrugPower.load(this, nbt.getDouble("GrugEnergy"));
        readLight(nbt);
        outputs.setCustomName(
                nbt.contains("GrugCustomName") ? nbt.getString("GrugCustomName") : null);
        // A copy loaded from NBT has its data, so it is not waiting for an update.
        GrugSavedDataSync.clientCopyReceived(this);

        // Recover the size from NBT before attempting to load items,
        // completely bypassing the world == null issue.
        if (nbt.contains("GrugInvSize")) {
            stacks = new ItemStack[nbt.getInt("GrugInvSize")];
            sized = true;
        } else {
            ensureSized();
        }

        NbtList items = nbt.getList("Items");
        for (int i = 0; i < items.size(); i++) {
            NbtCompound itemNbt = (NbtCompound) items.get(i);
            int slot = itemNbt.getByte("Slot") & 255;
            if (slot < stacks.length) {
                stacks[slot] = new ItemStack(itemNbt);
            }
        }

        resultInventory.setStack(
                0,
                nbt.contains("GrugResult") ? new ItemStack(nbt.getCompound("GrugResult")) : null);
    }

    @Override
    public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        writeSavedNumbers(nbt);
        writeSavedLists(nbt);
        writeSavedStrings(nbt);
        nbt.putDouble("GrugEnergy", GrugPower.stored(this));
        ensureSized();
        nbt.putByte("GrugLight", (byte) outputs.light());
        if (outputs.customName() != null) {
            nbt.putString("GrugCustomName", outputs.customName());
        }

        // Save the size so readNbt doesn't need the world object.
        nbt.putInt("GrugInvSize", stacks.length);

        NbtList items = new NbtList();
        for (int i = 0; i < stacks.length; i++) {
            if (stacks[i] != null) {
                NbtCompound itemNbt = new NbtCompound();
                itemNbt.putByte("Slot", (byte) i);
                stacks[i].writeNbt(itemNbt);
                items.add(itemNbt);
            }
        }
        nbt.put("Items", items);

        ItemStack resultStack = resultInventory.getStack(0);
        if (resultStack != null) {
            nbt.put("GrugResult", resultStack.writeNbt(new NbtCompound()));
        }
    }

    /**
     * The saved numbers, as a list of name and value pairs, the same layout the Ornithe loaders
     * write.
     */
    private void writeSavedNumbers(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Map.Entry<String, Double> entry : GrugSavedNumbers.snapshot(this).entrySet()) {
            NbtCompound number = new NbtCompound();
            number.putString("Name", entry.getKey());
            number.putDouble("Value", entry.getValue());
            list.add(number);
        }
        nbt.put("GrugNumbers", list);
    }

    private void readSavedNumbers(NbtCompound nbt) {
        Map<String, Double> numbers = new HashMap<>();
        NbtList list = nbt.getList("GrugNumbers");
        for (int i = 0; i < list.size(); i++) {
            NbtCompound number = (NbtCompound) list.get(i);
            numbers.put(number.getString("Name"), number.getDouble("Value"));
        }
        GrugSavedNumbers.replace(this, numbers);
    }

    /**
     * The saved lists, as a list of named lists of records, the same layout the Ornithe loaders
     * write: numbers as name and value pairs, and an item as the version's own stack NBT.
     */
    private void writeSavedLists(NbtCompound nbt) {
        NbtList lists = new NbtList();
        for (Map.Entry<String, List<GrugSavedLists.Record>> entry :
                GrugSavedLists.snapshot(this).entrySet()) {
            NbtCompound list = new NbtCompound();
            list.putString("Name", entry.getKey());
            NbtList records = new NbtList();
            for (GrugSavedLists.Record record : entry.getValue()) {
                NbtCompound recordTag = new NbtCompound();
                NbtList numbers = new NbtList();
                for (Map.Entry<String, Double> number : record.numbers().entrySet()) {
                    NbtCompound numberTag = new NbtCompound();
                    numberTag.putString("Name", number.getKey());
                    numberTag.putDouble("Value", number.getValue());
                    numbers.add(numberTag);
                }
                recordTag.put("Numbers", numbers);
                if (record.item() != null) {
                    ItemStack stack =
                            (ItemStack) GrugCore.getAdapter().createItemStack(record.item(), 0, 1);
                    recordTag.put("Item", stack.writeNbt(new NbtCompound()));
                }
                records.add(recordTag);
            }
            list.put("Records", records);
            lists.add(list);
        }
        nbt.put("GrugLists", lists);
    }

    /**
     * The saved text, as a list of name and value pairs, the same layout every old loader writes.
     */
    private void writeSavedStrings(NbtCompound nbt) {
        NbtList list = new NbtList();
        for (Map.Entry<String, String> entry : GrugSavedStrings.snapshot(this).entrySet()) {
            NbtCompound string = new NbtCompound();
            string.putString("Name", entry.getKey());
            string.putString("Value", entry.getValue());
            list.add(string);
        }
        nbt.put("GrugStrings", list);
    }

    private void readSavedStrings(NbtCompound nbt) {
        Map<String, String> strings = new HashMap<String, String>();
        NbtList list = nbt.getList("GrugStrings");
        for (int i = 0; i < list.size(); i++) {
            NbtCompound string = (NbtCompound) list.get(i);
            strings.put(string.getString("Name"), string.getString("Value"));
        }
        GrugSavedStrings.replace(this, strings);
    }

    private void readSavedLists(NbtCompound nbt) {
        Map<String, List<GrugSavedLists.Record>> lists = new HashMap<>();
        NbtList listTags = nbt.getList("GrugLists");
        for (int i = 0; i < listTags.size(); i++) {
            NbtCompound listTag = (NbtCompound) listTags.get(i);
            List<GrugSavedLists.Record> records = new ArrayList<>();
            NbtList recordTags = listTag.getList("Records");
            for (int j = 0; j < recordTags.size(); j++) {
                NbtCompound recordTag = (NbtCompound) recordTags.get(j);
                Map<String, Double> numbers = new HashMap<>();
                NbtList numberTags = recordTag.getList("Numbers");
                for (int k = 0; k < numberTags.size(); k++) {
                    NbtCompound numberTag = (NbtCompound) numberTags.get(k);
                    numbers.put(numberTag.getString("Name"), numberTag.getDouble("Value"));
                }
                Object item = null;
                if (recordTag.contains("Item")) {
                    item =
                            GrugCore.getAdapter()
                                    .getStackItem(new ItemStack(recordTag.getCompound("Item")));
                }
                records.add(new GrugSavedLists.Record(numbers, item));
            }
            lists.put(listTag.getString("Name"), records);
        }
        GrugSavedLists.replace(this, lists);
    }
}
