package net.grug.minecraft.forge1710.item;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemData;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.world.World;

/** ItemInitContext.set_part_host: a click with a part item places its host block (#2439). */
@GrugGenerated("placement in a real world: only a game reaches it")
public final class GrugPartPlacement {
    private static final int[][] FACES = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    private GrugPartPlacement() {}

    static boolean place(
            long itemFileId, World world, EntityPlayer player, int x, int y, int z, int face) {
        return placeInCell(
                itemFileId,
                world,
                player,
                x + FACES[face][0],
                y + FACES[face][1],
                z + FACES[face][2],
                // The face of the new cell that touches the clicked block.
                face ^ 1);
    }

    /**
     * Places the part item's host block in the cell unless it is there already, and asks its use
     * export with {@code useFace}. Answers false for an item with no part host and for a cell that
     * cannot hold one.
     */
    public static boolean placeInCell(
            long itemFileId,
            World world,
            EntityPlayer player,
            int cellX,
            int cellY,
            int cellZ,
            int useFace) {
        GrugItemData item = GrugDeclarations.itemDataByFileId.get(itemFileId);
        if (item == null || item.partHost == null) return false;

        ModLoaderAdapter adapter = GrugCore.getAdapter();
        if (!adapter.isBlock(world, cellX, cellY, cellZ, item.partHost)) {
            if (!replaceable(world.getBlock(cellX, cellY, cellZ))) return false;
            adapter.placeBlock(world, cellX, cellY, cellZ, item.partHost);
        }
        Block host = world.getBlock(cellX, cellY, cellZ);
        if (host == Blocks.air) return false;
        GrugBlockUse.forceFace(useFace);
        try {
            host.onBlockActivated(world, cellX, cellY, cellZ, player, useFace, 0.5F, 0.5F, 0.5F);
        } finally {
            GrugBlockUse.forceFace(-1);
        }
        return true;
    }

    public static boolean replaceable(Block block) {
        if (block == Blocks.air || block.getMaterial().isLiquid() || block == Blocks.fire) {
            return true;
        }
        return block instanceof GrugBlock && ((GrugBlock) block).replaceable();
    }
}
