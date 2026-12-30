package net.grug.minecraft.ornithe.item;

import net.grug.minecraft.grug.GrugItemUse;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class GrugItem extends Item {
    public final long itemFileId;

    /** The grug item sheet {@link #sprite} lives on, which the renderer binds (#3035). */
    public int sheet;

    public GrugItem(int id, long itemFileId) {
        super(id);
        this.itemFileId = itemFileId;
    }

    /** A click on a block runs the item's {@code use}, which keeps the game from placing it. */
    @Override
    public boolean useOn(
            ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        return GrugItemUse.useOnBlock(itemFileId, world, player, stack, x, y, z, face)
                || GrugPartPlacement.place(itemFileId, world, player, x, y, z, face);
    }

    /** The click a test makes at the air, false for an item that exports no {@code use}. */
    public boolean useInAir(ItemStack stack, World world, PlayerEntity player) {
        return GrugItemUse.useInAir(itemFileId, world, player, stack);
    }

    /** A click at the air, whose held stack the export may have replaced. */
    @Override
    public ItemStack startUsing(ItemStack stack, World world, PlayerEntity player) {
        GrugItemUse.useInAir(itemFileId, world, player, stack);
        ItemStack held = player.inventory.getSelectedItem();
        return held == null ? stack : held;
    }
}
