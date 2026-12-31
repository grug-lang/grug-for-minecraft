package net.grug.minecraft.forge1710.block;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1710.item.GrugItem1710;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugBlockFaces;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugBreakSpeed;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityType;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugHarvest;
import net.grug.minecraft.grug.GrugHarvestDrops;
import net.grug.minecraft.grug.GrugShape;
import net.grug.minecraft.grug.GrugShapes;
import net.grug.minecraft.grug.GrugSlabStairs;
import net.grug.minecraft.gui.GrugShiftKey;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.material.Material;
import net.minecraft.client.renderer.texture.IIconRegister;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemAxe;
import net.minecraft.item.ItemPickaxe;
import net.minecraft.item.ItemSpade;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.IIcon;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.ForgeDirection;

import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * A dynamic block backed by a grug block script.
 *
 * <p>Extends {@code BlockContainer} so 1.7.10's chunk gives it a {@link GrugBlockEntity} the same
 * way a furnace or chest gets one. Behaviour is delegated to the block script's exports, and script
 * data lives in {@link GrugDeclarations#blockDataByFileId}. The geometry a block declares through
 * {@code set_custom_render()} or {@code set_frame_render()} is drawn by the client's render stack
 * (#3085); a block that declares neither is drawn as the standard cube.
 */
public class GrugBlock extends BlockContainer {
    public final long blockFileId;

    /**
     * The render id the client registered for grug's custom geometry, or -1 before the client's
     * setup ran. A dedicated server never sets it, and never draws, so a block there answers the
     * standard cube.
     */
    private static int grugRenderId = -1;

    /**
     * The icon of each side the block's model names one for, indexed like {@code getIcon}'s side,
     * or null when the block has no per-face model. Filled by {@link #registerIcons}: client only.
     */
    private IIcon[] faceIcons;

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
        if (data.seeThrough()) {
            this.fullBlock = false;
            this.setLightOpacity(0);
        }
        this.constructed = true;
        // A slab or stair keeps the full light opacity the constructor gave it and takes its light
        // from its neighbours, as the game's own slabs and stairs do.
        if (data.slab || data.stairs) {
            this.useNeighborBrightness = true;
        }
    }

    // Forge's two hooks below are not in the unpatched class this loader compiles against, so they
    // carry no @Override.

    /** The declared light, or the larger one BlockEntity.set_light gave the block. */
    public int getLightValue(IBlockAccess world, int x, int y, int z) {
        TileEntity tile = world.getTileEntity(x, y, z);
        int set = tile instanceof GrugBlockEntity ? ((GrugBlockEntity) tile).getLight() : 0;
        return Math.max(getLightValue(), set);
    }

    /** A block with a signal of its own is read directly, even when it is a full cube. */
    public boolean shouldCheckWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity tile = world.getTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            for (int face = 0; face < 6; face++) {
                if (((GrugBlockEntity) tile).getRedstoneOutput(face) > 0) {
                    return false;
                }
            }
        }
        return isNormalCube();
    }

    @Override
    public int isProvidingWeakPower(IBlockAccess world, int x, int y, int z, int side) {
        TileEntity tile = world.getTileEntity(x, y, z);
        // The side runs from the asker to this block, so the face asked is the opposite one.
        return tile instanceof GrugBlockEntity
                ? ((GrugBlockEntity) tile).getRedstoneOutput(side ^ 1)
                : 0;
    }

    /** A slab or stair is solid only on the faces its shape fills. */
    public boolean isSideSolid(IBlockAccess world, int x, int y, int z, ForgeDirection side) {
        if (!isSlabOrStairs()) {
            return isNormalCube();
        }
        int metadata = world.getBlockMetadata(x, y, z);
        return isSlab()
                ? GrugSlabStairs.slabSideSolid(metadata, side.ordinal())
                : GrugSlabStairs.stairSideSolid(metadata, side.ordinal());
    }

    /** Whether the block is shaped by set_slab or set_stairs. */
    public boolean isSlabOrStairs() {
        GrugBlockData data = blockData();
        return data.slab || data.stairs;
    }

    /** Whether the block is a half block, declared by set_slab. */
    public boolean isSlab() {
        return blockData().slab;
    }

    /** The boxes of the slab or stair at a position, in block-local coordinates. */
    public List<GrugBox> slabOrStairBoxes(IBlockAccess world, int x, int y, int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        if (isSlab()) {
            return Collections.singletonList(GrugSlabStairs.slabBox(metadata));
        }
        return GrugSlabStairs.stairBoxes(
                metadata,
                (dx, dz) -> {
                    net.minecraft.block.Block other = world.getBlock(x + dx, y, z + dz);
                    return other instanceof GrugBlock && ((GrugBlock) other).blockData().stairs
                            ? world.getBlockMetadata(x + dx, y, z + dz)
                            : -1;
                });
    }

    /**
     * Sets a slab's bounds to its half before the game renders or targets it. Every other block
     * keeps the bounds it has.
     */
    @Override
    public void setBlockBoundsBasedOnState(IBlockAccess world, int x, int y, int z) {
        if (!constructed || !isSlab()) {
            super.setBlockBoundsBasedOnState(world, x, y, z);
            return;
        }
        GrugBox box = GrugSlabStairs.slabBox(world.getBlockMetadata(x, y, z));
        setRenderBounds(box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
    }

    /**
     * The drop an explosion is about to make, held until {@link #onBlockDestroyedByExplosion}
     * decides it.
     */
    private int explodedMetadata = -1;

    /** A doubled slab drops the two it was made of. */
    @Override
    public void dropBlockAsItemWithChance(
            World world, int x, int y, int z, int metadata, float chance, int fortune) {
        // Only an explosion drops at a chance below one.
        if (chance < 1.0F && GrugBlockEvents.declared("exploded")) {
            explodedMetadata = metadata;
            return;
        }
        grugDrop(world, x, y, z, metadata, chance, fortune);
    }

    /** A block that ran its exploded export drops nothing, and any other drops now. */
    @Override
    public void onBlockDestroyedByExplosion(World world, int x, int y, int z, Explosion explosion) {
        super.onBlockDestroyedByExplosion(world, x, y, z, explosion);
        int metadata = explodedMetadata;
        explodedMetadata = -1;
        if (!GrugBlockEvents.exploded(blockFileId, world, x, y, z) && metadata >= 0) {
            grugDrop(world, x, y, z, metadata, 1.0F / explosion.explosionSize, 0);
        }
    }

    private void grugDrop(
            World world, int x, int y, int z, int metadata, float chance, int fortune) {
        super.dropBlockAsItemWithChance(world, x, y, z, metadata, chance, fortune);
        grugHarvest(world, x, y, z, chance);
        if (isSlab() && metadata == GrugSlabStairs.DOUBLE_SLAB) {
            super.dropBlockAsItemWithChance(world, x, y, z, metadata, chance, fortune);
        }
    }

    /**
     * Drops what the {@code harvest} export says, on the calls that drop this block's items: a
     * player's harvest, and an explosion with the chance it gives each drop.
     */
    private void grugHarvest(World world, int x, int y, int z, float chance) {
        if (world.isRemote || !GrugHarvestDrops.declared()) return;
        for (Object drop : GrugHarvestDrops.run(this.blockFileId, world, x, y, z)) {
            if (world.rand.nextFloat() > chance) continue;
            dropBlockAsItem(world, x, y, z, (ItemStack) drop);
        }
    }

    /** Runs the block's projectile_hit export for an arrow that touched the block. */
    @Override
    public void onEntityCollidedWithBlock(World world, int x, int y, int z, Entity entity) {
        super.onEntityCollidedWithBlock(world, x, y, z, entity);
        if (entity instanceof EntityArrow && !world.isRemote) {
            GrugBlockEvents.projectileHit(blockFileId, world, x, y, z, entity.isBurning());
        }
    }

    /** The block's can_place export may refuse the cell. */
    @Override
    public boolean canPlaceBlockOnSide(World world, int x, int y, int z, int side) {
        return super.canPlaceBlockOnSide(world, x, y, z, side)
                && GrugBlockEvents.canPlace(blockFileId, world, x, y, z, side);
    }

    /** Lets the {@code break_speed} export change how fast a player mines this block. */
    @Override
    public float getPlayerRelativeBlockHardness(
            EntityPlayer player, World world, int x, int y, int z) {
        float progress = super.getPlayerRelativeBlockHardness(player, world, x, y, z);
        float hardness = getBlockHardness(world, x, y, z);
        if (progress <= 0 || hardness <= 0) {
            return progress;
        }
        double speed = progress * hardness * (player.canHarvestBlock(this) ? 30.0 : 100.0);
        return (float) (progress * grugBreakSpeed(player, speed) / speed);
    }

    /** The speed the export leaves a player mining at, from the speed the game worked out. */
    public double grugBreakSpeed(EntityPlayer player, double speed) {
        return GrugBreakSpeed.run(this.blockFileId, player, speed, grugHarvestLevel(player));
    }

    /** The held pickaxe's harvest level, or -1, read off what the game lets it mine. */
    private static int grugHarvestLevel(EntityPlayer player) {
        if (player.canHarvestBlock(Blocks.obsidian)) return 3;
        if (player.canHarvestBlock(Blocks.diamond_ore)) return 2;
        if (player.canHarvestBlock(Blocks.iron_ore)) return 1;
        return player.canHarvestBlock(Blocks.stone) ? 0 : -1;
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
        return data == null || (!data.slab && !data.stairs && !data.seeThrough());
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
        return data == null || (!data.slab && !data.stairs && !data.seeThrough());
    }

    /** Whether the block draws its own geometry, declared by set_custom_render. */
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
     * Whether the block decides for itself when its frame pass runs, declared by
     * set_frame_render_bounds. Its block entity then answers an unbounded render distance, so the
     * game visits it however far the block itself is, and the frame renderer culls the declared
     * volume against the frustum.
     */
    public boolean drawsFrameRenderBounds() {
        return blockData().frameRenderBounds;
    }

    /** Whether the custom geometry is drawn flat, declared by set_flat_lighting. */
    public boolean drawsFlatLighting() {
        return blockData().flatLighting;
    }

    /**
     * Sets the bounds the box renderer draws one of this block's geometry boxes through, because
     * {@code setBlockBounds} is protected. The face culling in {@code shouldSideBeRendered} then
     * asks against the box rather than the full cube. 1.7.10 keeps min/max on the shared {@code
     * Block} instance, so the box renderer puts them back to a full cube before it returns.
     */
    public void setRenderBounds(double x1, double y1, double z1, double x2, double y2, double z2) {
        setBlockBounds((float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2);
    }

    /**
     * Sets the render id the client registered for custom grug geometry, so a block that declares
     * it reaches the client's render hook instead of the standard cube renderer.
     */
    public static void setGrugRenderId(int renderId) {
        grugRenderId = renderId;
    }

    /**
     * The render type the game's block renderer switches on.
     *
     * <p>A block that declares custom rendering returns the FML render id the client registered,
     * which is outside the switch's own cases and so reaches FML's {@code renderWorldBlock} hook. A
     * block that does not, and a block on a client whose setup has not run, returns 0, the standard
     * cube.
     */
    @Override
    public int getRenderType() {
        if ((drawsCustomGeometry() || isSlabOrStairs()) && grugRenderId >= 0) {
            return grugRenderId;
        }
        return 0;
    }

    /**
     * Registers the atlas icons the block's faces use.
     *
     * <p>1.7.10 stitches one atlas from names the blocks register, so this is where a grug block's
     * textures enter it. The model comes first, as on every other loader: when the block's model
     * names its faces' textures, each face gets the icon of the texture its model names. Otherwise
     * the block gets the icon of {@code grug:<name>}, the by-name convention a block with no model
     * of its own uses.
     *
     * <p>The model names a texture under {@code textures/block/} while the atlas asks for {@code
     * textures/blocks/}; the resource pack installed by the client setup maps the second to the
     * first, which is what lets a texture from the mods tree reach the atlas. A texture no mod
     * ships falls back to the game's missing icon, which is what a frame-only block that draws
     * nothing through the atlas is drawn with anyway.
     *
     * <p>Client only: the dedicated server's {@code Block} has no icon method at all.
     */
    @SideOnly(Side.CLIENT)
    @Override
    public void registerIcons(IIconRegister register) {
        String cleanName = blockData().id.substring(blockData().id.indexOf(':') + 1);
        String[] faces =
                GrugBlockFaces.resolve(GrugCore.getAdapter().getGrugModsDirectory(), cleanName);
        if (faces == null) {
            blockIcon = register.registerIcon(iconName("grug:block/" + cleanName));
            return;
        }

        faceIcons = new IIcon[faces.length];
        for (int face = 0; face < faces.length; face++) {
            faceIcons[face] = register.registerIcon(iconName(faces[face]));
        }
        // The north face stands for the block elsewhere, as it does on every other loader.
        blockIcon = faceIcons[2];
    }

    /**
     * The icon of one side: the side's own when the model named one, else the block's single icon.
     *
     * <p>Client only, like {@link #registerIcons}.
     */
    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(int side, int metadata) {
        if (faceIcons != null && side >= 0 && side < faceIcons.length) {
            return faceIcons[side];
        }
        return blockIcon;
    }

    /**
     * The icon of the side the world's own block state asks for, which is what the standard cube
     * renderer asks a block for each face.
     *
     * <p>Client only, like {@link #registerIcons}.
     */
    @SideOnly(Side.CLIENT)
    @Override
    public IIcon getIcon(IBlockAccess world, int x, int y, int z, int side) {
        return getIcon(side, world.getBlockMetadata(x, y, z));
    }

    /**
     * The atlas name of a model texture reference: {@code grug:block/coverage_block} becomes {@code
     * grug:coverage_block}, which the atlas resolves under its plural directory.
     *
     * <p>{@code registerIcon} refuses a name with a slash in it, so the model's directory is
     * dropped. A grug model's textures all live one directory down, and a vanilla one is named the
     * same way.
     */
    private static String iconName(String textureRef) {
        int colon = textureRef.indexOf(':');
        String domain = colon < 0 ? "minecraft" : textureRef.substring(0, colon);
        String path = colon < 0 ? textureRef : textureRef.substring(colon + 1);
        for (String prefix : new String[] {"blocks/", "block/", "items/", "item/"}) {
            if (path.startsWith(prefix)) {
                path = path.substring(prefix.length());
                break;
            }
        }
        return domain + ":" + path.replace('/', '_');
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
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    ExportFns.Block_on_break(blockHandle, worldId, x, y, z);
                });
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
     * The drop after a player broke the block. The game calls this only when the block's material
     * lets the player harvest it, and a block that declared set_harvest_tool also asks for that
     * tool class at that level. Only the vanilla tool classes count: the jar this loader compiles
     * against has none of Forge's tool class additions.
     */
    @Override
    public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int metadata) {
        GrugBlockData data = blockData();
        ItemStack stack = player.inventory.getCurrentItem();
        Item held = stack == null ? null : stack.getItem();
        if (GrugHarvest.allows(data, toolClass(held), level -> reaches(held, level))) {
            super.harvestBlock(world, player, x, y, z, metadata);
        }
    }

    private static String toolClass(Item held) {
        if (held instanceof ItemPickaxe) return "pickaxe";
        if (held instanceof ItemAxe) return "axe";
        if (held instanceof ItemSpade) return "shovel";
        return held instanceof GrugItem1710 ? ((GrugItem1710) held).toolClass() : null;
    }

    /** A tool's harvest level is what the vanilla blocks it can mine say it is. */
    private static boolean reaches(Item held, int level) {
        return level <= 3
                && held.canItemHarvestBlock(
                        level == 3
                                ? Blocks.obsidian
                                : level == 2 ? Blocks.diamond_ore : Blocks.iron_ore);
    }

    /** The metadata a player's placement starts with: the clicked face, if the block asked. */
    @Override
    public int onBlockPlaced(
            World world,
            int x,
            int y,
            int z,
            int side,
            float hitX,
            float hitY,
            float hitZ,
            int metadata) {
        GrugBlockData data = blockData();
        if (data.faceMetadata) return side;
        if (data.slab) return GrugSlabStairs.slabPlacement(side, hitY);
        if (data.stairs) return GrugSlabStairs.upsideDownBit(side, hitY);
        return super.onBlockPlaced(world, x, y, z, side, hitX, hitY, hitZ, metadata);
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
        if (blockData().stairs) {
            int upsideDown = world.getBlockMetadata(x, y, z) & GrugSlabStairs.UPSIDE_DOWN;
            world.setBlockMetadataWithNotify(
                    x, y, z, upsideDown | GrugSlabStairs.stairFacing(placer.rotationYaw), 2);
        }
        TileEntity tile = world.getTileEntity(x, y, z);
        if (stack.hasDisplayName() && tile instanceof GrugBlockEntity) {
            ((GrugBlockEntity) tile).setCustomName(stack.getDisplayName());
        }
        if (world.isRemote || !(placer instanceof EntityPlayer)) {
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

    /** Hands one screen press to the block's {@code gui_button} export. */
    public void grugGuiButton(
            World world, int x, int y, int z, EntityPlayer player, String press, boolean shift) {
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
                    GrugShiftKey.heldAtPress = shift;
                    try {
                        ExportFns.Block_gui_button(blockHandle, worldId, x, y, z, playerId, press);
                    } finally {
                        GrugShiftKey.heldAtPress = false;
                    }
                });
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
        boolean handled =
                GrugEntities.callBlockExport(
                        this.blockFileId,
                        false,
                        blockHandle -> {
                            long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                            long playerId = GrugEntities.addEntity(GrugEntityType.Player, player);
                            // One right-click runs this on the client and again on the server. The
                            // client's run is
                            // only its prediction of the click, so what it writes stays on the
                            // client's own copy.
                            return world.isRemote
                                    ? GrugBlockUse.useAsClientPrediction(
                                            blockHandle, worldId, x, y, z, playerId)
                                    : GrugBlockUse.use(blockHandle, worldId, x, y, z, playerId);
                        });
        if (handled) {
            return true;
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
        if (isSlabOrStairs()) {
            addBoxes(x, y, z, mask, boxes, slabOrStairBoxes(world, x, y, z));
            return;
        }
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            super.addCollisionBoxesToList(world, x, y, z, mask, boxes, entity);
            return;
        }

        addBoxes(x, y, z, mask, boxes, shape.collision());
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void addBoxes(
            int x, int y, int z, AxisAlignedBB mask, List boxes, List<GrugBox> added) {
        for (GrugBox box : added) {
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
        if (isSlab()) {
            return union(x, y, z, slabOrStairBoxes(world, x, y, z));
        }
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
        if (isSlab()) {
            return union(x, y, z, slabOrStairBoxes(world, x, y, z));
        }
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
        if (blockData().untargetable) return null;
        if (isSlabOrStairs()) {
            return nearestHit(world, x, y, z, start, end);
        }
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

    /** The nearest hit of the ray against any box of the slab or stair, as the game's stairs do. */
    private MovingObjectPosition nearestHit(
            World world, int x, int y, int z, Vec3 start, Vec3 end) {
        MovingObjectPosition nearest = null;
        try {
            for (GrugBox box : slabOrStairBoxes(world, x, y, z)) {
                setRenderBounds(box.x1(), box.y1(), box.z1(), box.x2(), box.y2(), box.z2());
                MovingObjectPosition hit = super.collisionRayTrace(world, x, y, z, start, end);
                if (hit != null
                        && (nearest == null
                                || start.squareDistanceTo(hit.hitVec)
                                        < start.squareDistanceTo(nearest.hitVec))) {
                    nearest = hit;
                }
            }
        } finally {
            setRenderBounds(0.0, 0.0, 0.0, 1.0, 1.0, 1.0);
        }
        return nearest;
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

    /**
     * Forge's own question of whether a placement may take this block's cell. The jar compiled
     * against has none of Forge's additions, so nothing here says {@code @Override}.
     */
    public boolean isReplaceable(IBlockAccess world, int x, int y, int z) {
        return blockData().replaceable;
    }

    public boolean replaceable() {
        return blockData().replaceable;
    }
}
