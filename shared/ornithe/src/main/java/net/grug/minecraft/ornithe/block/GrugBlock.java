package net.grug.minecraft.ornithe.block;

import net.grug.minecraft.core.GrugStaleBlockEntity;
import net.grug.minecraft.grug.ExportFns;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockEvents;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugBox;
import net.grug.minecraft.grug.GrugBreakSpeed;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugDisplayTicks;
import net.grug.minecraft.grug.GrugEntities;
import net.grug.minecraft.grug.GrugEntityType;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugHarvestDrops;
import net.grug.minecraft.grug.GrugQuad;
import net.grug.minecraft.grug.GrugShape;
import net.grug.minecraft.grug.GrugShapes;
import net.grug.minecraft.grug.GrugSlabStairs;
import net.grug.minecraft.gui.GrugShiftKey;
import net.grug.minecraft.ornithe.GrugStackData;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

public class GrugBlock extends BlockWithBlockEntity {
    public final long blockFileId;

    /**
     * Sprite per face (down, up, north, south, west, east), or null to use `sprite` for all faces.
     */
    public int[] faceSprites;

    /**
     * Sheet per face, parallel to {@link #faceSprites}, or null to use {@link #spriteSheet} for all
     * faces. The sheet is what the renderer binds; the sprite is the tile index within it (#3035).
     */
    public int[] faceSheets;

    /** The sheet {@link net.minecraft.block.Block#sprite} lives on when no per-face list is set. */
    public int spriteSheet;

    public GrugBlock(int id, long blockFileId, Material material, float strength) {
        super(id, material);
        this.blockFileId = blockFileId;
        this.setStrength(strength);
        // The light level the block declares, which this version's setLight stores as the whole
        // level the fraction truncates to: 0.5 is 7, and a block that declared none stays dark.
        this.setLight(blockData().light);
        // setBlastResistance stores three times its argument and getBlastResistance reports a
        // fifth of that store, so the declared resistance, which is the value the game reports, is
        // stored as value * 5 / 3: 6.0 here reports 6.0, as it does on every loader.
        Float resistance = blockData().explosionResistance;
        if (resistance != null) {
            this.setBlastResistance(resistance * 5.0F / 3.0F);
        }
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
     * Whether the block declared that it is not a full opaque cube ({@link
     * GrugBlockData#seeThrough}), for the {@code Block} constructor, which asks about the block's
     * solidity before {@code blockFileId} is set, when there is no data to read yet. A missing
     * entry answers false, so the block is an ordinary cube until it is declared.
     */
    public boolean declaredSeeThrough() {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data != null && (data.seeThrough() || data.slab || data.stairs);
    }

    /** Whether the block declared set_shape, which makes it something other than a full cube. */
    public boolean declaredShape() {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data != null && data.hasShape;
    }

    /** Whether the block declared set_liquid, which the mixins answer as not solid. */
    public boolean declaredLiquid() {
        GrugBlockData data = GrugDeclarations.blockDataByFileId.get(this.blockFileId);
        return data != null && data.liquid != null;
    }

    /**
     * Whether the custom geometry is drawn flat, declared by set_flat_lighting: every face at the
     * light of the block's own position, with no per-side shade.
     */
    public boolean drawsFlatLighting() {
        return blockData().flatLighting;
    }

    /**
     * The item the block yields when it breaks: its own item, unless set_drops_nothing declared
     * that it leaves none. Both Ornithe generations skip an id of 0 in their drop loop, which is
     * what a block that drops nothing answers here.
     */
    @Override
    public int getDropItem(int metadata, Random random) {
        if (blockData().dropsNothing) {
            return 0;
        }
        return super.getDropItem(metadata, random);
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

    @Override
    public int getSprite(int side) {
        if (faceSprites != null && side >= 0 && side < faceSprites.length) {
            return faceSprites[side];
        }
        return super.getSprite(side);
    }

    /**
     * The grug sheet the face's sprite lives on, which the renderer binds before it draws that face
     * (#3035). The six face methods always pass 0 to 5, so the per-face array needs no range guard
     * beyond its own null check.
     */
    public int sheetForFace(int side) {
        return faceSheets != null ? faceSheets[side] : spriteSheet;
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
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
        return super.use(world, x, y, z, player);
    }

    /**
     * Drops what the {@code harvest} export says, on the calls that drop this block's items: a
     * player's harvest, and an explosion with the chance it gives each drop.
     */
    private void grugHarvest(World world, int x, int y, int z, float chance) {
        if (world.isMultiplayer || !GrugHarvestDrops.declared()) return;
        for (Object drop : GrugHarvestDrops.run(this.blockFileId, world, x, y, z)) {
            if (world.random.nextFloat() > chance) continue;
            ItemEntity entity =
                    new ItemEntity(
                            world,
                            x + world.random.nextFloat() * 0.7 + 0.15,
                            y + world.random.nextFloat() * 0.7 + 0.15,
                            z + world.random.nextFloat() * 0.7 + 0.15,
                            (ItemStack) drop);
            entity.pickUpDelay = 10;
            world.addEntity(entity);
        }
    }

    /** Lets the {@code break_speed} export change how fast a player mines this block. */
    @Override
    public float getMiningSpeed(PlayerEntity player) {
        float progress = super.getMiningSpeed(player);
        float speed = player.getMiningSpeed(this);
        if (progress <= 0 || speed <= 0) {
            return progress;
        }
        return (float) (progress * grugBreakSpeed(player, speed) / speed);
    }

    /** The speed the export leaves a player mining at, from the speed the game worked out. */
    public double grugBreakSpeed(PlayerEntity player, double speed) {
        return GrugBreakSpeed.run(this.blockFileId, player, speed, grugHarvestLevel(player));
    }

    /** The held pickaxe's harvest level, or -1, read off what the game lets it mine. */
    private static int grugHarvestLevel(PlayerEntity player) {
        if (player.canMineBlock(Block.OBSIDIAN)) return 3;
        if (player.canMineBlock(Block.DIAMOND_ORE)) return 2;
        if (player.canMineBlock(Block.IRON_ORE)) return 1;
        if (player.canMineBlock(Block.STONE)) return 0;
        return -1;
    }

    /** Hands one screen press to the block's {@code gui_button} export. */
    public void grugGuiButton(
            World world, int x, int y, int z, PlayerEntity player, String press, boolean shift) {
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

    /**
     * Calls the block's {@code placed} export after a player placed it. A mixin into the game's
     * block placement calls this, because Alpha has no placer callback and the two versions name
     * Beta's differently, which this shared source cannot override. A joined client's world is
     * skipped, because it only mirrors the server's and a block's {@code placed} is server logic.
     */
    public void grugPlaced(World world, int x, int y, int z, PlayerEntity placer) {
        if (world.isMultiplayer) {
            return;
        }
        // Placing has not taken the item yet, so the held stack still names the block.
        ItemStack held = placer.inventory.getSelectedItem();
        BlockEntity placed = world.getBlockEntity(x, y, z);
        if (held != null && placed instanceof GrugBlockEntity) {
            ((GrugBlockEntity) placed)
                    .outputs()
                    .setCustomName(GrugStackData.of(held).grug$customName());
        }
        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    long playerId = GrugEntities.addEntity(GrugEntityType.Player, placer);
                    ExportFns.Block_placed(blockHandle, worldId, x, y, z, playerId);
                });
    }

    /** Powers a side by the strength BlockEntity.set_redstone_output gave it (#2439). */
    @Override
    public boolean hasSignal(WorldView world, int x, int y, int z, int face) {
        // Alpha's server WorldView declares no getBlockEntity, so a World is asked as a World.
        BlockEntity entity =
                world instanceof World
                        ? ((World) world).getBlockEntity(x, y, z)
                        : world.getBlockEntity(x, y, z);
        // The face runs from the asker to this block, so the side asked is the opposite one.
        return entity instanceof GrugBlockEntity
                && ((GrugBlockEntity) entity).outputs().redstone(face ^ 1) > 0;
    }

    /** Stores the clicked face in the placed block, for a block that declared set_face_metadata. */
    @Override
    public void updateMetadataOnPlaced(World world, int x, int y, int z, int face) {
        super.updateMetadataOnPlaced(world, x, y, z, face);
        if (blockData().faceMetadata) {
            world.setBlockMetadata(x, y, z, face);
        }
    }

    @Override
    public void onRemoved(World world, int x, int y, int z) {
        GrugStaleBlockEntity.duringRemoval(() -> removeGrugBlock(world, x, y, z));
    }

    private void removeGrugBlock(World world, int x, int y, int z) {
        // Alpha has no BlockEntity removal callback, so free the grug entity here, before
        // super.onRemoved removes the tile. Otherwise it outlives its tile and a later hot reload
        // re-inits it against members Java has already collected. b1.7.3 also does this in
        // markRemoved; the call is idempotent.
        BlockEntity blockEntity = world.getBlockEntity(x, y, z);
        if (blockEntity instanceof GrugBlockEntity) {
            GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
            grugBlockEntity.destroyGrugEntity();
        }

        GrugEntities.runBlockExport(
                this.blockFileId,
                blockHandle -> {
                    long worldId = GrugEntities.addEntity(GrugEntityType.Level, world);
                    ExportFns.Block_on_break(blockHandle, worldId, x, y, z);
                });
        super.onRemoved(world, x, y, z);
    }

    @Override
    public void neighborChanged(World world, int x, int y, int z, int side) {
        BlockEntity blockEntity = world.getBlockEntity(x, y, z);
        if (blockEntity instanceof GrugBlockEntity) {
            GrugBlockEntity grugBlockEntity = (GrugBlockEntity) blockEntity;
            grugBlockEntity.notifyNeighborChanged();
        }
        super.neighborChanged(world, x, y, z, side);
    }

    @Override
    protected BlockEntity createBlockEntity() {
        return new GrugBlockEntity();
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

    /** Whether the block is a slab or a stair, declared by set_slab or set_stairs (#2439). */
    public boolean isSlabOrStairs() {
        return blockData().slab || blockData().stairs;
    }

    /** Whether {@code face} of the slab or stair with this metadata is a full solid square. */
    public boolean isSlabOrStairsSideSolid(int metadata, int face) {
        return blockData().slab
                ? GrugSlabStairs.slabSideSolid(metadata, face)
                : GrugSlabStairs.stairSideSolid(metadata, face);
    }

    /** The boxes of the slab or stair at a position, in block-local coordinates. */
    public List<GrugBox> slabOrStairsBoxes(WorldView world, int x, int y, int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        if (blockData().slab) {
            return Collections.singletonList(GrugSlabStairs.slabBox(metadata));
        }
        return GrugSlabStairs.stairBoxes(
                metadata, (dx, dz) -> stairMetadata(world, x + dx, y, z + dz));
    }

    private static int stairMetadata(WorldView world, int x, int y, int z) {
        Block block = Block.BY_ID[world.getBlock(x, y, z) & 0xFF];
        return block instanceof GrugBlock && ((GrugBlock) block).blockData().stairs
                ? world.getBlockMetadata(x, y, z)
                : -1;
    }

    /**
     * Sets the metadata of a slab or stair a player placed by a click on {@code face}. This version
     * passes no hit position, so a click on a side places the lower half.
     */
    public void grugShapePlaced(World world, int x, int y, int z, PlayerEntity placer, int face) {
        if (blockData().slab) {
            world.setBlockMetadata(x, y, z, GrugSlabStairs.slabPlacement(face, 0.5F));
        } else if (blockData().stairs) {
            world.setBlockMetadata(
                    x,
                    y,
                    z,
                    GrugSlabStairs.upsideDownBit(face, 0.5F)
                            | GrugSlabStairs.stairFacing(placer.yaw));
        }
    }

    /**
     * Joins the held slab onto a half slab of the same kind, on the clicked block or in the cell
     * the click would place into, and returns whether it did.
     */
    public boolean grugJoinSlab(ItemStack stack, World world, int x, int y, int z, int face) {
        if (!blockData().slab) {
            return false;
        }
        if (holds(world, x, y, z)
                && GrugSlabStairs.joinsClickedSlab(
                        ((WorldView) world).getBlockMetadata(x, y, z), face)) {
            return join(stack, world, x, y, z);
        }
        int[] step = GrugQuad.normal(face);
        int besideX = x + step[0];
        int besideY = y + step[1];
        int besideZ = z + step[2];
        return holds(world, besideX, besideY, besideZ)
                && ((WorldView) world).getBlockMetadata(besideX, besideY, besideZ)
                        != GrugSlabStairs.DOUBLE_SLAB
                && join(stack, world, besideX, besideY, besideZ);
    }

    private boolean holds(WorldView world, int x, int y, int z) {
        return (world.getBlock(x, y, z) & 0xFF) == this.id;
    }

    private boolean join(ItemStack stack, World world, int x, int y, int z) {
        world.setBlockMetadata(x, y, z, GrugSlabStairs.DOUBLE_SLAB);
        stack.size--;
        return true;
    }

    /** Whether {@code metadata} makes this a doubled slab. */
    public boolean isDoubleSlab(int metadata) {
        return blockData().slab && metadata == GrugSlabStairs.DOUBLE_SLAB;
    }

    /** The drop an explosion is about to make, held until {@link #onExploded} decides it. */
    private int explodedMetadata = -1;

    /** Runs the block's projectile_hit export for an arrow that touched the block at the cell. */
    public static void grugShot(World world, int x, int y, int z, boolean burning) {
        Block block = Block.BY_ID[world.getBlock(x, y, z) & 0xFF];
        if (block instanceof GrugBlock) {
            GrugBlockEvents.projectileHit(((GrugBlock) block).blockFileId, world, x, y, z, burning);
        }
    }

    /**
     * Alpha's explosion drops at a chance below one, empties the cell and then calls this, so a
     * block that ran its exploded export drops nothing and any other drops now.
     */
    @Override
    public void onExploded(World world, int x, int y, int z) {
        super.onExploded(world, x, y, z);
        int metadata = explodedMetadata;
        explodedMetadata = -1;
        if (!GrugBlockEvents.exploded(blockFileId, world, x, y, z) && metadata >= 0) {
            grugDrop(world, x, y, z, metadata, 0.3F);
        }
    }

    /** A doubled slab drops the two it was made of. */
    @Override
    public void dropItems(World world, int x, int y, int z, int metadata, float chance) {
        if (chance < 1.0F && GrugBlockEvents.declared("exploded")) {
            explodedMetadata = metadata;
            return;
        }
        grugDrop(world, x, y, z, metadata, chance);
    }

    private void grugDrop(World world, int x, int y, int z, int metadata, float chance) {
        super.dropItems(world, x, y, z, metadata, chance);
        grugHarvest(world, x, y, z, chance);
        if (isDoubleSlab(metadata)) {
            super.dropItems(world, x, y, z, metadata, chance);
        }
    }

    /**
     * The boxes the script declared, or null when the block never declared a shape. One call per
     * query, and only for a block that called set_shape.
     */
    private GrugShape shapeAt(World world, int x, int y, int z) {
        if (isSlabOrStairs()) {
            return new GrugShape(slabOrStairsBoxes(world, x, y, z), Collections.emptyList());
        }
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
    public void addCollisions(World world, int x, int y, int z, Box area, ArrayList boxes) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            super.addCollisions(world, x, y, z, area, boxes);
            return;
        }

        for (GrugBox box : shape.collision()) {
            Box collisionBox =
                    Box.fromPool(
                            x + box.x1(),
                            y + box.y1(),
                            z + box.z1(),
                            x + box.x2(),
                            y + box.y2(),
                            z + box.z2());
            if (area.intersects(collisionBox)) {
                boxes.add(collisionBox);
            }
        }
    }

    /**
     * The box the game targets and outlines, which is the one box around every selection box the
     * shape declared: this version's game can only target a single box.
     */
    @Override
    public Box getOutlineShape(World world, int x, int y, int z) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.getOutlineShape(world, x, y, z);
        }
        return union(x, y, z, shape.selection());
    }

    /**
     * The box the game targets and outlines at one position, read without asking the {@code Block}
     * class for its outline method: a dedicated server's {@code Block} has no such method, so a
     * test that asks the server what a player would target has to reach this block's own answer. It
     * is the same box {@link #getOutlineShape} returns, and for a block that declared no shape it
     * is the block's own bounds, which is what the inherited method answers.
     */
    public Box selectionBox(World world, int x, int y, int z) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return Box.fromPool(
                    x + this.minX,
                    y + this.minY,
                    z + this.minZ,
                    x + this.maxX,
                    y + this.maxY,
                    z + this.maxZ);
        }
        return union(x, y, z, shape.selection());
    }

    /**
     * The same box, for the callers that ask a block for one collision box instead of its list, and
     * the one {@link #addCollisions} answers for when a version asks a block for its shape.
     */
    @Override
    public Box getCollisionShape(World world, int x, int y, int z) {
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.getCollisionShape(world, x, y, z);
        }
        return union(x, y, z, shape.collision());
    }

    /**
     * Clips the ray against the same single box the game outlines, which is the box the reference
     * targets: a click on the part of the block that box does not cover misses the pipe. The
     * inherited method clips against whatever bounds the block last set, which this version's
     * render and collision passes both change, so it cannot be used as it is.
     */
    @Override
    public HitResult rayTrace(World world, int x, int y, int z, Vec3d start, Vec3d end) {
        if (blockData().untargetable) {
            return null;
        }
        GrugShape shape = shapeAt(world, x, y, z);
        if (shape == null) {
            return super.rayTrace(world, x, y, z, start, end);
        }

        // This version keeps one shape on the shared Block instance, so it goes back to the full
        // cube afterwards or the next block of this type is ray traced against this one's box.
        Box box = union(x, y, z, shape.selection());
        // A shape with no selection box, such as a liquid's, is targeted by nothing.
        if (box == null) {
            return null;
        }
        this.setShape(
                (float) (box.minX - x),
                (float) (box.minY - y),
                (float) (box.minZ - z),
                (float) (box.maxX - x),
                (float) (box.maxY - y),
                (float) (box.maxZ - z));
        try {
            return super.rayTrace(world, x, y, z, start, end);
        } finally {
            this.setShape(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    /**
     * The one box around every box of {@code boxes}, in world coordinates, or null when there are
     * none. A shape may declare a selection box and no collision box, and this version says "no
     * collision" with a null box. A pooled box is handed back, as the game expects from the methods
     * this answers for, so the caller has to read it before it asks for another box.
     */
    private static Box union(int x, int y, int z, List<GrugBox> boxes) {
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
        return Box.fromPool(x + minX, y + minY, z + minZ, x + maxX, y + maxY, z + maxZ);
    }
}
