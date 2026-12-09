package net.grug.minecraft.ornithe.gui;

import net.grug.minecraft.core.GrugLiveContainers;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** Slot layout for a grug GUI, built from the `GrugGuiBuilder` a mod filled in. */
public class GrugMenu extends InventoryMenu {
    private final Inventory blockInventory;
    private final int customSlotCount;
    private final boolean hasPlayerSlots;

    /**
     * The world and position the block inventory is read from when a bar draws, which is what lets
     * a screen opened on a placeholder pick the client's block entity up once it arrives (#3037).
     */
    private final World world;

    private final int blockX;
    private final int blockY;
    private final int blockZ;

    public GrugMenu(
            PlayerEntity player,
            Inventory blockInventory,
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
                    this.addSlot(
                            new InventorySlot(
                                    blockInventory,
                                    grid.startSlot() + col + row * 3,
                                    grid.x() + col * 18,
                                    grid.y() + row * 18));
                }
            }
        }

        for (GrugGuiBuilder.CraftingResultDef res : layout.craftingResults) {
            // The result is not an inventory slot; the block entity owns a one-slot container for
            // it. Taking from that container is the same path take_crafting_result uses. A
            // placeholder has no block entity behind it, so its result slot is one of its own and
            // nothing is notified when it is taken from: the server's own take sends the item. A
            // joined client's copy does not notify either, because the hook is the block entity's
            // own work: it consumes the taken result and restocks the grid, which only the server
            // owns, and a client's unsynchronised neighbours would diverge with no packet to
            // correct them (#1098).
            Inventory resultInventory =
                    blockInventory instanceof GrugBlockEntity
                            ? ((GrugBlockEntity) blockInventory).getResultInventory()
                            : new SimpleInventory("Crafting Result", 1);
            this.addSlot(
                    new InventorySlot(resultInventory, 0, res.x(), res.y()) {
                        @Override
                        public boolean isItemAllowed(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public void onItemRemoved(ItemStack stack) {
                            super.onItemRemoved(stack);
                            if (!player.world.isMultiplayer
                                    && blockInventory instanceof GrugBlockEntity) {
                                ((GrugBlockEntity) blockInventory)
                                        .notifyOutputTaken(stack != null ? stack.size : 0);
                            }
                        }
                    });
        }

        for (GrugGuiBuilder.SlotDef def : layout.slots) {
            this.addSlot(new InventorySlot(blockInventory, def.slot(), def.x(), def.y()));
        }

        this.customSlotCount = this.slots.size();
        this.hasPlayerSlots = layout.hasPlayerInventory;

        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    this.addSlot(
                            new InventorySlot(
                                    player.inventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                this.addSlot(
                        new InventorySlot(
                                player.inventory, col, layout.hotbarX + col * 18, layout.hotbarY));
            }
        }
    }

    @Override
    public boolean isValid(PlayerEntity player) {
        return this.blockInventory.isValid(player);
    }

    /**
     * The inventory the menu's block slots read, which is the client's block entity when it has
     * one.
     *
     * <p>The screen was built on a placeholder when the client's block entity had not arrived yet,
     * so a bar asks this every frame and picks the real one up when it does (#3037).
     */
    public Inventory blockInventory() {
        return GrugLiveContainers.liveOr(
                world,
                () -> world.getBlockEntity(blockX, blockY, blockZ),
                Inventory.class,
                blockInventory);
    }

    /**
     * Whether this menu was opened on {@code inventory}, which is the block entity a saved number
     * is sent for while the menu is up (#3037).
     */
    public boolean holds(Object inventory) {
        return blockInventory == inventory;
    }

    @Override
    public ItemStack quickMoveItem(int index) {
        if (!this.hasPlayerSlots) {
            return null;
        }

        ItemStack original = null;
        InventorySlot slot = this.getSlot(index);

        if (slot != null && slot.hasItem()) {
            ItemStack inSlot = slot.getItem();
            original = inSlot.copy();

            // The player's 27 main slots come first, then the 9 hotbar slots
            int start = this.customSlotCount;
            if (index >= start) {
                if (index < start + 27) {
                    this.moveItem(inSlot, start + 27, start + 36, false);
                } else {
                    this.moveItem(inSlot, start, start + 27, false);
                }
            } else {
                this.moveItem(inSlot, start, start + 36, true);
            }

            if (inSlot.size == 0) {
                slot.setItem(null);
            } else {
                slot.markDirty();
            }

            // Nothing was moved
            if (inSlot.size == original.size) {
                return null;
            }

            slot.onItemRemoved(inSlot);
        }

        return original;
    }
}
