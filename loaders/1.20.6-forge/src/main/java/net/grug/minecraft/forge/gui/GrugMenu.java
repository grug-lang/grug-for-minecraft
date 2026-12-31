package net.grug.minecraft.forge.gui;

import net.grug.minecraft.core.GrugLiveContainers;
import net.grug.minecraft.forge.block.entity.GrugBlockEntity;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiLayoutCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class GrugMenu extends AbstractContainerMenu {
    private final Container blockContainer;
    public final GrugGuiBuilder layout;

    /**
     * The level and position the menu's block container is read from at the moment a bar draws.
     *
     * <p>The open packet can reach the client before the block update that places the block, so the
     * container this menu was built on can be a placeholder that the real block entity never fills.
     * A screen therefore resolves its container through {@link #blockContainer()} instead of
     * keeping the one it opened with, and the placeholder only answers while the block entity is
     * still missing (#3037).
     */
    private final Level level;

    private final BlockPos pos;

    public GrugMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInventory,
            Container blockContainer,
            GrugGuiBuilder layout,
            Level level,
            BlockPos pos) {
        super(menuType, containerId);
        this.blockContainer = blockContainer;
        this.layout = layout;
        this.level = level;
        this.pos = pos;

        // Crafting Grids
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    this.addSlot(
                            new Slot(
                                    blockContainer,
                                    grid.startSlot() + col + row * 3,
                                    grid.x() + col * 18,
                                    grid.y() + row * 18));
                }
            }
        }

        // Crafting Results
        for (GrugGuiBuilder.CraftingResultDef res : layout.craftingResults) {
            // The result is not an inventory slot; the block entity owns a one-slot container for
            // it. Taking from that container is the same path take_crafting_result uses.
            Container resultContainer =
                    blockContainer instanceof GrugBlockEntity blockEntity
                            ? blockEntity.getResultContainer()
                            : new SimpleContainer(1);
            this.addSlot(
                    new Slot(resultContainer, 0, res.x(), res.y()) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return false;
                        }

                        @Override
                        public void onTake(Player player, ItemStack stack) {
                            super.onTake(player, stack);
                            if (blockContainer instanceof GrugBlockEntity blockEntity) {
                                blockEntity.notifyOutputTaken(stack.getCount());
                            }
                        }
                    });
        }

        // Plain Slots
        for (GrugGuiBuilder.SlotDef def : layout.slots) {
            this.addSlot(new Slot(blockContainer, def.slot(), def.x(), def.y()));
        }

        // Player Inventory
        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    this.addSlot(
                            new Slot(
                                    playerInventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                this.addSlot(
                        new Slot(playerInventory, col, layout.hotbarX + col * 18, layout.hotbarY));
            }
        }
    }

    /**
     * The container the client's copy of the menu reads its slots from.
     *
     * <p>The open packet can reach the client before the block update that places the block, when a
     * block is placed and used in the same server tick. The client then has no block entity yet, so
     * the menu is built on a placeholder container, as vanilla menus do, and the content packet
     * fills the slots. See #425.
     */
    public static Container clientContainer(BlockEntity blockEntity, GrugGuiBuilder layout) {
        if (blockEntity instanceof Container container) {
            return container;
        }
        int size = 0;
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            size = Math.max(size, grid.startSlot() + 9);
        }
        for (GrugGuiBuilder.SlotDef slot : layout.slots) {
            size = Math.max(size, slot.slot() + 1);
        }
        return new SimpleContainer(size);
    }

    /**
     * The container the menu's block slots read, which is the client's block entity when it has
     * one.
     *
     * <p>The menu is built on the container it was opened with, which on a joined client whose
     * block entity had not arrived yet is a placeholder. A bar reads this answer every frame, so
     * the real block entity is picked up as soon as the client holds it (#3037).
     */
    public Container blockContainer() {
        return GrugLiveContainers.liveOr(
                level, () -> level.getBlockEntity(pos), Container.class, blockContainer);
    }

    /**
     * Whether this menu was opened on {@code container}, which is the block entity a saved number
     * is sent for while the menu is up (#3037).
     */
    public boolean holds(Object container) {
        return blockContainer == container;
    }

    /**
     * Whether a player on this server has a grug menu open on {@code blockEntity}, which is the
     * other reason a saved number is visible to a client besides a per-frame draw (#3037).
     *
     * <p>The menu holds the block entity it was opened on, so a closed menu (the player is back on
     * its own inventory) answers false and a screen that closed itself is never counted. A client
     * has no player list, so only a server asks this.
     */
    public static boolean anyOpenOn(GrugBlockEntity blockEntity) {
        if (!(blockEntity.getLevel() instanceof ServerLevel level)) {
            return false;
        }
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers()) {
            if (player.containerMenu instanceof GrugMenu menu && menu.holds(blockEntity)) {
                return true;
            }
        }
        return false;
    }

    public static void writeMenuData(FriendlyByteBuf buf, BlockPos pos, GrugGuiBuilder builder) {
        buf.writeBlockPos(pos);
        buf.writeUtf(
                builder.texturePath != null ? builder.texturePath : "",
                GrugGuiLayoutCodec.MAX_TEXT);
        buf.writeBoolean(builder.hasPlayerInventory);
        buf.writeInt(builder.playerInvX);
        buf.writeInt(builder.playerInvY);
        buf.writeInt(builder.hotbarX);
        buf.writeInt(builder.hotbarY);

        buf.writeInt(builder.craftingGrids.size());
        for (GrugGuiBuilder.CraftingGridDef def : builder.craftingGrids) {
            buf.writeInt(def.startSlot());
            buf.writeInt(def.x());
            buf.writeInt(def.y());
        }

        buf.writeInt(builder.craftingResults.size());
        for (GrugGuiBuilder.CraftingResultDef def : builder.craftingResults) {
            buf.writeInt(def.x());
            buf.writeInt(def.y());
        }

        buf.writeInt(builder.slots.size());
        for (GrugGuiBuilder.SlotDef def : builder.slots) {
            buf.writeInt(def.slot());
            buf.writeInt(def.x());
            buf.writeInt(def.y());
        }

        buf.writeInt(builder.progressBars.size());
        for (GrugGuiBuilder.ProgressBarDef def : builder.progressBars) {
            buf.writeUtf(def.savedNumber(), GrugGuiLayoutCodec.MAX_TEXT);
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.width());
            buf.writeInt(def.height());
            buf.writeInt(def.u());
            buf.writeInt(def.v());
        }

        buf.writeInt(builder.liquidGauges.size());
        for (GrugGuiBuilder.LiquidGaugeDef def : builder.liquidGauges) {
            buf.writeUtf(def.savedNumber());
            buf.writeUtf(def.savedLiquid());
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.height());
        }

        buf.writeInt(builder.images.size());
        for (GrugGuiBuilder.ImageDef def : builder.images) {
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.u());
            buf.writeInt(def.v());
            buf.writeInt(def.width());
            buf.writeInt(def.height());
        }

        buf.writeInt(builder.texts.size());
        for (GrugGuiBuilder.TextDef def : builder.texts) {
            buf.writeUtf(def.text(), GrugGuiLayoutCodec.MAX_TEXT);
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.color());
        }

        buf.writeInt(builder.width);
        buf.writeInt(builder.height);
        buf.writeInt(builder.rects.size());
        for (GrugGuiBuilder.RectDef def : builder.rects) {
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.width());
            buf.writeInt(def.height());
            buf.writeInt(def.color());
        }
        buf.writeInt(builder.labels.size());
        for (GrugGuiBuilder.LabelDef def : builder.labels) {
            buf.writeUtf(def.text(), GrugGuiLayoutCodec.MAX_TEXT);
            buf.writeInt(def.x());
            buf.writeInt(def.y());
            buf.writeInt(def.color());
            buf.writeFloat(def.align());
            buf.writeFloat(def.scale());
            buf.writeInt(def.maxWidth());
        }
    }

    public static GrugGuiBuilder readBuilder(FriendlyByteBuf buf) {
        GrugGuiBuilder b = new GrugGuiBuilder(buf.readUtf(GrugGuiLayoutCodec.MAX_TEXT));
        b.hasPlayerInventory = buf.readBoolean();
        b.playerInvX = buf.readInt();
        b.playerInvY = buf.readInt();
        b.hotbarX = buf.readInt();
        b.hotbarY = buf.readInt();

        int grids = buf.readInt();
        for (int i = 0; i < grids; i++) {
            b.craftingGrids.add(
                    new GrugGuiBuilder.CraftingGridDef(
                            buf.readInt(), buf.readInt(), buf.readInt()));
        }

        int results = buf.readInt();
        for (int i = 0; i < results; i++) {
            b.craftingResults.add(
                    new GrugGuiBuilder.CraftingResultDef(buf.readInt(), buf.readInt()));
        }

        int slots = buf.readInt();
        for (int i = 0; i < slots; i++) {
            b.slots.add(new GrugGuiBuilder.SlotDef(buf.readInt(), buf.readInt(), buf.readInt()));
        }

        int bars = buf.readInt();
        for (int i = 0; i < bars; i++) {
            b.progressBars.add(
                    new GrugGuiBuilder.ProgressBarDef(
                            buf.readUtf(GrugGuiLayoutCodec.MAX_TEXT),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt()));
        }

        int gauges = buf.readInt();
        for (int i = 0; i < gauges; i++) {
            b.liquidGauges.add(
                    new GrugGuiBuilder.LiquidGaugeDef(
                            buf.readUtf(),
                            buf.readUtf(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt()));
        }

        int images = buf.readInt();
        for (int i = 0; i < images; i++) {
            b.images.add(
                    new GrugGuiBuilder.ImageDef(
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt()));
        }

        int texts = buf.readInt();
        for (int i = 0; i < texts; i++) {
            b.texts.add(
                    new GrugGuiBuilder.TextDef(
                            buf.readUtf(GrugGuiLayoutCodec.MAX_TEXT),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt()));
        }

        b.width = buf.readInt();
        b.height = buf.readInt();
        int rects = buf.readInt();
        for (int i = 0; i < rects; i++) {
            b.rects.add(
                    new GrugGuiBuilder.RectDef(
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt()));
        }
        int labels = buf.readInt();
        for (int i = 0; i < labels; i++) {
            b.labels.add(
                    new GrugGuiBuilder.LabelDef(
                            buf.readUtf(GrugGuiLayoutCodec.MAX_TEXT),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readInt(),
                            buf.readFloat(),
                            buf.readFloat(),
                            buf.readInt()));
        }
        return b;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack originalStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            originalStack = stackInSlot.copy();

            int customSlotCount = this.slots.size() - 36;

            if (index >= customSlotCount) {
                // The shift-click originated from the player's own inventory
                if (index >= customSlotCount && index < customSlotCount + 27) {
                    // Main Inventory -> Hotbar
                    if (!this.moveItemStackTo(
                            stackInSlot, customSlotCount + 27, customSlotCount + 36, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index >= customSlotCount + 27 && index < customSlotCount + 36) {
                    // Hotbar -> Main Inventory
                    if (!this.moveItemStackTo(
                            stackInSlot, customSlotCount, customSlotCount + 27, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            } else {
                // The shift-click originated from the custom GUI
                if (!this.moveItemStackTo(
                        stackInSlot, customSlotCount, customSlotCount + 36, true)) {
                    return ItemStack.EMPTY;
                }
            }

            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (stackInSlot.getCount() == originalStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, stackInSlot);
        }

        return originalStack;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.blockContainer.stillValid(player);
    }
}
