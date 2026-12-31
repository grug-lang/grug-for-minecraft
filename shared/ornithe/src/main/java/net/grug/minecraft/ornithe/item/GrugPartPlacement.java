package net.grug.minecraft.ornithe.item;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.ModLoaderAdapter;
import net.grug.minecraft.grug.GrugBlockData;
import net.grug.minecraft.grug.GrugBlockUse;
import net.grug.minecraft.grug.GrugDeclarations;
import net.grug.minecraft.grug.GrugItemData;
import net.grug.minecraft.ornithe.OrnitheWorldAccess;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** ItemInitContext.set_part_host: a click with a part item places its host block (#2439). */
public final class GrugPartPlacement {
    private static final int[][] FACES = {
        {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}
    };

    private GrugPartPlacement() {}

    static boolean place(
            long itemFileId, World world, PlayerEntity player, int x, int y, int z, int face) {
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
            PlayerEntity player,
            int cellX,
            int cellY,
            int cellZ,
            int useFace) {
        GrugItemData item = GrugDeclarations.itemDataByFileId.get(itemFileId);
        if (item == null || item.partHost == null) return false;

        ModLoaderAdapter adapter = GrugCore.getAdapter();
        OrnitheWorldAccess access = (OrnitheWorldAccess) adapter.worldAccess();
        if (!adapter.isBlock(world, cellX, cellY, cellZ, item.partHost)) {
            Block there = access.blockIn(world, cellX, cellY, cellZ);
            if (there != null && !replaceable(there)) return false;
            adapter.placeBlock(world, cellX, cellY, cellZ, item.partHost);
        }
        Block host = access.blockIn(world, cellX, cellY, cellZ);
        if (host == null) return false;
        GrugBlockUse.forceFace(useFace);
        try {
            host.use(world, cellX, cellY, cellZ, player);
        } finally {
            GrugBlockUse.forceFace(-1);
        }
        return true;
    }

    public static boolean replaceable(Block block) {
        if (block.material.isLiquid() || block == Block.FIRE) return true;
        if (!(block instanceof GrugBlock)) return false;
        GrugBlockData data =
                GrugDeclarations.blockDataByFileId.get(((GrugBlock) block).blockFileId);
        return data.replaceable;
    }
}
