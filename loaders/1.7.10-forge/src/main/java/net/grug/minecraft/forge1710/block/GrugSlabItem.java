package net.grug.minecraft.forge1710.block;

import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugSlabStairs;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * The item of a set_slab block: using it on the free half of the same slab, or into a cell that
 * already holds a half of it, joins the two into a full block, as the game's ItemSlab does.
 */
public final class GrugSlabItem extends ItemBlock {
    private final Block slab;

    public GrugSlabItem(Block slab) {
        super(slab);
        this.slab = slab;
    }

    @Override
    public boolean onItemUse(
            ItemStack stack,
            EntityPlayer player,
            World world,
            int x,
            int y,
            int z,
            int side,
            float hitX,
            float hitY,
            float hitZ) {
        if (stack.stackSize > 0 && player.canPlayerEdit(x, y, z, side, stack)) {
            if (world.getBlock(x, y, z) == slab
                    && GrugSlabStairs.joinsClickedSlab(world.getBlockMetadata(x, y, z), side)) {
                return join(stack, world, x, y, z);
            }
            int[] cell = beside(x, y, z, side);
            if (holdsHalf(world, cell[0], cell[1], cell[2])) {
                return join(stack, world, cell[0], cell[1], cell[2]);
            }
        }
        return super.onItemUse(stack, player, world, x, y, z, side, hitX, hitY, hitZ);
    }

    /** The client's check before it sends the use, which has to allow a join too. */
    @Override
    public boolean func_150936_a(
            World world, int x, int y, int z, int side, EntityPlayer player, ItemStack stack) {
        if (world.getBlock(x, y, z) == slab
                && GrugSlabStairs.joinsClickedSlab(world.getBlockMetadata(x, y, z), side)) {
            return true;
        }
        int[] cell = beside(x, y, z, side);
        return holdsHalf(world, cell[0], cell[1], cell[2])
                || super.func_150936_a(world, x, y, z, side, player, stack);
    }

    private boolean holdsHalf(World world, int x, int y, int z) {
        return world.getBlock(x, y, z) == slab
                && world.getBlockMetadata(x, y, z) != GrugSlabStairs.DOUBLE_SLAB;
    }

    private boolean join(ItemStack stack, World world, int x, int y, int z) {
        if (world.setBlockMetadataWithNotify(x, y, z, GrugSlabStairs.DOUBLE_SLAB, 3)) {
            world.playSoundEffect(
                    x + 0.5,
                    y + 0.5,
                    z + 0.5,
                    slab.stepSound.getPlaceSound(),
                    (slab.stepSound.getVolume() + 1.0F) / 2.0F,
                    slab.stepSound.getFrequency() * 0.8F);
            stack.stackSize--;
        }
        return true;
    }

    /** The cell the clicked side looks into. */
    @GrugGenerated("the six sides the game numbers")
    private static int[] beside(int x, int y, int z, int side) {
        int[][] steps = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
        return new int[] {x + steps[side][0], y + steps[side][1], z + steps[side][2]};
    }
}
