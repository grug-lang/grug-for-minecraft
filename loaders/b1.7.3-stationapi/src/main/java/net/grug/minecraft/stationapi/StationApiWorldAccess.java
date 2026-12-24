package net.grug.minecraft.stationapi;

import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.modificationstation.stationapi.api.item.BlockItemForm;

/**
 * The world operations (#2439). Redstone is on or off in this version, so a signal is 0 or 15
 * except a wire, which answers its own strength, and a grug block, which answers what it set. There
 * is no per side solidity, so a side is solid when its whole block is.
 */
public final class StationApiWorldAccess implements GrugWorldAccess {
    /** The offset of each face, 0 down, 1 up, 2 north, 3 south, 4 west and 5 east. */
    private static final int[][] FACES = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    /** The sea level, which this version's dimension does not name. */
    private static final int GROUND_LEVEL = 64;

    private final StationApiAdapter adapter;

    StationApiWorldAccess(StationApiAdapter adapter) {
        this.adapter = adapter;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static Block blockAt(Object level, double x, double y, double z) {
        return Block.BLOCKS[((World) level).getBlockId(floor(x), floor(y), floor(z))];
    }

    /** The block an item places, or null for an item that is not a block's. */
    private static Block blockOf(Object item) {
        return (Item) item instanceof BlockItemForm form ? form.getBlock() : null;
    }

    @Override
    public boolean isPlainOpaqueBlock(Object item) {
        Block block = blockOf(item);
        return block != null
                && block.isOpaque()
                && !Block.BLOCKS_RANDOM_TICK[block.id]
                && !Block.BLOCKS_WITH_ENTITY[block.id];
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
        Block block = blockAt(level, x, y, z);
        return block == null ? 0.0 : block.getHardness();
    }

    @Override
    public double explosionResistance(Object level, double x, double y, double z) {
        Block block = blockAt(level, x, y, z);
        return block == null ? 0.0 : block.getBlastResistance(null);
    }

    @Override
    public int blockMetadata(Object level, double x, double y, double z) {
        return ((World) level).getBlockMeta(floor(x), floor(y), floor(z));
    }

    @Override
    public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
        ((World) level).setBlockMeta(floor(x), floor(y), floor(z), metadata);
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
        return ((World) level).getTopY(floor(x), floor(z));
    }

    @Override
    public Object itemEntityAt(
            Object level, double x, double y, double z, double radius, int index) {
        int left = index;
        Box box =
                Box.create(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object entity : ((World) level).collectEntitiesByClass(ItemEntity.class, box)) {
            ItemEntity item = (ItemEntity) entity;
            double dx = item.x - x;
            double dy = item.y - y;
            double dz = item.z - z;
            if (dx * dx + dy * dy + dz * dz <= radius * radius && left-- == 0) {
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
    private static int output(World world, int x, int y, int z, int face) {
        BlockEntity entity = world.getBlockEntity(x, y, z);
        if (entity instanceof GrugBlockEntity grug) {
            return grug.outputs().redstone(face);
        }
        // The game asks by the side from the asker to the emitter, the opposite face.
        if (!world.isPoweringSide(x, y, z, face ^ 1)) {
            return 0;
        }
        return world.getBlockId(x, y, z) == Block.REDSTONE_WIRE.id
                ? world.getBlockMeta(x, y, z)
                : 15;
    }

    @Override
    public int redstoneOutput(Object level, double x, double y, double z, int face) {
        return output((World) level, floor(x), floor(y), floor(z), face);
    }

    @Override
    public int redstoneSignal(Object level, double x, double y, double z) {
        int strongest = 0;
        for (int face = 0; face < 6; face++) {
            strongest =
                    Math.max(
                            strongest,
                            output(
                                    (World) level,
                                    floor(x) + FACES[face][0],
                                    floor(y) + FACES[face][1],
                                    floor(z) + FACES[face][2],
                                    face ^ 1));
        }
        return strongest;
    }

    @Override
    public boolean isSideSolid(Object level, double x, double y, double z, int face) {
        Block block = blockAt(level, x, y, z);
        return block != null && block.isOpaque();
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
