package net.grug.minecraft.forge1122.client;

import net.grug.minecraft.core.GrugLiveContainers;
import net.grug.minecraft.forge1122.block.entity.GrugBlockEntity;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * The slot layout behind {@link GrugScreen}: a {@code Container} built from a grug GUI definition.
 *
 * <p>1.12.2 predates menu providers, so the slots are assembled by hand and the container is handed
 * straight to the screen instead of being registered with a menu type.
 *
 * <p>Both sides build one from the same layout: the server from the block entity's own inventory,
 * when {@code GUI.open} opens it for a player (#1098), and the client from the layout the server
 * sent, so the two number their slots identically. A client whose block entity has not arrived yet
 * builds it on a placeholder inventory instead, as vanilla menus do (#425).
 */
public class GrugContainer1122 extends Container {
    private final IInventory blockInventory;

    /**
     * Where the container's block entity stands, so a bar can read the copy the client holds now
     * rather than the placeholder the screen opened on (#3037).
     */
    private final World world;

    private final int blockX;
    private final int blockY;
    private final int blockZ;

    public GrugContainer1122(
            EntityPlayer player,
            IInventory blockInventory,
            GrugGuiBuilder layout,
            World world,
            int blockX,
            int blockY,
            int blockZ) {
        this.blockInventory = blockInventory;
        this.world = world;
        this.blockX = blockX;
        this.blockY = blockY;
        this.blockZ = blockZ;

        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    addSlotToContainer(
                            new Slot(
                                    blockInventory,
                                    grid.startSlot() + col + row * 3,
                                    grid.x() + col * 18,
                                    grid.y() + row * 18));
                }
            }
        }

        for (GrugGuiBuilder.CraftingResultDef result : layout.craftingResults) {
            // The result is not an inventory slot; the block entity owns a one-slot container for
            // it. Taking from that container is the same path take_crafting_result uses. A
            // placeholder has no block entity behind it, so its result slot is one of its own and
            // nothing is notified when it is taken from: the server's own take sends the item. A
            // joined client's copy does not notify either, because the hook is the block entity's
            // own work: it consumes the taken result and restocks the grid, which only the server
            // owns, and a client's unsynced neighbours would diverge with no packet to correct them
            // (#1098).
            IInventory resultInventory = resultInventoryOf(blockInventory);
            addSlotToContainer(
                    new Slot(resultInventory, 0, result.x(), result.y()) {
                        @Override
                        public boolean isItemValid(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public ItemStack onTake(EntityPlayer taker, ItemStack stack) {
                            ItemStack taken = super.onTake(taker, stack);
                            if (!taker.world.isRemote
                                    && blockInventory instanceof GrugBlockEntity) {
                                ((GrugBlockEntity) blockInventory)
                                        .notifyOutputTaken(stack.getCount());
                            }
                            return taken;
                        }
                    });
        }

        for (GrugGuiBuilder.SlotDef def : layout.slots) {
            addSlotToContainer(new Slot(blockInventory, def.slot(), def.x(), def.y()));
        }

        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlotToContainer(
                            new Slot(
                                    player.inventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(
                        new Slot(player.inventory, col, layout.hotbarX + col * 18, layout.hotbarY));
            }
        }
    }

    /**
     * The inventory the container's block slots read, which is the client's block entity when it
     * has one.
     *
     * <p>The screen opened on a placeholder while the client's block entity had not arrived yet, so
     * a bar asks this every frame and picks the real one up when it does (#3037).
     */
    public IInventory blockInventory() {
        return GrugLiveContainers.liveOr(
                world,
                () -> world.getTileEntity(new BlockPos(blockX, blockY, blockZ)),
                IInventory.class,
                blockInventory);
    }

    /**
     * Whether this container was opened on {@code inventory}, which is the block entity a saved
     * number is sent for while the container is up (#3037).
     */
    public boolean holds(Object inventory) {
        return blockInventory == inventory;
    }

    /**
     * The container the result slot reads: the block entity's own one-slot container, or a new one
     * when there is no block entity behind the layout, which is the client's placeholder (#425).
     */
    private static IInventory resultInventoryOf(IInventory blockInventory) {
        if (blockInventory instanceof GrugBlockEntity) {
            return ((GrugBlockEntity) blockInventory).getResultInventory();
        }
        return new InventoryBasic("Crafting Result", false, 1);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return blockInventory.isUsableByPlayer(player);
    }
}
