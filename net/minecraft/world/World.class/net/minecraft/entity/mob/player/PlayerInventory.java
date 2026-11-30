package net.minecraft.entity.mob.player;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

public class PlayerInventory implements Inventory {
    public ItemStack[] items = new ItemStack[37];
    public ItemStack[] armor = new ItemStack[4];
    public ItemStack[] crafting = new ItemStack[4];
    public int selectedSlot = 0;
    private PlayerEntity player;
    public ItemStack cursorItem;
    public boolean dirty = false;

    public PlayerInventory(PlayerEntity player) {
        this.player = player;
    }

    public ItemStack getSelectedItem() {
        return this.items[this.selectedSlot];
    }

    private int getSlot(int item) {
        for (int var2 = 0; var2 < this.items.length; var2++) {
            if (this.items[var2] != null && this.items[var2].id == item) {
                return var2;
            }
        }

        return -1;
    }

    private int getSlotWithSpace(int item) {
        for (int var2 = 0; var2 < this.items.length; var2++) {
            if (this.items[var2] != null
                    && this.items[var2].id == item
                    && this.items[var2].size < this.items[var2].getMaxSize()
                    && this.items[var2].size < this.getMaxStackSize()) {
                return var2;
            }
        }

        return -1;
    }

    private int getEmptySlot() {
        for (int var1 = 0; var1 < this.items.length; var1++) {
            if (this.items[var1] == null) {
                return var1;
            }
        }

        return -1;
    }

    public void selectSlot(int block, boolean creative) {
        int var3 = this.getSlot(block);
        if (var3 >= 0 && var3 < 9) {
            this.selectedSlot = var3;
        }
    }

    public void scrollInHotbar(int amount) {
        if (amount > 0) {
            amount = 1;
        }

        if (amount < 0) {
            amount = -1;
        }

        this.selectedSlot -= amount;

        while (this.selectedSlot < 0) {
            this.selectedSlot += 9;
        }

        while (this.selectedSlot >= 9) {
            this.selectedSlot -= 9;
        }
    }

    private int addItemStack(int item, int amount) {
        int var3 = this.getSlotWithSpace(item);
        if (var3 < 0) {
            var3 = this.getEmptySlot();
        }

        if (var3 < 0) {
            return amount;
        } else {
            if (this.items[var3] == null) {
                this.items[var3] = new ItemStack(item, 0);
            }

            int var4 = amount;
            if (amount > this.items[var3].getMaxSize() - this.items[var3].size) {
                var4 = this.items[var3].getMaxSize() - this.items[var3].size;
            }

            if (var4 > this.getMaxStackSize() - this.items[var3].size) {
                var4 = this.getMaxStackSize() - this.items[var3].size;
            }

            if (var4 == 0) {
                return amount;
            } else {
                amount -= var4;
                this.items[var3].size += var4;
                this.items[var3].popAnimationTime = 5;
                return amount;
            }
        }
    }

    public void tick() {
        for (int var1 = 0; var1 < this.items.length; var1++) {
            if (this.items[var1] != null && this.items[var1].popAnimationTime > 0) {
                this.items[var1].popAnimationTime--;
            }
        }
    }

    public boolean removeOne(int item) {
        int var2 = this.getSlot(item);
        if (var2 < 0) {
            return false;
        } else {
            if (--this.items[var2].size <= 0) {
                this.items[var2] = null;
            }

            return true;
        }
    }

    public boolean addItem(ItemStack item) {
        if (item.metadata == 0) {
            item.size = this.addItemStack(item.id, item.size);
            if (item.size == 0) {
                return true;
            }
        }

        int var2 = this.getEmptySlot();
        if (var2 >= 0) {
            this.items[var2] = item;
            this.items[var2].popAnimationTime = 5;
            return true;
        } else {
            return false;
        }
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack[] var3 = this.items;
        if (slot >= this.items.length) {
            var3 = this.armor;
            slot -= this.items.length;
        }

        if (var3[slot] != null) {
            if (var3[slot].size <= amount) {
                ItemStack var5 = var3[slot];
                var3[slot] = null;
                return var5;
            } else {
                ItemStack var4 = var3[slot].split(amount);
                if (var3[slot].size == 0) {
                    var3[slot] = null;
                }

                return var4;
            }
        } else {
            return null;
        }
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        ItemStack[] var3 = this.items;
        if (slot >= var3.length) {
            slot -= var3.length;
            var3 = this.armor;
        }

        if (slot >= var3.length) {
            slot -= var3.length;
            var3 = this.crafting;
        }

        var3[slot] = item;
    }

    public float getMiningSpeed(Block block) {
        float var2 = 1.0F;
        if (this.items[this.selectedSlot] != null) {
            var2 *= this.items[this.selectedSlot].getMiningSpeed(block);
        }

        return var2;
    }

    public NbtList writeNbt(NbtList list) {
        for (int var2 = 0; var2 < this.items.length; var2++) {
            if (this.items[var2] != null) {
                NbtCompound var3 = new NbtCompound();
                var3.putByte("Slot", (byte) var2);
                this.items[var2].writeNbt(var3);
                list.addElement(var3);
            }
        }

        for (int var4 = 0; var4 < this.armor.length; var4++) {
            if (this.armor[var4] != null) {
                NbtCompound var6 = new NbtCompound();
                var6.putByte("Slot", (byte) (var4 + 100));
                this.armor[var4].writeNbt(var6);
                list.addElement(var6);
            }
        }

        for (int var5 = 0; var5 < this.crafting.length; var5++) {
            if (this.crafting[var5] != null) {
                NbtCompound var7 = new NbtCompound();
                var7.putByte("Slot", (byte) (var5 + 80));
                this.crafting[var5].writeNbt(var7);
                list.addElement(var7);
            }
        }

        return list;
    }

    public void readNbt(NbtList list) {
        this.items = new ItemStack[36];
        this.armor = new ItemStack[4];
        this.crafting = new ItemStack[4];

        for (int var2 = 0; var2 < list.size(); var2++) {
            NbtCompound var3 = (NbtCompound) list.get(var2);
            int var4 = var3.getByte("Slot") & 255;
            if (var4 >= 0 && var4 < this.items.length) {
                this.items[var4] = new ItemStack(var3);
            }

            if (var4 >= 80 && var4 < this.crafting.length + 80) {
                this.crafting[var4 - 80] = new ItemStack(var3);
            }

            if (var4 >= 100 && var4 < this.armor.length + 100) {
                this.armor[var4 - 100] = new ItemStack(var3);
            }
        }
    }

    @Override
    public int getSize() {
        return this.items.length + 4;
    }

    @Override
    public ItemStack getItem(int slot) {
        ItemStack[] var2 = this.items;
        if (slot >= var2.length) {
            slot -= var2.length;
            var2 = this.armor;
        }

        if (slot >= var2.length) {
            slot -= var2.length;
            var2 = this.crafting;
        }

        return var2[slot];
    }

    @Override
    public String getInventoryName() {
        return "Inventory";
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    public int getAttackDamage(Entity target) {
        ItemStack var2 = this.getItem(this.selectedSlot);
        return var2 != null ? var2.getAttackDamage(target) : 1;
    }

    public boolean canMineBlock(Block block) {
        if (block.material != Material.STONE
                && block.material != Material.IRON
                && block.material != Material.SNOW
                && block.material != Material.SNOW_LAYER) {
            return true;
        } else {
            ItemStack var2 = this.getItem(this.selectedSlot);
            return var2 != null ? var2.canMineBlock(block) : false;
        }
    }

    public ItemStack getArmor(int slot) {
        return this.armor[slot];
    }

    public int getArmorProtection() {
        int var1 = 0;
        int var2 = 0;
        int var3 = 0;

        for (int var4 = 0; var4 < this.armor.length; var4++) {
            if (this.armor[var4] != null && this.armor[var4].getItem() instanceof ArmorItem) {
                int var5 = this.armor[var4].getMaxDamage();
                int var6 = this.armor[var4].metadata;
                int var7 = var5 - var6;
                var2 += var7;
                var3 += var5;
                int var8 = ((ArmorItem) this.armor[var4].getItem()).protection;
                var1 += var8;
            }
        }

        return var3 == 0 ? 0 : (var1 - 1) * var2 / var3 + 1;
    }

    public void damageArmor(int damage) {
        for (int var2 = 0; var2 < this.armor.length; var2++) {
            if (this.armor[var2] != null && this.armor[var2].getItem() instanceof ArmorItem) {
                this.armor[var2].takeDamageAndBreak(damage);
                if (this.armor[var2].size == 0) {
                    this.armor[var2].onRemoved(this.player);
                    this.armor[var2] = null;
                }
            }
        }
    }

    public void dropAll() {
        for (int var1 = 0; var1 < this.items.length; var1++) {
            if (this.items[var1] != null) {
                this.player.dropItem(this.items[var1], true);
                this.items[var1] = null;
            }
        }

        for (int var2 = 0; var2 < this.armor.length; var2++) {
            if (this.armor[var2] != null) {
                this.player.dropItem(this.armor[var2], true);
                this.armor[var2] = null;
            }
        }
    }

    @Override
    public void markDirty() {
        this.dirty = true;
    }

    public boolean contentEquals(PlayerInventory other) {
        for (int var2 = 0; var2 < this.items.length; var2++) {
            if (!this.itemsEqual(other.items[var2], this.items[var2])) {
                return false;
            }
        }

        for (int var3 = 0; var3 < this.armor.length; var3++) {
            if (!this.itemsEqual(other.armor[var3], this.armor[var3])) {
                return false;
            }
        }

        for (int var4 = 0; var4 < this.crafting.length; var4++) {
            if (!this.itemsEqual(other.crafting[var4], this.crafting[var4])) {
                return false;
            }
        }

        return true;
    }

    private boolean itemsEqual(ItemStack item1, ItemStack item2) {
        if (item1 == null && item2 == null) {
            return true;
        } else {
            return item1 != null && item2 != null
                    ? item1.id == item2.id
                            && item1.size == item2.size
                            && item1.metadata == item2.metadata
                    : false;
        }
    }

    public PlayerInventory copy() {
        PlayerInventory var1 = new PlayerInventory(null);

        for (int var2 = 0; var2 < this.items.length; var2++) {
            var1.items[var2] = this.items[var2] != null ? this.items[var2].copy() : null;
        }

        for (int var3 = 0; var3 < this.armor.length; var3++) {
            var1.armor[var3] = this.armor[var3] != null ? this.armor[var3].copy() : null;
        }

        for (int var4 = 0; var4 < this.crafting.length; var4++) {
            var1.crafting[var4] = this.crafting[var4] != null ? this.crafting[var4].copy() : null;
        }

        return var1;
    }
}
