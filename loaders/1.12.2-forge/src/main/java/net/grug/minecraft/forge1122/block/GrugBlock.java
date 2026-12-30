package net.grug.minecraft.forge1122.block;

import net.grug.minecraft.core.GrugSavedDataSync;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockGeometry;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityType;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugGeometry;
import net.grug.minecraft.grug.GrugShape;
import net.grug.minecraft.grug.GrugShapes;
import net.minecraft.block.Block;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;
import java.util.Random;

/**
 * A dynamic block backed by a grug block script (#3168). Its script data lives in {@link
 * GrugDeclarations#blockDataByFileId}.
 */
public class GrugBlock extends BlockContainer {
    public final long blockFileId;

    /**
     * False while the superclass constructor runs, which asks {@link #isOpaqueCube} before {@link
     * #blockFileId} is assigned.
     */
    private boolean constructed = false;

    public GrugBlock(long blockFileId, Material material) {
        super(material);
        this.blockFileId = blockFileId;

        GrugBlockData data = blockData();
        setHardness(data.hardness);
        setLightLevel(data.light);
        // setResistance stores three times its argument and the game reports a fifth of that.
        if (data.explosionResistance != null) {
            setResistance(data.explosionResistance * 5.0F / 3.0F);
        }
        if (data.seeThrough()) {
            this.fullBlock = false;
            setLightOpacity(0);
        }
        this.constructed = true;
    }

    @GrugGenerated("block data lookup: a GrugBlock always has data")
    private GrugBlockData blockData() {
        return GrugDeclarations.blockDataByFileId.get(this.blockFileId);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return !constructed || !blockData().seeThrough();
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return !constructed || !blockData().seeThrough();
    }

    public long getEntityFileId() {
        GrugBlockData data = blockData();
        if (data.blockEntityString == null) return Grug.INVALID_GRUG_FILE_ID;

        // "grug:foo_block_entity" -> "foo_block_entity"
        String cleanName =
                data.blockEntityString.substring(data.blockEntityString.lastIndexOf(':') + 1);
        Long fileId = GrugEntities.entityFileIdsByName.get(cleanName);
        return fileId == null ? Grug.INVALID_GRUG_FILE_ID : fileId.longValue();
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new GrugBlockEntity();
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        super.onBlockAdded(world, pos, state);
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    /** A block that declared set_frame_render leaves all of its geometry out of the chunk. */
    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) {
        return blockData().frameRender ? EnumBlockRenderType.INVISIBLE : EnumBlockRenderType.MODEL;
    }

    /** A see-through block's texture may have holes, which the solid layer would draw black. */
    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getRenderLayer() {
        return blockData().seeThrough() ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID;
    }

    /** A block's {@code placed} is server logic, run once the block and its tile are there. */
    @Override
    public void onBlockPlacedBy(
            World world,
            BlockPos pos,
            IBlockState state,
            EntityLivingBase placer,
            ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        if (world.isRemote || !(placer instanceof EntityPlayer)) return;
        placed(world, pos, (EntityPlayer) placer);
    }

    /** Runs the script's {@code placed} for a player's placement in the world that owns it. */
    public void placed(World world, BlockPos pos, EntityPlayer placer) {
        GrugEntities.runBlockExport(
                blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    long playerId = GrugEntities.addEntity(GrugEntityType.Player, placer);
                    ExportFns.Block_placed(
                            blockHandle, worldId, pos.getX(), pos.getY(), pos.getZ(), playerId);
                });
    }

    @Override
    public boolean onBlockActivated(
            World world,
            BlockPos pos,
            IBlockState state,
            EntityPlayer player,
            EnumHand hand,
            EnumFacing side,
            float hitX,
            float hitY,
            float hitZ) {
        // The game asks once per hand, and the script answers a click once.
        if (hand != EnumHand.MAIN_HAND) return false;
        // A client only predicts: the server's copy runs the script.
        return use(world, pos, player, world.isRemote);
    }

    /** Runs the script's {@code use}, or with {@code prediction} only asks what it would answer. */
    public boolean use(World world, BlockPos pos, EntityPlayer player, boolean prediction) {
        return GrugEntities.callBlockExport(
                blockFileId,
                false,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
                    int x = pos.getX();
                    int y = pos.getY();
                    int z = pos.getZ();
                    return prediction
                            ? GrugBlockUse.useAsClientPrediction(
                                    blockHandle, worldId, x, y, z, playerId)
                            : GrugBlockUse.use(blockHandle, worldId, x, y, z, playerId);
                });
    }

    /** Whether any of the geometry is baked into the chunk, rather than drawn every frame. */
    public boolean drawsChunkGeometry() {
        return blockData().drawsChunkGeometry();
    }

    /** Whether the block declares which volumes its frame pass covers. */
    public boolean drawsFrameRenderBounds() {
        return blockData().frameRenderBounds;
    }

    /** Whether the custom geometry is drawn flat, declared by set_flat_lighting. */
    public boolean drawsFlatLighting() {
        return blockData().flatLighting;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new ExtendedBlockState(
                this, new IProperty<?>[0], new IUnlistedProperty<?>[] {GrugChunkGeometry.PROPERTY});
    }

    /**
     * Runs a custom rendered block's {@code render()} for the chunk compile, or for the breaking
     * overlay, and carries what it drew to the block's baked model.
     */
    @Override
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        if (!(state instanceof IExtendedBlockState)
                || !drawsCustomGeometry()
                || !drawsChunkGeometry()) {
            return state;
        }
        TileEntity tile = world.getTileEntity(pos);
        if (!(tile instanceof GrugBlockEntity)) return state;
        GrugBlockEntity blockEntity = (GrugBlockEntity) tile;
        // A joined client's copy has no saved data until its first packet.
        if (GrugSavedDataSync.awaitingFirstData(blockEntity)) return state;

        GrugGeometry[] drawn = new GrugGeometry[1];
        // Chunks compile on worker threads, and a block entity's init moves process-wide state
        // around its call into the VM.
        GrugEntities.runLocked(
                () -> {
                    // Asked with the lock held: this thread may have waited for it since before a
                    // test's call started waiting on it, and would draw inside that call.
                    if (Thread.currentThread() == GrugChunkGeometry.deferredThread) {
                        GrugChunkGeometry.DEFERRED.add(pos.toImmutable());
                        // The section may be the one the waiting call captures, so it keeps
                        // what was last drawn here rather than meshing the block empty.
                        drawn[0] = blockEntity.lastDrawn;
                    } else if (!blockEntity.isInvalid()) {
                        drawn[0] =
                                GrugBlockGeometry.draw(
                                        blockEntity.getGrugEntityHandle(),
                                        blockEntity.getRenderFnId(),
                                        blockData().id
                                                + " at "
                                                + pos.getX()
                                                + ", "
                                                + pos.getY()
                                                + ", "
                                                + pos.getZ());
                        blockEntity.lastDrawn = drawn[0];
                    }
                });
        if (drawn[0] == null) return state;

        int visible = 0;
        for (EnumFacing side : EnumFacing.values()) {
            if (state.shouldSideBeRendered(world, pos, side)) visible |= 1 << side.getIndex();
        }
        return ((IExtendedBlockState) state)
                .withProperty(GrugChunkGeometry.PROPERTY, new GrugChunkGeometry(drawn[0], visible));
    }

    public int getInventorySize() {
        return blockData().inventorySize;
    }

    @Override
    public void neighborChanged(
            IBlockState state, World world, BlockPos pos, Block block, BlockPos fromPos) {
        TileEntity tile = world.getTileEntity(pos);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).notifyNeighborChanged();
        }
        super.neighborChanged(state, world, pos, block, fromPos);
    }

    /**
     * Whether the block draws its own geometry, declared by set_custom_render or its frame twin.
     */
    public boolean drawsCustomGeometry() {
        return blockData().customRender;
    }

    /**
     * Runs on_break while the block entity is still there: the chunk calls this after the state has
     * changed and before the tile is removed. Only a server's world calls it.
     */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    ExportFns.Block_on_break(
                            blockHandle, worldId, pos.getX(), pos.getY(), pos.getZ());
                });
        super.breakBlock(world, pos, state);
    }

    /**
     * The boxes the script declared, or null when the block never declared a shape. The script
     * reads the world, so a caller that only has a render thread's copy of it gets null.
     */
    private GrugShape shapeAt(IBlockAccess world, BlockPos pos) {
        if (!(world instanceof World)) return null;
        return GrugShapes.shape(this.blockFileId, world, pos.getX(), pos.getY(), pos.getZ());
    }

    /**
     * Collides with the boxes the shape declared rather than with the full cube. The game asks this
     * for entity movement.
     */
    @Override
    public void addCollisionBoxToList(
            IBlockState state,
            World world,
            BlockPos pos,
            AxisAlignedBB mask,
            List<AxisAlignedBB> boxes,
            Entity entity,
            boolean isActualState) {
        GrugShape shape = shapeAt(world, pos);
        if (shape == null) {
            super.addCollisionBoxToList(state, world, pos, mask, boxes, entity, isActualState);
            return;
        }
        for (GrugBox box : shape.collision()) {
            addCollisionBoxToList(pos, mask, boxes, relative(box));
        }
    }

    /** The one box around the collision boxes, for the callers that ask for a single one. */
    @Override
    public AxisAlignedBB getCollisionBoundingBox(
            IBlockState state, IBlockAccess world, BlockPos pos) {
        GrugShape shape = shapeAt(world, pos);
        if (shape == null) {
            return super.getCollisionBoundingBox(state, world, pos);
        }
        AxisAlignedBB union = union(shape.collision());
        return union == null ? NULL_AABB : union;
    }

    /** The outlined box, one around every selection box, in world coordinates. */
    @SideOnly(Side.CLIENT)
    @Override
    public AxisAlignedBB getSelectedBoundingBox(IBlockState state, World world, BlockPos pos) {
        GrugShape shape = shapeAt(world, pos);
        if (shape == null) {
            return super.getSelectedBoundingBox(state, world, pos);
        }
        AxisAlignedBB union = union(shape.selection());
        // A shape with no selection box, such as a liquid's, is outlined by nothing.
        return union == null ? new AxisAlignedBB(pos, pos) : union.offset(pos);
    }

    /** A click's ray meets the same single box the game outlines. */
    @Override
    public RayTraceResult collisionRayTrace(
            IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        GrugShape shape = shapeAt(world, pos);
        if (shape == null) {
            return super.collisionRayTrace(state, world, pos, start, end);
        }
        AxisAlignedBB union = union(shape.selection());
        return union == null ? null : rayTrace(pos, start, end, union);
    }

    private static AxisAlignedBB relative(GrugBox box) {
        return new AxisAlignedBB(box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
    }

    /** The one block-local box around every box, or null when there are none. */
    private static AxisAlignedBB union(List<GrugBox> boxes) {
        AxisAlignedBB union = null;
        for (GrugBox box : boxes) {
            union = union == null ? relative(box) : union.union(relative(box));
        }
        return union;
    }

    /** The game's display tick, which the client calls for blocks it samples around the player. */
    @SideOnly(Side.CLIENT)
    @Override
    public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random random) {
        GrugDisplayTicks.run(
                this.blockFileId, world, pos.getX(), pos.getY(), pos.getZ(), random::nextFloat);
        super.randomDisplayTick(state, world, pos, random);
    }

    /** Its own item, unless set_drops_nothing declared that it leaves none. */
    @Override
    public Item getItemDropped(IBlockState state, Random random, int fortune) {
        return blockData().dropsNothing ? Items.AIR : super.getItemDropped(state, random, fortune);
    }
}
