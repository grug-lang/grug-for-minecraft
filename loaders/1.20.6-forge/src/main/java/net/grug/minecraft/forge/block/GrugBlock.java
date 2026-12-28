package net.grug.minecraft.forge.block;

import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge.item.GrugDeclaredItem;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityType;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugHarvest;
import net.grug.minecraft.grug.GrugShape;
import net.grug.minecraft.grug.GrugShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class GrugBlock extends Block implements EntityBlock {
    public final long blockFileId;

    public GrugBlock(Properties properties, long blockFileId) {
        super(properties);
        this.blockFileId = blockFileId;
    }

    /**
     * The properties of a block that declared set_explosion_resistance.
     *
     * <p>This version keeps the resistance in the unit the game reports it, which is the number the
     * script wrote, where the older loaders store three times the argument to setResistance. A
     * block that declared none keeps the resistance strength() gave it, which is its hardness, as
     * every loader does for a block that only declares set_hardness.
     */
    public static BlockBehaviour.Properties explosionResistanceProperties(
            BlockBehaviour.Properties properties, GrugBlockData blockData) {
        return blockData.explosionResistance != null
                ? properties.explosionResistance(blockData.explosionResistance)
                : properties;
    }

    /**
     * The properties of a block that declared set_light, which this version takes at registration:
     * the fraction becomes the whole level every older version stores for it, so 0.5 is 7.
     */
    public static BlockBehaviour.Properties lightProperties(
            BlockBehaviour.Properties properties, GrugBlockData blockData) {
        return properties.lightLevel(state -> (int) (blockData.light * 15.0F));
    }

    public long getEntityFileId() {
        GrugBlockData data = blockData();
        if (data.blockEntityString == null) return Grug.INVALID_GRUG_FILE_ID;

        String cleanName =
                data.blockEntityString.substring(data.blockEntityString.lastIndexOf(':') + 1);
        return GrugEntities.entityFileIdsByName.getOrDefault(cleanName, Grug.INVALID_GRUG_FILE_ID);
    }

    public int getInventorySize() {
        return blockData().inventorySize;
    }

    /**
     * Whether the block draws its own geometry from its block entity's render function, declared by
     * set_custom_render or set_frame_render, instead of the cube its model describes.
     */
    public boolean drawsCustomGeometry() {
        return blockData().customRender;
    }

    /**
     * Whether any of that geometry is baked into the chunk's mesh, which a block that declared
     * set_frame_render draws per frame instead.
     */
    public boolean drawsChunkGeometry() {
        return blockData().drawsChunkGeometry();
    }

    /**
     * Whether the block leaves the culling of its frame pass to the volumes its block entity's
     * render_bounds() declares, declared by set_frame_render_bounds, rather than to the block's own
     * position.
     */
    public boolean drawsFrameRenderBounds() {
        return blockData().frameRenderBounds;
    }

    /**
     * Whether the custom geometry is drawn flat, declared by set_flat_lighting: no shade per side
     * and no smooth lighting.
     */
    public boolean drawsFlatLighting() {
        return blockData().flatLighting;
    }

    /**
     * The data for this block.
     *
     * <p>A {@code GrugBlock} is only ever built from a declared block, so the lookup always has an
     * entry; the missing-entry path is kept out of coverage.
     */
    @GrugGenerated("block data lookup: a GrugBlock always has data")
    private GrugBlockData blockData() {
        return GrugDeclarations.blockDataByFileId.get(this.blockFileId);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new GrugBlockEntity(pos, state);
    }

    /**
     * What the block leaves when it breaks.
     *
     * <p>A grug block ships no loot table, so the loader answers with the block's own item, which
     * is what vanilla's table for a block names. An explosion keeps vanilla's own chance of leaving
     * nothing, the table's survives_explosion condition, so a blast scatters a grug block the way
     * it scatters a vanilla one. A block that declared set_drops_nothing leaves nothing at all.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (blockData().dropsNothing) return List.of();

        Float radius = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
        if (radius != null && params.getLevel().getRandom().nextFloat() > 1.0F / radius) {
            return List.of();
        }
        return List.of(new ItemStack(this.asItem()));
    }

    /**
     * A block that declared set_harvest_tool drops only for that tool class at that level, a tool's
     * level being what the vanilla blocks it is correct for say it is.
     */
    @Override
    public boolean canHarvestBlock(
            BlockState state, BlockGetter level, BlockPos pos, Player player) {
        GrugBlockData data = blockData();
        if (data.harvestTool == null) return super.canHarvestBlock(state, level, pos, player);

        ItemStack held = player.getMainHandItem();
        return GrugHarvest.allows(
                data,
                toolClass(held.getItem()),
                wanted ->
                        wanted <= 3
                                && held.isCorrectToolForDrops(
                                        (wanted == 3
                                                        ? Blocks.OBSIDIAN
                                                        : wanted == 2
                                                                ? Blocks.DIAMOND_ORE
                                                                : Blocks.IRON_ORE)
                                                .defaultBlockState()));
    }

    private static String toolClass(Item held) {
        if (held instanceof PickaxeItem) return "pickaxe";
        if (held instanceof AxeItem) return "axe";
        if (held instanceof ShovelItem) return "shovel";
        return held instanceof GrugDeclaredItem declared ? declared.toolClass() : null;
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide()
                ? null
                : (level0, pos0, state0, blockEntity) -> {
                    if (blockEntity instanceof GrugBlockEntity grugBlockEntity) {
                        grugBlockEntity.tick();
                    }
                };
    }

    @Override
    public void onRemove(
            BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            GrugEntities.runBlockExport(
                    this.blockFileId,
                    blockHandle -> {
                        long worldId = GrugEntities.addEntity(GrugEntityType.Level, level);
                        ExportFns.Block_on_break(
                                blockHandle, worldId, pos.getX(), pos.getY(), pos.getZ());
                    });
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    /**
     * Calls the block's {@code placed} export after a player placed it, once the block and its
     * block entity are in the level. Only the server's level counts, because the client calls this
     * too as a prediction and a block's {@code placed} is server logic; singleplayer's integrated
     * server is a server. The game also calls this with no placer, as a dispenser places a block,
     * and with a mob, which are not placements by a player and call nothing.
     */
    @Override
    public void setPlacedBy(
            Level level,
            BlockPos pos,
            BlockState state,
            @Nullable LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && isPlayer(placer)) {
            nameFrom(level.getBlockEntity(pos), stack);
            GrugEntities.runBlockExport(
                    this.blockFileId,
                    blockHandle -> {
                        long worldId = GrugEntities.addEntity(GrugEntityType.Level, level);
                        long playerId = GrugEntities.addEntity(GrugEntityType.Player, placer);
                        ExportFns.Block_placed(
                                blockHandle, worldId, pos.getX(), pos.getY(), pos.getZ(), playerId);
                    });
        }
    }

    private static void nameFrom(BlockEntity placed, ItemStack held) {
        Component name = held.get(DataComponents.CUSTOM_NAME);
        if (name != null && placed instanceof GrugBlockEntity grug) {
            grug.outputs().setCustomName(name.getString());
        }
    }

    @Override
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        return Math.max(
                super.getLightEmission(state, level, pos), GrugBlockEntity.lightAt(level, pos));
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        // The side runs from the asker to this block, so the face asked is the opposite one.
        return level.getBlockEntity(pos) instanceof GrugBlockEntity grug
                ? grug.outputs().redstone(side.getOpposite().get3DDataValue())
                : 0;
    }

    @Override
    public boolean canConnectRedstone(
            BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return emitsAt(level, pos);
    }

    /** A block with a signal of its own is read directly, even when it is a full cube. */
    @Override
    public boolean shouldCheckWeakPower(
            BlockState state, SignalGetter level, BlockPos pos, Direction side) {
        return !emitsAt(level, pos) && super.shouldCheckWeakPower(state, level, pos, side);
    }

    private static boolean emitsAt(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof GrugBlockEntity grug && grug.outputs().emits();
    }

    @GrugGenerated("a dispenser places a block with no player, which no test drives")
    private static boolean isPlayer(@Nullable LivingEntity placer) {
        return placer instanceof Player;
    }

    @Override
    public void neighborChanged(
            BlockState state,
            Level level,
            BlockPos pos,
            Block block,
            BlockPos fromPos,
            boolean isMoving) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity instanceof GrugBlockEntity grugBlockEntity) {
            grugBlockEntity.notifyNeighborChanged();
        }
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // The game asks this on both sides: on the server as the authoritative click, and on the
        // client as a prediction of the click it is about to send. Both must run the export,
        // because the client's answer is what decides whether the click stops here or falls
        // through to the held item's own use: a client that answered without asking skipped a
        // held food's, pearl's or snowball's use (#1919). The prediction's hand change therefore
        // has to stay on the client's own copy, which ForgeAdapter.serverSideOf honours while
        // GrugBlockUse.inClientPrediction() is true; mapping it onto the integrated server's player
        // made the prediction replace the server's hand before the server ran the same click
        // (c13d382a6). Unlike placed, this export is not server logic.
        boolean client = level.isClientSide();
        boolean handled =
                GrugEntities.callBlockExport(
                        this.blockFileId,
                        false,
                        blockHandle -> {
                            long worldId = GrugEntities.addEntity(GrugEntityType.Level, level);
                            long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
                            return client
                                    ? GrugBlockUse.useAsClientPrediction(
                                            blockHandle,
                                            worldId,
                                            pos.getX(),
                                            pos.getY(),
                                            pos.getZ(),
                                            playerId)
                                    : GrugBlockUse.use(
                                            blockHandle,
                                            worldId,
                                            pos.getX(),
                                            pos.getY(),
                                            pos.getZ(),
                                            playerId);
                        });
        if (handled) {
            // The client's answer consumes the click so the game does not also use the held
            // item, and the server's answer is what its own click had to give.
            return InteractionResult.sidedSuccess(client);
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    /**
     * The game's random display tick, which the client calls for blocks it samples around the
     * player. A block that declared a display tick is asked with the generator the game handed
     * over, so the script draws from the same stream the reference's display tick does.
     */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        GrugDisplayTicks.run(
                this.blockFileId, level, pos.getX(), pos.getY(), pos.getZ(), random::nextFloat);
        super.animateTick(state, level, pos, random);
    }

    /**
     * The boxes the script declared, or null when the block never declared a shape.
     *
     * <p>A script reads its neighbours through a Level, and this version also asks for a block's
     * shape with a chunk's render region, which is a BlockGetter and not a Level. There the answer
     * is the full cube. That costs nothing visible for a block that draws its own geometry, which
     * turns occlusion off, so no neighbour's face is culled against this shape; a block that uses a
     * model keeps the cube its model describes, which is what the game already culls against.
     */
    private GrugShape shapeAt(BlockGetter level, BlockPos pos) {
        // The game caches each state's collision shape by asking with an empty BlockGetter, and a
        // cached full cube would suffocate a head inside a liquid. A liquid's shape needs no world.
        if (!(level instanceof Level) && blockData().liquid == null) {
            return null;
        }
        return GrugShapes.shape(this.blockFileId, level, pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * The box the game targets and outlines, which is the shape a player clicks and the outline
     * drawn around it. A version whose game can target several boxes draws each of them, so the
     * selection boxes are handed over as their own boxes rather than as one box around all of them.
     */
    @Override
    public VoxelShape getShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        GrugShape shape = shapeAt(level, pos);
        if (shape == null) {
            return super.getShape(state, level, pos, context);
        }
        return voxels(shape.selection());
    }

    /**
     * Collides with the boxes the shape declared rather than with the full cube, which is what lets
     * a pipe be a centre with arms.
     */
    @Override
    public VoxelShape getCollisionShape(
            BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        GrugShape shape = shapeAt(level, pos);
        if (shape == null) {
            return super.getCollisionShape(state, level, pos, context);
        }
        return voxels(shape.collision());
    }

    /** The boxes as one voxel shape, which is how this version describes a shape. */
    private static VoxelShape voxels(List<GrugBox> boxes) {
        VoxelShape shape = Shapes.empty();
        for (GrugBox box : boxes) {
            shape =
                    Shapes.or(
                            shape,
                            Shapes.box(box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2()));
        }
        return shape;
    }
}
