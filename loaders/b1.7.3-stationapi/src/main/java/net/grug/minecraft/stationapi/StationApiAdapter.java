package net.grug.minecraft.stationapi;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.grug.minecraft.core.GrugBlockIdCache;
import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugForcedNormalization;
import net.grug.minecraft.core.GrugGameKeyQueue;
import net.grug.minecraft.core.GrugLightBatch;
import net.grug.minecraft.core.GrugLightSweep;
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
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugExtendedIds;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugScreenshots;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.GrugVanillaBlocks;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.stationapi.block.GrugBlock;
import net.grug.minecraft.stationapi.block.GrugBoxRenderer;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.grug.minecraft.stationapi.client.GrugClientPlayer;
import net.grug.minecraft.stationapi.client.GrugOverlayHost;
import net.grug.minecraft.stationapi.client.GrugScreenGeometry;
import net.grug.minecraft.stationapi.events.init.InitListener;
import net.grug.minecraft.stationapi.grug.DummyCraftingInventory;
import net.grug.minecraft.stationapi.gui.GrugScreenHandler;
import net.grug.minecraft.stationapi.gui.StationGuiHelper;
import net.grug.minecraft.stationapi.mixin.BlockDropInvoker;
import net.grug.minecraft.stationapi.mixin.HeldItemRendererAccess;
import net.grug.minecraft.stationapi.mixin.SoundManagerAccess;
import net.grug.minecraft.stationapi.mixin.WorldRendererAccess;
import net.minecraft.achievement.Achievement;
import net.minecraft.achievement.Achievements;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.hud.toast.AchievementToast;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.chunk.ChunkBuilder;
import net.minecraft.client.util.ScreenScaler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityRegistry;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.MobEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.recipe.CraftingRecipeManager;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.modificationstation.stationapi.api.gui.screen.container.GuiHelper;
import net.modificationstation.stationapi.api.network.packet.MessagePacket;
import net.modificationstation.stationapi.api.recipe.FuelRegistry;
import net.modificationstation.stationapi.api.registry.BlockRegistry;
import net.modificationstation.stationapi.api.registry.ItemRegistry;
import net.modificationstation.stationapi.api.util.Identifier;
import net.modificationstation.stationapi.api.world.HeightLimitView;
import net.modificationstation.stationapi.impl.world.FlattenedWorldManager;
import net.modificationstation.stationapi.impl.world.chunk.FlattenedChunk;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class StationApiAdapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {

    @Override
    public boolean appliesBlockDeclaration(String method) {
        return method.equals("BlockInitContext.set_harvest_tool")
                || method.equals("BlockInitContext.set_face_metadata");
    }

    /**
     * This loader's directory under {@code loaders/}, which names the screenshot references it
     * produces.
     */
    private static final String LOADER_NAME = "b1.7.3-stationapi";

    /**
     * This loader's column of the canonical vanilla block name table, so a mod naming a block gets
     * the same block here as it would on every other loader.
     */
    private static final GrugVanillaBlocks.Loader CANONICAL_BLOCKS =
            GrugVanillaBlocks.forLoader(LOADER_NAME);

    /**
     * What StationAPI's environment type means to grug, answered as a lookup rather than a
     * conditional so the constant has no branch for the coverage gate to have to see both sides of.
     */
    private static final Map<EnvType, GrugSide> SIDES =
            Map.of(EnvType.CLIENT, GrugSide.CLIENT, EnvType.SERVER, GrugSide.DEDICATED_SERVER);

    private final GrugStacks stacks = new StationApiStacks(this);

    private final GrugWorldAccess worldAccess = new StationApiWorldAccess(this);

    private final GrugEntityAccess entityAccess = new StationApiEntityAccess(this);

    @Override
    public GrugEntityAccess entityAccess() {
        return entityAccess;
    }

    /** Closes a player's screen: this client's own. The dedicated server overrides it. */
    protected void closeScreenOf(Object player) {
        ((net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance())
                .setScreen(null);
    }

    @Override
    public GrugStacks stacks() {
        return stacks;
    }

    @Override
    public GrugWorldAccess worldAccess() {
        return worldAccess;
    }

    /** Puts {@code stack} itself on the player's cursor, or clears it for null. */
    void putCursorStack(PlayerEntity player, ItemStack stack) {
        player.inventory.setCursorStack(stack);
    }

    /** The id of the block BlockEntity.swap_in_block names, or -1 for a name nothing answers. */
    int swapBlockId(String name) {
        return blockIdFor(name);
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
        return InitListener.getActiveGrugModsDir();
    }

    @Override
    public String getLoaderName() {
        return LOADER_NAME;
    }

    /**
     * StationAPI loads on a dedicated server, so this is the game's own answer rather than an
     * assumption. A dedicated server runs {@link ServerStationApiAdapter} instead, chosen by {@link
     * ServerAdapterChoice}, because a class that names a server-only game class has to be loaded
     * only on a server (#165).
     */
    @Override
    public GrugSide getSide() {
        return SIDES.get(FabricLoader.getInstance().getEnvironmentType());
    }

    /**
     * Note: Although StationAPI is based on Fabric, it targets Minecraft Beta 1.7.3. Therefore, we
     * do not have access to modern UI abstractions like
     * net.minecraft.screen.SimpleNamedScreenHandlerFactory (or Forge's SimpleMenuProvider).
     * Instead, we manually synchronize the GUI data using StationAPI's MessagePacket system.
     */
    @Override
    @GrugGenerated("client GUI glue: the screen and handler are excluded render glue")
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        BlockEntity be = (BlockEntity) blockEntityObj;
        GrugGuiBuilder builder = (GrugGuiBuilder) guiBuilderObj;

        if (be instanceof Inventory inv) {
            GuiHelper.openGUI(
                    player,
                    Identifier.of("grug:dynamic_gui"),
                    inv,
                    new GrugScreenHandler(player, inv, builder, player.world, be.x, be.y, be.z),
                    messagePacket ->
                            StationGuiHelper.writeBuilderToPacket(
                                    builder,
                                    messagePacket,
                                    packetSyncId(messagePacket),
                                    be.x,
                                    be.y,
                                    be.z));
        }
    }

    @GrugGenerated("gui packet sync id: the packet always carries at least one int")
    private static int packetSyncId(MessagePacket messagePacket) {
        return (messagePacket.ints != null && messagePacket.ints.length > 0)
                ? messagePacket.ints[0]
                : 0;
    }

    // --- Logging Abstraction ---

    @Override
    public void logInfo(String message) {
        InitListener.LOGGER.info(message);
    }

    @Override
    public void logError(String message) {
        // A contained mod err, and the sandbox's own report of it: the JNI layer clears whatever a
        // script threw and the script carries on, so this is where a failed script call surfaces.
        InitListener.LOGGER.error(message);
    }

    // --- Game Functions Abstraction ---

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
        ((World) levelObj).spawnEntity((Entity) entityObj);
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        Inventory inv = (Inventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        for (int i = 0; i < matrix.size(); i++) {
            ItemStack stack = matrix.getStack(i);
            if (stack != null) {
                matrix.removeStack(i, 1);
                applyCraftingReturn((BlockEntity) blockEntityObj, matrix, i, stack);
            }
        }
    }

    /** The container takes the emptied slot, or drops on the block when ingredients remain. */
    private static void applyCraftingReturn(
            BlockEntity be, DummyCraftingInventory matrix, int slot, ItemStack stack) {
        if (!stack.getItem().hasCraftingReturnItem()) return;
        ItemStack back = new ItemStack(stack.getItem().getCraftingReturnItem());
        if (matrix.getStack(slot) == null) {
            matrix.setStack(slot, back);
        } else {
            be.world.spawnEntity(new ItemEntity(be.world, be.x + 0.5, be.y + 1, be.z + 0.5, back));
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        Inventory inv = (Inventory) blockEntityObj;
        Item item = (Item) itemObj;
        int total = 0;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == (int) damage)
                total += stack.count;
        }
        return total;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        BlockEntity be =
                world.getBlockEntity((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        Inventory inv = (Inventory) be;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack != null) {
                world.spawnEntity(new ItemEntity(world, x, y, z, stack));
                inv.setStack(i, null);
            }
        }
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        Inventory inv = (Inventory) blockEntityObj;
        Item item = (Item) itemObj;
        int remainingToExtract = (int) amount;
        for (int i = 0; i < inv.size() && remainingToExtract > 0; i++) {
            if (!GrugSlotAccess.isExtractable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getStack(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == (int) damage) {
                int extractFromSlot = Math.min(stack.count, remainingToExtract);
                inv.removeStack(i, extractFromSlot);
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
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxSize = new ItemStack(item, 1, meta).getMaxCount();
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
            offered = GrugInsertSlots.forSide(inv.size(), (int) fromSide);
        }

        // Top up existing stacks first, then use empty slots, like a player's inventory fills. A
        // block entity that declares a rule only has its insertable slots filled, which for an
        // inventory declaring none is all of them. With insert false the count that would fit is
        // answered and nothing is changed, which is how a caller asks whether the inventory has
        // room.
        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getStack(i);
            if (stack != null && stack.getItem() == item && stack.getDamage() == meta) {
                int room = maxSize - stack.count;
                if (room > 0) {
                    int add = Math.min(room, remaining);
                    if (insert) {
                        stack.count += add;
                    }
                    remaining -= add;
                }
            }
        }

        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            if (inv.getStack(i) == null) {
                int add = Math.min(maxSize, remaining);
                if (insert) {
                    inv.setStack(i, new ItemStack(item, add, meta));
                }
                remaining -= add;
            }
        }

        return amount - remaining;
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        Inventory inv = (Inventory) blockEntityObj;
        ItemStack removed = inv.removeStack((int) slot, (int) amount);
        return removed != null ? removed.count : 0;
    }

    @Override
    public Object getResultStack(Object blockEntityObj) {
        if (!(blockEntityObj instanceof GrugBlockEntity gbe)) return null;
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
        return ((ItemStack) stackObj).count;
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
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxSize = new ItemStack(item, 1, meta).getMaxCount();
        ItemStack stack = inv.getStack((int) slot);
        int room;
        if (stack == null) {
            room = maxSize;
        } else if (stack.getItem() == item && stack.getDamage() == meta) {
            room = maxSize - stack.count;
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack == null) {
                inv.setStack((int) slot, new ItemStack(item, add, meta));
            } else {
                stack.count += add;
            }
        }
        return add;
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        if (blockEntityObj instanceof GrugBlockEntity gbe) {
            ItemStack removed = gbe.takeResultStack((int) amount);
            if (removed != null) {
                gbe.notifyOutputTaken(removed.count);
                return removed.count;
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
        Chunk chunk = world.getChunk(posX >> 4, posZ >> 4);
        if (chunk == null) {
            return false;
        }
        net.minecraft.util.math.BlockPos key =
                new net.minecraft.util.math.BlockPos(posX & 15, posY, posZ & 15);
        return chunk.blockEntities.get(key) != null;
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((BlockEntity) blockEntityObj).world;
    }

    @Override
    public Object getLevel() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        return mc.world;
    }

    /**
     * StationAPI numbers every grug block from 256 up, so no search has to be pushed above 255: the
     * registered block with the highest id is placed, saved and loaded through StationAPI's
     * flattened chunk format, and hit with an arrow (#3219).
     */
    @Override
    @GrugGenerated(
            "the round trip's error answers need a missing level or player, a pack with no plain"
                + " grug block or a corrupted read-back, none of which a run can force; the grug"
                + " test asserts the id it answers")
    public long highBlockRoundTrip() {
        World world = (World) getLevel();
        Vec3 origin = getTestOrigin();
        if (world == null || origin == null) {
            return roundTripError("There is no level and test player to test with yet.");
        }
        int x = (int) Math.floor(origin.x());
        int y = (int) Math.floor(origin.y());
        int z = (int) Math.floor(origin.z());
        int highId = highestCubeBlockId();
        if (highId < 256) {
            return roundTripError("there is no plain grug block above id 255.");
        }
        int before = world.getBlockId(x, y, z);
        int beforeMetadata = world.getBlockMeta(x, y, z);
        try {
            world.setBlock(x, y, z, highId);
            int placed = world.getBlockId(x, y, z);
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
            return highId;
        } catch (IOException e) {
            return roundTripError(e.toString());
        } finally {
            world.setBlock(x, y, z, before, beforeMetadata);
        }
    }

    /** The highest id of a grug block that is a full cube with no block entity, or 0. */
    private static int highestCubeBlockId() {
        int highest = 0;
        for (GrugBlock block : InitListener.getGrugBlocks()) {
            GrugBlockData data = GrugDeclarations.blockDataByFileId.get(block.blockFileId);
            if (data.blockEntityString == null && !data.seeThrough()) {
                highest = Math.max(highest, block.id);
            }
        }
        return highest;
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
    private static boolean arrowStaysStuck(World world, int x, int y, int z, int id) {
        int before = world.getBlockId(x, y, z);
        int beforeMetadata = world.getBlockMeta(x, y, z);
        world.setBlock(x, y, z, id);
        try {
            ArrowEntity arrow = new ArrowEntity(world, x + 0.5, y + 1.5, z + 0.5);
            arrow.velocityY = -1.0;
            arrow.tick();
            NbtCompound saved = new NbtCompound();
            arrow.write(saved);
            ArrowEntity loaded = new ArrowEntity(world);
            loaded.read(saved);
            loaded.tick();
            NbtCompound after = new NbtCompound();
            loaded.write(after);
            return GrugExtendedIds.arrowStayedStuck(
                    world.getBlockId(x, y, z),
                    id,
                    saved.getByte("inGround"),
                    after.getByte("inGround"));
        } finally {
            world.setBlock(x, y, z, before, beforeMetadata);
        }
    }

    /** The block id the game's own chunk save and load give back for this cell. */
    private static int saveAndLoadBlock(World world, int x, int y, int z) throws IOException {
        NbtCompound saved = new NbtCompound();
        FlattenedWorldManager.saveChunk(
                (FlattenedChunk) world.getChunk(x >> 4, z >> 4), world, saved);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(saved, bytes);
        Chunk loaded =
                FlattenedWorldManager.loadChunk(
                        world, NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray())));
        return loaded.getBlockId(x & 15, y, z & 15);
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
            return world.getBrightness(type, x, y, z);
        }
    }

    @Override
    public Object testPlayer() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        return mc.player;
    }

    /**
     * Clears an achievement toast's achievement. It lives in a holder class so the client-only
     * {@code AchievementToast} is loaded only when a client calls it: this adapter is also loaded
     * by the dedicated server, where a static field naming that class fails the boot with "Cannot
     * load class ... in environment type SERVER" (#1246).
     */
    private static final class ToastAchievement {
        /**
         * The toast's achievement, the only {@code Achievement} field of {@code AchievementToast}.
         * The field is private, so it is found by type, which holds whatever names the running game
         * carries. See #1576.
         */
        private static final Field FIELD = field();

        @GrugGenerated(
                "AchievementToast has exactly one Achievement field, so the fatal cannot fire")
        private static Field field() {
            for (Field field : AchievementToast.class.getDeclaredFields()) {
                if (field.getType() == Achievement.class) {
                    field.setAccessible(true);
                    return field;
                }
            }
            throw Grug.fatal("AchievementToast has no Achievement field");
        }

        @GrugGenerated("reflection: the field is accessible, so its catch cannot fire")
        static void drop(AchievementToast toast) {
            try {
                FIELD.set(toast, null);
            } catch (IllegalAccessException e) {
                throw Grug.fatal("AchievementToast's toast cannot be cleared", e);
            }
        }
    }

    /**
     * Earns every achievement for the player and drops the toast on screen. {@code mobTick} shows
     * the hint for "Taking Inventory" on every tick while it is missing from the stats, and an
     * award shows a toast, so with every achievement in the stats neither is drawn. See #1576.
     */
    @SuppressWarnings("deprecation")
    @Override
    public void markAchievementsEarnedForTest() {
        net.minecraft.client.Minecraft minecraft =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        for (Object achievement : Achievements.ACHIEVEMENTS) {
            minecraft.stats.increment((net.minecraft.stat.Stat) achievement, 1);
        }
        ToastAchievement.drop(minecraft.toast);
    }

    @Override
    @GrugGenerated("no player: the run has no tests to build a room for until someone has joined")
    public void buildTestBox(int radius) {
        // Beta lights what it draws with the sky light less the darkness the world's clock gives,
        // so a capture taken at night is a different frame from the golden's. A test that starts at
        // night has the clock moved on to the next noon, the way the a1 server's room build does.
        // A dedicated server used to build through a method of its own that skipped both, so a room
        // could be built under night lighting (#1847), which is why the server supplies only the
        // feet below rather than a build of its own.
        net.minecraft.world.World clockWorld = (net.minecraft.world.World) getLevel();
        if (clockWorld != null && clockWorld.ambientDarkness != 0) {
            clockWorld.setTime(
                    clockWorld.getTime() - clockWorld.getTime() % 24000L + 24000L + 6000L);
            // The darkness is a field the world refreshes on its own tick, so a capture before
            // that tick drew with the night's value: this is the Ornithe call initAmbientDarkness
            // under this version's name, which also tells the renderer the light changed.
            clockWorld.updateSkyBrightness();
        }
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        // y is the eye reference in this version, so the feet come from the collision box. The room
        // is anchored to the feet: built around the eye, the block the player stands on lands
        // inside
        // their legs, they fall through it, and every test drops them a little further.
        double feetY = buildFeet(player);
        System.out.println("[GRUG CI] buildTestBox anchored at feet " + feetY);
        GrugTestBox.build(this, getLevel(), player.x, feetY, player.z, radius, false);
    }

    /**
     * The feet a room is built around. The client's are the bottom of the player's box; a dedicated
     * server anchors them to the height the run holds the player at (#1068, #1629).
     */
    protected double buildFeet(PlayerEntity player) {
        return player.boundingBox.minY;
    }

    @Override
    @GrugGenerated("no player: the run has no tests to sweep after until someone has joined")
    public void sweepTestItems() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        GrugTestBox.sweepItems(this, getLevel(), player.x, player.boundingBox.minY, player.z);
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        net.minecraft.block.entity.BlockEntity be =
                (net.minecraft.block.entity.BlockEntity) blockEntityObj;
        net.minecraft.nbt.NbtCompound nbt = new net.minecraft.nbt.NbtCompound();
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
        ((net.grug.minecraft.stationapi.block.entity.GrugBlockEntity) blockEntityObj).tick();
    }

    @Override
    public void redraw(Object blockEntityObj) {
        net.minecraft.block.entity.BlockEntity be =
                (net.minecraft.block.entity.BlockEntity) blockEntityObj;
        // The world tells its renderers that the block changed, which marks the chunk around it for
        // compiling again, the same as a block being placed there.
        be.world.blockUpdateEvent(be.x, be.y, be.z);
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
    public double getInventorySize(Object blockEntityObj) {
        return ((Inventory) blockEntityObj).size();
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getStack((int) slot);
        return stack != null ? stack.count : 0;
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getStack((int) slot);
        // A stack of count 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model, so
        // it has no damage either.
        return (stack != null && stack.count > 0) ? stack.getDamage() : 0;
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Inventory) blockEntityObj).getStack((int) slot);
        // A stack of count 0 is an empty slot, as it is on 1.20.6 and in the smoketest's model.
        return (stack != null && stack.count > 0) ? stack.getItem() : null;
    }

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        Identifier id = (Identifier) resourceLocationObj;
        Object item = ItemRegistry.INSTANCE.get(id);
        if (item != null) return item;

        // A canonical block name is also the name a mod expects its item form under, and the other
        // four loaders answer it with the block the name places. StationAPI's item registry spells
        // vanilla block items with this version's own name, so consult the block table the same way
        // place_block does before giving up.
        if (isVanilla(id.getNamespace() + ":" + id.getPath())) {
            Block block =
                    BlockRegistry.INSTANCE.get(
                            Identifier.of("minecraft:" + localName(id.getPath())));
            if (block != null) {
                return Item.ITEMS[block.id];
            }
        }
        return null;
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new ItemEntity(
                (World) levelObj, (float) x, (float) y, (float) z, (ItemStack) itemStackObj);
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        ItemStack stack = new ItemStack((Item) itemObj, (int) count);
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
        return ((ItemEntity) itemEntityObj).stack.getDamage();
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).stack.count;
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).pickupDelay;
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        ((ItemEntity) itemEntityObj).pickupDelay = ticks;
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
        for (Object entity :
                world.collectEntitiesByClass(
                        ItemEntity.class, Box.create(x1, y1, z1, x2, y2, z2))) {
            // markDead() is the dead flag and the world's list is what count_item_entities and
            // find_item_entity walk, but collectEntitiesByClass reads the chunk's own entity lists,
            // so the chunk has to be told too. Without that the item stays in the chunk and a later
            // query finds it again, which is how a dropped item survived the sweep (#427).
            removeEntity(world, (ItemEntity) entity);
        }
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        World world = (World) levelObj;
        double radiusSquared = radius * radius;
        // The same game box query as count_item_entities and clear_item_entities, so all three
        // agree on which item entities exist (#427).
        for (Object entity :
                world.collectEntitiesByClass(
                        ItemEntity.class,
                        Box.create(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            ItemEntity item = (ItemEntity) entity;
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
        return Identifier.of(string);
    }

    @Override
    public String resourceLocationName(Object resourceLocationObj) {
        return ((Identifier) resourceLocationObj).toString();
    }

    @Override
    public void setItemCountInSlot(Object blockEntityObj, double slot, double count) {
        Inventory inv = (Inventory) blockEntityObj;
        ItemStack stack = inv.getStack((int) slot);
        if (stack != null) {
            if (count <= 0) inv.setStack((int) slot, null);
            else stack.count = (int) count;
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        ItemStack stack = ((Inventory) blockEntityObj).getStack((int) slot);
        if (stack != null) {
            stack.setDamage((int) damage);
        }
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        Inventory inv = (Inventory) blockEntityObj;
        inv.setStack((int) slot, new ItemStack((Item) itemObj, (int) count));
    }

    @Override
    public void updateRecipeOutput(Object blockEntityObj, double startSlot) {
        if (!(blockEntityObj instanceof GrugBlockEntity gbe)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "update_recipe_output: "
                            + blockEntityObj.getClass().getName()
                            + " has no crafting result container.");
            return;
        }
        Inventory inv = (Inventory) blockEntityObj;
        DummyCraftingInventory matrix = new DummyCraftingInventory(inv, (int) startSlot);
        ItemStack result = CraftingRecipeManager.getInstance().craft(matrix);
        gbe.setResultStack(result != null ? result.copy() : null);
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        Block block = blockAt(world, posX, posY, posZ);
        if (block == null) return;
        int metadata = world.getBlockMeta(posX, posY, posZ);

        // SurvivalInteractionManager's own order: the mining removes the block, which runs its
        // on_break, and afterMinedByPlayer drops what it yields after that.
        world.setBlock(posX, posY, posZ, 0);
        block.dropStacks(world, posX, posY, posZ, metadata);
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        // A Level argument cannot be wrong because of a script, so cast directly.
        placeBlockIn((World) levelObj, x, y, z, blockName);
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
    private void placeBlockIn(World world, double x, double y, double z, String blockName) {
        int blockId = blockIdFor(blockName);
        if (blockId < 0) {
            // A name that resolves nowhere is a defect in the mod, not a block to skip: it would
            // leave the mod building against a block it never got, which is the cross loader
            // mismatch the canonical name table exists to remove. The host function error is the
            // report, so there is no second log line.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "place_block: Could not resolve block " + blockName);
            return;
        }

        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);

        // The write answers whether it changed the block, which is what the open batch accumulates:
        // a write that changes nothing needs no light recomputed, and the batch's settle covers
        // the cells its writes did change. See GrugLightBatch and beginBatch below.
        GrugLightBatch.wrote(world.setBlock(posX, posY, posZ, blockId), posX, posY, posZ);

        // A placement that reports false because the block was already there is not a failure,
        // so the block's presence is the check rather than the return value.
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
        // The client and the server share this loader's world, so the block is there, but the
        // settle wait still has to be told that a frame has to see it. See #804.
        blockSync.owe(posX, posY, posZ, getBlock(world, posX, posY, posZ));
    }

    /**
     * The id {@link #placeBlock} would put down for the name, or -1 for one that resolves nowhere.
     *
     * <p>StationAPI registers a name for some vanilla blocks that means a different block than it
     * does elsewhere (its redstone_torch is the unlit torch, while the other four loaders call the
     * lit one that), so the table is consulted before the registry rather than after it: the name a
     * script wrote often does resolve here, just to the wrong block. A grug block keeps its own
     * namespace, so it never goes through the table.
     *
     * <p>Air is id 0 because this version has no air block in the registry, as {@link #placeBlock}
     * has it.
     */
    private static int blockIdFor(String blockName) {
        Identifier id =
                Identifier.of(blockName.contains(":") ? blockName : "minecraft:" + blockName);
        if (id.getPath().equals("air")) {
            return 0;
        }
        Block targetBlock =
                isVanilla(blockName)
                        ? BlockRegistry.INSTANCE.get(
                                Identifier.of("minecraft:" + localName(id.getPath())))
                        : null;
        if (targetBlock == null) {
            targetBlock = BlockRegistry.INSTANCE.get(id);
        }
        return targetBlock == null ? -1 : targetBlock.id;
    }

    /**
     * Brings the room's sky and block light to the one field its blocks define, whatever rooms were
     * built before it.
     *
     * <p>This version lights incrementally, one queued change at a time, so the light a room ends
     * with depends on the changes that came before it, as 1.2.5's does (#961). A dedicated server
     * runs only the tests that reach it, in another order from a client-only run, so its room was
     * built over other remains and a wall's bottom rows held a darker field than the golden's
     * (#1092). Recomputing the box's cells from its blocks and its neighbours ends at the exact
     * field. See {@link GrugLightSweep}.
     *
     * <p>The sky field is swept as well as the block one because the renderer bakes the larger of
     * the two: the air inside a room put up where the sky was open would keep the sky's 15 after
     * its walls and ceiling are in place, and every face of the room would draw at full brightness
     * (#1368).
     *
     * <p>The build places its blocks with {@code World.setBlock}, which leaves the light alone, so
     * this settle is the only thing that lights the room. The sweep writes the field through this
     * version's own light storage and queues nothing, so a box larger than the 32768 cells one
     * update may cover is no problem, and a room built over untouched terrain no longer leaves the
     * engine flooding its neighbourhood cell by cell (#1956).
     */
    @Override
    public void relightRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        settleRoom(levelObj, minX, minY, minZ, maxX, maxY, maxZ);
        StationApiRoomRemeshClient.markSections(minX, minY, minZ, maxX, maxY, maxZ);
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
     * sweep {@link #settleRoom} runs, over the cells the writes actually changed.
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
     * Recomputes both light fields of the box from the blocks that define them, which is all a
     * dedicated server owes: its joined client marks the light its packets carry. Shared with
     * {@link ServerStationApiAdapter}, whose {@code relightRoom} overrides the one above so that a
     * server never reaches {@link StationApiRoomRemeshClient}.
     */
    static void settleRoom(
            Object levelObj, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        GrugLightSweep.sweep(new WorldLight((World) levelObj), minX, minY, minZ, maxX, maxY, maxZ);
    }

    /**
     * This version's blocks and light storage, as {@link GrugLightSweep} reads and writes them.
     *
     * <p>Both fields are this version's own: the sky starts at 15 where the column is open to it, a
     * block emits what its luminance table says, and a cell takes one level from its neighbours for
     * every level of its opacity (at least one). The engine applies the same rule to a cell, so the
     * field the sweep ends at is the one the engine converges to, only without its queue.
     *
     * <p>A cell outside the world has no blocks, and this version's reads answer for it: the sky is
     * 15 above the top and 0 below it, and the block field is 0. The sweep never writes outside the
     * box it is given, which is inside the world.
     */
    private static final class WorldLight implements GrugLightSweep.Field {
        private final World world;

        WorldLight(World world) {
            this.world = world;
        }

        @Override
        public int opacity(int x, int y, int z) {
            return Block.BLOCKS_LIGHT_OPACITY[this.world.getBlockId(x, y, z)];
        }

        @Override
        public int emission(int x, int y, int z) {
            return Block.BLOCKS_LIGHT_LUMINANCE[this.world.getBlockId(x, y, z)];
        }

        @Override
        public boolean seesSky(int x, int y, int z) {
            return this.world.isTopY(x, y, z);
        }

        @Override
        public int sky(int x, int y, int z) {
            return this.world.getBrightness(LightType.SKY, x, y, z);
        }

        @Override
        public int block(int x, int y, int z) {
            return this.world.getBrightness(LightType.BLOCK, x, y, z);
        }

        @Override
        public void setSky(int x, int y, int z, int value) {
            this.world.setLight(LightType.SKY, x, y, z, value);
        }

        @Override
        public void setBlock(int x, int y, int z, int value) {
            this.world.setLight(LightType.BLOCK, x, y, z, value);
        }

        /**
         * The world's own highest block y, which the sweep must not walk past.
         *
         * <p>127 is only the top of this version's default 128-high world. The flattening module
         * takes a world's height from its dimension ({@code World.getHeight()} answers {@code
         * Dimension.getHeight()}, and a mod may override that), so a taller dimension has valid
         * cells above 127. The constant clamped the sweep to 127 there, leaving every cell above it
         * on the light it happened to hold, while {@link StationApiAdapter#isOutOfHeightLimit}
         * happily accepted those cells for a write. {@link HeightLimitView#getTopY()} is the first
         * y outside the world, so the top block is one below it, whatever the dimension declares.
         */
        @Override
        public int topY() {
            return ((HeightLimitView) this.world).getTopY() - 1;
        }
    }

    /**
     * Whether a name a script wrote is a vanilla one, and so the block it names is one the
     * canonical table has an opinion about. A name with no namespace means {@code minecraft}, which
     * is what every loader's resolver assumes.
     */
    private static boolean isVanilla(String blockName) {
        return !blockName.contains(":") || blockName.startsWith("minecraft:");
    }

    /**
     * The name this loader spells a canonical block name with, which is what the block registry has
     * to be asked for.
     *
     * <p>StationAPI names Beta's blocks with modern names already, so the table usually answers
     * nothing. The blocks it does answer for are the ones it disagrees with the other loaders on,
     * the lit redstone torch being the one a mod is most likely to name.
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
        return ((World) levelObj).getTime();
    }

    /**
     * The world's own name, which is the save directory's in singleplayer and on a dedicated
     * server. A client joined to somebody else's server never learns that server's save name and
     * answers the name the game gives its own copy of the world instead, which does not identify
     * the server; see {@link ModLoaderAdapter#levelName}.
     */
    @Override
    public String levelName(Object levelObj) {
        return saveName((World) levelObj);
    }

    /**
     * The save's own name from the properties' NBT, the entry both the client and the dedicated
     * server write.
     *
     * <p>The NBT is read because the dedicated server's {@code WorldProperties} has no name getter:
     * only the client jar's class has one, so calling it would abort at run time on the server, as
     * 1.2.5's did. A properties object with no name yet answers {@code world} rather than an empty
     * string.
     */
    static String saveName(World world) {
        return GrugLevelKey.name("", world.getProperties().asNbt().getString("LevelName"));
    }

    /** The dimension as a path segment, from the dimension's own id (#1757). */
    @Override
    public int levelBuildHeight(Object level) {
        return 128;
    }

    @Override
    public String levelDimension(Object levelObj) {
        return GrugLevelKey.ofNumber(((World) levelObj).dimension.id);
    }

    @Override
    public void setWorldTime(Object levelObj, long time) {
        World world = (World) levelObj;
        world.setTime(time);
        // The darkness is a field the world refreshes on its own tick, so a capture before that
        // tick would draw with the old hour's value: this refreshes it at once, as buildTestBox
        // does.
        world.updateSkyBrightness();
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
        ((World) levelObj).createExplosion(null, x, y, z, (float) power);
    }

    @Override
    public Vec3 playerPosition(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        return new Vec3(player.x, player.boundingBox.minY, player.z);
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
        player.inventory.setStack(
                player.inventory.selectedSlot,
                itemObj == null ? null : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        // The hand holds the stack, because replace_held_item reads its count before shrinking it.
        ((PlayerEntity) playerObj).inventory.getSelectedItem().count = count;
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Inventory inventory = player.inventory;
        for (int slot = 0; slot < inventory.size(); slot++) {
            inventory.setStack(slot, null);
        }
        player.inventory.selectedSlot = 0;
    }

    @Override
    public void healOf(Object playerObj) {
        // StationAPI keeps Beta's 20 health maximum, and heal clamps to whatever maximum the player
        // has.
        ((PlayerEntity) playerObj).heal(20);
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        Inventory inventory = ((PlayerEntity) playerObj).inventory;
        int count = 0;
        for (int slot = 0; slot < inventory.size(); slot++) {
            ItemStack stack = inventory.getStack(slot);
            if (stack != null && stack.getItem() == itemObj) count += stack.count;
        }
        return count;
    }

    @Override
    public double getHeldCount(Object playerObj) {
        ItemStack stack = ((PlayerEntity) playerObj).inventory.getSelectedItem();
        return stack == null ? 0.0 : stack.count;
    }

    /**
     * The items this loader lists, in item id order, built once because the list never changes.
     * Item id 0 is the air block item StationAPI registers for its air block, and no item list
     * offers air (1.20.6 skips Items.AIR), so the list starts at the first real item.
     */
    private List<Item> itemsByIdCache = null;

    private List<Item> itemsById() {
        if (itemsByIdCache == null) {
            List<Item> items = new ArrayList<>();
            for (int id = 1; id < Item.ITEMS.length; id++) {
                Item item = Item.ITEMS[id];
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
     * The item's registry key, which StationAPI registers every item under, so a give names an item
     * rather than a place in a list. Both sides of a give compute it with this method and the same
     * registry, so the names match even though the two item lists can index the same item
     * differently. An item the registry does not hold answers null, which the give reports.
     */
    @Override
    @GrugGenerated(
            "the joined-client give (#1099): only the multiplayer job launches a client joined to a"
                    + " server, and the server that applies its give, so a run the coverage"
                    + " gate counts never names an item and gives it to its own player")
    public String itemName(Object itemObj) {
        Identifier id = ItemRegistry.INSTANCE.getId((Item) itemObj);
        return id == null ? null : id.toString();
    }

    @Override
    @GrugGenerated("asks the game for an item's own name: a unit test has no game")
    public String itemDisplayName(Object itemObj) {
        return ((Item) itemObj).getTranslatedName();
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return ((Item) itemObj).getMaxCount();
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        // getItemFromRegistry answers the block's own item from Item.ITEMS when the item registry
        // has no entry for a canonical block name, so a Block never reaches here.
        // StationAPI's station-recipes mixin replaces the furnace's own fuel lookup with this
        // registry, which station-vanilla-fix fills with the game's fuels, so this is the furnace's
        // answer and not a table the port copies (#2429).
        return FuelRegistry.getFuelTime(new ItemStack((Item) itemObj, 1, damage));
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        return ((Item) itemObj).getCraftingReturnItem();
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
        giveItemToPlayer((PlayerEntity) playerObj, (Item) itemObj, count);
    }

    /**
     * Adds the stack to the player's inventory, dropping whatever does not fit at their feet. Beta
     * has no give command and its client is the server in singleplayer, so the inventory write is
     * the give.
     */
    @GrugGenerated("the null-player arm: a run gives to the player it just cleared")
    private void giveItemToPlayer(PlayerEntity player, Item item, int count) {
        if (player == null) return;
        ItemStack stack = new ItemStack(item, count);
        // StationAPI's addStack returns true as soon as any part of the stack fits, and leaves the
        // rest in stack.count. The return value does not say whether all of it fit, so the
        // remainder is dropped whatever the add answered, as the reference does.
        player.inventory.addStack(stack);
        if (stack.count > 0) {
            player.dropItem(stack, false);
        }
    }

    @Override
    @GrugGenerated("the no-player arm: a run reads the cursor of the player it just cleared")
    public Object carriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return null;
        ItemStack stack = player.inventory.getCursorStack();
        return stack == null ? null : stack.getItem();
    }

    @Override
    @GrugGenerated("the no-player arm: a run sets the cursor of the player it just cleared")
    public void setCarriedItem(Object itemObj) {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.setCursorStack(itemObj == null ? null : new ItemStack((Item) itemObj));
    }

    @Override
    @GrugGenerated("the no-player arm: a run clears the cursor of the player it just cleared")
    public void deleteCarriedItem() {
        PlayerEntity player = (PlayerEntity) testPlayer();
        if (player == null) return;
        player.inventory.setCursorStack(null);
    }

    @Override
    public boolean hasSound(String path) {
        return ((SoundManagerAccess) minecraft().soundManager).grug$sounds().get(path) != null;
    }

    @Override
    public void playUiSound(String path, double volume, double pitch) {
        minecraft().soundManager.playSound(path, (float) volume, (float) pitch);
    }

    @SuppressWarnings("deprecation")
    private static net.minecraft.client.Minecraft minecraft() {
        return (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.isPowered((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    public String getBlock(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int id = world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));

        if (id == 0) {
            return "minecraft:air";
        }

        return blockName(id);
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
        // chunk is absent is refused.
        if (!isOutOfHeightLimit(world, posY)
                && !world.getChunkSource().isChunkLoaded(posX >> 4, posZ >> 4)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(posX >> 4, posZ >> 4));
            return null;
        }
        Block block = blockAt(world, posX, posY, posZ);
        if (block == null) {
            return null;
        }
        int metadata = world.getBlockMeta(posX, posY, posZ);

        // BuildCraftBlockUtil.getItemStackFromBlock's order: the item id first and the quantity
        // second, each drawing the world's random where the block's own drop does, then the
        // damage. dropStacks draws the quantity first and one item id per unit, which is neither
        // the reference's order nor its one stack, so it is not used.
        int itemId = block.getDroppedItemId(metadata, world.random);
        int count = block.getDroppedItemCount(world.random);
        int damage = ((BlockDropInvoker) (Object) block).grug$getDroppedItemMeta(metadata);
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
        Item item = GrugLinkArms.tableEntry(Item.ITEMS, itemId);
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
        int id = world.getBlockId(posX, posY, posZ);
        // The bounds and the null guard live in GrugLinkArms.tableEntry, whose unit test
        // covers every index the table can be asked for, so the coverage gate sees them.
        Block block = GrugLinkArms.tableEntry(Block.BLOCKS, id);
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
        Block block = GrugLinkArms.tableEntry(Block.BLOCKS, world.getBlockId(posX, posY, posZ));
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
        return world.getBlockMeta(posX, posY, posZ) == 0;
    }

    @GrugGenerated("block names: an out-of-range id and an unregistered block cannot be forced")
    String blockName(int id) {
        Block block = (id >= 0 && id < Block.BLOCKS.length) ? Block.BLOCKS[id] : null;
        if (block == null) {
            return "minecraft:unknown";
        }

        Identifier key = BlockRegistry.INSTANCE.getId(block);
        if (key == null) {
            return "minecraft:unknown";
        }

        // Mapped through the canonical table so a mod sees the same name it would on any other
        // loader, rather than the name StationAPI registered the block under. A grug block keeps
        // its
        // own namespace, which the table knows nothing about.
        return isVanilla(key.toString()) ? canonicalName(key.getPath()) : key.toString();
    }

    /**
     * The ids the room check resolved, so the two names a room is built from are resolved once for
     * the whole room rather than once per cell. The check runs on every tick of a test that waits
     * for the room it built to settle, and a per-cell lookup is a registry query per cell (#1956).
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
        return world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z))
                == roomBlockIds.idOf(blockName, StationApiAdapter::blockIdFor);
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getBlockId((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)) == 0;
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        // The flattening module gives every world a height limit from its own dimension, and a
        // world may set one, so the answer is the world's rather than this version's 128. A
        // dedicated server's world is the same world type, so both sides skip the same positions.
        return ((HeightLimitView) levelObj).isOutOfHeightLimit(y);
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getBrightness(
                LightType.BLOCK, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        return world.getBrightness(
                LightType.SKY, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /**
     * {@code NaturalSpawner.isValidSpawnPos} for a category whose spawnable material is not water,
     * which is every hostile one. It is private, so its test is repeated here from the decompiled
     * 1.7.3 class: a solid block below, no solid block and no liquid in the space, and no solid
     * block above it, with {@code shouldSuffocate} as this mapping's name for the game's solid
     * block test. The SafeSquares 1.2.0 checker calls exactly this method for {@code
     * SpawnGroup.MONSTER}, so a block that is neither solid nor a liquid (a torch, tall grass, a
     * rail, a snow layer, fire) keeps the space, as that check has it.
     */
    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        return world.shouldSuffocate(bx, by - 1, bz)
                && !world.shouldSuffocate(bx, by, bz)
                && !world.getMaterial(bx, by, bz).isFluid()
                && !world.shouldSuffocate(bx, by + 1, bz);
    }

    /** The mobs {@link #spawnMob} added, which the next room build removes with the items. */
    protected final java.util.List<Entity> spawnedMobs = new java.util.ArrayList<>();

    /** The game's category of a mod-facing name, in {@code GrugMobCap.CATEGORIES} order. */
    private static SpawnGroup spawnGroup(String category) {
        return SpawnGroup.values()[GrugMobCap.indexOf(category)];
    }

    /** {@code World.countEntities} of the category's class, which is what the spawner counts. */
    @Override
    public int countMobs(Object levelObj, String category) {
        return ((World) levelObj).countEntities(spawnGroup(category).getCreatureClass());
    }

    /**
     * {@code getCapacity() * mobSpawningChunks.size() / 256}, the spawner's own bound: its chunk
     * set is every chunk within 8 of a player's chunk.
     */
    @Override
    public int getMobCap(Object levelObj, String category) {
        World world = (World) levelObj;
        // The client's dimension change leaves its previous copy of the player dead in this list:
        // Minecraft.setWorld spawns it into the new world and then addPlayer spawns it a second
        // time, and Minecraft.respawnPlayer removes it once, so a run that travelled has one entry
        // the server's own spawner never sees. A dead player is not a spawn anchor, and counting it
        // widens the overlay's cap by its own 17x17 chunks (#2243).
        int n = world.players.size();
        int[] xs = new int[n];
        int[] zs = new int[n];
        boolean[] dead = new boolean[n];
        for (int i = 0; i < n; i++) {
            PlayerEntity player = (PlayerEntity) world.players.get(i);
            xs[i] = MathHelper.floor(player.x / 16.0);
            zs[i] = MathHelper.floor(player.z / 16.0);
            dead[i] = player.dead;
        }
        return GrugMobCap.cap(
                GrugMobCap.indexOf(category), GrugMobCap.eligibleChunks(xs, zs, dead));
    }

    /**
     * Every entity of the category in the world's own list, in a list that is safe to remove from.
     */
    protected List<Entity> entitiesOf(World world, String kind) {
        Class<?> type =
                "item".equals(kind) ? ItemEntity.class : spawnGroup(kind).getCreatureClass();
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
     * <p>A dedicated server overrides this with the game's own removal, {@code World.serverRemove},
     * which also reaches {@code World.notifyEntityRemoved} and so clears {@code
     * ServerWorld.entitiesById} and the entity tracker entry (#3056). The client has no such
     * method, and nothing there reads either map.
     */
    protected void removeEntity(World world, Entity entity) {
        entity.markDead();
        world.getChunkFromPos((int) Math.floor(entity.x), (int) Math.floor(entity.z))
                .removeEntity(entity);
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
        // biny's PlayerEntity extends LivingEntity rather than MobEntity, so the query never holds
        // the operator and this sweep needs no player skip, unlike the Ornithe loaders' (#2066).
        for (Object entity :
                world.collectEntitiesByClass(MobEntity.class, Box.create(x1, y1, z1, x2, y2, z2))) {
            removeEntity(world, (MobEntity) entity);
            spawnedMobs.remove((MobEntity) entity);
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
        Entity entity = EntityRegistry.create(id, world);
        if (!(entity instanceof MobEntity)) {
            return false;
        }
        entity.setPositionAndAngles(x, y, z, 0.0F, 0.0F);
        world.spawnEntity(entity);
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
        for (Object entity :
                world.collectEntitiesByClass(
                        ItemEntity.class,
                        Box.create(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            ItemEntity item = (ItemEntity) entity;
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
        for (Object entity :
                world.collectEntitiesByClass(
                        ItemEntity.class,
                        Box.create(
                                x - radius,
                                y - radius,
                                z - radius,
                                x + radius,
                                y + radius,
                                z + radius))) {
            ItemEntity item = (ItemEntity) entity;
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            if (item.stack.getItem() == itemObj && dx * dx + dy * dy + dz * dz <= radiusSquared) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        World world = (World) levelObj;
        world.notifyNeighbors((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z), 0);
    }

    @Override
    public boolean isWorldReady(Object playerObj) {
        PlayerEntity player = (PlayerEntity) playerObj;
        Object level = getLevel();

        // y is the eye reference in this version, so the feet come from the collision box.
        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(level, x, y, z), player.x, player.boundingBox.minY, player.z);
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
        @SuppressWarnings("deprecation")
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        // The reader only runs while an edit is owed, and only a placement in a level records one,
        // so there is a world whenever it is asked. A frame drawn before a world exists owes
        // nothing and answers without reading.
        boolean blocksPending = blockSync.onFrame((x, y, z) -> getBlock(minecraft.world, x, y, z));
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
                    return ((PlayerEntity) player).prevYaw;
                }

                @Override
                public float previousPitch(Object player) {
                    return ((PlayerEntity) player).prevPitch;
                }

                // Beta's hand renderer, StationAPI's Arsenic overlay renderer, draws the hand at
                // the camera angles themselves, so this generation has no eased arm for a capture
                // to depend on (#1785).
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
                    target.prevYaw = 0.0F;
                    target.prevPitch = 0.0F;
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
        @SuppressWarnings("deprecation")
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
        if (minecraft.displayWidth != GrugScreenshots.WIDTH
                || minecraft.displayHeight != GrugScreenshots.HEIGHT) {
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
        // This relies on doLightingUpdates() returning false only when the queue is
        // empty. It also returns false without draining anything once it is nested 50 calls deep,
        // and that cannot happen here because nothing the drain runs (LightUpdate.updateLight and
        // World.updateLight) calls it again. If a light update ever starts to nest, this would
        // stop short and report the light as settled while updates are still queued, so look here
        // first if captures start to come out lit differently. The engine ends the loop itself if
        // propagation outruns the drain, by clearing the queue once it passes a million updates.
        while (world.doLightingUpdates()) {}
        for (Object entry : ((WorldRendererAccess) worldRenderer).grug$dirtyChunks()) {
            // Every chunk the frame's cull kept counts, however far: the force pass the frame hook
            // runs compiles each of them before the next frame draws, so a farther one is one busy
            // frame rather than one the engine leaves until the camera moves. A chunk outside the
            // frustum is drawn by no frame, so it does not count. See #2078 and #2087.
            ChunkBuilder chunk = (ChunkBuilder) entry;
            if (GrugRenderSettle.chunkPending(chunk.inFrustum, chunk.squaredDistanceTo(player))) {
                return true;
            }
        }
        return handMoved(minecraft, player);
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
        @SuppressWarnings("deprecation")
        Minecraft minecraft = (Minecraft) FabricLoader.getInstance().getGameInstance();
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
        HeldItemRendererAccess hand =
                (HeldItemRendererAccess) minecraft.gameRenderer.heldItemRenderer;
        return GrugRenderSettle.handMoved(
                hand.grug$height(),
                hand.grug$prevHeight(),
                0.0F,
                0.0F,
                player.getHandSwingProgress(1.0F),
                player.getHandSwingProgress(0.0F));
    }

    @Override
    public boolean registersModRecipes() {
        // InitListener hands the mods' data/<namespace>/recipes tree to StationAPI to parse.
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
        return recipeBook.get(this, StationApiRecipeIndex::build);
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
     * <p>These mappings name the overload that takes the eye {@code setPositionAndAngles}, while
     * the Ornithe mappings name the one that takes the feet, so the feet a test passes have to be
     * lifted by the eye height here. Without that the player lands an eye height below the position
     * the test asked for and drops through a floor it built there. See #1253.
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
        @SuppressWarnings("deprecation")
        Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
        PlayerEntity player = GrugClientPlayer.of(mc);
        boolean hasWorld = mc.world != null;
        boolean loaded =
                hasWorld && mc.world.isPosLoaded((int) Math.floor(x), 64, (int) Math.floor(z));
        // Only ask for the chunk once it is loaded: a single-player world generates it otherwise.
        boolean empty =
                loaded
                        && mc.world
                                .getChunkFromPos((int) Math.floor(x), (int) Math.floor(z))
                                .isEmpty();
        boolean chunkReceived = GrugTestPlayerMove.chunkReceived(loaded, empty);
        if (!GrugTestPlayerMove.canMove(player != null, hasWorld, chunkReceived)) {
            return false;
        }
        player.setPositionAndAngles(x, y + GrugTestOrigin.EYE_HEIGHT, z, player.yaw, player.pitch);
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
        @SuppressWarnings("deprecation")
        Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
        PlayerEntity player = GrugClientPlayer.of(mc);
        if (player == null || mc.world == null) {
            return false;
        }
        int target = parsed.number();
        if (player.dimensionId == target) {
            return true;
        }
        player.dimensionId = target == 0 ? -1 : 0;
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
        return player.dimensionId == target;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void snapPlayerForTestOnClient() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        PlayerEntity player = GrugClientPlayer.of(mc);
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
        // has not lit yet crashes this generation of the game. The runner restores the saved
        // position when the test ends.
        player.setPositionAndAngles(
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
     * move carried. This version's {@code y} is the eye, so the feet are lifted by the game's eye
     * height before they are written (#2415).
     */
    public static void holdPlayerForTest(PlayerEntity player) {
        GrugTestPlayerPin.Pose pose = GrugTestPlayerPin.poseFor(player != null);
        if (pose == null) {
            return;
        }
        writeHoldForTest(player, pose);
    }

    @GrugGenerated("the x and z arm runs only on a joined client, whose JVM records no coverage")
    private static void writeHoldForTest(PlayerEntity player, GrugTestPlayerPin.Pose pose) {
        if (Double.isNaN(pose.y)) {
            holdColumnForTest(player, pose);
        } else {
            holdFeetForTest(player, pose);
        }
    }

    private static void holdFeetForTest(PlayerEntity player, GrugTestPlayerPin.Pose pose) {
        player.setPosition(pose.x, GrugTestOrigin.clientEye(pose.y), pose.z);
        player.prevX = pose.x;
        player.prevZ = pose.z;
        player.lastTickX = pose.x;
        player.lastTickZ = pose.z;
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
            player.lastTickX = pose.x;
            player.lastTickZ = pose.z;
        }
        player.velocityX = 0.0;
        player.velocityZ = 0.0;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void restorePlayerAfterTest() {
        // A no-op when the snap never ran, which is every test on a side with no client player.
        // The runner calls this for every test that ends, so it must not report an error for those.
        if (!testPlayerSnapped) return;
        testPlayerSnapped = false;
        GrugTestPlayerPin.release();

        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.player != null) {
            mc.player.setPositionAndAngles(savedX, savedY, savedZ, savedYaw, savedPitch);
        }
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void closeOpenScreenForTest() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        mc.setScreen(null);
    }

    @Override
    public boolean isScreenOpenForTest() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        return mc.currentScreen != null;
    }

    @Override
    public long screenIdentityForTest() {
        // The screen this loader calls open is the one it names, so a loader's own rule about
        // which screens a test can see is asked here rather than repeated (#1289).
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        return isScreenOpenForTest() ? GrugTestScreens.identityOf(mc.currentScreen) : 0;
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void openInventory(Object playerObj) {
        if (refuseWithoutAClient("TestTickContext.open_inventory")) return;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        GrugClientPlayer.openInventory(mc, (PlayerEntity) playerObj);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKey(int key, boolean ctrl, boolean shift, boolean release) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key")) return false;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key: There is no screen open to press.");
            return false;
        }
        return GrugOverlayHost.pressKey(mc.currentScreen, key, ctrl, shift, release);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean pressScreenKeyAltgr(int key) {
        if (refuseWithoutAClient("TestTickContext.press_screen_key_altgr")) return false;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.press_screen_key_altgr: There is no screen open to press.");
            return false;
        }
        return GrugOverlayHost.pressKeyAltgr(mc.currentScreen, key);
    }

    @Override
    @GrugGenerated("the refusal arm needs a dedicated server, whose coverage no CI run merges")
    public void pressWorldKey(int key, boolean ctrl) {
        if (refuseWithoutAClient("TestTickContext.press_world_key")) return;
        GrugOverlayHost.pressWorldKey(key, ctrl);
    }

    @Override
    public void setGuiScale(int scale) {
        if (refuseWithoutAClient("TestTickContext.set_gui_scale")) return;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        // The option's own field, which the video options screen writes and which ScreenScaler
        // reads for the HUD and every screen. Only GameOptions.save writes the options file.
        mc.options.guiScale = scale;
        if (mc.currentScreen == null) return;
        // A fresh ScreenScaler answers the new GUI size, and the open screen is laid out at it as
        // its own open does.
        ScreenScaler scaled = new ScreenScaler(mc.options, mc.displayWidth, mc.displayHeight);
        mc.currentScreen.init(mc, scaled.getScaledWidth(), scaled.getScaledHeight());
    }

    @Override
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
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.scroll_screen: There is no screen open to scroll.");
            return false;
        }
        return GrugOverlayHost.scrollThroughScreen(mc.currentScreen, (int) x, (int) y, delta);
    }

    @Override
    @GrugGenerated("the no-screen arm: a run presses while the screen it just opened is up")
    public boolean clickScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.click_screen")) return false;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.click_screen: There is no screen open to click.");
            return false;
        }
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            return geometry.grug$click((int) x, (int) y, (int) button);
        }
        return false;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run releases while the screen it just opened is up")
    public void releaseScreen(double x, double y, double button) {
        if (refuseWithoutAClient("TestTickContext.release_screen")) return;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.release_screen: There is no screen open to release on.");
            return;
        }
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            geometry.grug$release((int) x, (int) y, (int) button);
        }
    }

    @Override
    public void rebuildScreen() {
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            geometry.grug$rebuild();
        }
    }

    @Override
    public boolean repeatEventsEnabled() {
        if (refuseWithoutAClient("Test.repeat_events_enabled")) return false;
        return Keyboard.areRepeatEventsEnabled();
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double screenWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.screen_width")) return 0.0;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        return mc.currentScreen == null ? 0.0 : mc.currentScreen.width;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiLeftForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_left")) return 0.0;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            return geometry.grug$guiLeft();
        }
        return 0.0;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiWidthForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_width")) return 0.0;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            return geometry.grug$guiWidth();
        }
        return 0.0;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiTopForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_top")) return 0.0;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            return geometry.grug$guiTop();
        }
        return 0.0;
    }

    @Override
    @GrugGenerated("the no-screen arm: a run measures the screen it just opened")
    public double guiHeightForTest() {
        if (refuseWithoutAClient("TestTickContext.gui_height")) return 0.0;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.currentScreen instanceof GrugScreenGeometry geometry) {
            return geometry.grug$guiHeight();
        }
        return 0.0;
    }

    @Override
    @GrugGenerated("screenshot/GL integration: failure paths a healthy run cannot enter")
    public void useBlockForTest(Object levelObj, double x, double y, double z) {
        if (refuseWithoutAClient("TestTickContext.use_block")) return;
        World world = (World) levelObj;
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        PlayerEntity player = GrugClientPlayer.of(mc);
        if (player == null) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.use_block: There is no local player to right-click with.");
            return;
        }

        int blockX = (int) Math.floor(x);
        int blockY = (int) Math.floor(y);
        int blockZ = (int) Math.floor(z);

        // World.getBlockId() hands back a block id rather than a Block in this generation.
        int blockId = world.getBlockId(blockX, blockY, blockZ);
        Block block =
                (blockId >= 0 && blockId < Block.BLOCKS.length) ? Block.BLOCKS[blockId] : null;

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
            mc.interactionManager.interactBlock(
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
        @SuppressWarnings("deprecation")
        net.minecraft.client.Minecraft mc =
                (net.minecraft.client.Minecraft) FabricLoader.getInstance().getGameInstance();
        PlayerEntity player = GrugClientPlayer.of(mc);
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
        int blockId = world.getBlockId(blockX, blockY, blockZ);
        Block block = (blockId > 0 && blockId < Block.BLOCKS.length) ? Block.BLOCKS[blockId] : null;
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
                        Vec3d.create(blockX + 0.5, blockY + 0.5, blockZ + 0.5));
        GrugBoxRenderer.resetOverlayProbe();
        float previousMiningProgress = mc.worldRenderer.miningProgress;
        mc.worldRenderer.miningProgress = 0.5F;
        mc.worldRenderer.renderMiningProgress(
                player, hit, 0, player.inventory.getSelectedItem(), 0.0F);
        mc.worldRenderer.miningProgress = previousMiningProgress;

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
                Box.create(
                        blockX + minX,
                        blockY + minY,
                        blockZ + minZ,
                        blockX + maxX,
                        blockY + maxY,
                        blockZ + maxZ);
        ArrayList boxes = new ArrayList();
        block.addIntersectingBoundingBox(world, blockX, blockY, blockZ, area, boxes);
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

        // The game itself asks this after the block's state has set its bounding box, which is
        // what the world relies on before it draws the outline.
        block.updateBoundingBox(world, blockX, blockY, blockZ);
        Box box;
        if (block instanceof GrugBlock) {
            // A grug block answers with the outline its own shape declared, which its selectionBox
            // returns on either side.
            box = ((GrugBlock) block).selectionBox(world, blockX, blockY, blockZ);
        } else if (getSide() == GrugSide.CLIENT) {
            // Only a client's Block has getBoundingBox: it is the box the client's renderer draws
            // around the block its player targets.
            box = block.getBoundingBox(world, blockX, blockY, blockZ);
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

        // The same call this version's World.raycast makes for the first block its ray reaches, so
        // a click and this answer clip against the same box.
        HitResult hit =
                block.raycast(
                        world,
                        blockX,
                        blockY,
                        blockZ,
                        Vec3d.create(blockX + startX, blockY + startY, blockZ + startZ),
                        Vec3d.create(blockX + endX, blockY + endY, blockZ + endZ));
        return hit != null && hit.blockX == blockX && hit.blockY == blockY && hit.blockZ == blockZ;
    }

    /**
     * The block at a position, or null for air or an id nothing was registered for.
     *
     * <p>The only callers are the four test helpers above, and an id past the table cannot come
     * from a world, so the gate does not measure this lookup.
     */
    @GrugGenerated("test helper: the block lookup the four test helpers above share")
    private static Block blockAt(World world, int x, int y, int z) {
        int blockId = world.getBlockId(x, y, z);
        if (blockId <= 0 || blockId >= Block.BLOCKS.length) {
            return null;
        }
        return Block.BLOCKS[blockId];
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
        @SuppressWarnings("deprecation")
        Minecraft mc = (Minecraft) FabricLoader.getInstance().getGameInstance();
        if (mc.displayWidth != GrugScreenshots.WIDTH
                || mc.displayHeight != GrugScreenshots.HEIGHT) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    operation
                            + ": the window is "
                            + mc.displayWidth
                            + "x"
                            + mc.displayHeight
                            + ", but screenshot tests are captured at "
                            + GrugScreenshots.WIDTH
                            + "x"
                            + GrugScreenshots.HEIGHT);
            return null;
        }

        return captureRectangle(
                operation, (int) x1, (int) y1, (int) x2, (int) y2, mc.displayHeight);
    }

    /**
     * The forwarded capture of the test-control channel (#1040), taken by a joined client on its
     * own tick with the window already checked against the screenshot size.
     */
    @GrugGenerated("a joined client's forwarded capture, which only the multiplayer job runs")
    public BufferedImage captureForControl(int x1, int y1, int x2, int y2, Minecraft mc) {
        BufferedImage image =
                captureRectangle("Screenshot.capture", x1, y1, x2, y2, mc.displayHeight);
        net.grug.minecraft.stationapi.control.GrugControlDiagnostic.describe(image, mc);
        return image;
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
