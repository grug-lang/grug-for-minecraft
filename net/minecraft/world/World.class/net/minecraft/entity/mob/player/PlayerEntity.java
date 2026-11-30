package net.minecraft.entity.mob.player;

import net.minecraft.block.Block;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.MonsterEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;

import java.util.List;

public class PlayerEntity extends MobEntity {
    public PlayerInventory inventory = new PlayerInventory(this);
    public byte userType = 0;
    public int score = 0;
    public float lastBob;
    public float bob;
    public boolean swingArm = false;
    public int swingArmTicks = 0;
    public String name;
    private int damageSpill = 0;

    public PlayerEntity(World world) {
        super(world);
        this.eyeHeight = 1.62F;
        this.setPositionAndAngles(
                world.spawnPointX + 0.5,
                world.spawnPointY + 1,
                world.spawnPointZ + 0.5,
                0.0F,
                0.0F);
        this.health = 20;
        this.modelName = "humanoid";
        this.rotationOffset = 180.0F;
        this.safeOnFireTime = 20;
        this.texture = "/char.png";
    }

    @Override
    public void rideTick() {
        super.rideTick();
        this.lastBob = this.bob;
        this.bob = 0.0F;
    }

    @Override
    public void resetPos() {
        this.eyeHeight = 1.62F;
        this.setSize(0.6F, 1.8F);
        super.resetPos();
        this.health = 20;
        this.deathTicks = 0;
    }

    @Override
    protected void aiTick() {
        if (this.swingArm) {
            this.swingArmTicks++;
            if (this.swingArmTicks == 8) {
                this.swingArmTicks = 0;
                this.swingArm = false;
            }
        } else {
            this.swingArmTicks = 0;
        }

        this.attackAnimationProgress = this.swingArmTicks / 8.0F;
    }

    @Override
    public void mobTick() {
        if (this.world.difficulty == 0 && this.health < 20 && this.ticks % 20 * 4 == 0) {
            this.heal(1);
        }

        this.inventory.tick();
        this.lastBob = this.bob;
        super.mobTick();
        float var1 =
                MathHelper.sqrt(this.velocityX * this.velocityX + this.velocityZ * this.velocityZ);
        float var2 = (float) Math.atan(-this.velocityY * 0.2F) * 15.0F;
        if (var1 > 0.1F) {
            var1 = 0.1F;
        }

        if (!this.onGround || this.health <= 0) {
            var1 = 0.0F;
        }

        if (this.onGround || this.health <= 0) {
            var2 = 0.0F;
        }

        this.bob = this.bob + (var1 - this.bob) * 0.4F;
        this.tilt = this.tilt + (var2 - this.tilt) * 0.8F;
        if (this.health > 0) {
            List var3 = this.world.getEntities(this, this.shape.grown(1.0, 0.0, 1.0));
            if (var3 != null) {
                for (int var4 = 0; var4 < var3.size(); var4++) {
                    this.onEntityCollision((Entity) var3.get(var4));
                }
            }
        }
    }

    private void onEntityCollision(Entity entity) {
        entity.onPlayerCollision(this);
    }

    public int getScore() {
        return this.score;
    }

    @Override
    public void die(Entity killer) {
        this.setSize(0.2F, 0.2F);
        this.setPosition(this.x, this.y, this.z);
        this.velocityY = 0.1F;
        if (this.name.equals("Notch")) {
            this.dropItem(new ItemStack(Item.APPLE, 1), true);
        }

        this.inventory.dropAll();
        if (killer != null) {
            this.velocityX =
                    -MathHelper.cos((this.damagedSwingDir + this.yaw) * (float) Math.PI / 180.0F)
                            * 0.1F;
            this.velocityZ =
                    -MathHelper.sin((this.damagedSwingDir + this.yaw) * (float) Math.PI / 180.0F)
                            * 0.1F;
        } else {
            this.velocityX = this.velocityZ = 0.0;
        }

        this.eyeHeight = 0.1F;
    }

    @Override
    public void takeKillScore(Entity victim, int score) {
        this.score += score;
    }

    public void dropItem(ItemStack item) {
        this.dropItem(item, false);
    }

    public void dropItem(ItemStack item, boolean dead) {
        if (item != null) {
            ItemEntity var3 =
                    new ItemEntity(
                            this.world, this.x, this.y - 0.3F + this.getEyeHeight(), this.z, item);
            var3.pickUpDelay = 40;
            float var4 = 0.1F;
            if (dead) {
                float var5 = this.random.nextFloat() * 0.5F;
                float var6 = this.random.nextFloat() * (float) Math.PI * 2.0F;
                var3.velocityX = -MathHelper.sin(var6) * var5;
                var3.velocityZ = MathHelper.cos(var6) * var5;
                var3.velocityY = 0.2F;
            } else {
                var4 = 0.3F;
                var3.velocityX =
                        -MathHelper.sin(this.yaw / 180.0F * (float) Math.PI)
                                * MathHelper.cos(this.pitch / 180.0F * (float) Math.PI)
                                * var4;
                var3.velocityZ =
                        MathHelper.cos(this.yaw / 180.0F * (float) Math.PI)
                                * MathHelper.cos(this.pitch / 180.0F * (float) Math.PI)
                                * var4;
                var3.velocityY =
                        -MathHelper.sin(this.pitch / 180.0F * (float) Math.PI) * var4 + 0.1F;
                var4 = 0.02F;
                float var10 = this.random.nextFloat() * (float) Math.PI * 2.0F;
                var4 *= this.random.nextFloat();
                var3.velocityX = var3.velocityX + Math.cos(var10) * var4;
                var3.velocityY =
                        var3.velocityY + (this.random.nextFloat() - this.random.nextFloat()) * 0.1F;
                var3.velocityZ = var3.velocityZ + Math.sin(var10) * var4;
            }

            this.spawnItem(var3);
        }
    }

    protected void spawnItem(ItemEntity item) {
        this.world.addEntity(item);
    }

    public float getMiningSpeed(Block block) {
        float var2 = this.inventory.getMiningSpeed(block);
        if (this.isSubmergedIn(Material.WATER)) {
            var2 /= 5.0F;
        }

        if (!this.onGround) {
            var2 /= 5.0F;
        }

        return var2;
    }

    public boolean canMineBlock(Block block) {
        return this.inventory.canMineBlock(block);
    }

    @Override
    public void readCustomNbt(NbtCompound nbt) {
        super.readCustomNbt(nbt);
        NbtList var2 = nbt.getList("Inventory");
        this.inventory.readNbt(var2);
    }

    @Override
    public void writeCustomNbt(NbtCompound nbt) {
        super.writeCustomNbt(nbt);
        nbt.put("Inventory", this.inventory.writeNbt(new NbtList()));
    }

    public void openChestMenu(Inventory inventory) {}

    public void openCraftingMenu() {}

    public void pickUp(Entity item, int count) {}

    @Override
    protected float getEyeHeight() {
        return 0.12F;
    }

    @Override
    public boolean takeDamage(Entity source, int amount) {
        this.farFromPlayerTicks = 0;
        if (this.health <= 0) {
            return false;
        } else if (this.invulnerableTimer > this.invulnerableTicks / 2.0F) {
            return false;
        } else {
            if (source instanceof MonsterEntity || source instanceof ArrowEntity) {
                if (this.world.difficulty == 0) {
                    amount = 0;
                }

                if (this.world.difficulty == 1) {
                    amount = amount / 3 + 1;
                }

                if (this.world.difficulty == 3) {
                    amount = amount * 3 / 2;
                }
            }

            int var3 = 25 - this.inventory.getArmorProtection();
            int var4 = amount * var3 + this.damageSpill;
            this.inventory.damageArmor(amount);
            amount = var4 / 25;
            this.damageSpill = var4 % 25;
            return amount == 0 ? false : super.takeDamage(source, amount);
        }
    }

    public void openFurnaceMenu(FurnaceBlockEntity furnace) {}

    public void openSignEditor(SignBlockEntity sign) {}

    public void interact(Entity target) {}

    public ItemStack getItemInHand() {
        return this.inventory.getSelectedItem();
    }

    public void clearItemInHand() {
        this.inventory.setItem(this.inventory.selectedSlot, null);
    }

    @Override
    public double getRideHeight() {
        return this.eyeHeight - 0.5F;
    }

    public void swingArm() {
        this.swingArmTicks = -1;
        this.swingArm = true;
    }
}
