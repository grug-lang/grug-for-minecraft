package net.grug.minecraft.forge1710.client;

import io.netty.buffer.Unpooled;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLiveContainers;
import net.grug.minecraft.forge1710.block.GrugBlock;
import net.grug.minecraft.forge1710.block.entity.GrugBlockEntity;
import net.grug.minecraft.forge1710.control.GrugChannel1710;
import net.grug.minecraft.grug.Grug;
import net.grug.minecraft.grug.GrugItemScreens;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.grug.GrugStore;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.gui.GrugGuiWidgets;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * The slot layout behind {@link GrugScreen}: a {@code Container} built from a grug GUI definition.
 *
 * <p>1.7.10 predates menu providers, so the slots are assembled by hand and the container is handed
 * straight to the screen instead of being registered with a menu type.
 *
 * <p>Both sides build one from the same layout: the server from the block entity's own inventory,
 * when {@code GUI.open} opens it for a player (#1098), and the client from the layout the server
 * sent, so the two number their slots identically. A client whose block entity has not arrived yet
 * builds it on a placeholder inventory instead, as vanilla menus do (#425).
 */
public class GrugContainer1710 extends Container {
    private final IInventory blockInventory;

    /**
     * Where the container's block entity stands, so a bar can read the copy the client holds now
     * rather than the placeholder the screen opened on (#3037).
     */
    private final World world;

    private final int blockX;
    private final int blockY;
    private final int blockZ;

    private final EntityPlayer player;

    final GrugGuiBuilder layout;

    /** Set on a joined client's container of an item's screen, which holds no stack of its own. */
    boolean itemScreenSent;

    /** The server ticks since the ticker last pressed. */
    private int tickerAge;

    /** The view rows last sent, so that only a change is sent again. */
    private String sentViews = "";

    public GrugContainer1710(
            EntityPlayer player,
            IInventory blockInventory,
            GrugGuiBuilder layout,
            World world,
            int blockX,
            int blockY,
            int blockZ) {
        this.player = player;
        this.layout = layout;
        this.blockInventory = blockInventory;
        this.world = world;
        this.blockX = blockX;
        this.blockY = blockY;
        this.blockZ = blockZ;

        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    addSlotToContainer(
                            new GrugSlot(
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
                        public void onPickupFromSlot(EntityPlayer taker, ItemStack stack) {
                            super.onPickupFromSlot(taker, stack);
                            if (!player.worldObj.isRemote
                                    && blockInventory instanceof GrugBlockEntity) {
                                ((GrugBlockEntity) blockInventory)
                                        .notifyOutputTaken(stack != null ? stack.stackSize : 0);
                            }
                        }
                    });
        }

        for (GrugGuiBuilder.SlotDef def : layout.slots) {
            addSlotToContainer(new GrugSlot(blockInventory, def.slot(), def.x(), def.y()));
        }

        for (GrugGuiBuilder.BoundSlotDef def : layout.boundSlots) {
            // A joined client's copy of the layout names no data, so it draws what the server
            // sends.
            IInventory bound =
                    def.store == null && def.blockEntity == null
                            ? new InventoryBasic("Grug Slot", false, 1)
                            : new GrugBoundInventory1710(def);
            addSlotToContainer(new GrugSlot(bound, 0, def.x, def.y));
        }

        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlotToContainer(
                            new GrugSlot(
                                    player.inventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlotToContainer(
                        new GrugSlot(
                                player.inventory, col, layout.hotbarX + col * 18, layout.hotbarY));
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
                () -> world.getTileEntity(blockX, blockY, blockZ),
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
        return isItemScreen() || blockInventory.isUseableByPlayer(player);
    }

    /** Whether this is the screen {@code GUI.open_item} showed. */
    public boolean isItemScreen() {
        return layout.itemStack != null || itemScreenSent;
    }

    /**
     * The press a shift press on {@code slot} makes instead of the game's move, or null: only a
     * player slot holding a stack has one, and only when the layout names a button for it.
     */
    String shiftPress(Slot slot) {
        String name = layout.widgets.shiftClickButton;
        if (name.length() == 0
                || slot == null
                || slot.inventory != player.inventory
                || !slot.getHasStack()
                || !(slot instanceof GrugSlot)
                || locked((GrugSlot) slot)) {
            return null;
        }
        return name + ":" + ((GrugSlot) slot).index;
    }

    /** Whether the slot is the one holding the screen's own stack, which takes no clicks. */
    private boolean locked(GrugSlot slot) {
        return isItemScreen()
                && slot.inventory == player.inventory
                && slot.index == player.inventory.currentItem;
    }

    /** Hands one press on this screen to the item or the block that owns it, on the server. */
    public void press(String press, boolean shift) {
        if (GrugItemView.applyWheel(layout.widgets.views, press)) {
            return;
        }
        if (layout.itemStack != null) {
            GrugItemScreens.press(player.worldObj, player, layout.itemStack, press, shift);
        } else if (world.getBlock(blockX, blockY, blockZ) instanceof GrugBlock) {
            ((GrugBlock) world.getBlock(blockX, blockY, blockZ))
                    .grugGuiButton(world, blockX, blockY, blockZ, player, press, shift);
        }
    }

    public java.util.List<GrugItemView> views() {
        return layout.widgets.views;
    }

    /** Reads every view's list again, where this side holds the data. */
    public void refreshViews() {
        for (GrugItemView view : layout.widgets.views) {
            view.refresh(GrugCore.getAdapter()::itemName);
        }
    }

    @Override
    public void detectAndSendChanges() {
        super.detectAndSendChanges();
        if (player.worldObj.isRemote || player.openContainer != this) {
            return;
        }
        if (layout.itemStack != null && lostItem()) {
            ((EntityPlayerMP) player).closeScreen();
            return;
        }
        GrugGuiWidgets widgets = layout.widgets;
        if (widgets.tickerName.length() > 0 && ++tickerAge >= widgets.tickerTicks) {
            tickerAge = 0;
            press(widgets.tickerName + ":", false);
        }
        if (!widgets.views.isEmpty() && MinecraftServer.getServer().isDedicatedServer()) {
            sendViews();
        }
    }

    private boolean lostItem() {
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack == layout.itemStack) {
                return false;
            }
        }
        return player.inventory.getItemStack() != layout.itemStack;
    }

    private void sendViews() {
        refreshViews();
        StringBuilder signature = new StringBuilder();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(GrugScreenMessages1710.VIEWS);
            out.writeInt(windowId);
            out.writeInt(layout.widgets.views.size());
            for (GrugItemView view : layout.widgets.views) {
                out.writeInt(view.scroll);
                out.writeInt(view.rows.size());
                signature.append(view.scroll).append(';');
                for (GrugItemView.Row row : view.rows) {
                    out.writeUTF(row.itemName);
                    out.writeInt(row.damage);
                    out.writeDouble(row.count);
                    signature.append(row.itemName).append(',').append(row.damage);
                    signature.append(',').append(row.count).append(';');
                }
            }
        } catch (IOException e) {
            throw Grug.fatal("cannot write a screen's views", e);
        }
        if (signature.toString().equals(sentViews)) {
            return;
        }
        sentViews = signature.toString();
        ((EntityPlayerMP) player)
                .playerNetServerHandler.sendPacket(
                        new S3FPacketCustomPayload(
                                GrugChannel1710.SCREEN,
                                Unpooled.wrappedBuffer(bytes.toByteArray())));
    }

    /** Takes the view rows a server sent to a joined client. */
    void readViews(DataInputStream in) throws IOException {
        int views = in.readInt();
        for (int i = 0; i < views; i++) {
            int scroll = in.readInt();
            int count = in.readInt();
            List<GrugItemView.Row> rows = new ArrayList<GrugItemView.Row>();
            for (int row = 0; row < count; row++) {
                rows.add(new GrugItemView.Row(in.readUTF(), in.readInt(), in.readDouble()));
            }
            if (i < layout.widgets.views.size()) {
                layout.widgets.views.get(i).scroll = scroll;
                layout.widgets.views.get(i).rows = rows;
            }
        }
    }

    @Override
    public void onContainerClosed(EntityPlayer closing) {
        super.onContainerClosed(closing);
        if (!closing.worldObj.isRemote && layout.itemStack != null && !redrawn) {
            GrugItemScreens.closed(closing.worldObj, closing, layout.itemStack);
        }
    }

    /** Set on a container a new one of the same item replaces, which did not close. */
    public boolean redrawn;

    /** A slot with the layout's filters, limits and locked stack. */
    private final class GrugSlot extends Slot {
        /** The index in the inventory, which the game keeps to itself. */
        final int index;

        GrugSlot(IInventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
            this.index = index;
        }

        @Override
        public boolean isItemValid(ItemStack stack) {
            if (locked(this)) return false;
            if (inventory instanceof GrugBoundInventory1710) {
                return acceptsBound(((GrugBoundInventory1710) inventory).def, stack);
            }
            if (inventory != GrugContainer1710.this.blockInventory
                    || layout.widgets.filters.isEmpty()) {
                return super.isItemValid(stack);
            }
            return layout.widgets.accepts(
                    index,
                    filterItem(stack),
                    other -> {
                        ItemStack held =
                                GrugContainer1710.this.blockInventory.getStackInSlot(other);
                        return held == null ? null : filterItem(held);
                    },
                    other -> {
                        ItemStack held =
                                GrugContainer1710.this.blockInventory.getStackInSlot(other);
                        return held == null ? 0 : held.stackSize;
                    });
        }

        @Override
        public int getSlotStackLimit() {
            int most = super.getSlotStackLimit();
            if (inventory instanceof GrugBoundInventory1710) {
                GrugGuiBuilder.BoundSlotDef def = ((GrugBoundInventory1710) inventory).def;
                if (def.kind == GrugGuiBuilder.BoundSlotDef.STACK) return 1;
                return def.kind == GrugGuiBuilder.BoundSlotDef.ITEM
                        ? layout.widgets.limit(def.index, most)
                        : most;
            }
            return inventory == GrugContainer1710.this.blockInventory
                    ? layout.widgets.limit(index, most)
                    : most;
        }

        @Override
        public boolean canTakeStack(EntityPlayer taker) {
            return !locked(this) && super.canTakeStack(taker);
        }
    }

    /** A stack's item as a filter keeps it: a filter built from a block's name holds the block. */
    private static Object filterItem(ItemStack stack) {
        return GrugCore.getAdapter().canonicalItem(stack.getItem());
    }

    /** A record holds no data of a stack's own, so a slot kept in one takes no stack with any. */
    private boolean acceptsBound(GrugGuiBuilder.BoundSlotDef def, ItemStack stack) {
        Object item = filterItem(stack);
        if (def.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            return item == def.accepts;
        }
        if (!GrugStore.sameData(GrugCore.getAdapter().stacks().dataId(stack), null)) {
            return false;
        }
        if (def.kind == GrugGuiBuilder.BoundSlotDef.STACK) {
            return layout.stackFilters.isEmpty() || layout.stackFilters.contains(item);
        }
        return layout.widgets.accepts(
                def.index,
                item,
                index -> {
                    Object[] held = heldByItemSlot(index);
                    return held == null ? null : GrugCore.getAdapter().canonicalItem(held[0]);
                },
                index -> {
                    Object[] held = heldByItemSlot(index);
                    return held == null ? 0 : (Double) held[2];
                });
    }

    private Object[] heldByItemSlot(int index) {
        for (GrugGuiBuilder.BoundSlotDef def : layout.boundSlots) {
            if (def.kind == GrugGuiBuilder.BoundSlotDef.ITEM && def.index == index) {
                return ((GrugStore) def.store).slotAt(def.key, index);
            }
        }
        return null;
    }
}
