package net.grug.minecraft.forge125;

import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.forge125.block.entity.GrugBlockEntity;
import net.minecraft.src.Block;
import net.minecraft.src.EntityItem;
import net.minecraft.src.Item;
import net.minecraft.src.ItemBlock;
import net.minecraft.src.TileEntity;
import net.minecraft.src.World;

/**
 * 1.2.5's AE2 world operations (#2439). Redstone is on or off in this version, so a signal is 0 or
 * 15 except a wire, which answers its own strength, and a grug block, which answers what it set.
 */
final class Grug125WorldAccess implements GrugWorldAccess {
    /** The offset of each face, 0 down, 1 up, 2 north, 3 south, 4 west and 5 east. */
    private static final int[][] FACES = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    private final Grug125Adapter adapter;

    Grug125WorldAccess(Grug125Adapter adapter) {
        this.adapter = adapter;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    private static Block blockAt(World world, int x, int y, int z) {
        return Block.blocksList[world.getBlockId(x, y, z)];
    }

    /** The block an item places, or null for an item that is not a block's. */
    private static Block blockOf(Object item) {
        return item instanceof ItemBlock ? Block.blocksList[((Item) item).shiftedIndex] : null;
    }

    @Override
    public boolean isPlainOpaqueBlock(Object item) {
        Block block = blockOf(item);
        return block != null
                && block.isOpaqueCube()
                && !block.getTickRandomly()
                && !block.hasTileEntity();
    }

    @Override
    public String itemBlock(Object item, int damage) {
        Block block = blockOf(item);
        return block == null ? "" : Grug125Adapter.blockName(block.blockID);
    }

    @Override
    public void breakBlock(Object level, double x, double y, double z) {
        // The game's own break, drops and hooks included, which the test call makes too.
        adapter.breakBlockForTest(level, x, y, z);
    }

    @Override
    public double blockHardness(Object level, double x, double y, double z) {
        World world = (World) level;
        Block block = blockAt(world, floor(x), floor(y), floor(z));
        return block == null
                ? 0.0
                : block.getHardness(world.getBlockMetadata(floor(x), floor(y), floor(z)));
    }

    @Override
    public double explosionResistance(Object level, double x, double y, double z) {
        Block block = blockAt((World) level, floor(x), floor(y), floor(z));
        return block == null ? 0.0 : block.getExplosionResistance(null);
    }

    @Override
    public int blockMetadata(Object level, double x, double y, double z) {
        return ((World) level).getBlockMetadata(floor(x), floor(y), floor(z));
    }

    @Override
    public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
        ((World) level).setBlockMetadataWithNotify(floor(x), floor(y), floor(z), metadata);
    }

    @Override
    public boolean swapInBlock(Object level, double x, double y, double z, String name) {
        int id = adapter.swapBlockId(name);
        if (id < 0) {
            return false;
        }
        World world = (World) level;
        // The entity goes first, so the block being replaced has nothing left to drop.
        world.removeBlockTileEntity(floor(x), floor(y), floor(z));
        world.setBlock(floor(x), floor(y), floor(z), id);
        world.markBlockNeedsUpdate(floor(x), floor(y), floor(z));
        adapter.oweBlock(world, floor(x), floor(y), floor(z));
        return true;
    }

    @Override
    public int groundLevel(Object level) {
        return ((World) level).worldProvider.getAverageGroundLevel();
    }

    @Override
    public int height(Object level, double x, double z) {
        return ((World) level).getHeightValue(floor(x), floor(z));
    }

    @Override
    public Object itemEntityAt(
            Object level, double x, double y, double z, double radius, int index) {
        int left = index;
        for (Object entity : ((World) level).loadedEntityList) {
            if (entity instanceof EntityItem) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (dx * dx + dy * dy + dz * dz <= radius * radius && left-- == 0) {
                    return item;
                }
            }
        }
        return null;
    }

    @Override
    public Object player(Object level, String name) {
        return ((World) level).getPlayerEntityByName(name);
    }

    /** The signal the block at the position gives the neighbor on its face. */
    private static int output(World world, int x, int y, int z, int face) {
        TileEntity tile = world.getBlockTileEntity(x, y, z);
        if (tile instanceof GrugBlockEntity) {
            return ((GrugBlockEntity) tile).outputs().redstone(face);
        }
        // The game asks by the side from the asker to the emitter, the opposite face.
        if (!world.isBlockIndirectlyProvidingPowerTo(x, y, z, face ^ 1)) {
            return 0;
        }
        return world.getBlockId(x, y, z) == Block.redstoneWire.blockID
                ? world.getBlockMetadata(x, y, z)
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
        return ((World) level).isBlockSolidOnSide(floor(x), floor(y), floor(z), face);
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
