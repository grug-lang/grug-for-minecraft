package net.grug.minecraft.forge125.block;

import net.grug.minecraft.core.GrugBlockOutputs;
import net.grug.minecraft.forge125.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge125.mod_Grug;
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
import net.minecraft.src.AxisAlignedBB;
import net.minecraft.src.BlockContainer;
import net.minecraft.src.EntityLiving;
import net.minecraft.src.EntityPlayer;
import net.minecraft.src.IBlockAccess;
import net.minecraft.src.ItemStack;
import net.minecraft.src.Material;
import net.minecraft.src.MovingObjectPosition;
import net.minecraft.src.TileEntity;
import net.minecraft.src.Vec3D;
import net.minecraft.src.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A dynamic block backed by a grug block script.
 *
 * <p>Extends {@code BlockContainer} so 1.2.5's {@code World} gives it a {@link GrugBlockEntity} the
 * same way a furnace or chest gets one. Behaviour is delegated to the block script's exports, and
 * script data lives in {@link GrugDeclarations#blockDataByFileId}.
 */
public class GrugBlock extends BlockContainer {
    public final long blockFileId;

    /**
     * Sprite per face (down, up, north, south, west, east), or null to use `sprite` for all faces.
     */
    public int[] faceSprites;

    /** The single sprite used when {@link #faceSprites} is null. */
    public int sprite;

    public GrugBlock(int id, long blockFileId, Material material, float strength) {
        super(id, 0, material);
        this.blockFileId = blockFileId;
        this.sprite = this.blockIndexInTexture;
        this.setHardness(strength);
        // The light level the block declares, which setLightValue stores as the whole level the
        // fraction truncates to: 0.5 is 7, and a block that declared none stays dark.
        this.setLightValue(blockData().light);
        // setResistance stores three times its argument and getExplosionResistance reports a fifth
        // of that store, so the declared resistance, which is the value the game reports, is stored
        // as value * 5 / 3: 6.0 here reports 6.0, as it does on every loader.
        Float resistance = blockData().explosionResistance;
        if (resistance != null) {
            this.setResistance(resistance * 5.0F / 3.0F);
        }
        // The game reads a block's opacity once, in the Block constructor, when the block's grug
        // data is not reachable yet. A block that draws its own geometry is not a full cube, unless
        // it declared set_opaque_cube, in which case the cube it draws blocks light as a model
        // does.
        if (blockData().seeThrough()) {
            opaqueCubeLookup[id] = false;
            lightOpacity[id] = 0;
        }
    }

    /**
     * Whether the custom geometry is drawn flat, declared by set_flat_lighting: every face at the
     * light of the block's own position, with no per-side shade.
     */
    public boolean drawsFlatLighting() {
        return blockData().flatLighting;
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
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data == null || !data.seeThrough();
    }

    /**
     * A block that draws its own geometry is not a normal cube either, which is what the smooth
     * lighting asks before it shades a neighbouring face, unless it declared set_opaque_cube: a
     * full, opaque cube is a normal cube too.
     *
     * <p>{@code World.isBlockNormalCube} is {@code blockMaterial.isOpaque() &&
     * renderAsNormalBlock()}, and this version's smooth lighting answers an occluded sample with
     * {@code 0.2} instead of {@code 1.0} ({@code Block.getAmbientOcclusionLightValue}). A pipe of
     * wood or iron is an opaque material whose inherited {@code renderAsNormalBlock} is true, so
     * leaving it alone darkens the wall around the pipe by up to a fifth, which the reference's
     * pipe avoids by overriding it to false. The reference's table is a real cube and keeps the
     * inherited true.
     */
    @Override
    public boolean renderAsNormalBlock() {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data == null || !data.seeThrough();
    }

    /** The light, signals and name of the block entity here, or null when there is none. */
    private static GrugBlockOutputs outputsAt(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        return tile instanceof GrugBlockEntity ? ((GrugBlockEntity) tile).outputs() : null;
    }

    /** The declared light, or the larger one BlockEntity.set_light gave the block. */
    @Override
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        GrugBlockOutputs outputs = outputsAt(world, x, y, z);
        return Math.max(lightValue[blockID], outputs == null ? 0 : outputs.light());
    }

    /** A block with a signal of its own is read directly, even when it is a full cube. */
    @Override
    public boolean isBlockNormalCube(World world, int x, int y, int z) {
        GrugBlockOutputs outputs = outputsAt(world, x, y, z);
        return (outputs == null || !outputs.emits()) && super.isBlockNormalCube(world, x, y, z);
    }

    @Override
    public boolean isPoweringTo(IBlockAccess world, int x, int y, int z, int side) {
        GrugBlockOutputs outputs = outputsAt(world, x, y, z);
        // The side runs from the asker to this block, so the face asked is the opposite one. The
        // game's redstone is on or off, so any strength above 0 powers.
        return outputs != null && outputs.redstone(side ^ 1) > 0;
    }

    public long getEntityFileId() {
        GrugBlockData data = blockData();
        if (data.blockEntityString == null) return Grug.INVALID_GRUG_FILE_ID;

        // "grug:foo_block_entity" -> "foo_block_entity"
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
     * Whether the block leaves the culling of its frame pass to the volumes its block entity's
     * render_bounds() declares, declared by set_frame_render_bounds, rather than to the block's own
     * position.
     */
    public boolean drawsFrameRenderBounds() {
        return blockData().frameRenderBounds;
    }

    /**
     * Whether any of that geometry is baked into the chunk's mesh, which a block that declared
     * set_frame_render draws per frame instead.
     */
    public boolean drawsChunkGeometry() {
        return blockData().drawsChunkGeometry();
    }

    /**
     * The render type the game's block renderer switches on.
     *
     * <p>A block that declares custom rendering returns the FML render ID {@code mod_Grug}
     * registered, which is outside the switch's own cases and so reaches FML's {@code
     * renderWorldBlock} hook. A block that does not returns 0, the standard cube.
     */
    @Override
    public int getRenderType() {
        if (drawsCustomGeometry()) {
            return mod_Grug.getCustomRenderId();
        }
        return 0;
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
     * The item the block yields when it breaks: its own item, unless set_drops_nothing declared
     * that it leaves none. 1.2.5's drop path skips an id of 0, which is what a block that drops
     * nothing answers here.
     */
    @Override
    public int idDropped(int metadata, Random random, int fortune) {
        if (blockData().dropsNothing) {
            return 0;
        }
        return super.idDropped(metadata, random, fortune);
    }

    @Override
    public int getBlockTextureFromSide(int side) {
        if (faceSprites != null && side >= 0 && side < faceSprites.length) {
            return faceSprites[side];
        }
        return this.sprite;
    }

    @Override
    public boolean blockActivated(World world, int x, int y, int z, EntityPlayer player) {
        boolean handled =
                GrugEntities.callBlockExport(
                        this.blockFileId,
                        false,
                        blockHandle -> {
                            long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                            long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
                            return GrugBlockUse.use(blockHandle, worldId, x, y, z, playerId);
                        });
        if (handled) {
            return true;
        }
        return super.blockActivated(world, x, y, z, player);
    }

    @Override
    public void onBlockRemoval(World world, int x, int y, int z) {
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    ExportFns.Block_on_break(blockHandle, worldId, x, y, z);
                });
        super.onBlockRemoval(world, x, y, z);
    }

    /** Stores the clicked face in the placed block, for a block that declared set_face_metadata. */
    @Override
    public void onBlockPlaced(World world, int x, int y, int z, int side) {
        super.onBlockPlaced(world, x, y, z, side);
        if (blockData().faceMetadata) {
            world.setBlockMetadataWithNotify(x, y, z, side);
        }
    }

    /**
     * Calls the block's {@code placed} export after a player placed it. The item's placement calls
     * this once the block, its metadata and its tile are in the world, so the export reads a
     * finished block. A remote world is skipped, because a joined client's world only mirrors the
     * server's and a block's {@code placed} is server logic; singleplayer's world is not remote.
     */
    @Override
    public void onBlockPlacedBy(World world, int x, int y, int z, EntityLiving placer) {
        super.onBlockPlacedBy(world, x, y, z, placer);
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        if (placer instanceof EntityPlayer && tile instanceof GrugBlockEntity) {
            ItemStack held = ((EntityPlayer) placer).getCurrentEquippedItem();
            if (held != null && held.hasTagCompound() && held.getTagCompound().hasKey("GrugName")) {
                ((GrugBlockEntity) tile).setCustomName(held.getTagCompound().getString("GrugName"));
            }
        }
        if (world.isRemote || !isPlayer(placer)) {
            return;
        }
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    long playerId = GrugEntities.addEntity(GrugEntityType.Player, placer);
                    ExportFns.Block_placed(blockHandle, worldId, x, y, z, playerId);
                });
    }

    @GrugGenerated(
            "a placer that is not a player is passed by other mods only, which no test drives")
    private static boolean isPlayer(EntityLiving placer) {
        return placer instanceof EntityPlayer;
    }

    /**
     * Creates the placed tile's grug entity once {@code super} has put the tile in its chunk's map,
     * so an {@code init} that looks the tile up finds it. See {@link GrugBlockEntity#onRegistered}.
     */
    @Override
    public void onBlockAdded(World world, int x, int y, int z) {
        super.onBlockAdded(world, x, y, z);
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).onRegistered();
        }
    }

    @Override
    public TileEntity getBlockEntity() {
        return new GrugBlockEntity();
    }

    @Override
    public void onNeighborBlockChange(World world, int x, int y, int z, int blockId) {
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).notifyNeighborChanged();
        }
        super.onNeighborBlockChange(world, x, y, z, blockId);
    }

    /**
     * The game's random display tick, which the client calls for blocks it samples around the
     * player. A block that declared a display tick is asked with the generator the game handed
     * over, so the script draws from the same stream the reference's {@code randomDisplayTick}
     * does.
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
     * a pipe be a centre with arms.
     *
     * <p>The game asks this for entity movement, so this is where a player is kept out of the space
     * a shape declares and free to walk through the rest of its block.
     */
    @Override
    @SuppressWarnings("rawtypes")
    public void getCollidingBoundingBoxes(
            World world, int x, int y, int z, AxisAlignedBB area, ArrayList boxes) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            super.getCollidingBoundingBoxes(world, x, y, z, area, boxes);
            return;
        }

        for (GrugBox box : shape.collision()) {
            AxisAlignedBB collisionBox =
                    AxisAlignedBB.getBoundingBoxFromPool(
                            x + box.x1(),
                            y + box.y1(),
                            z + box.z1(),
                            x + box.x2(),
                            y + box.y2(),
                            z + box.z2());
            if (area.intersectsWith(collisionBox)) {
                boxes.add(collisionBox);
            }
        }
    }

    /**
     * The box the game targets and outlines, which is the one box around every selection box the
     * shape declared: this version's game can only target a single box.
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
            World world, int x, int y, int z, Vec3D start, Vec3D end) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.collisionRayTrace(world, x, y, z, start, end);
        }

        // This version keeps one shape on the shared Block instance, so it goes back to the full
        // cube afterwards or the next block of this type is ray traced against this one's box.
        AxisAlignedBB box = union(x, y, z, shape.selection());
        // A shape with no selection box, such as a liquid's, is targeted by nothing.
        if (box == null) {
            return null;
        }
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
     * collision" with a null box. A pooled box is handed back, as the game expects from the methods
     * this answers for, so the caller has to read it before it asks for another box.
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
        return AxisAlignedBB.getBoundingBoxFromPool(
                x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }
}
