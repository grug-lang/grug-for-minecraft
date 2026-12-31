package net.grug.minecraft.forge.block.entity;

import net.grug.minecraft.core.GrugBlockOutputs;
import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge.GrugModLoader;
import net.grug.minecraft.forge.block.GrugBakedModel;
import net.grug.minecraft.forge.block.GrugBlock;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityHolder;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugObject;
import net.grug.minecraft.grug.GrugPower;
import net.grug.minecraft.grug.GrugRenderBounds;
import net.grug.minecraft.grug.GrugSavedLists;
import net.grug.minecraft.grug.GrugSavedNumbers;
import net.grug.minecraft.grug.GrugSavedStrings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class GrugBlockEntity extends BlockEntity
        implements Container,
                GrugSavedNumbers.Holder,
                GrugSavedStrings.Holder,
                GrugSavedLists.Holder,
                GrugPower.Holder,
                GrugEntityHolder {
    /**
     * The key a redraw's block entity packet sets in its update tag, which the client's {@code
     * onDataPacket} reads to know it has to build the block's mesh again. A change send leaves it
     * out, so the client only reads the data. It is written into the tag the packet carries, never
     * into saved NBT.
     */
    public static final String REDRAW_TAG = "GrugRedraw";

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

    private NonNullList<ItemStack> stacks = NonNullList.create();
    private boolean sized = false;

    /**
     * The cached recipe result, in a one-slot container of its own so it never takes an inventory
     * address: {@link #getContainerSize()} reports only the grid. The adapter's recipe lookup fills
     * it, the GUI result slot renders it, and taking from either path removes from this same slot.
     */
    private final SimpleContainer resultContainer = new SimpleContainer(1);

    public GrugBlockEntity(BlockPos pos, BlockState state) {
        super(GrugModLoader.BLOCK_ENTITIES.getEntries().iterator().next().get(), pos, state);
    }

    private void ensureSized() {
        if (sized) return;
        sized = trySizeInventory();
    }

    /** The one-slot container holding the cached crafting result. */
    public Container getResultContainer() {
        return resultContainer;
    }

    /** Caches the recipe result, or clears it when {@code stack} is empty. */
    public void setResultStack(ItemStack stack) {
        resultContainer.setItem(0, stack);
    }

    /** Removes up to {@code amount} from the cached result and returns what was removed. */
    public ItemStack takeResultStack(int amount) {
        return resultContainer.removeItem(0, amount);
    }

    /** The cached result as it stands, or null when there is none. */
    public ItemStack getResultStack() {
        ItemStack stack = resultContainer.getItem(0);
        return !stack.isEmpty() ? stack : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        initGrug();
        if (outputs.light() > 0) {
            relight();
        }
    }

    /**
     * The position and level the breaking overlay needs to draw this block's custom geometry.
     *
     * <p>The overlay is drawn outside a chunk compile, and it asks the block's baked model for its
     * quads with this block entity's model data instead of with the position the section mesher
     * supplies. Without them {@link GrugBakedModel} has no place to look the block entity up, so it
     * draws nothing and a custom-rendered block being mined shows no crack. These are the same two
     * values the mesher hands the model, and {@code onLoad} asks the game to refresh them, so the
     * overlay sees them from the first frame. See #201.
     */
    @Override
    public ModelData getModelData() {
        return ModelData.builder()
                .with(GrugBakedModel.POS, worldPosition)
                .with(GrugBakedModel.LEVEL, level)
                .build();
    }

    /**
     * Creates this block entity's grug entity.
     *
     * <p>Serialized because 1.20.6 compiles chunks on worker threads: the chunk mesher asks for the
     * handle while the render thread's frame renderer can ask for it at the same time, and two
     * unsynchronized calls would both find no handle, create one each, and leak the first. The
     * other loaders compile and draw on one thread, so only this one needs it.
     *
     * <p>The state lock is taken before this entity's monitor, which is a method of its own so the
     * order is the same as every host call's. A script export holds the state lock and can reach
     * {@code initGrug} through an uninitialized block entity, so taking the monitor first would let
     * a mesher holding the monitor wait for the state lock while the export waits for the monitor.
     */
    private void initGrug() {
        GrugEntities.runLocked(this::initGrugLocked);
    }

    private synchronized void initGrugLocked() {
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
            "inventory/entity setup guards: the level and block are not controllable in tests")
    private boolean trySizeInventory() {
        if (level == null) return false;

        Block block = getBlockState().getBlock();
        if (!(block instanceof GrugBlock grugBlock)) return false;

        stacks = NonNullList.withSize(grugBlock.getInventorySize(), ItemStack.EMPTY);
        return true;
    }

    @GrugGenerated(
            "inventory/entity setup guards: the level and block are not controllable in tests")
    private long createGrugEntity() {
        ensureSized();
        if (level == null) return 0;

        Block block = getBlockState().getBlock();
        if (!(block instanceof GrugBlock grugBlock)) return 0;

        long fileId = grugBlock.getEntityFileId();
        if (fileId == Grug.INVALID_GRUG_FILE_ID) return 0;

        return GrugEntities.createEntityWithOwner(fileId, childEntities, this);
    }

    public void tick() {
        if (entityHandle == 0) initGrug();

        if (entityHandle != 0 && tickFnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
            GrugEntities.callExportFnWithOwner(entityHandle, tickFnId, new ArrayList<>(), null);
        }
    }

    /**
     * This block entity's grug entity handle, or 0 when it has none yet.
     *
     * <p>A chunk can be compiled before the block entity has ticked, which is when its geometry is
     * drawn, so the render path inits rather than assuming a tick got there first. On this version
     * the render path is the chunk mesher, which runs on a worker thread, but every native entry
     * takes the state lock, so the init is safe from there.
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
     * The volume the game culls this block entity's frame pass on, when the block declared {@code
     * set_frame_render_bounds}: the union its {@code render_bounds()} declares, in world space, so
     * the pass is drawn while any part of that volume is in view rather than only while the block
     * itself is (#2453). A declaration of nothing falls back to the block's own volume, and a block
     * that did not opt in keeps the game's answer, whose collision shape this version uses.
     *
     * <p>The game asks this immediately before it renders the entity and skips the render when it
     * culls, so the answer is kept for that frame pass: {@code render_bounds()} is asked once per
     * frame here rather than twice, and a declaration that changes the state it reads cannot answer
     * the cull one way and the pass another.
     */
    @Override
    @GrugGenerated("asks the script's render_bounds() every frame, which only a game has")
    public AABB getRenderBoundingBox() {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof GrugBlock grugBlock)
                || !grugBlock.drawsFrameRenderBounds()) {
            return super.getRenderBoundingBox();
        }
        GrugRenderBounds.Box box =
                GrugBlockGeometry.renderBounds(
                        getGrugEntityHandle(),
                        this,
                        getBoundsFnId(),
                        worldPosition.getX(),
                        worldPosition.getY(),
                        worldPosition.getZ());
        if (box == null) return new AABB(worldPosition);
        return new AABB(box.x1, box.y1, box.z1, box.x2, box.y2, box.z2);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && LIT.remove(new LitPos(level, worldPosition)) != null) {
            level.getChunkSource().getLightEngine().checkBlock(worldPosition);
        }
        if (entityHandle != 0) {
            Grug.destroyEntity(entityHandle);
            entityHandle = 0;
            GrugEntities.clearRoots(childEntities);
        }
        // Reset with the handle, so a tile that is re-inited after a hot reload resolves its render
        // function again rather than answering from a cache the destroyed entity left behind.
        renderFnIdResolved = false;
        frameRenderFnIdResolved = false;
        boundsFnIdResolved = false;
    }

    // --- Container Implementation ---

    @Override
    public int getContainerSize() {
        ensureSized();
        return stacks.size();
    }

    @Override
    public boolean isEmpty() {
        ensureSized();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        ensureSized();
        return slot >= 0 && slot < stacks.size() ? stacks.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ensureSized();
        ItemStack result = ContainerHelper.removeItem(stacks, slot, amount);
        if (!result.isEmpty()) {
            setChanged();
            initGrug();
            if (entityHandle != 0) {
                long fnId = Grug.getExportFnId("BlockEntity", "item_extracted");
                if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                    ExportFns.BlockEntity_item_extracted(entityHandle, slot, amount);
                }
            }
        }
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ensureSized();
        return ContainerHelper.takeItem(stacks, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        ensureSized();
        if (slot < 0 || slot >= stacks.size()) {
            // A write outside the inventory is a bounded defect in the caller, not something to
            // drop silently: the caller has usually taken the stack from its source already, so a
            // no-op here destroys it. The report fails the scope that asked and the game carries
            // on (#1205).
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Grug block entity write: slot "
                            + slot
                            + " is outside the inventory of "
                            + stacks.size()
                            + " slots.");
            return;
        }
        stacks.set(slot, stack);
        if (stack.getCount() > getMaxStackSize()) {
            stack.setCount(getMaxStackSize());
        }
        setChanged();
        initGrug();
        if (entityHandle != 0) {
            long fnId = Grug.getExportFnId("BlockEntity", "item_inserted");
            if (fnId != Grug.INVALID_GRUG_EXPORT_FN_ID) {
                ExportFns.BlockEntity_item_inserted(entityHandle, slot, stack.getCount());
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
    public boolean stillValid(Player player) {
        return withinReach(player);
    }

    @GrugGenerated("container reachability: the game only asks with the GUI open")
    private boolean withinReach(Player player) {
        if (this.level == null || this.level.getBlockEntity(this.worldPosition) != this)
            return false;
        return player.distanceToSqr(
                        this.worldPosition.getX() + 0.5D,
                        this.worldPosition.getY() + 0.5D,
                        this.worldPosition.getZ() + 0.5D)
                <= 64.0D;
    }

    private final GrugBlockOutputs outputs = new GrugBlockOutputs();

    /**
     * The lit positions, which the light engine reads from a thread of its own, where the level
     * answers no block entity.
     */
    private static final Map<LitPos, Integer> LIT = new ConcurrentHashMap<>();

    private record LitPos(BlockGetter level, BlockPos pos) {}

    public GrugBlockOutputs outputs() {
        return outputs;
    }

    /** The light the grug block at the position was given, or 0 where there is none. */
    public static int lightAt(BlockGetter level, BlockPos pos) {
        return LIT.isEmpty() ? 0 : LIT.getOrDefault(new LitPos(level, pos.immutable()), 0);
    }

    public void setLight(int value) {
        if (outputs.setLight(value)) {
            relight();
            setChanged();
            GrugSavedDataSync.changed(this);
        }
    }

    /** Recomputes the light around this block; a block entity still loading has no level. */
    private void relight() {
        if (level == null) return;
        LitPos key = new LitPos(level, worldPosition);
        if (outputs.light() > 0) {
            LIT.put(key, outputs.light());
        } else {
            LIT.remove(key);
        }
        level.getChunkSource().getLightEngine().checkBlock(worldPosition);
    }

    public void setRedstoneOutput(int face, int strength) {
        if (outputs.setRedstone(face, strength)) {
            setChanged();
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    @Override
    public void clearContent() {
        ensureSized();
        stacks.clear();
        resultContainer.clearContent();
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readSavedNumbers(tag);
        readSavedLists(tag, registries);
        readSavedStrings(tag);
        GrugPower.load(this, tag.getDouble("GrugEnergy"));
        if (outputs.setLight(tag.getByte("GrugLight"))) {
            relight();
        }
        outputs.setCustomName(
                tag.contains("GrugCustomName") ? tag.getString("GrugCustomName") : null);
        if (tag.contains("GrugInvSize")) {
            stacks = NonNullList.withSize(tag.getInt("GrugInvSize"), ItemStack.EMPTY);
            sized = true;
        } else {
            ensureSized();
        }
        ContainerHelper.loadAllItems(tag, stacks, registries);

        resultContainer.setItem(
                0,
                tag.contains("GrugResult")
                        ? ItemStack.parseOptional(registries, tag.getCompound("GrugResult"))
                        : ItemStack.EMPTY);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeSavedNumbers(tag);
        writeSavedLists(tag, registries);
        writeSavedStrings(tag);
        tag.putDouble("GrugEnergy", GrugPower.stored(this));
        ensureSized();
        tag.putByte("GrugLight", (byte) outputs.light());
        if (outputs.customName() != null) {
            tag.putString("GrugCustomName", outputs.customName());
        }
        tag.putInt("GrugInvSize", stacks.size());
        ContainerHelper.saveAllItems(tag, stacks, registries);

        ItemStack resultStack = resultContainer.getItem(0);
        if (!resultStack.isEmpty()) {
            tag.put("GrugResult", resultStack.save(registries));
        }
    }

    /**
     * A saved number changed, so the chunk has to be saved with it, and the client's copy of the
     * block entity is sent the data the frame pass reads from it. Nothing else would send it:
     * {@code setChanged} only marks the chunk unsaved.
     */
    @Override
    public void markSavedNumbersChanged() {
        setChanged();
        // Only a change the client has not been sent, because a script may set a number to what it
        // already holds every tick and each send is a packet.
        GrugSavedDataSync.changed(this);
    }

    /**
     * The energy this block entity holds changed, so the chunk has to be saved with it, and the
     * client's copy of the block entity is sent the store a frame pass may read from it.
     */
    @Override
    public void markEnergyChanged() {
        setChanged();
        GrugSavedDataSync.changed(this);
    }

    /**
     * What the client's copy of this block entity is sent when its chunk is, on every change to its
     * saved data, and on every redraw: the same data the game saves, because the saved numbers in
     * it are what the client's render function draws from. A change send carries it as it is and a
     * redraw adds {@link #REDRAW_TAG}.
     */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    /** The data-only packet: the update tag as it is, with no redraw flag. */
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * The packet a redraw sends the client: the same update tag as {@link #getUpdatePacket}, with
     * {@link #REDRAW_TAG} set, so the client's {@code onDataPacket} builds the block's mesh again
     * after it reads the data. The flag is put on the tag this call built, which the game never
     * saves, so it does not reach NBT.
     */
    public Packet<ClientGamePacketListener> getRedrawPacket() {
        return ClientboundBlockEntityDataPacket.create(
                this,
                (blockEntity, registries) -> {
                    CompoundTag tag = blockEntity.getUpdateTag(registries);
                    tag.putBoolean(REDRAW_TAG, true);
                    return tag;
                });
    }

    /**
     * The client's copy reads the data the server sent, then builds the block's mesh again when the
     * packet says the redraw asked for it: the block itself did not change, so nothing else would
     * mesh it again. A change to saved data alone carries no redraw flag, so it never rebuilds a
     * section; a block that draws per frame reads the data from the next frame on, and one whose
     * geometry is in the chunk's mesh draws it when the script's {@code redraw} arrives.
     */
    @Override
    public void onDataPacket(
            Connection connection,
            ClientboundBlockEntityDataPacket packet,
            HolderLookup.Provider registries) {
        CompoundTag tag = packet.getTag();
        boolean redraw = tag != null && tag.getBoolean(REDRAW_TAG);
        super.onDataPacket(connection, packet, registries);
        if (level != null && level.isClientSide()) {
            // Only a block with geometry in the chunk's mesh has anything to mesh again: a block
            // that draws per frame reads this data from the next frame on.
            if (redraw && ((GrugBlock) getBlockState().getBlock()).drawsChunkGeometry()) {
                level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 0);
            }
        }
    }

    /** The saved numbers, as a list of name and value pairs, as the older loaders write them. */
    private void writeSavedNumbers(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<String, Double> entry : GrugSavedNumbers.snapshot(this).entrySet()) {
            CompoundTag number = new CompoundTag();
            number.putString("Name", entry.getKey());
            number.putDouble("Value", entry.getValue());
            list.add(number);
        }
        tag.put("GrugNumbers", list);
    }

    private void readSavedNumbers(CompoundTag tag) {
        Map<String, Double> numbers = new HashMap<>();
        ListTag list = tag.getList("GrugNumbers", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag number = list.getCompound(i);
            numbers.put(number.getString("Name"), number.getDouble("Value"));
        }
        GrugSavedNumbers.replace(this, numbers);
    }

    /**
     * The saved lists, as a list of named lists of records, as the older loaders write them:
     * numbers as name and value pairs, and an item as this version's own stack data.
     */
    private void writeSavedLists(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag lists = new ListTag();
        for (Map.Entry<String, List<GrugSavedLists.Record>> entry :
                GrugSavedLists.snapshot(this).entrySet()) {
            CompoundTag list = new CompoundTag();
            list.putString("Name", entry.getKey());
            ListTag records = new ListTag();
            for (GrugSavedLists.Record record : entry.getValue()) {
                CompoundTag recordTag = new CompoundTag();
                ListTag numbers = new ListTag();
                for (Map.Entry<String, Double> number : record.numbers().entrySet()) {
                    CompoundTag numberTag = new CompoundTag();
                    numberTag.putString("Name", number.getKey());
                    numberTag.putDouble("Value", number.getValue());
                    numbers.add(numberTag);
                }
                recordTag.put("Numbers", numbers);
                if (record.item() != null) {
                    ItemStack stack =
                            (ItemStack) GrugCore.getAdapter().createItemStack(record.item(), 0, 1);
                    recordTag.put("Item", stack.save(registries));
                }
                records.add(recordTag);
            }
            list.put("Records", records);
            lists.add(list);
        }
        tag.put("GrugLists", lists);
    }

    /** The saved text, as a list of name and value pairs. */
    private void writeSavedStrings(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Map.Entry<String, String> entry : GrugSavedStrings.snapshot(this).entrySet()) {
            CompoundTag string = new CompoundTag();
            string.putString("Name", entry.getKey());
            string.putString("Value", entry.getValue());
            list.add(string);
        }
        tag.put("GrugStrings", list);
    }

    private void readSavedStrings(CompoundTag tag) {
        Map<String, String> strings = new HashMap<>();
        ListTag list = tag.getList("GrugStrings", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag string = list.getCompound(i);
            strings.put(string.getString("Name"), string.getString("Value"));
        }
        GrugSavedStrings.replace(this, strings);
    }

    private void readSavedLists(CompoundTag tag, HolderLookup.Provider registries) {
        Map<String, List<GrugSavedLists.Record>> lists = new HashMap<>();
        ListTag listTags = tag.getList("GrugLists", Tag.TAG_COMPOUND);
        for (int i = 0; i < listTags.size(); i++) {
            CompoundTag listTag = listTags.getCompound(i);
            List<GrugSavedLists.Record> records = new ArrayList<>();
            ListTag recordTags = listTag.getList("Records", Tag.TAG_COMPOUND);
            for (int j = 0; j < recordTags.size(); j++) {
                CompoundTag recordTag = recordTags.getCompound(j);
                Map<String, Double> numbers = new HashMap<>();
                ListTag numberTags = recordTag.getList("Numbers", Tag.TAG_COMPOUND);
                for (int k = 0; k < numberTags.size(); k++) {
                    CompoundTag numberTag = numberTags.getCompound(k);
                    numbers.put(numberTag.getString("Name"), numberTag.getDouble("Value"));
                }
                Object item = null;
                if (recordTag.contains("Item")) {
                    ItemStack stack =
                            ItemStack.parseOptional(registries, recordTag.getCompound("Item"));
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
}
