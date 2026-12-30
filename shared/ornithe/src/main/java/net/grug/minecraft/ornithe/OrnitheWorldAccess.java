package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.grug.minecraft.ornithe.mixin.BlockStrengthAccess;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/**
 * The world operations both Ornithe versions share (#2439). Redstone is on or off in these
 * versions, so a signal is 0 or 15 except a wire, which answers its own strength, and a grug block,
 * which answers what it set. Neither version has a per side solidity, so a side is solid when its
 * whole block is.
 */
public abstract class OrnitheWorldAccess implements GrugWorldAccess {
    /** The offset of each face, 0 down, 1 up, 2 north, 3 south, 4 west and 5 east. */
    private static final int[][] FACES = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /** The sea level, which neither version's dimension names. */
    private static final int GROUND_LEVEL = 64;

    protected final OrnitheAdapter adapter;

    protected OrnitheWorldAccess(OrnitheAdapter adapter) {
        this.adapter = adapter;
    }

    protected abstract int blockId(World world, int x, int y, int z);

    protected abstract int metadata(World world, int x, int y, int z);

    /** Writes the metadata and tells the neighbors. */
    protected abstract void writeMetadata(World world, int x, int y, int z, int metadata);

    protected abstract boolean opaque(Block block);

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    /** The block in the cell, or null for air. */
    public Block blockIn(World world, int x, int y, int z) {
        // Alpha has a Block at id 0, so air is answered as no block.
        int id = blockId(world, x, y, z);
        return id == 0 ? null : Block.BY_ID[id];
    }

    private Block blockAt(World world, double x, double y, double z) {
        return blockIn(world, floor(x), floor(y), floor(z));
    }

    /** The block an item places, or null for an item that is not a block's. */
    private static Block blockOf(Object item) {
        if (item instanceof Block) {
            return (Block) item;
        }
        // A block's item has the block's own id.
        int id = ((Item) item).id;
        return id < Block.BY_ID.length ? Block.BY_ID[id] : null;
    }

    @Override
    public boolean isPlainOpaqueBlock(Object item) {
        Block block = blockOf(item);
        return block != null
                && opaque(block)
                && !Block.TICKS_RANDOMLY[block.id]
                && !hasEntity(block);
    }

    /** Alpha gives every grug block a tile, so a grug block answers from what it declared. */
    private static boolean hasEntity(Block block) {
        if (!(block instanceof GrugBlock)) {
            return Block.HAS_BLOCK_ENTITY[block.id];
        }
        GrugBlock grug = (GrugBlock) block;
        return grug.getEntityFileId() != Grug.INVALID_GRUG_FILE_ID
                || grug.declaredShape()
                || grug.drawsCustomGeometry();
    }

    @Override
    public String itemBlock(Object item, int damage) {
        Block block = blockOf(item);
        return block == null ? "" : adapter.blockName(block.id);
    }

    @Override
    public void breakBlock(Object level, double x, double y, double z) {
        // The game's own break, drops and hooks included, which the test call makes too.
        adapter.breakBlockForTest(level, x, y, z);
    }

    @Override
    public double blockHardness(Object level, double x, double y, double z) {
        Block block = blockAt((World) level, x, y, z);
        return block == null ? 0.0 : ((BlockStrengthAccess) block).grug$miningTime();
    }

    @Override
    public double explosionResistance(Object level, double x, double y, double z) {
        Block block = blockAt((World) level, x, y, z);
        return block == null ? 0.0 : block.getBlastResistance(null);
    }

    @Override
    public int blockMetadata(Object level, double x, double y, double z) {
        return metadata((World) level, floor(x), floor(y), floor(z));
    }

    @Override
    public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
        writeMetadata((World) level, floor(x), floor(y), floor(z), metadata);
    }

    @Override
    public boolean swapInBlock(Object level, double x, double y, double z, String name) {
        int id = adapter.swapBlockId(name);
        if (id < 0) {
            return false;
        }
        World world = (World) level;
        // The entity goes first, so the block being replaced has nothing left to drop.
        world.removeBlockEntity(floor(x), floor(y), floor(z));
        world.setBlock(floor(x), floor(y), floor(z), id);
        adapter.oweBlock(world, floor(x), floor(y), floor(z));
        return true;
    }

    @Override
    public int groundLevel(Object level) {
        return GROUND_LEVEL;
    }

    @Override
    public int height(Object level, double x, double z) {
        return ((World) level).getHeight(floor(x), floor(z));
    }

    @Override
    public Object itemEntityAt(
            Object level, double x, double y, double z, double radius, int index) {
        int left = index;
        Box box = Box.of(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object entity : ((World) level).getEntitiesOfType(ItemEntity.class, box)) {
            ItemEntity item = (ItemEntity) entity;
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            // A discarded item stays listed until the world's next entity update.
            if (!item.removed && dx * dx + dy * dy + dz * dz <= radius * radius && left-- == 0) {
                return item;
            }
        }
        return null;
    }

    @Override
    public Object player(Object level, String name) {
        for (Object player : ((World) level).players) {
            if (name.equals(((PlayerEntity) player).name)) {
                return player;
            }
        }
        return null;
    }

    /** The signal the block at the position gives the neighbor on its face. */
    private int output(World world, int x, int y, int z, int face) {
        BlockEntity entity = world.getBlockEntity(x, y, z);
        if (entity instanceof GrugBlockEntity) {
            return ((GrugBlockEntity) entity).outputs().redstone(face);
        }
        // The game asks by the side from the asker to the emitter, the opposite face.
        if (!world.hasSignal(x, y, z, face ^ 1)) {
            return 0;
        }
        return blockId(world, x, y, z) == Block.REDSTONE_WIRE.id ? metadata(world, x, y, z) : 15;
    }

    @Override
    public int redstoneOutput(Object level, double x, double y, double z, int face) {
        return output((World) level, floor(x), floor(y), floor(z), face);
    }

    @Override
    public boolean isSideSolid(Object level, double x, double y, double z, int face) {
        Block block = blockAt((World) level, x, y, z);
        if (block instanceof GrugBlock && ((GrugBlock) block).isSlabOrStairs()) {
            int metadata = metadata((World) level, floor(x), floor(y), floor(z));
            return ((GrugBlock) block).isSlabOrStairsSideSolid(metadata, face);
        }
        return block != null && opaque(block);
    }

    @Override
    public void setLight(Object blockEntity, int light) {
        ((GrugBlockEntity) blockEntity).setLight(light);
    }

    @Override
    public void setRedstoneOutput(Object blockEntity, int face, int strength) {
        ((GrugBlockEntity) blockEntity).setRedstoneOutput(face, strength);
    }
}
