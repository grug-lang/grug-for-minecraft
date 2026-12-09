package net.grug.minecraft.forge1710.block;

import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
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
import net.grug.minecraft.grug.GrugShape;
import net.grug.minecraft.grug.GrugShapes;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

import java.util.List;
import java.util.Random;

/**
 * A dynamic block backed by a grug block script.
 *
 * <p>Extends {@code BlockContainer} so 1.7.10's chunk gives it a {@link GrugBlockEntity} the same
 * way a furnace or chest gets one. Behaviour is delegated to the block script's exports, and script
 * data lives in {@link GrugDeclarations#blockDataByFileId}. Nothing here draws: this loader has no
 * renderer yet (#3084), so the block is drawn as the standard cube whatever it declared.
 */
public class GrugBlock extends BlockContainer {
    public final long blockFileId;

    /**
     * False while the superclass constructor runs, which reads {@link #isOpaqueCube()} before
     * {@link #blockFileId} is assigned. The answer then is the ordinary opaque cube the superclass
     * would have given, and the constructor body corrects a block that draws its own unsolid
     * geometry once it can read its data.
     */
    private boolean constructed = false;

    public GrugBlock(long blockFileId, Material material) {
        super(material);
        this.blockFileId = blockFileId;

        GrugBlockData data = blockData();
        this.setHardness(data.hardness);
        // The light level the block declares, which setLightLevel stores as the whole level the
        // fraction truncates to: 0.5 is 7, and a block that declared none stays dark.
        this.setLightLevel(data.light);
        // setResistance stores three times its argument and getExplosionResistance reports a fifth
        // of that store, so the declared resistance, which is the game reports, is stored as value
        // * 5 / 3: 6.0 here reports 6.0, as it does on every loader.
        if (data.explosionResistance != null) {
            this.setResistance(data.explosionResistance * 5.0F / 3.0F);
        }
        // A block always needs a texture name, because the default registerIcons asks the atlas for
        // getTextureName(), and a null name is a crash rather than a missing sprite.
        this.setTextureName(data.id);
        // The game reads a block's opacity once, in the Block constructor, before this block's data
        // is reachable through blockFileId. A block that draws its own geometry is not a full cube,
        // unless it declared set_opaque_cube, in which case the cube it draws blocks light as a
        // model does.
        if (data.customRender && !data.opaqueCube) {
            this.fullBlock = false;
            this.setLightOpacity(0);
        }
        this.constructed = true;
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

    /**
     * A block that draws its own geometry is not a full cube, so it neither blocks light nor hides
     * its neighbours' faces, unless it declared set_opaque_cube: then the cube it draws is a full,
     * opaque one.
     *
     * <p>The Block constructor calls this before {@code blockFileId} is set, when there is no data
     * to read yet, so a missing entry answers as an ordinary opaque cube.
     */
    @Override
    public boolean isOpaqueCube() {
        if (!constructed) return true;
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data == null || !data.customRender || data.opaqueCube;
    }

    /**
     * A block that draws its own geometry is not a normal cube either, which is what the smooth
     * lighting asks before it shades a neighbouring face, unless it declared set_opaque_cube: a
     * full, opaque cube is a normal cube too.
     */
    @Override
    public boolean renderAsNormalBlock() {
        if (!constructed) return true;
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data == null || !data.customRender || data.opaqueCube;
    }

    /** Whether the block draws its own geometry, declared by set_custom_render. */
    public boolean drawsCustomGeometry() {
        return blockData().customRender;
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

    public int getInventorySize() {
        return blockData().inventorySize;
    }

    @Override
    public TileEntity createNewTileEntity(World world, int metadata) {
        return new GrugBlockEntity();
    }

    /**
     * Creates the placed tile's grug entity once the tile is in its chunk's map, so an {@code init}
     * that looks the tile up finds it. See {@link GrugBlockEntity#onRegistered}.
     *
     * <p>1.7.10 runs this only on a world that is not remote, which on a dedicated server is the
     * world that owns the block. The lookup below makes the tile if the chunk has not made it yet,
     * because this hook runs before the chunk's own tile creation.
     */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    @Override
    public void breakBlock(
            World world, int x, int y, int z, net.minecraft.block.Block block, int metadata) {
        long blockHandle = Grug.createEntity(this.blockFileId);
        if (blockHandle != 0) {
            long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
            ExportFns.Block_on_break(blockHandle, worldId, x, y, z);
            Grug.destroyEntity(blockHandle);
        }
        super.breakBlock(world, x, y, z, block, metadata);
    }

    /**
     * The item the block yields when it breaks: its own item, unless set_drops_nothing declared
     * that it leaves none. 1.7.10 drops nothing when this answers null.
     */
    @Override
    public Item getItemDropped(int metadata, Random random, int fortune) {
        if (blockData().dropsNothing) {
            return null;
        }
        return super.getItemDropped(metadata, random, fortune);
    }

    /**
     * Calls the block's {@code placed} export after a player placed it. The item's placement calls
     * this once the block, its metadata and its tile are in the world, so the export reads a
     * finished block. A remote world is skipped, because a joined client's world only mirrors the
     * server's and a block's {@code placed} is server logic.
     */
    @Override
    public void onBlockPlacedBy(
            World world, int x, int y, int z, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, x, y, z, placer, stack);
        if (world.isRemote || !(placer instanceof EntityPlayer)) {
            return;
        }
        long blockHandle = Grug.createEntity(this.blockFileId);
        if (blockHandle != 0) {
            long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
            long playerId = GrugEntities.addEntity(GrugEntityType.Player, placer);
            ExportFns.Block_placed(blockHandle, worldId, x, y, z, playerId);
            Grug.destroyEntity(blockHandle);
        }
    }

    @Override
    public boolean onBlockActivated(
            World world,
            int x,
            int y,
            int z,
            EntityPlayer player,
            int side,
            float hitX,
            float hitY,
            float hitZ) {
        long blockHandle = Grug.createEntity(this.blockFileId);
        if (blockHandle != 0) {
            long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
            long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
            boolean handled = GrugBlockUse.use(blockHandle, worldId, x, y, z, playerId);
            Grug.destroyEntity(blockHandle);
            if (handled) {
                return true;
            }
        }
        return super.onBlockActivated(world, x, y, z, player, side, hitX, hitY, hitZ);
    }

    @Override
    public void onNeighborBlockChange(
            World world, int x, int y, int z, net.minecraft.block.Block neighbor) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).notifyNeighborChanged();
        }
        super.onNeighborBlockChange(world, x, y, z, neighbor);
    }

    /**
     * The game's random display tick, which the client calls for blocks it samples around the
     * player. A block that declared a display tick is asked with the generator the game handed
     * over, so the script draws from the same stream the reference's display tick does.
     */
    @Override
    public void randomDisplayTick(World world, int x, int y, int z, Random random) {
        GrugDisplayTicks.run(this.blockFileId, world, x, y, z, random::nextFloat);
        super.randomDisplayTick(world, x, y, z, random);
    }

    /**
     * The boxes the script declared, or null when the block never declared a shape. One call per
     * query, and only for a block that called set_shape.
     */
    private GrugShape shapeAt(World world, int x, int y, int z) {
        return GrugShapes.shape(this.blockFileId, world, x, y, z);
    }

    /**
     * Collides with the boxes the shape declared rather than with the full cube, which is what lets
     * a pipe be a centre with arms. The game asks this for entity movement.
     */
    @Override
    @SuppressWarnings("rawtypes")
    public void addCollisionBoxesToList(
            World world, int x, int y, int z, AxisAlignedBB mask, List boxes, Entity entity) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            super.addCollisionBoxesToList(world, x, y, z, mask, boxes, entity);
            return;
        }

        for (GrugBox box : shape.collision()) {
            AxisAlignedBB collisionBox =
                    AxisAlignedBB.getBoundingBox(
                            x + box.x1(),
                            y + box.y1(),
                            z + box.z1(),
                            x + box.x2(),
                            y + box.y2(),
                            z + box.z2());
            if (mask == null || mask.intersectsWith(collisionBox)) {
                boxes.add(collisionBox);
            }
        }
    }

    /**
     * The box the game targets and outlines, which is the one box around every selection box the
     * shape declared, because this version's game can only target a single box.
     */
    @Override
    public AxisAlignedBB getSelectedBoundingBoxFromPool(World world, int x, int y, int z) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.getSelectedBoundingBoxFromPool(world, x, y, z);
        }
        return union(x, y, z, shape.selection());
    }

    /**
     * The same box, for the callers that ask a block for one collision box instead of its list: an
     * arrow asks this before it sticks, and the box around the whole shape is the closest a
     * single-box answer can come to the arms.
     */
    @Override
    public AxisAlignedBB getCollisionBoundingBoxFromPool(World world, int x, int y, int z) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.getCollisionBoundingBoxFromPool(world, x, y, z);
        }
        return union(x, y, z, shape.collision());
    }

    /**
     * Clips the ray against the same single box the game outlines, which is the box the reference's
     * c(...) answers with: a click on the part of the block that box does not cover misses the
     * pipe. The inherited method clips against whatever bounds the block last set, which this
     * version's render and collision passes both change, so it cannot be used as it is.
     */
    @Override
    public MovingObjectPosition collisionRayTrace(
            World world, int x, int y, int z, Vec3 start, Vec3 end) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.collisionRayTrace(world, x, y, z, start, end);
        }

        // This version keeps one shape on the shared Block instance, so it goes back to the full
        // cube afterwards or the next block of this type is ray traced against this one's box.
        AxisAlignedBB box = union(x, y, z, shape.selection());
        this.setBlockBounds(
                (float) (box.minX - x),
                (float) (box.minY - y),
                (float) (box.minZ - z),
                (float) (box.maxX - x),
                (float) (box.maxY - y),
                (float) (box.maxZ - z));
        try {
            return super.collisionRayTrace(world, x, y, z, start, end);
        } finally {
            this.setBlockBounds(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * The one box around every box of {@code boxes}, in world coordinates, or null when there are
     * none. A shape may declare a selection box and no collision box, and this version says "no
     * collision" with a null box.
     */
    private static AxisAlignedBB union(int x, int y, int z, List<GrugBox> boxes) {
        if (boxes.isEmpty()) {
            return null;
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        double maxZ = -Double.MAX_VALUE;
        for (GrugBox box : boxes) {
            minX = Math.min(minX, box.x1());
            minY = Math.min(minY, box.y1());
            minZ = Math.min(minZ, box.z1());
            maxX = Math.max(maxX, box.x2());
            maxY = Math.max(maxY, box.y2());
            maxZ = Math.max(maxZ, box.z2());
        }
        return AxisAlignedBB.getBoundingBox(
                x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }
}
