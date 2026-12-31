package net.grug.minecraft.forge1710;

import net.grug.minecraft.core.GrugWorldAccess;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityTNTPrimed;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.DamageSource;
import net.minecraft.world.World;

/**
 * 1.7.10's AE2 world operations (#2439). The jar this loader compiles against has none of Forge's
 * additions, so a face's solidity is the vanilla answer: a whole cube on every face, and whatever
 * carries a torch on top.
 */
final class GrugWorldAccess1710 implements GrugWorldAccess {
    private final Forge1710Adapter adapter;

    GrugWorldAccess1710(Forge1710Adapter adapter) {
        this.adapter = adapter;
    }

    private static int floor(double value) {
        return (int) Math.floor(value);
    }

    @Override
    public boolean isPlainOpaqueBlock(Object item) {
        Block block = Block.getBlockFromItem((Item) item);
        return block != null
                && block != Blocks.air
                && block.isOpaqueCube()
                && !block.getTickRandomly()
                && !(block instanceof ITileEntityProvider);
    }

    @Override
    public String itemBlock(Object item, int damage) {
        Block block = Block.getBlockFromItem((Item) item);
        return block == null || block == Blocks.air ? "" : Forge1710Adapter.blockName(block);
    }

    @Override
    public void breakBlock(Object level, double x, double y, double z) {
        World world = (World) level;
        world.breakBlock(floor(x), floor(y), floor(z), true);
        adapter.oweBlock(world, floor(x), floor(y), floor(z));
    }

    @Override
    public double blockHardness(Object level, double x, double y, double z) {
        World world = (World) level;
        return world.getBlock(floor(x), floor(y), floor(z))
                .getBlockHardness(world, floor(x), floor(y), floor(z));
    }

    @Override
    public double explosionResistance(Object level, double x, double y, double z) {
        Block block = ((World) level).getBlock(floor(x), floor(y), floor(z));
        return block == Blocks.air ? 0.0 : block.getExplosionResistance(null);
    }

    @Override
    public int blockMetadata(Object level, double x, double y, double z) {
        return ((World) level).getBlockMetadata(floor(x), floor(y), floor(z));
    }

    @Override
    public void setBlockMetadata(Object level, double x, double y, double z, int metadata) {
        ((World) level).setBlockMetadataWithNotify(floor(x), floor(y), floor(z), metadata, 3);
    }

    @Override
    public boolean swapInBlock(Object level, double x, double y, double z, String name) {
        Block block = Forge1710Adapter.resolveBlock(name);
        if (block == null) {
            return false;
        }
        World world = (World) level;
        // The entity goes first, so the block being replaced has nothing left to drop.
        world.removeTileEntity(floor(x), floor(y), floor(z));
        world.setBlock(floor(x), floor(y), floor(z), block, 0, 2);
        adapter.oweBlock(world, floor(x), floor(y), floor(z));
        return true;
    }

    @Override
    public int groundLevel(Object level) {
        return ((World) level).provider.getAverageGroundLevel();
    }

    @Override
    public int height(Object level, double x, double z) {
        return ((World) level).getHeightValue(floor(x), floor(z));
    }

    @Override
    public Object itemEntityAt(
            Object level, double x, double y, double z, double radius, int index) {
        int left = index;
        for (EntityItem item : itemEntities((World) level, x, y, z, radius)) {
            if (left-- == 0) {
                return item;
            }
        }
        return null;
    }

    /** The item entities within the radius, in the order the world keeps them. */
    static java.util.List<EntityItem> itemEntities(
            World world, double x, double y, double z, double radius) {
        java.util.List<EntityItem> found = new java.util.ArrayList<>();
        for (Object entity : world.loadedEntityList) {
            if (entity instanceof EntityItem) {
                EntityItem item = (EntityItem) entity;
                double dx = item.posX - x;
                double dy = item.posY - y;
                double dz = item.posZ - z;
                if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                    found.add(item);
                }
            }
        }
        return found;
    }

    @Override
    public Object player(Object level, String name) {
        EntityPlayer player = ((World) level).getPlayerEntityByName(name);
        return player;
    }

    @Override
    public int redstoneOutput(Object level, double x, double y, double z, int face) {
        World world = (World) level;
        // The game asks by the side from the asker to the emitter, the opposite face.
        return world.getBlock(floor(x), floor(y), floor(z))
                .isProvidingWeakPower(world, floor(x), floor(y), floor(z), face ^ 1);
    }

    @Override
    public boolean isSideSolid(Object level, double x, double y, double z, int face) {
        World world = (World) level;
        Block block = world.getBlock(floor(x), floor(y), floor(z));
        if (face == 1 && World.doesBlockHaveSolidTopSurface(world, floor(x), floor(y), floor(z))) {
            return true;
        }
        return block.getMaterial().isOpaque() && block.renderAsNormalBlock();
    }

    @Override
    public void setLight(Object blockEntity, int light) {
        ((GrugBlockEntity) blockEntity).setLight(light);
    }

    @Override
    public void setRedstoneOutput(Object blockEntity, int face, int strength) {
        ((GrugBlockEntity) blockEntity).setRedstoneOutput(face, strength);
    }

    @Override
    public int light(Object level, double x, double y, double z) {
        return ((World) level).getBlockLightValue(floor(x), floor(y), floor(z));
    }

    @Override
    public int lightOpacity(Object level, double x, double y, double z) {
        return ((World) level).getBlock(floor(x), floor(y), floor(z)).getLightOpacity();
    }

    @Override
    public boolean rainingAt(Object level, double x, double y, double z) {
        return ((World) level).isRainingAt(floor(x), floor(y), floor(z));
    }

    @Override
    public int entityCountInChunk(Object level, double x, double z) {
        int count = 0;
        for (Object candidate : ((World) level).loadedEntityList) {
            Entity entity = (Entity) candidate;
            if (!entity.isDead
                    && floor(entity.posX) >> 4 == floor(x) >> 4
                    && floor(entity.posZ) >> 4 == floor(z) >> 4) {
                count++;
            }
        }
        return count;
    }

    @Override
    public void damageEntities(
            Object level, double x, double y, double z, double radius, double amount) {
        AxisAlignedBB box =
                AxisAlignedBB.getBoundingBox(
                        x - radius, y - radius, z - radius, x + radius, y + radius, z + radius);
        for (Object mob : ((World) level).getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            ((EntityLivingBase) mob).attackEntityFrom(DamageSource.magic, (float) amount);
        }
    }

    @Override
    public boolean primeTnt(Object level, double x, double y, double z, int fuse) {
        World world = (World) level;
        if (world.getBlock(floor(x), floor(y), floor(z)) != Blocks.tnt) {
            return false;
        }
        world.setBlockToAir(floor(x), floor(y), floor(z));
        EntityTNTPrimed tnt =
                new EntityTNTPrimed(world, floor(x) + 0.5, floor(y) + 0.5, floor(z) + 0.5, null);
        tnt.fuse = fuse;
        world.spawnEntityInWorld(tnt);
        return true;
    }

    @Override
    public boolean playSound(
            Object level, double x, double y, double z, String path, float volume, float pitch) {
        ((World) level).playSoundEffect(x, y, z, oldSound(path), volume, pitch);
        return true;
    }

    /** 1.7.10's name for a sound a mod names by its current id. */
    private static String oldSound(String path) {
        switch (path) {
            case "block.chest.open":
                return "random.chestopen";
            case "block.chest.close":
                return "random.chestclosed";
            case "block.gravel.step":
                return "step.gravel";
            case "block.stone.place":
                return "step.stone";
            case "entity.generic.explode":
                return "random.explode";
            case "entity.tnt.primed":
                return "game.tnt.primed";
            case "item.flintandsteel.use":
                return "fire.ignite";
            default:
                return path;
        }
    }
}
