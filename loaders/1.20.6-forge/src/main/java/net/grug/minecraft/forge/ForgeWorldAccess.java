package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.forge.block.GrugFacedBlock;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * The world operations (#2439). This version keeps a variant in the block state, so the metadata is
 * the face of a faced grug block, the half of a slab and the facing of stairs, and 0 for every
 * other block, whose colours are blocks of their own here.
 */
final class ForgeWorldAccess implements GrugWorldAccess {
    /** The stairs facings in the order of their metadata. */
    private static final Direction[] STAIRS = {
        Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH
    };

    private final ForgeAdapter adapter;

    ForgeWorldAccess(ForgeAdapter adapter) {
        this.adapter = adapter;
    }

    private static BlockPos pos(double x, double y, double z) {
        return BlockPos.containing(x, y, z);
    }

    private static BlockState state(Object level, double x, double y, double z) {
        return ((Level) level).getBlockState(pos(x, y, z));
    }

    @Override
    public boolean isPlainOpaqueBlock(Object item) {
        Block block = Block.byItem((Item) item);
        BlockState state = block.defaultBlockState();
        return block != Blocks.AIR
                && state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)
                && !state.isRandomlyTicking()
                && !(block instanceof EntityBlock);
    }

    @Override
    public String itemBlock(Object item, int damage) {
        Block block = Block.byItem((Item) item);
        return block == Blocks.AIR ? "" : BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    @Override
    public void breakBlock(Object level, double x, double y, double z) {
        // The game's own break, drops and hooks included, which the test call makes too.
        adapter.breakBlockForTest(level, x, y, z);
    }

    @Override
    public double blockHardness(Object level, double x, double y, double z) {
        return state(level, x, y, z).getDestroySpeed((Level) level, pos(x, y, z));
    }

    @Override
    public double explosionResistance(Object level, double x, double y, double z) {
        return state(level, x, y, z).getBlock().getExplosionResistance();
    }

    @Override
    public int blockMetadata(Object level, double x, double y, double z) {
        BlockState state = state(level, x, y, z);
        if (state.getBlock() instanceof GrugFacedBlock) {
            return state.getValue(GrugFacedBlock.FACE).get3DDataValue();
        }
        if (state.getBlock() instanceof SlabBlock) {
            SlabType type = state.getValue(SlabBlock.TYPE);
            return type == SlabType.BOTTOM ? 0 : type == SlabType.TOP ? 1 : 2;
        }
        if (state.getBlock() instanceof StairBlock) {
            int facing = 0;
            while (STAIRS[facing] != state.getValue(StairBlock.FACING)) {
                facing++;
            }
            return state.getValue(StairBlock.HALF) == Half.TOP ? facing + 4 : facing;
        }
        return 0;
    }

    @Override
    public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
        BlockState state = state(level, x, y, z);
        BlockState next = state;
        if (state.getBlock() instanceof GrugFacedBlock && metadata < 6) {
            next = state.setValue(GrugFacedBlock.FACE, Direction.from3DDataValue(metadata));
        } else if (state.getBlock() instanceof SlabBlock && metadata < 3) {
            SlabType[] types = {SlabType.BOTTOM, SlabType.TOP, SlabType.DOUBLE};
            next = state.setValue(SlabBlock.TYPE, types[metadata]);
        } else if (state.getBlock() instanceof StairBlock && metadata < 8) {
            next =
                    state.setValue(StairBlock.FACING, STAIRS[metadata % 4])
                            .setValue(StairBlock.HALF, metadata < 4 ? Half.BOTTOM : Half.TOP);
        }
        ((Level) level).setBlock(pos(x, y, z), next, Block.UPDATE_ALL);
    }

    @Override
    public boolean swapInBlock(Object level, double x, double y, double z, String name) {
        Block block = adapter.swapBlock(name);
        if (block == null) {
            return false;
        }
        Level world = (Level) level;
        BlockPos pos = pos(x, y, z);
        // The entity goes first, so the block being replaced has nothing left to drop.
        world.removeBlockEntity(pos);
        world.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS);
        adapter.oweBlock(world, pos);
        return true;
    }

    @Override
    public int groundLevel(Object level) {
        return ((Level) level).getSeaLevel();
    }

    @Override
    public int height(Object level, double x, double z) {
        BlockPos pos = pos(x, 0, z);
        return ((Level) level).getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
    }

    @Override
    public Object itemEntityAt(
            Object level, double x, double y, double z, double radius, int index) {
        int left = index;
        AABB box = new AABB(x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (ItemEntity item : ((Level) level).getEntitiesOfClass(ItemEntity.class, box)) {
            if (item.distanceToSqr(x, y, z) <= radius * radius && left-- == 0) {
                return item;
            }
        }
        return null;
    }

    @Override
    public Object player(Object level, String name) {
        for (Player player : ((Level) level).players()) {
            if (name.equals(player.getGameProfile().getName())) {
                return player;
            }
        }
        return null;
    }

    @Override
    public int redstoneOutput(Object level, double x, double y, double z, int face) {
        // The game asks by the side from the asker to the emitter, the opposite face.
        return state(level, x, y, z)
                .getSignal(
                        (Level) level, pos(x, y, z), Direction.from3DDataValue(face).getOpposite());
    }

    @Override
    public int redstoneSignal(Object level, double x, double y, double z) {
        return ((Level) level).getBestNeighborSignal(pos(x, y, z));
    }

    @Override
    public boolean isSideSolid(Object level, double x, double y, double z, int face) {
        return state(level, x, y, z)
                .isFaceSturdy((Level) level, pos(x, y, z), Direction.from3DDataValue(face));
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
