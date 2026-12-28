package net.grug.minecraft.ornithe;

import net.grug.minecraft.core.GrugCore;
import net.grug.minecraft.core.GrugLiveContainers;
import net.grug.minecraft.core.GrugMenuClick;
import net.grug.minecraft.grug.GrugGenerated;
import net.grug.minecraft.grug.GrugItemView;
import net.grug.minecraft.gui.GrugGuiBuilder;
import net.grug.minecraft.ornithe.block.GrugBlock;
import net.grug.minecraft.ornithe.block.entity.GrugBlockEntity;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One grug GUI's slot table on Alpha, built from the same layout on the server and on the joined
 * client (#1098).
 *
 * <p>Alpha has no menu or slot class of its own: its container screen owns the slots, and a screen
 * exists only on a client. So this class holds only what both sides need, the ordered table of
 * (inventory, slot, position) the vanilla click path uses, and both sides build it from the same
 * layout with {@link #build}. That is what keeps the slot a click names the slot the other side
 * means, which is the one thing that must not drift.
 *
 * <p>The table is the one the client built before this class existed: the crafting grids in layout
 * order, then the crafting results, then the player's main inventory and its hotbar. A server's
 * {@code PlayerInventory} has no cursor item of its own, so the cursor a server-held menu applies a
 * click to lives in {@link #cursor}; the client's cursor stays where that game keeps it.
 *
 * <p>{@link #build} and {@link Slot} are measured by the coverage gate, because a singleplayer GUI
 * test reaches them through the client's screen constructor. The click algorithm, the content
 * packet's reads and the joined-client arms below are not: they need a dedicated server or a
 * server-opened screen, so each carries {@link GrugGenerated}, and what the click decides from
 * numbers and can be checked without a game is in core's {@code GrugMenuClick}.
 */
public final class GrugAlphaMenu {
    /**
     * The stack size a slot accepts. Every inventory a grug GUI binds a slot to is an ordinary
     * container, whose size is this; the a0.2.1 server's {@code Inventory} interface declares no
     * {@code getMaxStackSize}, so it cannot be asked there.
     */
    public static final int MAX_STACK_SIZE = GrugMenuClick.MAX_STACK_SIZE;

    /** One slot of the table: which inventory and index it reads, and where the screen draws it. */
    public static final class Slot {
        public final Inventory inventory;
        public final int index;
        public final int x;
        public final int y;

        /**
         * Whether this is a crafting result, which accepts nothing and tells the block entity when
         * something is taken from it.
         */
        public final boolean result;

        Slot(Inventory inventory, int index, int x, int y, boolean result) {
            this.inventory = inventory;
            this.index = index;
            this.x = x;
            this.y = y;
            this.result = result;
        }
    }

    public final List<Slot> slots = new ArrayList<>();
    public final Inventory blockInventory;
    public final PlayerInventory playerInventory;

    /**
     * The world and position the block inventory is read from when a bar draws, which is what lets
     * a screen opened on a placeholder pick the client's block entity up once it arrives (#3037).
     */
    private final net.minecraft.world.World world;

    /** The layout the table was built from, for its filtered and limited slots. */
    private GrugGuiBuilder layout;

    private final int blockX;
    private final int blockY;
    private final int blockZ;

    /** The block entity behind {@link #blockInventory}, or null for a client's placeholder. */
    public final GrugBlockEntity blockEntity;

    /** The one-slot container a crafting result is drawn from. */
    public final Inventory resultInventory;

    /** The window id the server installed this menu under, and -1 on a singleplayer client. */
    public int windowId = -1;

    /** The first window id of the screen this menu redraws; a server's clicks and presses. */
    public int firstWindowId = -1;

    /** Whether this menu is {@code old}'s screen drawn again: the same slots, size and ticker. */
    public boolean redraws(GrugAlphaMenu old) {
        return slots.size() == old.slots.size()
                && layout.width == old.layout.width
                && layout.height == old.layout.height
                && tickerVerb().equals(old.tickerVerb());
    }

    /** The name the screen's ticker presses, or empty for a screen without one. */
    public String tickerVerb() {
        return layout.widgets.tickerName;
    }

    /** The world ticks since this server's menu last pressed its ticker. */
    public int tickerAge;

    /** Whether this is a tick the ticker presses on, counting one world tick. */
    public boolean tickerDue() {
        if (tickerVerb().isEmpty() || ++tickerAge < layout.widgets.tickerTicks) {
            return false;
        }
        tickerAge = 0;
        return true;
    }

    /** Whether an item's screen outlived the stack it was opened from. */
    public boolean lostItem() {
        if (!itemScreen()) {
            return false;
        }
        for (net.minecraft.item.ItemStack stack : playerInventory.items) {
            if (stack == layout.itemStack) {
                return false;
            }
        }
        return true;
    }

    /** The layout's item views, whose rows the side that owns their data reads. */
    public List<GrugItemView> views = Collections.emptyList();

    /** Reads every view's list again, answering whether one changed. */
    public boolean refreshViews() {
        boolean changed = false;
        for (GrugItemView view : views) {
            changed |= view.refresh(GrugCore.getAdapter()::itemName);
        }
        return changed;
    }

    /** The stack a server-held menu's next click carries; a client keeps its own. */
    public ItemStack cursor = null;

    private GrugAlphaMenu(
            Inventory blockInventory,
            PlayerInventory playerInventory,
            Inventory resultInventory,
            GrugBlockEntity blockEntity,
            net.minecraft.world.World world,
            int blockX,
            int blockY,
            int blockZ) {
        this.blockInventory = blockInventory;
        this.playerInventory = playerInventory;
        this.resultInventory = resultInventory;
        this.blockEntity = blockEntity;
        this.world = world;
        this.blockX = blockX;
        this.blockY = blockY;
        this.blockZ = blockZ;
    }

    /**
     * Builds the slot table from {@code layout}. The order of the loops is the wire format: the
     * client's screen and the server's table both come from here, so neither can reorder them.
     */
    public static GrugAlphaMenu build(
            PlayerInventory playerInventory,
            Inventory blockInventory,
            GrugGuiBuilder layout,
            net.minecraft.world.World world,
            int x,
            int y,
            int z) {
        GrugAlphaMenu menu =
                new GrugAlphaMenu(
                        blockInventory,
                        playerInventory,
                        resultInventoryOf(blockInventory),
                        blockEntityOf(blockInventory),
                        world,
                        x,
                        y,
                        z);
        menu.layout = layout;
        menu.views = layout.widgets.views;

        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    menu.slots.add(
                            new Slot(
                                    blockInventory,
                                    grid.startSlot() + col + row * 3,
                                    grid.x() + col * 18,
                                    grid.y() + row * 18,
                                    false));
                }
            }
        }

        for (GrugGuiBuilder.CraftingResultDef res : layout.craftingResults) {
            menu.slots.add(new Slot(menu.resultInventory, 0, res.x(), res.y(), true));
        }

        for (GrugGuiBuilder.SlotDef def : layout.slots) {
            menu.slots.add(new Slot(blockInventory, def.slot(), def.x(), def.y(), false));
        }

        for (GrugGuiBuilder.BoundSlotDef def : layout.boundSlots) {
            // A joined client's copy of the layout names no data, so it draws what the server
            // sends.
            Inventory bound =
                    def.store == null && def.blockEntity == null
                            ? new PlaceholderInventory(1)
                            : new GrugBoundInventory(def);
            menu.slots.add(new Slot(bound, 0, def.x, def.y, false));
        }

        if (layout.hasPlayerInventory) {
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    menu.slots.add(
                            new Slot(
                                    playerInventory,
                                    col + row * 9 + 9,
                                    layout.playerInvX + col * 18,
                                    layout.playerInvY + row * 18,
                                    false));
                }
            }
            for (int col = 0; col < 9; col++) {
                menu.slots.add(
                        new Slot(
                                playerInventory,
                                col,
                                layout.hotbarX + col * 18,
                                layout.hotbarY,
                                false));
            }
        }
        return menu;
    }

    /**
     * The press a shift press on slot {@code index} makes instead of the game's move, or null: only
     * a player slot holding a stack has one, and only when the layout names a button for it.
     */
    public String shiftPress(int index) {
        String name = layout.widgets.shiftClickButton;
        if (name.isEmpty() || index < 0 || index >= slots.size()) {
            return null;
        }
        Slot slot = slots.get(index);
        return slot.inventory == playerInventory && itemOf(slot) != null && !locked(index)
                ? name + ":" + slot.index
                : null;
    }

    /** Whether this is the screen {@code GUI.open_item} showed. */
    public boolean itemScreen() {
        return layout.itemStack != null;
    }

    /** Hands one press on this screen to the item or the block that owns it. */
    public void press(PlayerEntity player, String press, boolean shift) {
        if (itemScreen()) {
            net.grug.minecraft.grug.GrugItemScreens.press(
                    world, player, layout.itemStack, press, shift);
            return;
        }
        press(blockEntity, player, press, shift);
    }

    /** Tells the item whose screen this was that it closed. */
    public void closed(PlayerEntity player) {
        if (itemScreen()) {
            net.grug.minecraft.grug.GrugItemScreens.closed(world, player, layout.itemStack);
        }
    }

    /** Whether the slot is the one holding the screen's own stack, which takes no clicks. */
    public boolean locked(int index) {
        if (!itemScreen() || index < 0 || index >= slots.size()) return false;
        Slot slot = slots.get(index);
        return slot.inventory == playerInventory && slot.index == playerInventory.selectedSlot;
    }

    /** Hands one screen press to the block at {@code entity}'s position. */
    public static void press(
            net.minecraft.block.entity.BlockEntity entity,
            PlayerEntity player,
            String press,
            boolean shift) {
        if (entity == null) {
            return;
        }
        Block block = Block.BY_ID[entity.world.getBlock(entity.x, entity.y, entity.z)];
        if (block instanceof GrugBlock) {
            ((GrugBlock) block)
                    .grugGuiButton(
                            entity.world, entity.x, entity.y, entity.z, player, press, shift);
        }
    }

    /**
     * The result inventory a menu draws its result slots from: the block entity's own, or a
     * placeholder for a joined client whose block entity has not arrived (#425).
     */
    @GrugGenerated("the placeholder arm: only a joined client whose block entity has not arrived")
    private static Inventory resultInventoryOf(Inventory blockInventory) {
        return blockInventory instanceof GrugBlockEntity
                ? ((GrugBlockEntity) blockInventory).getResultInventory()
                : new PlaceholderInventory(1);
    }

    /**
     * The block entity behind {@code blockInventory}, or null for a joined client's placeholder.
     */
    @GrugGenerated("the null arm: only a joined client whose block entity has not arrived")
    private static GrugBlockEntity blockEntityOf(Inventory blockInventory) {
        return blockInventory instanceof GrugBlockEntity ? (GrugBlockEntity) blockInventory : null;
    }

    /**
     * Applies the contents a server sent for {@code menu}: one entry per slot, in the order {@link
     * #build} makes them. The inventory writes go through {@link GrugInventoryAccess}, which is the
     * same call on both sides.
     */
    @GrugGenerated("only a server's content packet applies one: no singleplayer run reaches it")
    public static void applyContents(GrugAlphaMenu menu, ItemStack[] contents) {
        int count = Math.min(contents.length, menu.slots.size());
        for (int i = 0; i < count; i++) {
            Slot slot = menu.slots.get(i);
            GrugInventoryAccess.setItem(slot.inventory, slot.index, contents[i]);
        }
    }

    /** The stack {@code stack} holds in its slot, or null when the slot is empty. */
    @GrugGenerated("reads a slot for a server's content packet: no singleplayer run sends one")
    public static ItemStack itemOf(Slot slot) {
        return slot.inventory.getItem(slot.index);
    }

    /**
     * Applies one click of the client's screen to this menu, in the order the game's own screen
     * applies it (#1098): a slot under the pointer takes or places a stack, and a click that named
     * no slot drops the carried stack where the player is. {@code button} is 0 for a left click and
     * 1 for a right click.
     *
     * <p>The game's own handler is private to its screen and reads the client's cursor field, which
     * a server does not have, so the same decisions are written here over this menu's {@link
     * #cursor}. The branches follow {@code InventoryMenuScreen.mouseClicked} and the stack limits
     * follow what it asks an inventory and a stack for. A result slot accepts nothing, which is its
     * {@code isItemAllowed} answering false, and taking from it tells its block entity, which
     * restocks the grid.
     */
    @GrugGenerated("the server's click algorithm: a singleplayer screen uses the game's handler")
    public void click(PlayerEntity player, int index, int button) {
        if (button != 0 && button != 1) {
            return;
        }
        if (locked(index)) {
            return;
        }
        if (index < 0 || index >= slots.size()) {
            dropCursor(player, button);
            return;
        }
        Slot slot = slots.get(index);
        ItemStack inSlot = itemOf(slot);
        if (inSlot == null && cursor == null) {
            return;
        }
        int limit = limitOf(slot);
        boolean accepted = cursor == null || accepts(slot, cursor);
        if (inSlot != null && cursor == null) {
            int amount = button == 0 ? inSlot.size : (inSlot.size + 1) / 2;
            cursor = GrugInventoryAccess.removeItem(slot.inventory, slot.index, amount);
            if (inSlot.size == 0) {
                GrugInventoryAccess.setItem(slot.inventory, slot.index, null);
            }
            if (slot.result && blockEntity != null) {
                blockEntity.notifyOutputTaken(amount);
            }
        } else if (inSlot == null && cursor != null && !slot.result && accepted) {
            int amount = button == 0 ? cursor.size : 1;
            if (amount > limit) {
                amount = limit;
            }
            GrugInventoryAccess.setItem(slot.inventory, slot.index, split(cursor, amount));
            if (cursor.size == 0) {
                cursor = null;
            }
        } else if (inSlot != null && cursor != null) {
            if (!slot.result) {
                if (!accepted) {
                    return;
                }
                if (inSlot.id != cursor.id) {
                    if (cursor.size <= limit) {
                        GrugInventoryAccess.setItem(slot.inventory, slot.index, cursor);
                        cursor = inSlot;
                    }
                } else {
                    int amount =
                            GrugMenuClick.mergeAmount(
                                    button, cursor.size, inSlot.size, cursor.getMaxSize());
                    amount = Math.min(amount, limit - inSlot.size);
                    if (amount > 0) {
                        split(cursor, amount);
                        if (cursor.size == 0) {
                            cursor = null;
                        }
                        inSlot.size += amount;
                        // Written through the inventory rather than into the stack in place, so the
                        // block entity's dirty flag and its item_inserted export both run: an
                        // autocrafting table refreshes its result from that export, and Alpha's
                        // save loop skips a chunk whose block entity is not dirty.
                        GrugInventoryAccess.setItem(slot.inventory, slot.index, inSlot);
                    }
                }
            } else if (inSlot.id == cursor.id && cursor.getMaxSize() > 1) {
                int amount = inSlot.size;
                if (amount > 0 && amount + cursor.size <= cursor.getMaxSize()) {
                    cursor.size += amount;
                    split(inSlot, amount);
                    GrugInventoryAccess.setItem(
                            slot.inventory, slot.index, inSlot.size == 0 ? null : inSlot);
                    if (blockEntity != null) {
                        blockEntity.notifyOutputTaken(amount);
                    }
                }
            }
        }
    }

    /** The most {@code slot} holds: only a block inventory slot can be limited. */
    private int limitOf(Slot slot) {
        GrugGuiBuilder.BoundSlotDef bound = boundOf(slot);
        if (bound != null) {
            if (bound.kind == GrugGuiBuilder.BoundSlotDef.STACK) return 1;
            return bound.kind == GrugGuiBuilder.BoundSlotDef.ITEM
                    ? layout.widgets.limit(bound.index, MAX_STACK_SIZE)
                    : MAX_STACK_SIZE;
        }
        return slot.inventory == blockInventory && !slot.result
                ? layout.widgets.limit(slot.index, MAX_STACK_SIZE)
                : MAX_STACK_SIZE;
    }

    private static GrugGuiBuilder.BoundSlotDef boundOf(Slot slot) {
        return slot.inventory instanceof GrugBoundInventory
                ? ((GrugBoundInventory) slot.inventory).def
                : null;
    }

    /** Whether {@code slot}'s filters take {@code stack}; only a block inventory slot has any. */
    private boolean accepts(Slot slot, ItemStack stack) {
        GrugGuiBuilder.BoundSlotDef bound = boundOf(slot);
        if (bound != null) {
            return acceptsBound(bound, stack);
        }
        if (slot.inventory != blockInventory || slot.result || layout.widgets.filters.isEmpty()) {
            return true;
        }
        return layout.widgets.accepts(
                slot.index,
                filterItem(stack),
                index -> {
                    ItemStack held = blockInventory.getItem(index);
                    return held == null ? null : filterItem(held);
                },
                index -> {
                    ItemStack held = blockInventory.getItem(index);
                    return held == null ? 0 : held.size;
                });
    }

    /** A stack's item as a filter keeps it: a filter built from a block's name holds the block. */
    private static Object filterItem(ItemStack stack) {
        return GrugCore.getAdapter().canonicalItem(GrugCore.getAdapter().getStackItem(stack));
    }

    /** A record holds no data of a stack's own, so a slot kept in one takes no stack with any. */
    private boolean acceptsBound(GrugGuiBuilder.BoundSlotDef bound, ItemStack stack) {
        Object item = filterItem(stack);
        if (bound.kind == GrugGuiBuilder.BoundSlotDef.BLOCK) {
            return item == bound.accepts;
        }
        String data = GrugCore.getAdapter().stacks().dataId(stack);
        if (!net.grug.minecraft.grug.GrugStore.sameData(data, null)) {
            return false;
        }
        if (bound.kind == GrugGuiBuilder.BoundSlotDef.STACK) {
            return layout.stackFilters.isEmpty() || layout.stackFilters.contains(item);
        }
        return layout.widgets.accepts(
                bound.index,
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
                return ((net.grug.minecraft.grug.GrugStore) def.store).slotAt(def.key, index);
            }
        }
        return null;
    }

    /**
     * Drops the carried stack where the player is, which the game's screen does for a click outside
     * the panel: a left click drops the whole stack and a right click one item (#1098).
     */
    @GrugGenerated("the click algorithm's outside-panel arm: no singleplayer run reaches it")
    private void dropCursor(PlayerEntity player, int button) {
        if (cursor == null) {
            return;
        }
        if (button == 0) {
            player.dropItem(cursor);
            cursor = null;
        } else {
            player.dropItem(split(cursor, 1));
            if (cursor.size == 0) {
                cursor = null;
            }
        }
    }

    /**
     * Takes {@code amount} off {@code stack} and returns them as a new stack. The a0.2.1 server's
     * {@code ItemStack} declares no {@code split}, so a call to it throws a {@code
     * NoSuchMethodError} there; the fields exist on both sides.
     */
    @GrugGenerated("the click algorithm's stack math: no singleplayer run reaches it")
    private static ItemStack split(ItemStack stack, int amount) {
        ItemStack removed =
                GrugStackData.copy(stack, new ItemStack(stack.id, amount, stack.metadata));
        stack.size -= amount;
        return GrugStackData.copy(stack, removed);
    }

    /**
     * A client's stand-in for an inventory of {@code size} when its block entity has not arrived
     * yet (#425). The contents come from the server's content packet either way, and a click that
     * changes them is the server's, so a placeholder changes nothing the script can observe.
     */
    @GrugGenerated("a placeholder for a block entity that has not arrived on a joined client")
    public static final class PlaceholderInventory implements Inventory {
        private final ItemStack[] items;

        public PlaceholderInventory(int size) {
            items = new ItemStack[size];
        }

        @Override
        public int getSize() {
            return items.length;
        }

        @Override
        public ItemStack getItem(int slot) {
            return slot >= 0 && slot < items.length ? items[slot] : null;
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            if (slot < 0 || slot >= items.length || items[slot] == null) return null;
            ItemStack stack = items[slot];
            if (stack.size <= amount) {
                items[slot] = null;
                return stack;
            }
            ItemStack removed =
                    GrugStackData.copy(stack, new ItemStack(stack.id, amount, stack.metadata));
            stack.size -= amount;
            return removed;
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            if (slot >= 0 && slot < items.length) items[slot] = stack;
        }

        @Override
        public String getInventoryName() {
            return "Grug Inventory";
        }

        @Override
        public int getMaxStackSize() {
            return MAX_STACK_SIZE;
        }

        @Override
        public void markDirty() {}
    }

    /**
     * The inventory a client draws a GUI over: its own copy of the block entity, or a placeholder
     * of the size the layout's grids need when that copy has not arrived yet.
     */
    @GrugGenerated("a joined client's own copy or its placeholder: no singleplayer run reaches it")
    public static Inventory clientInventory(
            Object worldObj, int x, int y, int z, GrugGuiBuilder layout) {
        if (worldObj instanceof net.minecraft.world.World) {
            net.minecraft.block.entity.BlockEntity blockEntity =
                    ((net.minecraft.world.World) worldObj).getBlockEntity(x, y, z);
            if (blockEntity instanceof Inventory) {
                return (Inventory) blockEntity;
            }
        }
        int size = 0;
        for (GrugGuiBuilder.CraftingGridDef grid : layout.craftingGrids) {
            size = Math.max(size, grid.startSlot() + 9);
        }
        for (GrugGuiBuilder.SlotDef slot : layout.slots) {
            size = Math.max(size, slot.slot() + 1);
        }
        return new PlaceholderInventory(size);
    }

    /**
     * The inventory a bar reads its saved number from, which is the client's block entity when it
     * has one.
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
}
