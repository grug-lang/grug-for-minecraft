package net.grug.minecraft.stationapi.gui;

import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.stationapi.block.entity.GrugBlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;

public class GrugScreenHandler extends ScreenHandler {
    private final Inventory blockInventory;

    public GrugScreenHandler(PlayerEntity player, Inventory blockInventory, GrugGuiBuilder layout) {
        this.blockInventory = blockInventory;

        // Crafting Grids (Standard Slots)
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    this.addSlot(
                            new Slot(
                                    blockInventory,
                                    grid.startSlot() + col + row * 3,
                                    grid.x() + col * 18,
                                    grid.y() + row * 18));
                }
            }
        }

        // Crafting Results
        for (GrugGuiBuilder.CraftingResultDef res : layout.craftingResults) {
            // The result is not an inventory slot; the block entity owns a one-slot container for
            // it. Taking from that container is the same path take_crafting_result uses. The client
            // copy is built on a placeholder when the block entity has not arrived, so the result
            // container is one too. See #428.
            Inventory resultInventory =
                    blockInventory instanceof GrugBlockEntity grugBlockEntity
                            ? grugBlockEntity.getResultInventory()
                            : new SimpleInventory("Crafting Result", 1);
            this.addSlot(
                    new Slot(resultInventory, 0, res.x(), res.y()) {
                        @Override
                        public boolean canInsert(ItemStack stack) {
                            return false; // Prevent player from inserting manually
                        }

                        @Override
                        public void onTakeItem(ItemStack stack) {
                            super.onTakeItem(stack);
                            // The hook consumes the taken result and restocks the grid, which only
                            // the server owns: a client's unsynchronised neighbours would diverge
                            // with no packet to correct them, and the server's own click already
                            // sends the item (#1098).
                            if (!player.world.isRemote
                                    && blockInventory instanceof GrugBlockEntity grugBlockEntity) {
                                grugBlockEntity.notifyOutputTaken(stack != null ? stack.count : 0);
                            }
                        }
                    });
        }

        // Player Inventory
        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    this.addSlot(
                            new Slot(
                                    player.inventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                this.addSlot(
                        new Slot(player.inventory, col, layout.hotbarX + col * 18, layout.hotbarY));
            }
        }
    }

    @Override
    public ItemStack quickMove(int index) {
        ItemStack originalStack = null;
        Slot slot = (Slot) this.slots.get(index);

        if (slot != null && slot.hasStack()) {
            ItemStack stackInSlot = slot.getStack();
            originalStack = stackInSlot.copy();

            // The player's inventory (27 main + 9 hotbar) is always the last 36 slots we
            // added
            int customSlotCount = this.slots.size() - 36;

            if (index >= customSlotCount) {
                // The shift-click originated from the player's own inventory
                if (index >= customSlotCount && index < customSlotCount + 27) {
                    // Main Inventory -> Hotbar
                    this.insertItem(stackInSlot, customSlotCount + 27, customSlotCount + 36, false);
                } else if (index >= customSlotCount + 27 && index < customSlotCount + 36) {
                    // Hotbar -> Main Inventory
                    this.insertItem(stackInSlot, customSlotCount, customSlotCount + 27, false);
                }
            } else {
                // The shift-click originated from the custom GUI (e.g., the crafting output
                // slot)
                // Attempt to push it into the player's inventory (hotbar first, then main)
                this.insertItem(stackInSlot, customSlotCount, customSlotCount + 36, true);
            }

            // Standard boilerplate to update the slot after items have been moved
            if (stackInSlot.count == 0) {
                slot.setStack(null);
            } else {
                slot.markDirty();
            }

            // If the count didn't change, nothing was moved
            if (stackInSlot.count == originalStack.count) {
                return null;
            }

            slot.onTakeItem(stackInSlot);
        }

        return originalStack;
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        boolean diagUse = this.blockInventory.canPlayerUse(player);
        System.out.println(
                "[GRUG CI] diag canUse: handler "
                        + this.syncId
                        + " use? "
                        + diagUse
                        + " player "
                        + player.x
                        + ","
                        + player.y
                        + ","
                        + player.z
                        + " block "
                        + ((net.grug.minecraft.stationapi.block.entity.GrugBlockEntity)
                                        this.blockInventory)
                                .getPosForDiag());
        return diagUse;
    }
}
