package net.grug.minecraft.forge;

import net.grug.minecraft.core.GrugRecipeTransfer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The open menu as the recipe transfer reads and changes it (#867), over the game's own slots so
 * every rule a slot carries is the game's: a crafting slot's own stack size, a slot the player may
 * not take from, and the menu's own change broadcast.
 *
 * <p>An item is handed out as a one-count copy, because the transfer compares items with {@code
 * equals} and a game stack's equality includes its count: a copy of one makes the comparison the
 * item and its components alone, which is what the reference's {@code
 * ItemStack.isSameItemSameComponents} means. A count is read separately.
 */
final class ForgeMenuSlots implements GrugRecipeTransfer.Slots {

    private final Player player;
    private final AbstractContainerMenu menu;

    ForgeMenuSlots(Player player) {
        this.player = player;
        this.menu = player.containerMenu;
    }

    private Slot slot(int index) {
        return menu.getSlot(index);
    }

    @Override
    public int slotCount() {
        return menu.slots.size();
    }

    @Override
    public Object item(int index) {
        ItemStack stack = slot(index).getItem();
        return stack.isEmpty() ? null : stack.copyWithCount(1);
    }

    @Override
    public int count(int index) {
        return slot(index).getItem().getCount();
    }

    @Override
    public int maxStack(int index, Object item) {
        return slot(index).getMaxStackSize((ItemStack) item);
    }

    @Override
    public boolean mayPickup(int index) {
        return slot(index).mayPickup(player);
    }

    @Override
    public boolean mayPlace(int index, Object item) {
        return slot(index).mayPlace((ItemStack) item);
    }

    @Override
    public int insert(int index, Object itemObj, int count, int limit) {
        ItemStack item = (ItemStack) itemObj;
        Slot target = slot(index);
        int size = Math.min(count, Math.min(limit, target.getMaxStackSize(item)));
        if (size <= 0) {
            return 0;
        }
        ItemStack toInsert = item.copyWithCount(size);
        ItemStack remainder = target.safeInsert(toInsert);
        target.setChanged();
        return size - remainder.getCount();
    }

    @Override
    public int remove(int index, int count) {
        Slot target = slot(index);
        ItemStack before = target.getItem();
        if (before.isEmpty() || count <= 0) {
            return 0;
        }
        int taken = Math.min(count, before.getCount());
        target.remove(taken);
        target.setChanged();
        return taken;
    }

    @Override
    public void set(int index, Object itemObj, int count) {
        Slot target = slot(index);
        target.set(((ItemStack) itemObj).copyWithCount(count));
        target.setChanged();
    }

    @Override
    public void drop(Object itemObj, int count) {
        if (count <= 0) {
            return;
        }
        player.drop(((ItemStack) itemObj).copyWithCount(count), false);
    }

    @Override
    public void changed() {
        menu.broadcastChanges();
    }
}
