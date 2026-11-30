package net.minecraft.block.entity;

import net.minecraft.block.Block;
import net.minecraft.block.FurnaceBlock;
import net.minecraft.block.material.Material;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

public class FurnaceBlockEntity extends BlockEntity implements Inventory {
    private ItemStack[] inventory = new ItemStack[3];
    private int fuelTime = 0;
    private int totalFuelTime = 0;
    private int cookTime = 0;

    @Override
    public int getSize() {
        return this.inventory.length;
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.inventory[slot];
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (this.inventory[slot] != null) {
            if (this.inventory[slot].size <= amount) {
                ItemStack var4 = this.inventory[slot];
                this.inventory[slot] = null;
                return var4;
            } else {
                ItemStack var3 = this.inventory[slot].split(amount);
                if (this.inventory[slot].size == 0) {
                    this.inventory[slot] = null;
                }

                return var3;
            }
        } else {
            return null;
        }
    }

    @Override
    public void setItem(int slot, ItemStack item) {
        this.inventory[slot] = item;
        if (item != null && item.size > this.getMaxStackSize()) {
            item.size = this.getMaxStackSize();
        }
    }

    @Override
    public String getInventoryName() {
        return "Chest";
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        NbtList var2 = nbt.getList("Items");
        this.inventory = new ItemStack[this.getSize()];

        for (int var3 = 0; var3 < var2.size(); var3++) {
            NbtCompound var4 = (NbtCompound) var2.get(var3);
            byte var5 = var4.getByte("Slot");
            if (var5 >= 0 && var5 < this.inventory.length) {
                this.inventory[var5] = new ItemStack(var4);
            }
        }

        this.fuelTime = nbt.getShort("BurnTime");
        this.cookTime = nbt.getShort("CookTime");
        this.totalFuelTime = this.getFuelTime(this.inventory[1]);
    }

    @Override
    public void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putShort("BurnTime", (short) this.fuelTime);
        nbt.putShort("CookTime", (short) this.cookTime);
        NbtList var2 = new NbtList();

        for (int var3 = 0; var3 < this.inventory.length; var3++) {
            if (this.inventory[var3] != null) {
                NbtCompound var4 = new NbtCompound();
                var4.putByte("Slot", (byte) var3);
                this.inventory[var3].writeNbt(var4);
                var2.addElement(var4);
            }
        }

        nbt.put("Items", var2);
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    public int getCookProgress(int range) {
        return this.cookTime * range / 200;
    }

    public int getLitProgress(int range) {
        if (this.totalFuelTime == 0) {
            this.totalFuelTime = 200;
        }

        return this.fuelTime * range / this.totalFuelTime;
    }

    public boolean hasFuel() {
        return this.fuelTime > 0;
    }

    @Override
    public void tick() {
        boolean var1 = this.fuelTime > 0;
        boolean var2 = false;
        if (this.fuelTime > 0) {
            this.fuelTime--;
        }

        if (!this.world.isMultiplayer) {
            if (this.fuelTime == 0 && this.canCook()) {
                this.totalFuelTime = this.fuelTime = this.getFuelTime(this.inventory[1]);
                if (this.fuelTime > 0) {
                    var2 = true;
                    if (this.inventory[1] != null) {
                        this.inventory[1].size--;
                        if (this.inventory[1].size == 0) {
                            this.inventory[1] = null;
                        }
                    }
                }
            }

            if (this.hasFuel() && this.canCook()) {
                this.cookTime++;
                if (this.cookTime == 200) {
                    this.cookTime = 0;
                    this.finishCooking();
                    var2 = true;
                }
            } else {
                this.cookTime = 0;
            }

            if (var1 != this.fuelTime > 0) {
                var2 = true;
                FurnaceBlock.updateLitState(this.fuelTime > 0, this.world, this.x, this.y, this.z);
            }
        }

        if (var2) {
            this.markDirty();
        }
    }

    private boolean canCook() {
        if (this.inventory[0] == null) {
            return false;
        } else {
            int var1 = this.getResult(this.inventory[0].getItem().id);
            if (var1 < 0) {
                return false;
            } else if (this.inventory[2] == null) {
                return true;
            } else if (this.inventory[2].id != var1) {
                return false;
            } else {
                return this.inventory[2].size < this.getMaxStackSize()
                                && this.inventory[2].size < this.inventory[2].getMaxSize()
                        ? true
                        : this.inventory[2].size < Item.BY_ID[var1].getMaxStackSize();
            }
        }
    }

    public void finishCooking() {
        if (this.canCook()) {
            int var1 = this.getResult(this.inventory[0].getItem().id);
            if (this.inventory[2] == null) {
                this.inventory[2] = new ItemStack(var1, 1);
            } else if (this.inventory[2].id == var1) {
                this.inventory[2].size++;
            }

            this.inventory[0].size--;
            if (this.inventory[0].size <= 0) {
                this.inventory[0] = null;
            }
        }
    }

    private int getResult(int input) {
        if (input == Block.IRON_ORE.id) {
            return Item.IRON_INGOT.id;
        } else if (input == Block.GOLD_ORE.id) {
            return Item.GOLD_INGOT.id;
        } else if (input == Block.DIAMOND_ORE.id) {
            return Item.DIAMOND.id;
        } else if (input == Block.SAND.id) {
            return Block.GLASS.id;
        } else if (input == Item.PORKCHOP.id) {
            return Item.COOKED_PORKCHOP.id;
        } else if (input == Block.COBBLESTONE.id) {
            return Block.STONE.id;
        } else {
            return input == Item.CLAY.id ? Item.BRICK.id : -1;
        }
    }

    private int getFuelTime(ItemStack item) {
        if (item == null) {
            return 0;
        } else {
            int var2 = item.getItem().id;
            if (var2 < 256 && Block.BY_ID[var2].material == Material.WOOD) {
                return 300;
            } else if (var2 == Item.STICK.id) {
                return 100;
            } else if (var2 == Item.COAL.id) {
                return 1600;
            } else {
                return var2 == Item.LAVA_BUCKET.id ? 20000 : 0;
            }
        }
    }
}
