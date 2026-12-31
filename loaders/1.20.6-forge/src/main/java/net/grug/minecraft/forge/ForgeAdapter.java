package net.grug.minecraft.forge;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;

import net.grug.minecraft.core.GrugBlockRegion;
import net.grug.minecraft.core.GrugBlockSync;
import net.grug.minecraft.core.GrugClientLight;
import net.grug.minecraft.core.GrugEntityAccess;
import net.grug.minecraft.core.GrugGiveCalls;
import net.grug.minecraft.core.GrugItemList;
import net.grug.minecraft.core.GrugItemSearch;
import net.grug.minecraft.core.GrugLightSync;
import net.grug.minecraft.core.GrugLinkArms;
import net.grug.minecraft.core.GrugOperatorStatus;
import net.grug.minecraft.core.GrugRecipeBook;
import net.grug.minecraft.core.GrugRecipeBookAdapter;
import net.grug.minecraft.core.GrugRecipeBookCache;
import net.grug.minecraft.core.GrugRecipeTransfer;
import net.grug.minecraft.core.GrugRenderSettle;
import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.core.GrugSettleReport;
import net.grug.minecraft.core.GrugStacks;
import net.grug.minecraft.core.GrugTestBox;
import net.grug.minecraft.core.GrugTestRunner;
import net.grug.minecraft.core.GrugTickLockstep;
import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.core.GrugWorldReady;
import net.grug.minecraft.core.GrugWorldRevision;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge.block.GrugBlock;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge.gui.GrugMenu;
import net.grug.minecraft.forge.mixin.LayerLightSectionStorageAccessor;
import net.grug.minecraft.forge.mixin.LightEngineStorageAccessor;
import net.grug.minecraft.grug.BlockDrop;
import net.grug.minecraft.grug.BlockPos;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockEntityNbt;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugInsertSlots;
import net.grug.minecraft.grug.GrugLevelKey;
import net.grug.minecraft.grug.GrugLiquids;
import net.grug.minecraft.grug.GrugMobCap;
import net.grug.minecraft.grug.GrugSlotAccess;
import net.grug.minecraft.grug.Vec3;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LayerLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.forgespi.language.IModInfo;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

import org.slf4j.Logger;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public abstract class ForgeAdapter extends GrugRecipeBookAdapter implements ModLoaderAdapter {
    /**
     * This loader's directory under {@code loaders/}, which names the screenshot references it
     * produces.
     */
    private static final String LOADER_NAME = "1.20.6-forge";

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * The adapter for whichever process this is, called from {@code GrugModLoader}, which runs on
     * both sides: Forge loads a {@code @Mod} class on whichever side the game started as, and
     * grug's {@code [[mods]]} block in {@code mods.toml} has no {@code side} key at all. The two
     * {@code side = "BOTH"} lines in that file are on the dependency blocks, which say how those
     * two dependencies resolve, not how grug loads.
     */
    @GrugGenerated(
            "the choice is which process the game is, which a client run only ever picks one of")
    public static ModLoaderAdapter forCurrentEnvironment() {
        // Two returns and not a conditional expression: the verifier merges a conditional's two
        // types into their common superclass, which loads both classes, and the dedicated server
        // must never load the client one (#1314).
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            return new ServerForgeAdapter();
        }
        return new ClientForgeAdapter();
    }

    /**
     * Whether the client holds the chunk at these block coordinates. A dedicated server has no
     * client, so only {@code ClientForgeAdapter} reads the game's client classes to answer it.
     */
    protected abstract boolean clientHasChunk(int x, int z);

    /**
     * The client's own copy of the world. A dedicated server never asks, because it forwards the
     * read to the joined client, so only {@code ClientForgeAdapter} reads the game's client
     * classes.
     */
    @Override
    public boolean appliesBlockDeclaration(String method) {
        return method.equals("BlockInitContext.set_harvest_tool")
                || method.equals("BlockInitContext.set_face_metadata");
    }

    @Override
    public abstract Object clientLevel();

    @Override
    public File getGameDirectory() {
        return FMLPaths.GAMEDIR.get().toFile();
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
    @GrugGenerated("client GUI glue: the menu and screen are excluded render glue")
    public void openGui(Object playerObj, Object blockEntityObj, Object guiBuilderObj) {
        if (playerObj instanceof ServerPlayer serverPlayer) {
            if (blockEntityObj instanceof BlockEntity be) {
                GrugGuiBuilder builder = (GrugGuiBuilder) guiBuilderObj;

                serverPlayer.openMenu(
                        new SimpleMenuProvider(
                                (windowId, inv, player) ->
                                        new GrugMenu(
                                                GrugModLoader.GRUG_MENU.get(),
                                                windowId,
                                                inv,
                                                (Container) be,
                                                builder,
                                                player.level(),
                                                be.getBlockPos()),
                                Component.literal("Grug GUI")),
                        buf -> GrugMenu.writeMenuData(buf, be.getBlockPos(), builder));
                // A number saved while nothing drew and no screen was open was never sent, so the
                // data goes out with the menu rather than a frame later (#3133).
                GrugSavedDataSync.opened(be);
            }
        }
    }

    @Override
    public void logInfo(String message) {
        LOGGER.info(message);
    }

    @Override
    public void logError(String message) {
        // A contained mod err, and the sandbox's own report of it: the JNI layer clears whatever a
        // script threw and the script carries on, so this is where a failed script call surfaces.
        LOGGER.error(message);
    }

    @Override
    public void setEntityDeltaMovement(Object entityObj, double dx, double dy, double dz) {
        ((Entity) entityObj).setDeltaMovement(dx, dy, dz);
    }

    @Override
    public Vec3 getEntityDeltaMovement(Object entityObj) {
        net.minecraft.world.phys.Vec3 movement = ((Entity) entityObj).getDeltaMovement();
        return new Vec3(movement.x, movement.y, movement.z);
    }

    @Override
    public Vec3 getEntityPosition(Object entityObj) {
        Entity entity = (Entity) entityObj;
        return new Vec3(entity.getX(), entity.getY(), entity.getZ());
    }

    @Override
    public void spawnEntity(Object levelObj, Object entityObj) {
        ((Level) levelObj).addFreshEntity((Entity) entityObj);
    }

    @Override
    public void consumeCraftingIngredients(Object blockEntityObj, double startSlot) {
        Container inv = (Container) blockEntityObj;
        for (int i = 0; i < 9; i++) {
            int slot = (int) startSlot + i;
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) {
                // Read the item first: a stack emptied by removeItem reads as air.
                Item item = stack.getItem();
                inv.removeItem(slot, 1);
                applyCraftingRemaining((BlockEntity) blockEntityObj, inv, slot, item);
            }
        }
    }

    /** The container takes the emptied slot, or drops on the block when ingredients remain. */
    private static void applyCraftingRemaining(BlockEntity be, Container inv, int slot, Item item) {
        if (!item.hasCraftingRemainingItem()) return;
        ItemStack back = new ItemStack(item.getCraftingRemainingItem());
        if (inv.getItem(slot).isEmpty()) {
            inv.setItem(slot, back);
        } else {
            net.minecraft.core.BlockPos pos = be.getBlockPos();
            be.getLevel()
                    .addFreshEntity(
                            new ItemEntity(
                                    be.getLevel(),
                                    pos.getX() + 0.5,
                                    pos.getY() + 1,
                                    pos.getZ() + 0.5,
                                    back));
        }
    }

    @Override
    public double countItemInInventory(Object blockEntityObj, Object itemObj, double damage) {
        Container inv = (Container) blockEntityObj;
        Item item = (Item) itemObj;
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            // 1.20.6 has removed traditional damage values for components, but assuming
            // direct comparison here.
            if (!stack.isEmpty() && stack.is(item) && stack.getDamageValue() == (int) damage) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public void dropInventory(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        BlockEntity be =
                world.getBlockEntity(
                        new net.minecraft.core.BlockPos(
                                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
        Container inv = (Container) be;
        Containers.dropContents(world, be.getBlockPos(), inv);
        inv.clearContent();
    }

    @Override
    public double extractItemFromInventory(
            Object blockEntityObj, Object itemObj, double damage, double amount) {
        Container inv = (Container) blockEntityObj;
        Item item = (Item) itemObj;
        int remainingToExtract = (int) amount;
        for (int i = 0; i < inv.getContainerSize() && remainingToExtract > 0; i++) {
            if (!GrugSlotAccess.isExtractable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(item) && stack.getDamageValue() == (int) damage) {
                int extractFromSlot = Math.min(stack.getCount(), remainingToExtract);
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
        if (!(blockEntityObj instanceof Container)) {
            return 0;
        }
        Container inv = (Container) blockEntityObj;
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxSize = new ItemStack(item).getMaxStackSize();
        int remaining = (int) amount;

        // The reference tests ISidedInventory before it reads the size, and its 1.2.5 runtime has a
        // sided furnace and brewing stand. Following this version's WorldlyContainer instead would
        // put an item into the furnace's fuel slot from a horizontal side and its result slot from
        // below, and offer the brewing stand's fifth fuel slot, none of which the reference does,
        // so the two vanilla tiles take the reference's mapping and every other inventory its size
        // arms. GrugInsertSlots names the rule.
        GrugInsertSlots offered;
        if (blockEntityObj instanceof FurnaceBlockEntity) {
            offered = GrugInsertSlots.forTile(GrugInsertSlots.VanillaTile.FURNACE, (int) fromSide);
        } else if (blockEntityObj instanceof BrewingStandBlockEntity) {
            offered =
                    GrugInsertSlots.forTile(
                            GrugInsertSlots.VanillaTile.BREWING_STAND, (int) fromSide);
        } else {
            offered = GrugInsertSlots.forSide(inv.getContainerSize(), (int) fromSide);
        }

        // Top up existing stacks first, then use empty slots, like a player's inventory fills. A
        // block entity that declares a rule only has its insertable slots filled, which for an
        // inventory declaring none is all of them. With insert false the count that would fit is
        // answered and nothing is changed, which is how a caller asks whether the inventory has
        // room.
        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(item) && stack.getDamageValue() == meta) {
                int room = maxSize - stack.getCount();
                if (room > 0) {
                    int add = Math.min(room, remaining);
                    if (insert) {
                        stack.grow(add);
                    }
                    remaining -= add;
                }
            }
        }

        for (int i = offered.first(); i < offered.first() + offered.count() && remaining > 0; i++) {
            if (!GrugSlotAccess.isInsertable(blockEntityObj, i)) continue;
            if (inv.getItem(i).isEmpty()) {
                int add = Math.min(maxSize, remaining);
                if (insert) {
                    ItemStack stack = new ItemStack(item, add);
                    stack.setDamageValue(meta);
                    inv.setItem(i, stack);
                }
                remaining -= add;
            }
        }

        return amount - remaining;
    }

    @Override
    public double takeItemFromSlot(Object blockEntityObj, double slot, double amount) {
        Container inv = (Container) blockEntityObj;
        ItemStack removed = inv.removeItem((int) slot, (int) amount);
        return !removed.isEmpty() ? removed.getCount() : 0;
    }

    private final GrugStacks stacks = new ForgeStacks(this);

    private final GrugWorldAccess worldAccess = new ForgeWorldAccess(this);

    private final GrugEntityAccess entityAccess = new ForgeEntityAccess(this);

    @Override
    public GrugEntityAccess entityAccess() {
        return entityAccess;
    }

    /** Closes a player's screen, which each side does through its own player class. */
    protected abstract void closeScreenOf(Object player);

    @Override
    public GrugStacks stacks() {
        return stacks;
    }

    @Override
    public GrugWorldAccess worldAccess() {
        return worldAccess;
    }

    /** The block BlockEntity.swap_in_block names, or null for a name nothing answers. */
    Block swapBlock(String name) {
        ResourceLocation id = new ResourceLocation(name.contains(":") ? name : "minecraft:" + name);
        return id.getPath().equals("air") ? Blocks.AIR : resolveBlock(id);
    }

    /** Owes the joined clients a change this server made to a block. */
    void oweBlock(Level level, net.minecraft.core.BlockPos pos) {
        if (clientHasChunk(pos.getX(), pos.getZ())) {
            BLOCK_SYNC.owe(pos.getX(), pos.getY(), pos.getZ(), blockNameAt(level, pos));
        }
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
        return ((ItemStack) stackObj).getDamageValue();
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
        Container inv = (Container) blockEntityObj;
        Item item = (Item) itemObj;
        int meta = (int) damage;
        int maxSize = new ItemStack(item).getMaxStackSize();
        ItemStack stack = inv.getItem((int) slot);
        int room;
        if (stack.isEmpty()) {
            room = maxSize;
        } else if (stack.is(item) && stack.getDamageValue() == meta) {
            room = maxSize - stack.getCount();
        } else {
            room = 0;
        }
        int add = Math.min(Math.max(room, 0), (int) amount);
        if (commit && add > 0) {
            if (stack.isEmpty()) {
                ItemStack created = new ItemStack(item, add);
                created.setDamageValue(meta);
                inv.setItem((int) slot, created);
            } else {
                stack.grow(add);
            }
        }
        return add;
    }

    @Override
    public double takeCraftingResult(Object blockEntityObj, double amount) {
        if (blockEntityObj instanceof GrugBlockEntity gbe) {
            ItemStack removed = gbe.takeResultStack((int) amount);
            if (!removed.isEmpty()) {
                gbe.notifyOutputTaken(removed.getCount());
                return removed.getCount();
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
        return ((Level) levelObj)
                .getBlockEntity(
                        new net.minecraft.core.BlockPos(
                                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
    }

    /**
     * Whether this client's own chunk map holds a block entity at the position (#2107). The map is
     * read directly because {@code Level.getBlockEntity} calls the chunk's lazy lookup, which makes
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
        Level level = (Level) levelObj;
        int posX = (int) Math.floor(x);
        int posY = (int) Math.floor(y);
        int posZ = (int) Math.floor(z);
        net.minecraft.world.level.chunk.ChunkAccess chunk =
                level.getChunkSource().getChunk(posX >> 4, posZ >> 4, ChunkStatus.FULL, false);
        if (!(chunk instanceof LevelChunk levelChunk)) {
            return false;
        }
        return levelChunk
                .getBlockEntities()
                .containsKey(new net.minecraft.core.BlockPos(posX, posY, posZ));
    }

    @Override
    public Object getBlockEntityLevel(Object blockEntityObj) {
        return ((BlockEntity) blockEntityObj).getLevel();
    }

    /**
     * The running server's world when there is one, and the client's own copy otherwise.
     *
     * <p>In singleplayer the two are not the same object: the client holds a {@code ClientLevel}
     * that mirrors the {@code ServerLevel}, and a block placed through the client is placed in the
     * mirror. A fixture has to go into the world that owns it, so the server's answer wins and the
     * client's is only there for a client connected to somebody else, where there is no local
     * server at all.
     */
    @GrugGenerated(
            "singleplayer versus a connected client: which world owns the block is loader plumbing")
    @Override
    public Object getLevel() {
        if (ServerLifecycleHooks.getCurrentServer() != null) {
            return ServerLifecycleHooks.getCurrentServer().overworld();
        }
        return clientLevel();
    }

    /**
     * Waits until the joined client holds the destination's blocks at the player's column and
     * answers settled, then answers whether it arrived.
     *
     * <p>The ask carries the three blocks of the player's column through the same checksum a
     * client-only settle uses ({@link GrugBlockRegion}): a client still in the level it left
     * answers a different one there, and an unreceived chunk answers absent. The chunks are sent
     * after the respawn on the same connection, so a checksum that matches proves the client
     * applied the destination's chunk to the destination's level. A server with no starter has no
     * client to wait for. The deadline ends the wait, and the test then fails with the reason
     * rather than skipping the arm as a host that cannot travel.
     *
     * <p>The chunks sent are not only the player's own: the next test's room, and the light around
     * it, reaches into the neighbouring ones, and a chunk the game still has queued for this
     * connection is not one it sends that room's changes to. See {@link #sendRoomChunks}.
     *
     * <p>{@code resendTeleport} is the restore after a travel. It waits on the same region, and
     * sends the position once more after that settle: the client lost its copy of the level with
     * the respawn and can already have fallen through it by the time the chunk arrives, so the
     * position has to follow the ground. It cannot also require the camera as the travel's original
     * wait did: this wait runs on the server thread with its tick held, so the client's player is
     * never ticked and can fall through the level it lost, and its camera and the server's player
     * then never agree. The region's settle answer is what proves the client holds this level
     * (#2302).
     *
     * <p>{@code caller} names the call the wait belongs to, so a timeout says which one did not
     * arrive.
     *
     * <p>Both travels use it, the dedicated adapter's and the singleplayer client's own, because
     * the client of a singleplayer run loses its copy of the level at a respawn exactly as a joined
     * one does, and its next room build's changes are dropped the same way when the game still has
     * the chunk queued (#2302).
     */
    @GrugGenerated(
            "the timeout arm: a healthy client holds the destination's blocks within a few frames")
    static boolean awaitClientDestination(
            ServerPlayer player, ServerLevel destination, boolean resendTeleport, String caller) {
        if (!GrugControlForge.server().hasStarter()) {
            return true;
        }
        int x = (int) Math.floor(player.getX());
        int z = (int) Math.floor(player.getZ());
        int feet = (int) Math.floor(player.getY());
        // The game's own chunk send runs between ticks, which this wait holds, so the
        // destination's chunks are loaded and sent here, after the respawn the travel already
        // sent: the connection keeps that order, so the client applies them to the level it has
        // just switched to (#2302, the rule #2242 added to b1.7.3-ornithe). They have to be there
        // for the ask's checksum: a server without them would read every position as air and agree
        // with a client in a level that is mostly air too.
        sendRoomChunks(player, destination);
        GrugBlockRegion region = new GrugBlockRegion();
        region.note(x, feet - 1, z);
        region.note(x, feet, z);
        region.note(x, feet + 1, z);
        String ask =
                region.ask(
                        (bx, by, bz) ->
                                Block.getId(
                                        destination.getBlockState(
                                                new net.minecraft.core.BlockPos(bx, by, bz))),
                        (cx, cz) -> destination.hasChunk(cx, cz));
        long deadline = System.nanoTime() + DESTINATION_TIMEOUT_NANOS;
        // One fresh revision is enough: the chunk went out before it, so an answer settled at this
        // revision has the client's own copy of the destination's chunk (#2302).
        GrugWorldRevision.bump();
        while (System.nanoTime() < deadline) {
            Boolean settled = askSettled(ask, caller);
            if (settled == null) {
                // The refusal is reported and the client is not answering, so another ask would
                // only spend a second timeout on it.
                return false;
            }
            if (!settled) {
                continue;
            }
            if (resendTeleport) {
                // The ground is there now, so put the client back on it. The next room build's
                // packets ride the same connection after this one (#2242).
                player.connection.teleport(
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        player.getYRot(),
                        player.getXRot());
            }
            return true;
        }
        Grug.hostFunctionErrorHappened(
                Grug.statePtr,
                caller
                        + ": the joined client did not reach the position the server holds within"
                        + " 20 seconds");
        return false;
    }

    /**
     * Sends the joined client every chunk the next test's room can reach, and takes each one out of
     * the connection's pending-chunk set first.
     *
     * <p>A respawn for a dimension change replaces the client's copy of its level, and the game
     * queues the whole new view again. That queue is per connection rather than per level, and the
     * send that drains it runs between ticks, which a travel's wait holds: so a chunk of the view
     * can still be waiting there when the wait's ask is answered, and the game reads a chunk with
     * an entry as one the client does not hold while it broadcasts a change. The next room's build
     * changes blocks and light in every chunk it reaches, and a chunk the game does not consider
     * held has those changes dropped instead of queued, so nothing sends them afterwards (#2302).
     * The send here is the client's copy of the destination's chunks, and the removal is what lets
     * the build's own changes through.
     *
     * <p>The view is moved to the player first, because the game's tick would do that for the
     * position the restore put them in and the tick is held here (#2242). The chunks are the ones
     * within {@link #ROOM_REACH_CHUNKS} of the player's own, which is what a room of the widest
     * radius the host builds covers, and the run gives the client a render distance of two chunks
     * so that it holds them.
     */
    static void sendRoomChunks(ServerPlayer player, ServerLevel destination) {
        destination.getChunkSource().move(player);
        ChunkPos centre = player.chunkPosition();
        for (int dx = -ROOM_REACH_CHUNKS; dx <= ROOM_REACH_CHUNKS; dx++) {
            for (int dz = -ROOM_REACH_CHUNKS; dz <= ROOM_REACH_CHUNKS; dz++) {
                ChunkPos pos = new ChunkPos(centre.x + dx, centre.z + dz);
                // A chunk with an entry is one the game has not sent to this level, so the removal
                // sends no forget packet for it and the send below is its only copy.
                if (player.connection.chunkSender.isPending(pos.toLong())) {
                    player.connection.chunkSender.dropChunk(player, pos);
                }
                LevelChunk chunk = destination.getChunk(pos.x, pos.z);
                player.connection.send(
                        new ClientboundLevelChunkWithLightPacket(
                                chunk, destination.getLightEngine(), null, null));
            }
        }
    }

    /**
     * Asks the joined client whether it holds {@code ask} at the settle generation the wait has
     * open, and answers its answer, or null when the client refused the ask, whose refusal is
     * reported.
     */
    static Boolean askSettled(String ask, String caller) {
        return GrugLinkArms.callOrReport(
                () -> GrugControlForge.server().worldSettled(ask),
                caller + ": ",
                (Boolean) null,
                ForgeAdapter::travelAskFailed);
    }

    /** A travel's settle ask fails only when the joined client cannot answer it. */
    @GrugGenerated("a travel's settle ask fails only when the joined client cannot answer it")
    static void travelAskFailed(String message) {
        Grug.hostFunctionErrorHappened(Grug.statePtr, message);
    }

    /**
     * How long a dimension travel waits for the joined client: the destination's blocks and the
     * client's player during the travel, and the restored player before the next test.
     */
    static final long DESTINATION_TIMEOUT_NANOS = 20_000_000_000L;

    /**
     * How many chunks from the player's own the next test's room can reach. The widest room the
     * host builds has a radius of 30 plus its wall ring (#948), and the player can stand anywhere
     * in their chunk, so the farthest block is at most 30 + 1 + 15 = 46 from the chunk's origin,
     * which is two chunks. The run gives the client a render distance of two chunks for the same
     * reason, so every one of these chunks is one the server sends it.
     */
    static final int ROOM_REACH_CHUNKS = 2;

    /**
     * The level's name: the save's own name on the dedicated server, and on a client the address it
     * dialled when it joined somebody else's server or its integrated server's name in
     * singleplayer. Each side implements it, because a dedicated server has no client to ask and a
     * client joined to another server never learns that server's save name; see {@link
     * net.grug.minecraft.core.ModLoaderAdapter#levelName}.
     */
    @Override
    public abstract String levelName(Object levelObj);

    /**
     * The dimension's key as one path segment, settled the same on every loader: {@code overworld},
     * {@code the_nether}, {@code the_end}, and for any other dimension {@code dimension_} followed
     * by the key's namespace, {@code ~}, and its path with each {@code /} replaced by {@code +}.
     * Neither part of a resource key may hold {@code ~} or {@code +}, so the encoding is injective:
     * two different dimensions never answer the same string. The versions that number their
     * dimensions answer {@code dimension_<number>} instead, which is also different for each, and
     * Alpha, which has one dimension, always answers {@code overworld}. See {@link
     * ModLoaderAdapter#levelDimension}.
     */
    @Override
    public int levelBuildHeight(Object level) {
        return ((net.minecraft.world.level.Level) level).getMaxBuildHeight();
    }

    @Override
    public String levelDimension(Object levelObj) {
        ResourceLocation id = ((Level) levelObj).dimension().location();
        return GrugLevelKey.ofKey(id.getNamespace(), id.getPath());
    }

    @Override
    @GrugGenerated("no player: the run has no tests to build a room for until someone has joined")
    public void buildTestBox(int radius) {
        Player player = (Player) testPlayer();
        if (player == null) return;
        GrugTestBox.build(
                this, getLevel(), player.getX(), player.getY(), player.getZ(), radius, false);
    }

    @Override
    @GrugGenerated("no player: the run has no tests to sweep after until someone has joined")
    public void sweepTestItems() {
        Player player = (Player) testPlayer();
        if (player == null) return;
        GrugTestBox.sweepItems(this, getLevel(), player.getX(), player.getY(), player.getZ());
    }

    @Override
    public void roundTripNbt(Object blockEntityObj) {
        BlockEntity be = (BlockEntity) blockEntityObj;
        Level level = be.getLevel();
        CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
        be.loadWithComponents(tag, level.registryAccess());
    }

    private final GrugBlockEntityNbtAccess blockEntityNbt = new GrugBlockEntityNbtAccess();

    @Override
    public GrugBlockEntityNbt.Access blockEntityNbt() {
        return blockEntityNbt;
    }

    /**
     * The ticks per second of the game's clock in real time, which vanilla's tick rate defaults to.
     */
    static final float REAL_TIME_TICK_RATE = 20.0F;

    /**
     * The tick rate of the integrated server while the clock runs fast: high enough that the
     * schedule is never what holds a tick back, because the lockstep with the client is. See {@link
     * GrugTickLockstep}.
     */
    static final float FAST_TICK_RATE = REAL_TIME_TICK_RATE * GrugTestRunner.MAX_GAME_SPEED;

    @Override
    public double maxGameSpeed() {
        return CLIENT_TICKS_PER_FRAME;
    }

    @Override
    public void tickBlockEntity(Object blockEntityObj) {
        ((GrugBlockEntity) blockEntityObj).tick();
    }

    /**
     * Runs the server level's own tick the given number of times, at the point of the call.
     *
     * <p>The test's tick is a task the server runs from {@code waitUntilNextTick}, between its own
     * ticks, so the advance happens between server ticks rather than inside one. {@code
     * ServerLevel.tick} is that tick: the world border, weather, the level's clock, scheduled block
     * and fluid ticks, the chunk source with its random block ticks and natural spawning, block
     * events, entity ticks and block entity ticks. The server's own bookkeeping around it does not
     * run, which is the point: no {@code tickCount}, no tick rate manager, no autosave, no {@code
     * LevelTickEvent} or {@code ServerTickEvent} listener and no packet flush per tick.
     *
     * <p>{@code hasTimeLeft} answers true so that the chunk source drains its whole tick instead of
     * stopping at a deadline that the caller is the one holding. The answer is the number of ticks
     * that ran, so a test can tell an advance from a call that did nothing. See #753 and #780.
     */
    @GrugGenerated(
            "which process holds a level: a test's level is the server's overworld whenever a"
                + " server runs, which every run does, and a client's own copy otherwise, which no"
                + " test reaches because nothing here runs a client against another server")
    @Override
    public int tickLevel(Object levelObj, int ticks) {
        if (!(levelObj instanceof ServerLevel serverLevel)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "TestTickContext.tick_level: Only a server level has a tick this process can"
                            + " run, and this is not one.");
            return 0;
        }
        return advanceLevelTicks(serverLevel, ticks);
    }

    /**
     * The advance itself, which is what a test pays for instead of a frame per tick, answering how
     * many ticks it ran.
     *
     * <p>No test can see the order inside one advance: the test's own tick observes the state after
     * every tick it asked for, and grug has no way to schedule a block update that comes due at a
     * chosen tick of the advance, so the order is checked against the game's own tick that this
     * method calls, not by a test. What a test does see is that the level moved at all, which is
     * {@code mods/coverage/tests/tick_level-Test.grug}'s clock and the wooden pipe test's item.
     */
    private static int advanceLevelTicks(ServerLevel level, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            level.tick(() -> true);
        }
        return ticks;
    }

    @Override
    public void redraw(Object blockEntityObj) {
        BlockEntity be = (BlockEntity) blockEntityObj;
        // The client learns of the change from a packet it has not read yet, so no frame has seen
        // it and the frames drawn before this call say nothing about it: the capture waits for two
        // after it. Up to 10 ticks run for a frame, so the test's own wait cannot stand in for it.
        RENDER_SETTLE.noteBusy();
        GrugSettleReport.busy("a redraw");
        // The transport is the side that owns the block entity: it sends the saved data to the
        // clients holding it, and their GrugBlockEntity.onDataPacket marks their own section and
        // builds the mesh again. A client's own copy of a redrawn block entity has no transport
        // that sends, so its rebuild is the local mark below; a client never sends a packet. One
        // rebuild per side, never two. The side decision lives in core, so a core unit test covers
        // both answers, and redraw_custom_render draws the client's rebuilt plate.
        GrugSavedDataSync.redrawn(be);
        GrugSavedDataSync.onClientLevel(
                be.getLevel().isClientSide(),
                () ->
                        be.getLevel()
                                .sendBlockUpdated(
                                        be.getBlockPos(),
                                        be.getBlockState(),
                                        be.getBlockState(),
                                        net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
    }

    @Override
    public BlockPos getBlockPosOfBlockEntity(Object blockEntityObj) {
        net.minecraft.core.BlockPos pos = ((BlockEntity) blockEntityObj).getBlockPos();
        return new BlockPos(pos.getX(), pos.getY(), pos.getZ());
    }

    @Override
    public double getInventorySize(Object blockEntityObj) {
        return ((Container) blockEntityObj).getContainerSize();
    }

    @Override
    public double getItemCountInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Container) blockEntityObj).getItem((int) slot);
        return !stack.isEmpty() ? stack.getCount() : 0;
    }

    @Override
    public double getItemDamageInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Container) blockEntityObj).getItem((int) slot);
        return !stack.isEmpty() ? stack.getDamageValue() : 0;
    }

    @Override
    public Object getItemInSlot(Object blockEntityObj, double slot) {
        ItemStack stack = ((Container) blockEntityObj).getItem((int) slot);
        return !stack.isEmpty() ? stack.getItem() : null;
    }

    @Override
    public Object getItemFromRegistry(Object resourceLocationObj) {
        ResourceLocation id = (ResourceLocation) resourceLocationObj;

        // Forge answers a key it does not have with air, which would make a typo look like a real
        // item and differ from the other four loaders, so ask whether the key exists first. A real
        // minecraft:air still resolves.
        return ForgeRegistries.ITEMS.containsKey(id) ? ForgeRegistries.ITEMS.getValue(id) : null;
    }

    /**
     * Every item this loader lists, in the order item_at answers it: the minecraft namespace first,
     * then every other namespace and the path inside it alphabetically.
     *
     * <p>JEI lists by creative tab and then by mod name, so the order differs from the reference
     * and the port records that as a deviation. Ordering by key is stable across runs and does not
     * move when a mod is added, which a golden of the grid needs.
     *
     * <p>Built once and kept: the registry does not change while the game runs, and rebuilding and
     * sorting about a thousand items on every drawn frame would cost more than the drawing does.
     */
    private List<Item> itemsByNameCache;

    /** The list without the operator tab's items, built with {@link #itemsByNameCache}. */
    private List<Item> itemsByNameWithoutOperatorCache;

    /**
     * The items only the creative operator tab lists (#892): JEI shows them to a player who may use
     * game master blocks and to nobody else. The tab also lists presets of paintings and the light
     * block's levels, which are stacks of items listed here once.
     */
    private static final java.util.Set<Item> OPERATOR_ONLY_ITEMS =
            java.util.Set.of(
                    Items.COMMAND_BLOCK,
                    Items.CHAIN_COMMAND_BLOCK,
                    Items.REPEATING_COMMAND_BLOCK,
                    Items.COMMAND_BLOCK_MINECART,
                    Items.JIGSAW,
                    Items.STRUCTURE_BLOCK,
                    Items.STRUCTURE_VOID,
                    Items.BARRIER,
                    Items.DEBUG_STICK,
                    Items.LIGHT);

    /**
     * Whether the player whose list this is may use the operator tab's items. A dedicated server
     * lists for nobody, so it keeps the whole list, which is what its give lookup names items from.
     */
    @GrugGenerated(
            "the dedicated server's arm: the coverage gate counts the client runner, whose adapter"
                    + " overrides this")
    protected boolean mayUseOperatorItems() {
        return true;
    }

    private List<Item> itemsByName() {
        if (itemsByNameCache == null) {
            List<Item> items = new ArrayList<>();
            for (Item item : ForgeRegistries.ITEMS) {
                // Air is an item in the registry but not an ingredient: JEI's list comes from the
                // creative tabs, which have no air, and an empty stack cannot be drawn or given.
                if (item == Items.AIR) continue;
                items.add(item);
            }
            items.sort(
                    (a, b) -> {
                        ResourceLocation keyA = ForgeRegistries.ITEMS.getKey(a);
                        ResourceLocation keyB = ForgeRegistries.ITEMS.getKey(b);
                        boolean vanillaA = "minecraft".equals(keyA.getNamespace());
                        boolean vanillaB = "minecraft".equals(keyB.getNamespace());
                        int vanillaOrder = Boolean.compare(vanillaB, vanillaA);
                        if (vanillaOrder != 0) return vanillaOrder;
                        return keyA.compareTo(keyB);
                    });
            itemsByNameCache = items;
            itemsByNameWithoutOperatorCache =
                    GrugItemList.withoutOperatorOnly(items, OPERATOR_ONLY_ITEMS);
        }
        return itemsByNameCache;
    }

    /**
     * The list the local player sees: the whole one, without the operator tab's items if they may
     * not use them.
     */
    private List<Item> listedItems() {
        List<Item> all = itemsByName();
        return GrugItemList.listedFor(mayUseOperatorItems(), all, itemsByNameWithoutOperatorCache);
    }

    @Override
    public int listedItemCount() {
        return listedItems().size();
    }

    @Override
    @GrugGenerated(
            "the out-of-range guard: the host function checks the range first, so a run"
                    + " never reaches this arm")
    public Object listedItemByIndex(int index) {
        List<Item> items = listedItems();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    @Override
    @GrugGenerated(
            "the whole registry list only the server's give by name reads: only the multiplayer"
                    + " job joins a client, and the listed list is the one a run counts")
    public int itemCount() {
        return itemsByName().size();
    }

    @Override
    @GrugGenerated(
            "the out-of-range guard: the host function checks the range first, so a run"
                    + " never reaches this arm")
    public Object itemByIndex(int index) {
        List<Item> items = itemsByName();
        return index >= 0 && index < items.size() ? items.get(index) : null;
    }

    @Override
    @GrugGenerated(
            "the joined-client give (#1099): only the multiplayer job launches a client joined to a"
                    + " server, and the server that applies its give, so a run the coverage"
                    + " gate counts never names an item and gives it to its own player")
    public String itemName(Object itemObj) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey((Item) itemObj);
        return key == null ? null : key.toString();
    }

    @Override
    @GrugGenerated("asks the game for an item's own name: a unit test has no game")
    public String itemDisplayName(Object itemObj) {
        return new ItemStack((Item) itemObj).getHoverName().getString();
    }

    /**
     * The tags the item is in, for the search's {@code $} words (#865): its item tags and, as the
     * reference includes while its {@code lookupBlockTagsEnabled} option keeps its default, the
     * tags of the block a block item places. The search reads only each tag's path, as the
     * reference does, so the namespace is carried here and dropped there.
     */
    @Override
    @GrugGenerated("reads the game's tags: a unit test has no game")
    public List<String> itemTagIds(Object itemObj) {
        Item item = (Item) itemObj;
        List<String> tags = new ArrayList<>();
        new ItemStack(item).getTags().forEach(tag -> tags.add(tag.location().toString()));
        if (item instanceof BlockItem) {
            ((BlockItem) item)
                    .getBlock()
                    .defaultBlockState()
                    .getTags()
                    .forEach(tag -> tags.add(tag.location().toString()));
        }
        return tags;
    }

    /**
     * The name the game shows for the item's mod: Forge's mod list names it, and the mod id with
     * its first letter upper-cased stands in for a namespace the list does not hold, which is the
     * reference's own fallback ({@code ModHelper.getModNameForModId}).
     */
    @Override
    @GrugGenerated("reads the game's mod list: a unit test has no game")
    public String itemModName(Object itemObj) {
        String modId = itemModId(itemObj);
        if (modId == null) {
            modId = GrugItemSearch.modIdOf(itemName(itemObj));
        }
        ModContainer container = ModList.get().getModContainerById(modId).orElse(null);
        IModInfo info = container == null ? null : container.getModInfo();
        String display = info == null ? null : info.getDisplayName();
        return display == null || display.isEmpty()
                ? ModLoaderAdapter.capitalizeModId(modId)
                : display;
    }

    @Override
    public int getItemMaxStack(Object itemObj) {
        return new ItemStack((Item) itemObj).getMaxStackSize();
    }

    @Override
    public int getItemBurnTime(Object itemObj, int damage) {
        // The stack's damage is no part of the furnace's fuel map here, but it is set so the answer
        // is the game's for the same stack a player would put in the slot. The recipe type is the
        // furnace's own, because that is the question this entry answers: a null would reach a
        // mod's FurnaceFuelBurnTimeEvent handler as null, and an item that overrides its burn time
        // per recipe type would answer for null.
        ItemStack stack = new ItemStack((Item) itemObj, 1);
        if (damage != 0) {
            stack.setDamageValue(damage);
        }
        return ForgeHooks.getBurnTime(stack, RecipeType.SMELTING);
    }

    @Override
    public Object getItemContainerItem(Object itemObj) {
        return ((Item) itemObj).getCraftingRemainingItem();
    }

    @Override
    public void giveItemCountToPlayer(Object playerObj, Object itemObj, int count) {
        giveItemToPlayer((Player) playerObj, (Item) itemObj, count);
    }

    /**
     * What this loader answers for the owner of a singleplayer world (#1331). The game's own rule
     * makes the owner an operator only while the world allows cheats, which a world that was made
     * without them never does, and holds no state a script could revoke and read back, so the
     * answer is the operator list's, or the owner while no script has revoked it.
     */
    private final GrugOperatorStatus operatorStatus = new GrugOperatorStatus();

    /**
     * The server that holds the players: the dedicated server, or the integrated one under a
     * singleplayer client. A client joined to a remote server has none, and the host functions
     * never ask it (see {@code GrugOperatorCalls}), so reaching this without one is a bug here.
     */
    @GrugGenerated("the invariant arm: the host functions refuse a joined client before asking")
    private static MinecraftServer serverHoldingPlayers() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            throw Grug.fatal("An operator was asked for with no server that holds the players.");
        }
        return server;
    }

    /**
     * Whether the operator list holds the player, or the player owns a singleplayer world and no
     * script has removed that. The list is the game's own {@code PlayerList.getOps}, read by the
     * profile, which both the client's player and the server's carry. An entry counts only at the
     * cheat level, as the reference's {@code hasPermissionForCheatMode} requires.
     */
    @Override
    public boolean isOperator(Object playerObj) {
        MinecraftServer server = serverHoldingPlayers();
        GameProfile profile = ((Player) playerObj).getGameProfile();
        ServerOpListEntry entry = server.getPlayerList().getOps().get(profile);
        return operatorStatus.isOperator(
                server.isSingleplayerOwner(profile),
                Optional.ofNullable(entry)
                        .map(ServerOpListEntry::getLevel)
                        .map(GrugOperatorStatus::levelMayCheat)
                        .orElse(false));
    }

    /** Adds the player to the operator list, as the game's {@code /op} does. */
    @Override
    public void makeOperator(Object playerObj) {
        serverHoldingPlayers().getPlayerList().op(((Player) playerObj).getGameProfile());
        operatorStatus.granted();
    }

    /** Removes the player from the operator list, as the game's {@code /deop} does. */
    @Override
    public void removeOperator(Object playerObj) {
        serverHoldingPlayers().getPlayerList().deop(((Player) playerObj).getGameProfile());
        operatorStatus.revoked();
    }

    /**
     * Counts the runner's resets between tests, which is how a give the game queued for its server
     * thread by the test that just ended is dropped instead of landing in the next test's inventory
     * (#1144). {@link GrugGiveCalls#applyQueuedGiveIfCurrent} compares it with the count a give
     * captured.
     */
    private volatile long giveResets;

    @Override
    public void forgetQueuedGivesForTest() {
        giveResets++;
    }

    @GrugGenerated(
            "the no-server and server-thread arms: a run clicks from the client of an"
                    + " integrated server, so the give is always queued")
    private void giveItemToPlayer(Player player, Item item, int count) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            // A dedicated server or a client with no world: there is no inventory to add to, and a
            // report here would fire on every click of a screen that is not in a real game.
            return;
        }
        // An overlay's click arrives on the client thread, but the inventory is the server's, so
        // the
        // give is queued for the server thread rather than mutated from the client. It is not
        // waited
        // for: the server thread can be blocked waiting on the client, and the waiting would be a
        // deadlock. The give lands on that thread's next tick, exactly as JEI's packet does.
        if (server.isSameThread()) {
            giveOnServerThread(player, item, count);
            return;
        }
        // The reset that starts the next test drops a give still queued here: it belongs to no
        // test's inventory once one has run since it was queued (#1144).
        long resets = giveResets;
        server.execute(
                () ->
                        GrugGiveCalls.applyQueuedGiveIfCurrent(
                                resets, giveResets, () -> giveOnServerThread(player, item, count)));
    }

    @GrugGenerated(
            "a full inventory and a missing dropped entity: a run has room for the one item"
                    + " or stack it gives")
    private void giveOnServerThread(Player playerObj, Item item, int count) {
        Player player = serverSideOf(playerObj);
        ItemStack stack = new ItemStack(item, count);

        // add() takes what fits and leaves the rest in the stack, so a full inventory drops exactly
        // the remainder at the player's feet rather than losing it, which is what JEI's own give
        // does when its inventory add does not empty the stack.
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            ItemEntity dropped = player.drop(stack, false);
            if (dropped != null) {
                dropped.setNoPickUpDelay();
                dropped.setTarget(player.getUUID());
            }
        }
        player.inventoryMenu.broadcastChanges();
    }

    @Override
    public Object createItemEntity(
            Object levelObj, double x, double y, double z, Object itemStackObj) {
        return new ItemEntity((Level) levelObj, x, y, z, (ItemStack) itemStackObj);
    }

    @Override
    public Object createItemStack(Object itemObj, double damage, double count) {
        ItemStack stack = new ItemStack((Item) itemObj, (int) count);
        stack.setDamageValue((int) damage);
        return stack;
    }

    @Override
    public int maxItemStackCount() {
        return Integer.MAX_VALUE;
    }

    @Override
    public double getItemEntityDamage(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).getItem().getDamageValue();
    }

    @Override
    public double getItemEntityCount(Object itemEntityObj) {
        return ((ItemEntity) itemEntityObj).getItem().getCount();
    }

    @Override
    public double getItemEntityPickupDelay(Object itemEntityObj) {
        // The field is private and has no getter; the saved data holds it as a short.
        return ((ItemEntity) itemEntityObj)
                .saveWithoutId(new net.minecraft.nbt.CompoundTag())
                .getShort("PickupDelay");
    }

    @Override
    public void setItemEntityPickupDelay(Object itemEntityObj, int ticks) {
        ((ItemEntity) itemEntityObj).setPickUpDelay(ticks);
    }

    @Override
    public void clearItemEntities(
            Object levelObj, double x1, double y1, double z1, double x2, double y2, double z2) {
        Level world = (Level) levelObj;
        net.minecraft.world.phys.AABB box =
                new net.minecraft.world.phys.AABB(x1, y1, z1, x2, y2, z2);
        for (Entity mob : spawnedMobs) {
            // The mob sweep ran first and took every mob the box held. What is left stands
            // outside it, and goes here wherever it is, so no mob a test spawned with spawn_mob
            // outlives it (#2066).
            mob.discard();
        }
        spawnedMobs.clear();
        for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, box)) {
            item.discard();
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
        Level world = (Level) levelObj;
        net.minecraft.world.phys.AABB box =
                new net.minecraft.world.phys.AABB(x1, y1, z1, x2, y2, z2);
        for (Mob mob : world.getEntitiesOfClass(Mob.class, box)) {
            mob.discard();
            spawnedMobs.remove(mob);
        }
    }

    /**
     * The mobs {@link #spawnMob} added, which the next sweep removes with the items so a mob never
     * outlives its test. Only the server thread that runs the tests touches it.
     */
    private final List<Entity> spawnedMobs = new ArrayList<>();

    /** The game's category of a mod-facing name, in {@code GrugMobCap.CATEGORIES} order. */
    private static final MobCategory[] MOB_CATEGORIES = {
        MobCategory.MONSTER, MobCategory.CREATURE, MobCategory.WATER_CREATURE
    };

    /**
     * Every entity the level holds, which is what the spawner's count walks. A server level's own
     * list here; a client overrides it to read its mirror when asked about one, so the render
     * thread never touches a server level (#1255).
     */
    protected Iterable<Entity> entitiesOf(Level level) {
        return ((ServerLevel) level).getAllEntities();
    }

    /**
     * The entities {@code NaturalSpawner.createState} counts toward the category: every entity of
     * it except a mob that must persist or is riding something, so a named or leashed mob is not
     * one.
     */
    @Override
    public int countMobs(Object levelObj, String category) {
        MobCategory wanted = MOB_CATEGORIES[GrugMobCap.indexOf(category)];
        int count = 0;
        for (Entity entity : entitiesOf((Level) levelObj)) {
            boolean persistent =
                    Optional.of(entity)
                            .filter(Mob.class::isInstance)
                            .map(Mob.class::cast)
                            .map(
                                    mob ->
                                            mob.isPersistenceRequired()
                                                    | mob.requiresCustomPersistence())
                            .orElse(false);
            if (GrugMobCap.counted(persistent, wanted.equals(entity.getClassification(true)))) {
                count++;
            }
        }
        return count;
    }

    /**
     * {@code getMaxInstancesPerChunk() * spawnableChunkCount / 289}, the bound {@code
     * SpawnState.canSpawnForCategory} compares the count with. The server's chunk count is every
     * chunk within 8 of a player who is not a spectator, which is computed here from the level's
     * own player list, so the same answer comes from the client's mirror of the world (the players
     * it knows of) and from the server's.
     */
    @Override
    public int getMobCap(Object levelObj, String category) {
        List<? extends Player> players =
                ((Level) levelObj)
                        .players().stream()
                                .filter(java.util.function.Predicate.not(Player::isSpectator))
                                .toList();
        int[] xs = players.stream().mapToInt(p -> p.chunkPosition().x).toArray();
        int[] zs = players.stream().mapToInt(p -> p.chunkPosition().z).toArray();
        int chunks = GrugMobCap.eligibleChunks(xs, zs);
        int perChunk = MOB_CATEGORIES[GrugMobCap.indexOf(category)].getMaxInstancesPerChunk();
        return GrugMobCap.cap(perChunk, chunks, 17 * 17);
    }

    /**
     * Discards every entity of the kind in the level: the server's own removal, which tells every
     * client watching it, so the joined client of a dedicated server loses them too.
     */
    @Override
    public void removeEntities(Object levelObj, String kind) {
        List<Entity> entities = new ArrayList<>();
        entitiesOf((Level) levelObj).forEach(entities::add);
        for (Entity entity : entities) {
            boolean matches =
                    "item".equals(kind)
                            ? entity instanceof ItemEntity
                            : entity instanceof Mob
                                    && MOB_CATEGORIES[GrugMobCap.indexOf(kind)].equals(
                                            entity.getClassification(true));
            // A mob that must persist is one countMobs skips, so it stays. A rider is not skipped
            // for riding: it would be counted once its vehicle is gone.
            boolean persistent =
                    Optional.of(entity)
                            .filter(Mob.class::isInstance)
                            .map(Mob.class::cast)
                            .map(
                                    mob ->
                                            mob.isPersistenceRequired()
                                                    | (mob.requiresCustomPersistence()
                                                            & Boolean.logicalXor(
                                                                    mob.isPassenger(), true)))
                            .orElse(false);
            if (GrugMobCap.counted(persistent, matches)) {
                entity.discard();
            }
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
        Level level = (Level) levelObj;
        return Optional.ofNullable(ResourceLocation.tryParse(id))
                .flatMap(BuiltInRegistries.ENTITY_TYPE::getOptional)
                .map(type -> type.create(level))
                .filter(Mob.class::isInstance)
                .map(
                        mob -> {
                            mob.moveTo(x, y, z, 0.0F, 0.0F);
                            level.addFreshEntity(mob);
                            if (track) {
                                spawnedMobs.add(mob);
                            }
                            return true;
                        })
                .orElse(false);
    }

    @Override
    public Object findItemEntity(Object levelObj, double x, double y, double z, double radius) {
        Level world = (Level) levelObj;
        net.minecraft.world.phys.AABB box =
                new net.minecraft.world.phys.AABB(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        java.util.List<ItemEntity> entities = world.getEntitiesOfClass(ItemEntity.class, box);
        return entities.isEmpty() ? null : entities.get(0);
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
        Container inv = (Container) blockEntityObj;
        ItemStack stack = inv.getItem((int) slot);
        if (!stack.isEmpty()) {
            if (count <= 0) {
                inv.setItem((int) slot, ItemStack.EMPTY);
            } else {
                stack.setCount((int) count);
            }
        }
    }

    @Override
    public void setItemDamageInSlot(Object blockEntityObj, double slot, double damage) {
        ItemStack stack = ((Container) blockEntityObj).getItem((int) slot);
        if (!stack.isEmpty()) {
            stack.setDamageValue((int) damage);
        }
    }

    @Override
    public void setItemInSlot(Object blockEntityObj, double slot, Object itemObj, double count) {
        Container inv = (Container) blockEntityObj;
        inv.setItem((int) slot, new ItemStack((Item) itemObj, (int) count));
    }

    @GrugGenerated("recipe output: crafting glue that needs the level's recipe manager")
    @Override
    public void updateRecipeOutput(Object blockEntityObj, double startSlot) {
        if (!(blockEntityObj instanceof GrugBlockEntity gbe)
                || !(blockEntityObj instanceof BlockEntity be)
                || be.getLevel() == null
                || !(be instanceof Container inv)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "update_recipe_output: "
                            + blockEntityObj.getClass().getName()
                            + " has no crafting result container.");
            return;
        }

        Level level = be.getLevel();
        TransientCraftingContainer craftingContainer =
                new TransientCraftingContainer(
                        new AbstractContainerMenu(null, -1) {
                            @GrugGenerated("crafting menu placeholder")
                            @Override
                            public ItemStack quickMoveStack(Player player, int index) {
                                return ItemStack.EMPTY;
                            }

                            @GrugGenerated("crafting menu placeholder")
                            @Override
                            public boolean stillValid(Player player) {
                                return false;
                            }
                        },
                        3,
                        3);

        int start = (int) startSlot;
        for (int i = 0; i < 9; i++) {
            craftingContainer.setItem(i, inv.getItem(start + i));
        }

        Optional<RecipeHolder<CraftingRecipe>> recipe =
                level.getRecipeManager()
                        .getRecipeFor(RecipeType.CRAFTING, craftingContainer, level);

        if (recipe.isPresent()) {
            ItemStack result =
                    recipe.get().value().assemble(craftingContainer, level.registryAccess());
            gbe.setResultStack(result);
        } else {
            gbe.setResultStack(ItemStack.EMPTY);
        }
    }

    @Override
    public void breakBlockForTest(Object levelObj, double x, double y, double z) {
        Level level = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));

        // Level.destroyBlock is vanilla's own break: it drops what the block's getDrops answers and
        // then removes the block, which runs its on_break.
        level.destroyBlock(pos, true);

        if (clientHasChunk(pos.getX(), pos.getZ())) {
            BLOCK_SYNC.owe(pos.getX(), pos.getY(), pos.getZ(), blockNameAt(level, pos));
        }
    }

    @Override
    public void placeBlock(Object levelObj, double x, double y, double z, String blockName) {
        Level world = (Level) levelObj;
        ResourceLocation id =
                new ResourceLocation(
                        blockName.contains(":") ? blockName : "minecraft:" + blockName);
        // air cannot go through resolveBlock: Forge's registry answers AIR for a name it does not
        // know, so air and "not a block" are the same answer there. Placing air is how a test
        // removes a block, so it skips the lookup and is placed like any other block.
        Block targetBlock = id.getPath().equals("air") ? Blocks.AIR : resolveBlock(id);

        if (targetBlock == null) {
            // A name that resolves nowhere is a defect in the mod, not a block to skip: it would
            // leave the mod building against a block it never got, which is the cross loader
            // mismatch the canonical name table exists to remove. The host function error is the
            // report, so there is no second log line.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, "place_block: Could not resolve block " + blockName);
            return;
        }

        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));

        world.setBlockAndUpdate(pos, targetBlock.defaultBlockState());
        // The client learns of the block from a packet it has not read yet, so the frames drawn
        // before this call say nothing about it. See redraw.
        RENDER_SETTLE.noteBusy();
        GrugSettleReport.busy("a placed block");

        // A placement that reports false because the block was already there is not a failure,
        // so the block's presence is the check rather than the return value. A y outside the
        // build height is refused, and a position in a chunk the client has not received is
        // written to the server's world only: the client never gets that chunk, so it shows
        // nothing there and the settle wait does not wait for it. A write the game accepts and
        // does not leave in place is reported the same way: the caller asked for a block that is
        // not there afterwards. See #151.
        if (world.getBlockState(pos).getBlock() != targetBlock) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "place_block: the game did not put "
                            + blockName
                            + " at "
                            + pos.getX()
                            + ", "
                            + pos.getY()
                            + ", "
                            + pos.getZ()
                            + ". A y outside this version's world height is refused, and a"
                            + " position in a chunk the client has not received is written to the"
                            + " server's world alone, which the client never shows.");
            return;
        }
        // The client's copy of a chunk it has not received does not exist: this version answers
        // void air there and never sends the chunk while the player is nowhere near it, so the
        // settle wait would wait for a block the client can never show. The chunk packet that does
        // arrive carries the block states it was sent with, and the frames a chunk load draws are
        // what the frame rule already waits for, so only a position in a chunk the client already
        // holds has an update of its own to wait for. See #804.
        if (!clientHasChunk(pos.getX(), pos.getZ())) {
            return;
        }
        // The client learns of the block from a packet it has not read yet, so the settle wait has
        // to ask the client's own copy rather than trust the frames that passed. See #804.
        BLOCK_SYNC.owe(pos.getX(), pos.getY(), pos.getZ(), blockNameAt(world, pos));
    }

    @Override
    public long getWorldTime(Object levelObj) {
        // The game time, not the day time: the day time advances only while the daylight cycle is
        // on, so every duration a port measures with Level.get_time would freeze with it off
        // (#1762). The day time is what getDayTime reads.
        return ((Level) levelObj).getGameTime();
    }

    /**
     * Sets the day time of the level the game simulates, as {@code /time set} does, and the level
     * data's game time the same, so that {@code Level.get_time} reads back the time that was set
     * while the sky moves to it: the two counters a version has are both set, so the read-back and
     * the sky a test asks for can both hold (#1762). The day time is what {@code /time set} and the
     * sky use; the game time is the counter that keeps counting, which is not moved by the command.
     * A client's mirror of either is not set: the server's time packet would overwrite it, and the
     * mirror follows the server's within 20 ticks.
     */
    @Override
    public void setWorldTime(Object levelObj, long time) {
        ServerLevel level = (ServerLevel) levelObj;
        level.setDayTime(time);
        // The level's own level data, which is the server's for a level the game simulates: the
        // setter lives on ServerLevelData, and a dimension the server derives it for ignores it,
        // exactly as its own tick does not advance it.
        ((ServerLevelData) level.getLevelData()).setGameTime(time);
    }

    /**
     * Test only: the day time, the clock the sky follows, which stops counting while the daylight
     * cycle is off. Level.get_time reads the game time instead, so a test can tell the two apart
     * (#1762).
     */
    @Override
    public double getDayTime(Object levelObj) {
        return ((Level) levelObj).getDayTime();
    }

    /**
     * Test only: turns {@code doDaylightCycle} on or off, so a test can prove the game time keeps
     * counting while the day time stands still (#1762). Answers true, since this version has the
     * rule: the loaders without one keep the interface's false. The cast is the level a test gets,
     * which is always the one the game simulates, as {@code setWorldTime} casts it.
     */
    @Override
    public boolean setDaylightCycle(Object levelObj, boolean on) {
        ServerLevel level = (ServerLevel) levelObj;
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(on, level.getServer());
        return true;
    }

    /**
     * The level a parsed dimension key names, or null when this save does not have it. The three
     * the game ships answer their fixed keys, and any other key is the resource location this
     * version names a dimension with, which only a datapack that ships it loads. A number this
     * version has no name for names no level, which is what tells a test that the dimension is not
     * there from a typo (#2158).
     */
    @GrugGenerated("a save without the named dimension: only a game running one can answer")
    static ServerLevel dimensionLevel(MinecraftServer server, GrugLevelKey.Parsed dimension) {
        if (dimension.numbered()) {
            if (dimension.number() == 0) {
                return server.getLevel(Level.OVERWORLD);
            }
            if (dimension.number() == -1) {
                return server.getLevel(Level.NETHER);
            }
            if (dimension.number() == 1) {
                return server.getLevel(Level.END);
            }
            return null;
        }
        ResourceLocation location =
                ResourceLocation.tryBuild(dimension.namespace(), dimension.path());
        if (location == null) {
            return null;
        }
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, location));
    }

    @Override
    public int nextRandomInt(Object levelObj, int bound) {
        return ((Level) levelObj).random.nextInt(bound);
    }

    @Override
    public double nextRandomFloat(Object levelObj) {
        return ((Level) levelObj).random.nextFloat();
    }

    @Override
    public double nextRandomGaussian(Object levelObj) {
        return ((Level) levelObj).random.nextGaussian();
    }

    @Override
    public void explode(Object levelObj, double x, double y, double z, double power) {
        ((Level) levelObj).explode(null, x, y, z, (float) power, Level.ExplosionInteraction.BLOCK);
    }

    /**
     * The player a right-click is answered for. In single player the block's use runs on the
     * integrated server, which reads the server's copy of the player's hand, so a test that puts
     * something in the client player's hand has to put it in the server's copy to be seen.
     *
     * <p>A client's own prediction of a click is the exception: its export is handed the client's
     * player and changes only that copy, which is what every other loader's prediction does.
     * Mapping it onto the server's player made the prediction replace the server's hand before the
     * server ran the same click (c13d382a6), so the prediction is answered with the player it was
     * given (#1919).
     */
    @GrugGenerated("singleplayer versus a connected client: which hand the use reads is plumbing")
    static Player serverSideOf(Player player) {
        if (GrugBlockUse.inClientPrediction()) return player;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !player.level().isClientSide) return player;
        ServerPlayer serverPlayer = server.getPlayerList().getPlayer(player.getUUID());
        return serverPlayer != null ? serverPlayer : player;
    }

    @Override
    public Vec3 playerPosition(Object playerObj) {
        Player player = (Player) playerObj;
        return new Vec3(player.getX(), player.getY(), player.getZ());
    }

    @Override
    public double playerYaw(Object playerObj) {
        return ((Player) playerObj).getYRot();
    }

    @Override
    public double playerPitch(Object playerObj) {
        return ((Player) playerObj).getXRot();
    }

    @Override
    public void setPlayerRotationForTest(double yaw, double pitch) {
        Player player = (Player) testPlayer();
        player.setYRot((float) yaw);
        player.setXRot((float) pitch);
    }

    @Override
    public boolean placedSupportedForTest() {
        return true;
    }

    @Override
    public Object getHeldItem(Object playerObj) {
        ItemStack stack = serverSideOf((Player) playerObj).getMainHandItem();
        return !stack.isEmpty() ? stack.getItem() : null;
    }

    @Override
    public void setHeldItem(Object playerObj, Object itemObj) {
        serverSideOf((Player) playerObj)
                .setItemInHand(
                        InteractionHand.MAIN_HAND,
                        itemObj == null ? ItemStack.EMPTY : new ItemStack((Item) itemObj));
    }

    @Override
    public void setHeldItemCount(Object playerObj, int count) {
        // The hand holds the stack, because replace_held_item reads its count before shrinking it.
        serverSideOf((Player) playerObj).getMainHandItem().setCount(count);
    }

    @Override
    public void clearInventoryOf(Object playerObj) {
        // The server's copy is the one a test's clicks are answered with, and the one the container
        // sync below sends from. The client's own copy is emptied by that packet on the client
        // thread; clearing it here would write the same list while the client renders and ticks it,
        // because this reset runs on the server thread even when the client is the local player.
        Player server = serverSideOf((Player) playerObj);
        net.minecraft.world.entity.player.Inventory inventory = server.getInventory();
        inventory.clearContent();
        inventory.selected = 0;
        selectFirstSlotOnClient(server);
        // The whole menu, as the game itself sends after an item use. The client applies it to its
        // own inventory menu, so the copy the HUD draws is emptied too, a dedicated server's joined
        // client included. A copy with no server behind it has no synchronizer and sends nothing.
        server.inventoryMenu.sendAllDataToRemote();
    }

    /**
     * The menu sync below carries slot contents and not which slot is selected, so without this a
     * run started on another hotbar slot leaves the client drawing that slot while a test puts its
     * item in the server's first one, and a settle wait never ends (#3208).
     */
    @GrugGenerated("the no-server arm: a test's reset always has the server's player")
    private static void selectFirstSlotOnClient(Player server) {
        if (server instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.send(new ClientboundSetCarriedItemPacket(0));
        }
    }

    @Override
    public void healOf(Object playerObj) {
        // The server's copy is the player whose health the joined client's HUD draws, so the heal
        // goes there and the health packet carries it.
        Player player = serverSideOf((Player) playerObj);
        player.setHealth(player.getMaxHealth());
    }

    @Override
    public double countInventoryItem(Object playerObj, Object itemObj) {
        return serverSideOf((Player) playerObj).getInventory().countItem((Item) itemObj);
    }

    @Override
    public double getHeldCount(Object playerObj) {
        return serverSideOf((Player) playerObj).getMainHandItem().getCount();
    }

    @Override
    public boolean hasSound(String path) {
        return BuiltInRegistries.SOUND_EVENT.containsKey(new ResourceLocation("minecraft", path));
    }

    @Override
    public boolean hasNeighborSignal(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        return world.hasNeighborSignal(
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
    }

    public String getBlock(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return blockNameAt(world, pos);
    }

    @GrugGenerated(
            "the client-level arm: a test's level is the server's overworld whenever a server runs,"
                + " which every run does, and a client's own level otherwise, which no test reaches"
                + " because nothing here runs a client against another server")
    @Override
    public BlockDrop getBlockDrop(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        if (!(world instanceof ServerLevel serverLevel)) {
            // The loot table lives in the server's data pack, so only a server level can answer.
            // A dedicated server and a singleplayer client both hand a mod the server's own level
            // (see getLevel), so this is a client joined to a remote server.
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr,
                    "Level.get_block_drop: this level is not a server level, and only a server"
                            + " level holds the loot table a block's drop comes from.");
            return null;
        }
        return serverBlockDrop(serverLevel, x, y, z);
    }

    /**
     * The drop a server level answers for a position, which is this version's one-stack read.
     *
     * <p>It lives apart from {@link #getBlockDrop} so that a grug test covers it: the caller keeps
     * the client-level arm, which no test reaches, and the annotation that excuses it.
     */
    private static BlockDrop serverBlockDrop(ServerLevel world, double x, double y, double z) {
        net.minecraft.core.BlockPos pos = blockPosOf(x, y, z);
        // A server's block read loads or generates the chunk it names, so this guard is what keeps
        // a query from changing the world: getBlockState reads through Level.getChunk, whose
        // LevelReader.getChunk passes load true, the same load the four older loaders' reads make.
        // A position outside the world's build height names no block without asking a chunk, so it
        // keeps the empty answer every loader gives it.
        if (!world.isOutsideBuildHeight(pos.getY()) && !world.hasChunkAt(pos)) {
            Grug.hostFunctionErrorHappened(
                    Grug.statePtr, BlockDrop.notLoadedMessage(pos.getX() >> 4, pos.getZ() >> 4));
            return null;
        }
        // Block.getDrops(BlockState, ServerLevel, BlockPos, BlockEntity) is the static helper that
        // puts an empty tool in the loot context and no entity or block entity, the same no-tool,
        // no-player drop BuildCraftBlockUtil.getItemStackFromBlock reads. The null block entity is
        // what keeps a container's contents out: a chest answers only the chest item, and a
        // shulker box's own getDrops sees no entity and answers only the box, so this reads the
        // version's single block drop and never the stack a block entity would add to it. A table
        // that answers several stacks answers the first non-empty one, which is the one-stack
        // answer the reference's well routes. The loot table's rolls and chances draw the server's
        // random in table order, where the four loaders before 1.20.6 draw the item id and then the
        // quantity.
        for (ItemStack stack : Block.getDrops(world.getBlockState(pos), world, pos, null)) {
            if (!stack.isEmpty()) {
                return new BlockDrop(stack.getItem(), stack.getCount(), stack.getDamageValue());
            }
        }
        return null;
    }

    @Override
    public String getLiquid(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos = blockPosOf(x, y, z);
        if (world.getBlockState(pos).getBlock() instanceof GrugBlock grugBlock) {
            return GrugDeclarations.liquidOf(grugBlock.blockFileId);
        }
        // A waterlogged block, kelp, seagrass and a bubble column all have a non-empty water fluid
        // state, but 2.2.14's API.softBlock tests the block's material, so a liquid is a liquid
        // block here too: still or flowing water, and either lava (#1943).
        if (!(world.getBlockState(pos).getBlock() instanceof LiquidBlock)) {
            return null;
        }
        // A liquid block always holds a fluid, so the block check above is the only one needed.
        FluidState fluid = world.getFluidState(pos);
        // The registry holds a still and a flowing entry for each of the two fluids, so the key is
        // normalised to the still liquid's canonical name, the answer Level.get_liquid promises
        // (#1626).
        String name = BuiltInRegistries.FLUID.getKey(fluid.getType()).toString();
        return GrugLiquids.canonical(name);
    }

    /**
     * Whether the space holds a liquid block whose fluid state is its source, this version's form
     * of the reference's {@code TilePump.isPumpableLiquid} rule (#2035): the block is a liquid by
     * {@link #getLiquid}'s definition, and the fluid says it is the still one rather than a flowing
     * one.
     *
     * <p>The block check keeps the answer the same as {@link #getLiquid}'s: a waterlogged block
     * holds a source fluid, but the reference tests the block's material, so it is not a liquid the
     * pump may take. 1.20.6 keeps one water block for both still and flowing water and gives it a
     * fluid state, so the fluid's source flag is what tells a source from a liquid that only flows.
     */
    @Override
    public boolean isLiquidSource(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos = blockPosOf(x, y, z);
        if (world.getBlockState(pos).getBlock() instanceof GrugBlock grugBlock) {
            return GrugDeclarations.liquidOf(grugBlock.blockFileId) != null;
        }
        if (!(world.getBlockState(pos).getBlock() instanceof LiquidBlock)) {
            return false;
        }
        return world.getFluidState(pos).isSource();
    }

    /** The name the client or the server holds at a position, as both spell it in a registry. */
    static String blockNameAt(Level world, net.minecraft.core.BlockPos pos) {
        Block block = world.getBlockState(pos).getBlock();
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    static String blockNameAt(Level world, int x, int y, int z) {
        return blockNameAt(world, new net.minecraft.core.BlockPos(x, y, z));
    }

    @Override
    public int getBlockLight(Object levelObj, double x, double y, double z) {
        return ((Level) levelObj).getBrightness(LightLayer.BLOCK, blockPosOf(x, y, z));
    }

    @Override
    public int getSkyLight(Object levelObj, double x, double y, double z) {
        return ((Level) levelObj).getBrightness(LightLayer.SKY, blockPosOf(x, y, z));
    }

    @Override
    public boolean isOutOfHeightLimit(Object levelObj, int y) {
        return ((Level) levelObj).isOutsideBuildHeight(y);
    }

    @Override
    public int getHostileBlockLightLimit(Object levelObj) {
        return ((Level) levelObj).dimensionType().monsterSpawnBlockLightLimit();
    }

    /**
     * What 1.20.6's spawner asks of a position before it looks at light, for a zombie, the
     * representative hostile type (every hostile on-ground type shares the placement, and the
     * zombie's box is the one a position has to fit): {@code
     * NaturalSpawner.isValidSpawnPostitionForType} calls {@code SpawnPlacements.isSpawnPositionOk},
     * which is the block below accepting a spawn ({@code BlockState.isValidSpawn}) and the space
     * and the one above it not being a full collision block, a signal source, a fluid or one that
     * prevents mob spawning, and then it asks that the type's spawn box is free of collisions. Its
     * light rule is the type's own ({@code Monster.checkMonsterSpawnRules}) and is left to the
     * overlay's two reads.
     *
     * <p>So a block that is neither solid nor a fluid is not enough here, unlike the older
     * versions' spawner and the SafeSquares 1.2.0 checker: a rail is in {@code
     * prevent_mob_spawning_inside}, and fire is dangerous to a zombie, which is not fire immune, so
     * both refuse the space.
     */
    @Override
    public boolean isHostileSpawnSpace(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos = blockPosOf(x, y, z);
        net.minecraft.world.entity.EntityType<?> type =
                net.minecraft.world.entity.EntityType.ZOMBIE;
        return net.minecraft.world.entity.SpawnPlacements.isSpawnPositionOk(type, world, pos)
                && world.noCollision(
                        type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    private static net.minecraft.core.BlockPos blockPosOf(double x, double y, double z) {
        return new net.minecraft.core.BlockPos(
                (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    @Override
    public boolean isAir(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        return world.getBlockState(pos).isAir();
    }

    @Override
    public double countItemEntities(Object levelObj, double x, double y, double z, double radius) {
        Level world = (Level) levelObj;
        net.minecraft.world.phys.AABB box =
                new net.minecraft.world.phys.AABB(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        return world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)
                .size();
    }

    /**
     * {@link #countItemEntities} narrowed to the item entities that carry {@code itemObj}, whatever
     * their damage, so a test that knows which item a block was moving can tell that item's drop
     * from any other item entity in reach (#1692).
     */
    @Override
    public double countItemEntitiesOf(
            Object levelObj, double x, double y, double z, double radius, Object itemObj) {
        Level world = (Level) levelObj;
        net.minecraft.world.phys.AABB box =
                new net.minecraft.world.phys.AABB(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        int count = 0;
        for (net.minecraft.world.entity.item.ItemEntity item :
                world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, box)) {
            if (item.getItem().getItem() == itemObj) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void notifyNeighbors(Object levelObj, double x, double y, double z) {
        Level world = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        world.updateNeighborsAt(pos, world.getBlockState(pos).getBlock());
    }

    @GrugGenerated("block resolution: Forge returns AIR rather than null for unknown blocks")
    private Block resolveBlock(ResourceLocation id) {
        Block targetBlock = ForgeRegistries.BLOCKS.getValue(id);
        return (targetBlock != null && targetBlock != Blocks.AIR) ? targetBlock : null;
    }

    @Override
    public boolean isWorldReady(Object playerObj) {
        Player player = (Player) playerObj;
        Object level = getLevel();

        return GrugWorldReady.isReady(
                (x, y, z) -> isAir(level, x, y, z), player.getX(), player.getY(), player.getZ());
    }

    @Override
    public boolean separatesClientLight() {
        return true;
    }

    /**
     * This client's own copy of the light of the section the position falls in, which is the copy
     * its frame pass bakes the room from (#1207).
     *
     * <p>{@link GrugClientLight#NOT_RECEIVED} for a position in a chunk column this client was
     * never sent: it holds no copy of that section at all, which is not the same answer as a
     * section whose light is still zero. A section the client was never sent cannot hold the
     * world's light, and a fingerprint of 0 would agree with a world section the light engine has
     * not reached yet, so the comparison would call a room the client has never seen settled
     * (#1242). The light a client holds for a column it has is the section's published layer, which
     * is the copy the server thread can read (#1207).
     */
    @GrugGenerated(
            "client light: a client process with no level has no section to read, which a CI"
                    + " client run never is")
    @Override
    public long clientLightFingerprint(double x, double y, double z) {
        Object levelObj = clientLevel();
        if (levelObj == null) {
            return GrugClientLight.CANNOT_VERIFY;
        }
        Level level = (Level) levelObj;
        if (!level.getChunkSource()
                .hasChunk(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4)) {
            return GrugClientLight.NOT_RECEIVED;
        }
        return sectionLightFingerprint(level, x, y, z);
    }

    /**
     * Whether this client's copy holds the light the simulated world has in the section the
     * position falls in (#1207). A dedicated server overrides this to ask its joined client,
     * because there is no client here and the inherited answer would read a null level.
     *
     * <p>The section's bytes, not the position's light. A test reads the client's copy from the
     * server thread on the leg where both run in one process, and the position read goes through
     * the light engine's working store, which the client thread does not publish: its update is
     * preceded by no memory barrier, and its two-entry section cache can hand the server thread the
     * layer from before the change for as long as the test waits. The client thread does publish
     * the finished section through {@code visibleSectionData}, which is volatile, and that is what
     * {@link #blockLightLayer} reads and what the settle already compares. So the section bytes are
     * the copy the server thread can see arrive, and the copy the client draws from once it has.
     *
     * <p>The world's light is sampled after the settled check and again after the client's copy is
     * read, so a light batch that the engine had already scheduled and that publishes between the
     * samples makes them differ rather than passing the pre-batch light for the room's, and the
     * engine is asked once more after both. A client answer of {@link GrugClientLight#NOT_RECEIVED}
     * is false because a column the client was never sent cannot hold the world's light, while
     * {@link GrugClientLight#CANNOT_VERIFY} is true. See {@link GrugLightSync#lightApplied}, #1240
     * and #1248.
     */
    @GrugGenerated(
            "client light: the simulated world is always there on a CI client run, so the arm"
                    + " with no level has no test")
    @Override
    public boolean lightApplied(double x, double y, double z) {
        long simulated = sectionLightFingerprint(getLevel(), x, y, z);
        if (!lightEngineSettled(getLevel())) {
            return false;
        }
        long client = clientLightFingerprint(x, y, z);
        long settled = sectionLightFingerprint(getLevel(), x, y, z);
        boolean idle = lightEngineSettled(getLevel());
        return GrugLightSync.lightApplied(idle, simulated, settled, client);
    }

    /**
     * The light of the section a position falls in, as {@link GrugLightSync#lightFingerprint}, or
     * -1 when there is no level to read it from (#1207).
     */
    @GrugGenerated("client light: a level that does not exist has no section to read")
    static long sectionLightFingerprint(Object levelObj, double x, double y, double z) {
        if (levelObj == null) {
            return -1;
        }
        return GrugLightSync.lightFingerprint(
                blockLightLayer(
                        levelObj,
                        ((int) Math.floor(x)) >> 4,
                        ((int) Math.floor(y)) >> 4,
                        ((int) Math.floor(z)) >> 4));
    }

    /**
     * Whether the light engine of a level this server simulates has no light work left in its own
     * queues, so the light it holds at every block is the light the last change asked for (#1207).
     * Without this, the two copies are compared before the change has been worked out. A client
     * level has no engine of its own here and answers true.
     *
     * <p>This reads the engine's propagation queues, the checks in its task list, whether it has a
     * batch scheduled, and the checks the chunk sorter has not handed it yet. That last read is
     * what keeps two stale copies from agreeing: {@code ThreadedLevelLightEngine.checkBlock} posts
     * a block change's check through the sorter, and until the sorter's message adds it to the
     * engine's own list none of the other three reads sees it, so both copies can still hold the
     * previous light (#1207, #3061).
     */
    @GrugGenerated(
            "client light: a client level never reaches this (the simulated side is the integrated"
                    + " server), and every 1.20.6 engine is the threaded one this reads")
    static boolean lightEngineSettled(Object levelObj) {
        if (!(levelObj instanceof ServerLevel serverLevel)) {
            return true;
        }
        ThreadedLevelLightEngine engine = serverLevel.getChunkSource().getLightEngine();
        boolean tasksQueued = false;
        boolean updateScheduled = false;
        boolean checksInbound = false;
        if (engine instanceof GrugLightEngineState state) {
            tasksQueued = state.grug$hasQueuedLightTasks();
            updateScheduled = state.grug$isUpdateScheduled();
            checksInbound = state.grug$hasInboundLightChecks();
        }
        return GrugRenderSettle.serverLightSettled(
                engine.hasLightWork(), tasksQueued, updateScheduled, checksInbound);
    }

    /**
     * A section's block light as its 2048 bytes, or null when the level has no layer for it, which
     * is the same as a section nothing has lit.
     *
     * <p>Read from either side of the client-server pair. The client's store is written only by the
     * client thread, so a read taken from the server thread can see a section's layer before or
     * after an update. A read that lands before it reports the older light, which makes the settle
     * answer wait another tick; what is compared is the bytes the client holds, so the light it has
     * not been sent compares unequal rather than passing early. This is also the read that is safe
     * across the two threads: the client publishes its finished sections through a volatile field,
     * which this goes through, while a position's {@code getBrightness} reads the working store
     * with no such publication (#1207). {@code DataLayer.getData} allocates the array of a layer
     * that holds its default value instead of one, which for block light is no light at all.
     */
    @GrugGenerated(
            "settle: a level that does not exist and a section outside the light engine's height"
                    + " are reads a test's own room never asks for")
    static byte[] blockLightLayer(Object levelObj, int sectionX, int sectionY, int sectionZ) {
        if (levelObj == null) {
            return null;
        }
        return lightLayer(levelObj, LightLayer.BLOCK, sectionX, sectionY, sectionZ);
    }

    /**
     * One of a section's light layers as its 2048 bytes, or null when the level has no layer for
     * it.
     *
     * <p>Read from the layer the client draws from, which is the storage's {@code
     * visibleSectionData} rather than the copy {@code getDataLayerData} answers: that one returns a
     * light packet's queued layer before the render thread has swapped it in, so a read taken
     * between the packet and the swap holds data no frame has been meshed from yet. The swap
     * happens in the same frame, before the sections are compiled, so the visible layer and the
     * drawn light are the same thing. See #1266.
     */
    @GrugGenerated(
            "settle: a section the engine has no layer for is one outside its height, and a light"
                    + " engine this level has none of is one the Nether or the End has, neither of"
                    + " which a test's own room asks for")
    private static byte[] lightLayer(
            Object levelObj, LightLayer lightType, int sectionX, int sectionY, int sectionZ) {
        Level level = (Level) levelObj;
        LayerLightEventListener listener =
                level.getChunkSource().getLightEngine().getLayerListener(lightType);
        // A level whose light engine has no engine for a layer (the Nether and the End have no sky
        // light) answers a dummy listener rather than null, and it has no section data to read.
        if (!(listener instanceof LightEngine<?, ?>)) {
            return null;
        }
        LayerLightSectionStorage<?> storage =
                ((LightEngineStorageAccessor) listener).grug$storage();
        DataLayer layer =
                ((LayerLightSectionStorageAccessor) storage)
                        .grug$visibleSectionData()
                        .getLayer(SectionPos.asLong(sectionX, sectionY, sectionZ));
        return layer == null ? null : layer.getData();
    }

    /**
     * The client's frames, and whether the last one had work in it, for {@link #clientSettled}.
     *
     * <p>Static because the frame hook is a Forge render event and there is one client per process;
     * the event handler is the only caller of {@link #onFrameRendered}.
     */
    static final GrugRenderSettle RENDER_SETTLE = new GrugRenderSettle();

    /**
     * The client's copy of the blocks a test has placed. The test's edits reach the integrated
     * server in its own tick, and the client only after a packet, so a settle answer built from
     * frames alone can describe a world without them. See #804.
     */
    static final GrugBlockSync BLOCK_SYNC = new GrugBlockSync();

    @Override
    public boolean isLoaderReloading() {
        return GrugModLoader.isReloading();
    }

    @Override
    public void forgetSettledFrames() {
        RENDER_SETTLE.reset();
        GrugSettleReport.busy("the settled frames being forgotten");
    }

    @Override
    public boolean registersModRecipes() {
        // Forge's own recipe manager does the work, because grug adds a pack whose data side is the
        // mods' data/<namespace> trees, so the level's RecipeManager loads grug:recipes/... itself.
        return true;
    }

    /**
     * The recipe index of the level this adapter draws on, built the first time a recipe call asks
     * for it and kept until the level changes. A client in a menu has no level and answers no
     * category; a joined client's own level holds the recipes the server sent it, which is what the
     * overlay draws.
     */
    private final GrugRecipeBookCache recipeBook = new GrugRecipeBookCache();

    @Override
    protected GrugRecipeBook recipeBook() {
        return recipeBook.get(getLevel(), () -> ForgeRecipeIndex.build((Level) getLevel()));
    }

    /**
     * The kind of the menu the player has open, with the same names the click areas use, so a
     * dedicated server finds the transfer handler its client's screen asked about without having a
     * screen itself (#867). The player a null object names is this side's own player.
     */
    @Override
    public String containerMenuKind(Object playerObj) {
        return menuKind(menuPlayer(playerObj).containerMenu);
    }

    @Override
    public GrugRecipeTransfer.Slots containerSlots(Object playerObj) {
        return new ForgeMenuSlots(menuPlayer(playerObj));
    }

    private Player menuPlayer(Object playerObj) {
        return playerObj == null ? (Player) testPlayer() : (Player) playerObj;
    }

    /**
     * The player's own menu has no menu type, so it is named here. Every other menu is named by its
     * type's registry id without the vanilla namespace, which leaves a mod's menu its own name and
     * so no transfer handler. A menu built without a type, such as a horse's or the creative
     * screen's, has no kind at all, and the game only says so by throwing.
     */
    static String menuKind(AbstractContainerMenu menu) {
        if (menu instanceof InventoryMenu) {
            return "inventory";
        }
        MenuType<?> type;
        try {
            type = menu.getType();
        } catch (UnsupportedOperationException typeless) {
            return "";
        }
        return String.valueOf(BuiltInRegistries.MENU.getKey(type)).replaceFirst("^minecraft:", "");
    }

    @Override
    public Vec3 testPlayerEye(Object playerObj) {
        Player player = (Player) playerObj;
        return new Vec3(player.getX(), player.getEyeY(), player.getZ());
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its collision boxes")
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
        Level level = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        AABB area =
                new AABB(
                        pos.getX() + minX,
                        pos.getY() + minY,
                        pos.getZ() + minZ,
                        pos.getX() + maxX,
                        pos.getY() + maxY,
                        pos.getZ() + maxZ);
        // The two-argument getCollisionShape answers the block state's cached shape, which is the
        // one built when the block was made and never follows a block whose collision changes with
        // its neighbours. The game's own collision code asks this four-argument form.
        VoxelShape shape =
                level.getBlockState(pos).getCollisionShape(level, pos, CollisionContext.empty());
        for (AABB box : shape.toAabbs()) {
            if (box.move(pos).intersects(area)) {
                return true;
            }
        }
        return false;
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
        Level level = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        net.minecraft.world.phys.Vec3 point =
                new net.minecraft.world.phys.Vec3(
                        pos.getX() + pointX, pos.getY() + pointY, pos.getZ() + pointZ);
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        for (AABB box : shape.toAabbs()) {
            if (box.move(pos).contains(point)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void addRedstoneDust(Object levelObj, double x, double y, double z) {
        // The dust particle takes its colour from its options and ignores the motion.
        ((Level) levelObj)
                .addParticle(
                        net.minecraft.core.particles.DustParticleOptions.REDSTONE,
                        x,
                        y,
                        z,
                        0,
                        0,
                        0);
    }

    @Override
    @GrugGenerated("test helper: it asks a game's own block for its display tick")
    public void displayTickForTest(Object levelObj, double x, double y, double z, long seed) {
        Level level = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        BlockState state = level.getBlockState(pos);
        state.getBlock().animateTick(state, level, pos, RandomSource.create(seed));
    }

    @Override
    @GrugGenerated("test helper: it asks the game's own block clip for the block's shape")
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
        Level level = (Level) levelObj;
        net.minecraft.core.BlockPos pos =
                new net.minecraft.core.BlockPos(
                        (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));

        // The clip a player's click takes, against the outline shape rather than the collision one,
        // so this version answers through Block#getShape exactly as a click does.
        BlockHitResult hit =
                level.clip(
                        new ClipContext(
                                new net.minecraft.world.phys.Vec3(
                                        pos.getX() + startX,
                                        pos.getY() + startY,
                                        pos.getZ() + startZ),
                                new net.minecraft.world.phys.Vec3(
                                        pos.getX() + endX, pos.getY() + endY, pos.getZ() + endZ),
                                ClipContext.Block.OUTLINE,
                                ClipContext.Fluid.NONE,
                                CollisionContext.empty()));
        return hit.getType() != HitResult.Type.MISS && hit.getBlockPos().equals(pos);
    }
}
